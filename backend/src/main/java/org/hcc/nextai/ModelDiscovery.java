package org.hcc.nextai;

import java.io.IOException;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Automatic model discovery over allowlisted local services (Ollama, llama.cpp)
 * and the cross-platform loopback/host-gateway Desktop AI Bridge (macOS, Windows, Linux).
 */
@Service
class ModelDiscovery {
 record Target(String chatEndpoint,String runtime,String path,String listField,String idField,String providerId) {}
 record Model(String runtime,String modelId,String firstSeenAt,String lastSeenAt,boolean detected) {}
 record DiscoveredModel(String id,String name,String providerId,String remoteId,String runtime,boolean authenticated,boolean local) {}
 record Report(int configuredTargets,List<Model> models) {}
 record DiscoveredAi(String id,String name,String kind,String runtime,String endpoint,boolean reachable,boolean apiCapable,List<String> models,String note) {}
 record ScanReport(String platform,boolean inDocker,boolean hostBridgeConnected,String scannedAt,List<DiscoveredAi> items,Report inventory) {}
 interface Reader { JsonNode read(URI endpoint) throws IOException, InterruptedException; }
 interface BridgeReader { JsonNode read(URI endpoint,String bearerToken) throws IOException, InterruptedException; }

 private static final Pattern MODEL_ID=Pattern.compile("[a-zA-Z0-9][a-zA-Z0-9._:/-]{0,149}");
 private static final Pattern SLUG_ID=Pattern.compile("[a-z0-9][a-z0-9-]{0,63}");
 private static final Pattern SCOPED_REMOTE_ID=Pattern.compile("default|(codex|agy|gcli|hostlocal)\\.[A-Za-z0-9._-]{1,130}");
 private static final int MAX_ITEMS=128;
 private static final Map<String,Target> TARGETS=Map.of(
  "http://hcc-nextai-ollama:11434/api/chat",new Target("http://hcc-nextai-ollama:11434/api/chat","Ollama","http://hcc-nextai-ollama:11434/api/tags","models","name","ollama"),
  "http://hcc-ollama:11434/api/chat",new Target("http://hcc-ollama:11434/api/chat","Ollama","http://hcc-ollama:11434/api/tags","models","name","ollama"),
  "http://hcc-nextai-llama:8080/v1/chat/completions",new Target("http://hcc-nextai-llama:8080/v1/chat/completions","llama.cpp","http://hcc-nextai-llama:8080/v1/models","data","id","local"),
  Registry.STRICT_LARGE_ENDPOINT,new Target(Registry.STRICT_LARGE_ENDPOINT,"llama.cpp",Registry.STRICT_LARGE_MODELS_ENDPOINT,"data","id","local"),
  "http://hcc-llama-cpp:8080/v1/chat/completions",new Target("http://hcc-llama-cpp:8080/v1/chat/completions","llama.cpp","http://hcc-llama-cpp:8080/v1/models","data","id","local")
 );
 private static final Set<String> BUILTIN_LOCAL_REMOTES=Set.of(
  "qwen3:0.6b","qwen3-06b",Registry.STRICT_LARGE_REMOTE,"Qwen3-8B-Q4_K_M.gguf","qwen3-nextai:8b"
 );

 private final ObjectMapper json;
 private final Path file;
 private final List<Target> targets;
 private final List<URI> bridgeTargets;
 private final Function<String,String> environment;
 private final Reader reader;
 private final BridgeReader bridgeReader;
 private volatile List<Model> models;
 private volatile List<DiscoveredModel> discoveredModels=List.of();
 private volatile boolean lastBridgeConnected=false;
 private volatile String lastHostPlatform="";

 @org.springframework.beans.factory.annotation.Autowired
 ModelDiscovery(ObjectMapper json,
                @Value("${nextai.registry.path:.runtime/registry.json}") String path,
                @Value("${nextai.local.endpoints:}") String allowed,
                @Value("${nextai.workers.codex:}") String codexWorker,
                @Value("${nextai.workers.gemini:}") String geminiWorker)throws IOException {
  this(json,path,allowed,codexWorker,geminiWorker,System::getenv,httpReader(json),httpBridgeReader(json));
 }
 ModelDiscovery(ObjectMapper json,String path,String allowed,Reader reader)throws IOException {
  this(json,path,allowed,"","",k->null,reader,(u,t)->{throw new IOException("bridge_disabled");});
 }
 ModelDiscovery(ObjectMapper json,String path,String allowed,String codexWorker,String geminiWorker,
                Function<String,String> environment,Reader reader,BridgeReader bridgeReader)throws IOException {
  this.json=json;this.reader=reader;this.bridgeReader=bridgeReader;this.environment=environment;
  Path registryPath=Path.of(path).toAbsolutePath();
  file=registryPath.resolveSibling("discovery-"+registryPath.getFileName());
  targets=Arrays.stream(allowed.split(",")).map(String::strip).map(TARGETS::get).filter(Objects::nonNull).distinct().toList();
  bridgeTargets=resolveBridgeInventoryUris(codexWorker,geminiWorker,environment.apply("NEXTAI_SECRET_HOST_CLI"));
  models=Files.isRegularFile(file)
    ?Arrays.stream(json.readValue(Files.readString(file),Model[].class)).limit(MAX_ITEMS)
      .filter(m->m!=null&&MODEL_ID.matcher(m.modelId()).matches())
      .map(m->new Model(m.runtime(),m.modelId(),m.firstSeenAt(),m.lastSeenAt(),false)).toList()
    :List.of();
 }

