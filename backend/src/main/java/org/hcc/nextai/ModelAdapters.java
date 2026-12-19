package org.hcc.nextai;

import tools.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
class ModelAdapters {
 interface Adapter { String generate(Registry.Provider p,Registry.Model m,Registry.Connection c,String prompt,int maxTokens) throws Exception; }
 private final ObjectMapper json;
 private final Map<Registry.Transport,Adapter> adapters;
 private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
 private final HttpClient strictLargeHttp=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
     .followRedirects(HttpClient.Redirect.NEVER).proxy(ProxySelector.of(null)).build();
 private final String codexWorker,geminiWorker;
 ModelAdapters(ObjectMapper json,@Value("${nextai.workers.codex:}") String codex,@Value("${nextai.workers.gemini:}") String gemini){
  this.json=json;codexWorker=codex;geminiWorker=gemini;
  adapters=Map.of(Registry.Transport.API,this::api,Registry.Transport.LOCAL,this::api,Registry.Transport.CODEX_CLI,this::worker,Registry.Transport.GEMINI_CLI,this::worker);
 }
 String generate(Registry.Provider p,Registry.Model m,Registry.Connection c,String prompt,int maxTokens){return generate(p,m,c,prompt,maxTokens,"technical_review");}
 String generate(Registry.Provider p,Registry.Model m,Registry.Connection c,String prompt,int maxTokens,String purpose){
  if(c.type()==Registry.Transport.CODEX_CLI||c.type()==Registry.Transport.GEMINI_CLI){try{return worker(p,m,c,prompt,maxTokens,purpose);}catch(InterruptedException e){Thread.currentThread().interrupt();throw unavailable();}catch(Exception e){throw unavailable();}}
  try{return c.type()==Registry.Transport.LOCAL&&"synthetic_integer_check".equals(purpose)?api(p,m,c,prompt,maxTokens,true):adapters.get(c.type()).generate(p,m,c,prompt,maxTokens);}catch(InterruptedException e){Thread.currentThread().interrupt();throw unavailable();}catch(Exception e){throw unavailable();}
 }
 String secret(Registry.Connection c){if(c.secretRef()==null||c.secretRef().isBlank())throw unavailable();String value=System.getenv(c.secretRef());if(value==null||value.isBlank())throw unavailable();return value;}
 private String api(Registry.Provider p,Registry.Model m,Registry.Connection c,String prompt,int limit)throws Exception{return api(p,m,c,prompt,limit,false);}
 private String api(Registry.Provider p,Registry.Model m,Registry.Connection c,String prompt,int limit,boolean deterministic)throws Exception{
  String endpoint=c.endpoint();Map<String,Object> body;var message=List.of(Map.of("role","user","content",prompt));
  var headers=new HashMap<String,String>();
  boolean strictLarge=Registry.STRICT_LARGE_ENDPOINT.equals(endpoint);
  if(strictLarge&&(p.type()!=Registry.ProviderType.LOCAL||c.type()!=Registry.Transport.LOCAL
      ||!Registry.STRICT_LARGE_REMOTE.equals(m.remoteId())||!strictLargeIdentityReady()))throw unavailable();
  switch(p.type()){
   case OPENAI->{body=Map.of("model",m.remoteId(),"max_completion_tokens",limit,"messages",message);headers.put("Authorization","Bearer "+secret(c));}
   case ANTHROPIC->{body=Map.of("model",m.remoteId(),"max_tokens",limit,"messages",message);headers.put("x-api-key",secret(c));headers.put("anthropic-version","2023-06-01");}
   case GEMINI->{endpoint+="/models/"+m.remoteId()+":generateContent";body=Map.of("contents",List.of(Map.of("parts",List.of(Map.of("text",prompt)))),"generationConfig",Map.of("maxOutputTokens",limit));headers.put("x-goog-api-key",secret(c));}
   case LOCAL->{if(endpoint.endsWith("/v1/chat/completions")){
    var localBody=new HashMap<String,Object>(Map.of("model",m.remoteId(),"stream",false,"messages",message,"max_tokens",limit,"chat_template_kwargs",Map.of("enable_thinking",false)));
    if(deterministic)localBody.put("temperature",0);
    body=localBody;
   }else {var localBody=new HashMap<String,Object>();localBody.put("model",m.remoteId());localBody.put("stream",false);localBody.put("messages",message);localBody.put("options",Map.of("num_predict",limit));if(m.remoteId().toLowerCase(Locale.ROOT).startsWith("qwen3"))localBody.put("think",false);body=localBody;}}
   default->throw unavailable();
  }
  var node=strictLarge?send(endpoint,body,headers,strictLargeHttp):send(endpoint,body,headers);
  if(strictLarge&&!strictLargeCompletionMatches(node))throw unavailable();
  String result=switch(p.type()){
   case OPENAI->node.path("choices").path(0).path("message").path("content").asText();
   case ANTHROPIC->join(node.path("content"),"text");
   case GEMINI->join(node.path("candidates").path(0).path("content").path("parts"),"text");
   case LOCAL->c.endpoint().endsWith("/v1/chat/completions")?node.path("choices").path(0).path("message").path("content").asText():node.path("message").path("content").asText();
  };return bounded(result);
 }
 boolean strictLargeIdentityReady(){
  try{
   var req=HttpRequest.newBuilder(URI.create(Registry.STRICT_LARGE_MODELS_ENDPOINT))
       .timeout(Duration.ofSeconds(4)).GET().build();
   var pending=strictLargeHttp.sendAsync(req,ignored->new BoundedBody());
   try{
    var result=pending.get(4,java.util.concurrent.TimeUnit.SECONDS);
    return result.statusCode()==200&&strictLargeManifestMatches(json.readTree(result.body()));
   }finally{pending.cancel(true);}
  }catch(InterruptedException stopped){Thread.currentThread().interrupt();return false;}
  catch(Exception unavailable){return false;}
 }
 static boolean strictLargeManifestMatches(JsonNode payload){
  var entries=payload.path("data");
  if(!entries.isArray()||entries.size()!=1)return false;
  var entry=entries.get(0);
  var count=entry.path("meta").path("n_params");
  return Registry.STRICT_LARGE_REMOTE.equals(entry.path("id").asText(""))
      &&"llamacpp".equals(entry.path("owned_by").asText(""))
      &&count.isIntegralNumber()&&count.canConvertToLong()&&count.asLong()>=7_000_000_000L&&count.asLong()<9_000_000_000L;
 }
 static boolean strictLargeCompletionMatches(JsonNode payload){
  return Registry.STRICT_LARGE_REMOTE.equals(payload.path("model").asText(""));
 }
 private static String join(JsonNode parts,String key){var out=new StringBuilder();parts.forEach(p->out.append(p.path(key).asText()));return out.toString();}
 /** CLI execution is delegated to an operator-installed isolated worker, never a shell in the API process. */
 private String worker(Registry.Provider p,Registry.Model m,Registry.Connection c,String prompt,int limit)throws Exception{return worker(p,m,c,prompt,limit,"technical_review");}
 private String worker(Registry.Provider p,Registry.Model m,Registry.Connection c,String prompt,int limit,String purpose)throws Exception{
  String endpoint=c.type()==Registry.Transport.CODEX_CLI?codexWorker:geminiWorker;
  if(endpoint.isBlank())throw unavailable();
  var uri=URI.create(endpoint);
  if(!"http".equals(uri.getScheme())||!Set.of("localhost","127.0.0.1","[::1]","host.docker.internal").contains(uri.getHost())||uri.getUserInfo()!=null||uri.getQuery()!=null||uri.getFragment()!=null)throw unavailable();
  if(uri.getPath().equals("/v1/execute")){
   if(!DesktopCliBridgeValidator.isDesktopCliConfigured(endpoint,true))throw unavailable();
   boolean defaultModel=m.remoteId().equals("default");
   boolean scopedCliModel=m.remoteId().matches("(codex|agy|gcli|hostlocal)\\.[A-Za-z0-9._-]{1,130}");
   if(!defaultModel&&!scopedCliModel)throw unavailable();
   String role=purpose.endsWith("_assist")?purpose.substring(0,purpose.length()-7).toUpperCase(java.util.Locale.ROOT):"ANALYST";
   if(!Set.of("ORCHESTRATOR","ANALYST","HUMAN_CENTERED_TRANSFORMATION_ARCHITECT","ARCHITECT","UX_UI_DESIGNER","DEVELOPER","OPEN_SOURCE_SPECIALIST","TEST_SPECIALIST","SECURITY_SPECIALIST","AUDITOR","DEVOPS").contains(role))role="ANALYST";
   var payload=new HashMap<String,Object>(Map.of("providerId",c.type()==Registry.Transport.CODEX_CLI?"codex-cli":"gemini-cli","role",role,"prompt",prompt,"timeoutSeconds",150));
   if(scopedCliModel)payload.put("model",m.remoteId());
   return bounded(send(endpoint,payload,Map.of("Authorization","Bearer "+secret(c))).path("output").asText());
  }
  return bounded(send(endpoint,Map.of("protocol","nextai.cli.v1","model",m.remoteId(),"prompt",prompt,"maxOutputTokens",limit,"toolsAllowed",false),Map.of("Authorization","Bearer "+secret(c))).path("text").asText());
 }
 private JsonNode send(String endpoint,Object body,Map<String,String> headers)throws Exception{
  return send(endpoint,body,headers,http);
 }
 private JsonNode send(String endpoint,Object body,Map<String,String> headers,HttpClient client)throws Exception{
  var b=HttpRequest.newBuilder(URI.create(endpoint)).timeout(Duration.ofSeconds(175)).header("Content-Type","application/json");headers.forEach(b::header);
  var pending=client.sendAsync(b.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build(),ignored -> new BoundedBody());
  try {
   var response=pending.get(175,java.util.concurrent.TimeUnit.SECONDS);
   if(response.statusCode()!=200)throw unavailable();return json.readTree(response.body());
  } finally {pending.cancel(true);}
 }
 /** Bound memory before buffering and enforce a deadline across headers and the entire body. */
 static class BoundedBody implements HttpResponse.BodySubscriber<byte[]> {
  private final java.util.concurrent.CompletableFuture<byte[]> result=new java.util.concurrent.CompletableFuture<>();
  private final java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
  private java.util.concurrent.Flow.Subscription subscription;
  public java.util.concurrent.CompletionStage<byte[]> getBody(){return result;}
  public void onSubscribe(java.util.concurrent.Flow.Subscription s){subscription=s;s.request(1);}
  public void onNext(List<java.nio.ByteBuffer> chunks){
   for(var chunk:chunks){if((long)out.size()+chunk.remaining()>262144){subscription.cancel();result.completeExceptionally(new IllegalStateException("response_too_large"));return;}byte[] bytes=new byte[chunk.remaining()];chunk.get(bytes);out.writeBytes(bytes);}subscription.request(1);
  }
  public void onError(Throwable error){result.completeExceptionally(error);}
  public void onComplete(){result.complete(out.toByteArray());}

 }
 private static String bounded(String text){if(text.isBlank()||text.length()>48000)throw unavailable();return text;}
 static ResponseStatusException unavailable(){return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"connection_unavailable");}
}
