package org.hcc.nextai;

import java.io.IOException;
import java.net.URI;
import java.net.ProxySelector;

import java.net.http.*;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Read-only model discovery over exact operator-allowlisted local services. */
@Service
class ModelDiscovery {
 record Target(String runtime,String path,String listField,String idField) {}
 record Model(String runtime,String modelId,String firstSeenAt,String lastSeenAt,boolean detected) {}
 record Report(int configuredTargets,List<Model> models) {}
 interface Reader { JsonNode read(URI endpoint) throws IOException, InterruptedException; }

 private static final Pattern MODEL_ID=Pattern.compile("[a-zA-Z0-9][a-zA-Z0-9._:/-]{0,149}");
 private static final int MAX_ITEMS=128;
 private static final Map<String,Target> TARGETS=Map.of(
  "http://hcc-nextai-ollama:11434/api/chat",new Target("Ollama","http://hcc-nextai-ollama:11434/api/tags","models","name"),
  "http://hcc-ollama:11434/api/chat",new Target("Ollama","http://hcc-ollama:11434/api/tags","models","name"),
  "http://hcc-nextai-llama:8080/v1/chat/completions",new Target("llama.cpp","http://hcc-nextai-llama:8080/v1/models","data","id"),
  "http://hcc-llama-cpp:8080/v1/chat/completions",new Target("llama.cpp","http://hcc-llama-cpp:8080/v1/models","data","id")
 );
 private final ObjectMapper json;
 private final Path file;
 private final List<Target> targets;
 private final Reader reader;
 private volatile List<Model> models;

 @org.springframework.beans.factory.annotation.Autowired
 ModelDiscovery(ObjectMapper json,@Value("${nextai.registry.path:.runtime/registry.json}") String path,
                @Value("${nextai.local.endpoints:}") String allowed,
                @Value("${NEXTAI_DISCOVERY_ENABLED:false}") boolean enabled)throws IOException {
  this(json,path,enabled?allowed:"",httpReader(json));
 }
 ModelDiscovery(ObjectMapper json,String path,String allowed,Reader reader)throws IOException {
  this.json=json;this.reader=reader;
  Path registryPath=Path.of(path).toAbsolutePath();
  file=registryPath.resolveSibling("discovery-"+registryPath.getFileName());
  targets=Arrays.stream(allowed.split(",")).map(String::strip).map(TARGETS::get).filter(Objects::nonNull).distinct().toList();
  models=targets.isEmpty()?List.of():loadHistory();
 }
 private List<Model> loadHistory(){
  if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))return List.of();
  try(var in=Files.newInputStream(file)){
   byte[] data=in.readNBytes(65537);
   if(data.length>65536)return List.of();
   return Arrays.stream(json.readValue(data,Model[].class)).limit(MAX_ITEMS)
    .filter(m->m!=null&&Set.of("Ollama","llama.cpp").contains(m.runtime())
      &&m.modelId()!=null&&MODEL_ID.matcher(m.modelId()).matches()
      &&validDate(m.firstSeenAt())&&validDate(m.lastSeenAt()))
    .map(m->new Model(m.runtime(),m.modelId(),m.firstSeenAt(),m.lastSeenAt(),false)).toList();
  }catch(IOException|RuntimeException badCache){return List.of();}
 }
 private static boolean validDate(String value){
  try{Instant.parse(value);return true;}catch(RuntimeException invalid){return false;}
 }
 Report report(){return new Report(targets.size(),models);}
 @Scheduled(initialDelayString="${nextai.discovery.initial-delay-ms:1500}",fixedDelayString="${nextai.discovery.refresh-ms:60000}")
 synchronized void refresh(){
  if(targets.isEmpty())return;
  Map<String,Model> previous=new HashMap<>();
  for(Model model:models)previous.put(key(model.runtime(),model.modelId()),model);
  Map<String,Model> next=new TreeMap<>();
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
    }
   }catch(InterruptedException stop){Thread.currentThread().interrupt();return;}
   catch(IOException|RuntimeException unavailable){/* No credentials or prompt contents are logged. */}
  }
  for(Model old:previous.values()){
   if(next.size()>=MAX_ITEMS)break;
   next.putIfAbsent(key(old.runtime(),old.modelId()),new Model(old.runtime(),old.modelId(),old.firstSeenAt(),old.lastSeenAt(),false));
  }
  List<Model> update=List.copyOf(next.values());
  if(update.equals(models))return;
  try{persist(update);models=update;}
  catch(IOException|RuntimeException failed){/* Do not represent unpersisted records as saved. */}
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
  var http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
   .followRedirects(HttpClient.Redirect.NEVER).proxy(ProxySelector.of(null)).build();
  return uri->{
   var req=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(3)).header("Accept","application/json").GET().build();
   var pending=http.sendAsync(req,ignored->new ModelAdapters.BoundedBody());
   try{
    var response=pending.get(3,java.util.concurrent.TimeUnit.SECONDS);
    if(response.statusCode()!=200||!response.headers().firstValue("Content-Type").orElse("").toLowerCase(Locale.ROOT).startsWith("application/json"))
     throw new IOException("not_model_inventory");
    if(response.body().length>65536)throw new IOException("model_inventory_too_large");
    return json.readTree(response.body());
   }catch(java.util.concurrent.ExecutionException|java.util.concurrent.TimeoutException failure){
    throw new IOException("model_inventory_unavailable");
   }finally{pending.cancel(true);}
  };
 }
}