 private static List<URI> resolveBridgeInventoryUris(String codexWorker,String geminiWorker,String token){
  boolean hasToken=token!=null&&!token.isBlank();
  var uris=new LinkedHashSet<URI>();
  for(String candidate:List.of(codexWorker==null?"":codexWorker,geminiWorker==null?"":geminiWorker)){
   if(DesktopCliBridgeValidator.isDesktopCliConfigured(candidate,hasToken)){
    URI execUri=URI.create(candidate);
    uris.add(URI.create(execUri.getScheme()+"://"+execUri.getRawAuthority()+"/v1/models"));
   }
  }
  return List.copyOf(uris);
 }

 Report report(){return new Report(targets.size()+bridgeTargets.size(),models);}
 List<DiscoveredModel> discoveredModels(){return discoveredModels;}

 Report refreshNow(){
  refreshInternal(true);
  return report();
 }

 ScanReport scan(){
  refreshInternal(true);
  boolean inDocker=Files.exists(Path.of("/.dockerenv"));
  String os=lastHostPlatform.isBlank()
    ?(System.getProperty("os.name","unknown")+" ("+System.getProperty("os.arch","unknown")+")")
    :lastHostPlatform;
  Map<String,List<String>> byRuntime=new LinkedHashMap<>();
  for(Model m:models){
   if(m.detected())byRuntime.computeIfAbsent(m.runtime(),k->new ArrayList<>()).add(m.modelId());
  }
  List<DiscoveredAi> items=new ArrayList<>();
  byRuntime.forEach((rt,list)->{
   boolean cli=rt.contains("CLI")||rt.contains("Host");
   items.add(new DiscoveredAi(slugify(rt),rt,cli?"host_bridge":"allowlisted_local",rt,"",true,true,List.copyOf(list),
     cli?"cli_detected_via_host_bridge":"allowlisted_runtime_online"));
  });
  return new ScanReport(os,inDocker,lastBridgeConnected,Instant.now().toString(),List.copyOf(items),report());
 }

 @Scheduled(initialDelayString="${nextai.discovery.initial-delay-ms:1000}",fixedDelayString="${nextai.discovery.refresh-ms:60000}")
 synchronized void refresh(){
  refreshInternal(false);
 }

