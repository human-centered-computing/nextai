package org.hcc.nextai;

import java.net.*;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.KeyStore;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.Flow;
import java.util.stream.Collectors;
import javax.net.ssl.*;

/** Private Java NextShield service protocol; no legacy fallback or external destination. */
final class JavaShieldTransport {
 static final String MODE="strict";
 static final int MAX_FORM=524_288, MAX_RESPONSE=262_144;
 record Session(String receipt,String maskedText,String original){
  @Override public String toString(){return "StrictSession[redacted]";}
 }
 private final URI base;
 private final HttpClient http;

 JavaShieldTransport(String base, SSLContext tls) {
  URI endpoint=URI.create(base);
  if(!"https".equals(endpoint.getScheme())
      || !Set.of("hcc-nextshield-java","localhost","127.0.0.1").contains(endpoint.getHost())
      || endpoint.getPort()<1 || endpoint.getPort()>65535
      || endpoint.getRawUserInfo()!=null || endpoint.getRawQuery()!=null || endpoint.getRawFragment()!=null
      || !Set.of("","/").contains(endpoint.getRawPath()))
   throw new IllegalArgumentException("invalid java shield endpoint");
  this.base=endpoint;
  var options=new SSLParameters();
  options.setProtocols(new String[]{"TLSv1.3"});
  options.setEndpointIdentificationAlgorithm("HTTPS");
  this.http=HttpClient.newBuilder().sslContext(tls).sslParameters(options)
      .proxy(new ProxySelector() {
       @Override public List<Proxy> select(URI uri){return List.of(Proxy.NO_PROXY);}
       @Override public void connectFailed(URI uri,SocketAddress address,java.io.IOException failure){}
      }).version(HttpClient.Version.HTTP_1_1).followRedirects(HttpClient.Redirect.NEVER)
      .connectTimeout(Duration.ofSeconds(3)).build();
 }

 static SSLContext tls(Path client,Path clientPassword,Path trust,Path trustPassword) throws Exception {
  char[] cp=password(clientPassword),tp=null;
  try {
   tp=password(trustPassword);
   KeyStore clientKeys=load(client,cp), serverTrust=load(trust,tp);
   if(clientKeys.size()!=1 || !clientKeys.isKeyEntry(clientKeys.aliases().nextElement())
       || serverTrust.size()!=1 || !serverTrust.isCertificateEntry(serverTrust.aliases().nextElement()))
    throw new IllegalArgumentException("dedicated Java Shield certificates required");
   var keys=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
   keys.init(clientKeys,cp);
   var roots=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
   roots.init(serverTrust);
   SSLContext tls=SSLContext.getInstance("TLSv1.3");
   tls.init(keys.getKeyManagers(),roots.getTrustManagers(),null);
   return tls;
  } finally {
   Arrays.fill(cp,'\0');
   if(tp!=null) Arrays.fill(tp,'\0');
  }
 }
 private static KeyStore load(Path path,char[] secret) throws Exception {
  var store=KeyStore.getInstance("PKCS12");
  try(var in=Files.newInputStream(path)) {
   byte[] bytes=in.readNBytes(1_048_577);
   try {
    if(bytes.length==0||bytes.length>1_048_576)throw new IllegalArgumentException("invalid certificate store size");
    store.load(new java.io.ByteArrayInputStream(bytes),secret);
   } finally {Arrays.fill(bytes,(byte)0);}
  }
  return store;
 }
 private static char[] password(Path path) throws Exception {
  try(var in=Files.newInputStream(path)) {
   byte[] bytes=in.readNBytes(1025);
   try {
    if(bytes.length==0||bytes.length>1024)throw new IllegalArgumentException("invalid certificate password size");
    var chars=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes));
    int end=chars.limit();
    while(end>0&&(chars.get(end-1)=='\n'||chars.get(end-1)=='\r'))end--;
    if(end==0)throw new IllegalArgumentException("invalid certificate password");
    char[] value=new char[end];
    chars.get(value);
    if(chars.hasArray())Arrays.fill(chars.array(),'\0');
    return value;
   } finally {Arrays.fill(bytes,(byte)0);}
  }
 }
 Session mask(String original) {
  var reply=post("/v1/mask",Map.of("text",original,"mode",MODE));
  var receipts=reply.headers().allValues("X-NextShield-Receipt");
  var modes=reply.headers().allValues("X-NextShield-Mode");
  if(receipts.size()!=1||!receipts.getFirst().matches("[A-Za-z0-9_-]{64}") || !modes.equals(List.of(MODE)))
   throw NextShieldClient.unavailable();
  return new Session(receipts.getFirst(),reply.body(),original);
 }
 String restore(Session s,String maskedResponse) {
  if(s.original()==null||s.receipt()==null||!s.receipt().matches("[A-Za-z0-9_-]{64}"))
   throw NextShieldClient.unavailable();
  return post("/v1/restore",Map.of("original",s.original(),"masked",s.maskedText(),
      "processed",maskedResponse,"mode",MODE,"receipt",s.receipt())).body();
 }
 private HttpResponse<String> post(String path,Map<String,String> fields) {
  try {
   if(fields.values().stream().anyMatch(v->v.length()>MAX_RESPONSE||!StandardCharsets.UTF_8.newEncoder().canEncode(v)))
    throw NextShieldClient.unavailable();
   String form=fields.entrySet().stream().sorted(Map.Entry.comparingByKey())
       .map(e->e.getKey()+"="+URLEncoder.encode(e.getValue(),StandardCharsets.UTF_8))
       .collect(Collectors.joining("&"));
   if(form.length()>MAX_FORM)throw NextShieldClient.unavailable();
   var req=HttpRequest.newBuilder(base.resolve(path)).timeout(Duration.ofSeconds(8))
       .header("Content-Type","application/x-www-form-urlencoded")
       .POST(HttpRequest.BodyPublishers.ofString(form,StandardCharsets.UTF_8)).build();
   CompletableFuture<HttpResponse<String>> pending=http.sendAsync(req,meta->new BoundedUtf8());
   try {
    var result=pending.get(8,TimeUnit.SECONDS);
    if(result.statusCode()!=200
        || !result.headers().allValues("Content-Type").equals(List.of("text/plain; charset=utf-8"))
        || result.body().isBlank())
     throw NextShieldClient.unavailable();
    return result;
   } finally { if(!pending.isDone())pending.cancel(true); }
  } catch(InterruptedException e) {
   Thread.currentThread().interrupt();
   throw NextShieldClient.unavailable();
  } catch(Exception e) {throw NextShieldClient.unavailable();}
 }
 private static final class BoundedUtf8 implements HttpResponse.BodySubscriber<String> {
  private final CompletableFuture<String> result=new CompletableFuture<>();
  private final byte[] bytes=new byte[MAX_RESPONSE];
  private int used;
  private Flow.Subscription subscription;
  @Override public CompletionStage<String> getBody(){return result;}
  @Override public void onSubscribe(Flow.Subscription s){subscription=s;s.request(1);}
  @Override public void onNext(List<ByteBuffer> segments){
   for(var segment:segments){
    int n=segment.remaining();
    if(n>bytes.length-used){
     subscription.cancel();onError(new IllegalArgumentException("oversized Java Shield response"));return;
    }
    segment.get(bytes,used,n);used+=n;
   }
   subscription.request(1);
  }
  @Override public void onError(Throwable failure){
   Arrays.fill(bytes,(byte)0);result.completeExceptionally(failure);
  }
  @Override public void onComplete(){
   try { result.complete(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes,0,used)).toString()); }
   catch(Exception e){result.completeExceptionally(e);}
   finally {Arrays.fill(bytes,(byte)0);}
  }
 }
}