 private synchronized void refreshInternal(boolean forceBridgeRefresh){
  if(targets.isEmpty()&&bridgeTargets.isEmpty())return;
  Map<String,Model> previous=new HashMap<>();
  for(Model model:models)previous.put(key(model.runtime(),model.modelId()),model);
  Map<String,Model> next=new TreeMap<>();
  Map<String,DiscoveredModel> nextDiscovered=new LinkedHashMap<>();
  String now=Instant.now().toString();

  for(Target target:targets){
   try{
    JsonNode items=reader.read(URI.create(target.path())).path(target.listField());
    if(!items.isArray())continue;
    int count=0;
    for(JsonNode item:items){
     if(++count>MAX_ITEMS || next.size()>=MAX_ITEMS)break;
     String id=item.path(target.idField()).asText("");
     if(!MODEL_ID.matcher(id).matches())continue;
     var k=key(target.runtime(),id);var before=previous.get(k);
     next.put(k,new Model(target.runtime(),id,before==null?now:before.firstSeenAt(),now,true));
     if(!BUILTIN_LOCAL_REMOTES.contains(id)
         &&!Registry.STRICT_LARGE_ENDPOINT.equals(target.chatEndpoint())
         &&!Registry.PUBLIC_LLAMA_ENDPOINT.equals(target.chatEndpoint())
         &&!Registry.PUBLIC_LOCAL_ENDPOINT.equals(target.chatEndpoint())){
      String slug=slugify("local-"+target.providerId()+"-"+id);
      if(SLUG_ID.matcher(slug).matches()){
       nextDiscovered.putIfAbsent(slug,new DiscoveredModel(slug,target.runtime()+" · "+id,target.providerId(),id,target.runtime(),true,true));
      }
     }
    }
   }catch(InterruptedException stop){Thread.currentThread().interrupt();return;}
   catch(IOException|RuntimeException unavailable){/* No credentials or prompt contents are logged. */}
  }

  String bridgeToken=environment.apply("NEXTAI_SECRET_HOST_CLI");
  boolean bridgeOk=false;
  String detectedPlatform="";
  if(bridgeToken!=null&&!bridgeToken.isBlank()){
   for(URI bridgeUri:bridgeTargets){
    try{
     URI targetUri=forceBridgeRefresh?URI.create(bridgeUri.toString()+"?refresh=1"):bridgeUri;
     JsonNode root=bridgeReader.read(targetUri,bridgeToken);
     bridgeOk=true;
     String platform=root.path("platform").asText("");
     if(!platform.isBlank())detectedPlatform=platform;
     JsonNode items=root.path("models");
     if(!items.isArray())continue;
     int count=0;
     for(JsonNode item:items){
      if(++count>MAX_ITEMS || next.size()>=MAX_ITEMS)break;
      String slug=item.path("id").asText("");
      String name=item.path("name").asText("");
      String providerId=item.path("providerId").asText("");
      String remoteId=item.path("remoteId").asText("");
      String runtime=item.path("runtime").asText("Desktop CLI");
      boolean auth=item.path("authenticated").asBoolean(false);
      boolean local=item.path("local").asBoolean(false);
      if(!SLUG_ID.matcher(slug).matches()||name.isBlank()||name.length()>100)continue;
      if(!Set.of("openai","gemini").contains(providerId))continue;
      if(!SCOPED_REMOTE_ID.matcher(remoteId).matches()||"default".equals(remoteId))continue;
      String runtimeLabel=platform.isBlank()?runtime:(runtime+" ("+platform+")");
      var k=key(runtimeLabel,remoteId);var before=previous.get(k);
      next.put(k,new Model(runtimeLabel,remoteId,before==null?now:before.firstSeenAt(),now,auth));
      nextDiscovered.putIfAbsent(slug,new DiscoveredModel(slug,name,providerId,remoteId,runtimeLabel,auth,local));
     }
    }catch(InterruptedException stop){Thread.currentThread().interrupt();return;}
    catch(IOException|RuntimeException unavailable){/* Bridge offline; keep previous state safely. */}
   }
  }

  lastBridgeConnected=bridgeOk;
  if(!detectedPlatform.isBlank())lastHostPlatform=detectedPlatform;
  discoveredModels=List.copyOf(nextDiscovered.values());
  for(Model old:previous.values()){
   if(next.size()>=MAX_ITEMS)break;
   next.putIfAbsent(key(old.runtime(),old.modelId()),new Model(old.runtime(),old.modelId(),old.firstSeenAt(),old.lastSeenAt(),false));
  }
  List<Model> update=List.copyOf(next.values());
  if(update.equals(models))return;
  try{persist(update);models=update;}
  catch(IOException|RuntimeException failed){/* Do not represent unpersisted records as saved. */}
 }

 private static String slugify(String raw){
  String s=raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+","-").replaceAll("^-+|-+$","");
  if(s.isEmpty())return "discovered-model";
  return s.length()>63?s.substring(0,63).replaceAll("-+$",""):s;
 }
 private static String key(String runtime,String id){return runtime+"\n"+id;}
 private void persist(List<Model> value)throws IOException{
  Files.createDirectories(file.getParent());
  Path temp=Files.createTempFile(file.getParent(),"nextai-discovery-",".tmp");
  try{
   try{Files.setPosixFilePermissions(temp,PosixFilePermissions.fromString("rw-------"));}catch(UnsupportedOperationException ignored){}
   json.writeValue(temp.toFile(),value);Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
  }finally{Files.deleteIfExists(temp);}
 }
 private static Reader httpReader(ObjectMapper json){
  var http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).followRedirects(HttpClient.Redirect.NEVER).proxy(ProxySelector.of(null)).build();
  return uri->{
   var req=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(3)).header("Accept","application/json").GET().build();
   var response=http.send(req,HttpResponse.BodyHandlers.ofInputStream());
   try(var body=response.body()){
    if(response.statusCode()!=200||!response.headers().firstValue("Content-Type").orElse("").toLowerCase(Locale.ROOT).startsWith("application/json"))throw new IOException("not_model_inventory");
    byte[] bytes=body.readNBytes(65537);
    if(bytes.length>65536)throw new IOException("model_inventory_too_large");
    return json.readTree(bytes);
   }
  };
 }
 private static BridgeReader httpBridgeReader(ObjectMapper json){
  var http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).proxy(ProxySelector.of(null)).build();
  return (uri,token)->{
   var req=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(25))
       .header("Accept","application/json")
       .header("Authorization","Bearer "+token).GET().build();
   var response=http.send(req,HttpResponse.BodyHandlers.ofInputStream());
   try(var body=response.body()){
    if(response.statusCode()!=200||!response.headers().firstValue("Content-Type").orElse("").toLowerCase(Locale.ROOT).startsWith("application/json"))throw new IOException("not_bridge_inventory");
    byte[] bytes=body.readNBytes(65537);
    if(bytes.length>65536)throw new IOException("bridge_inventory_too_large");
    return json.readTree(bytes);
   }
  };
 }
}
