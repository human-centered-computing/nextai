package org.hcc.nextai;

import tools.jackson.databind.ObjectMapper;
import jakarta.validation.constraints.*;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Single-institution, single-writer registry. Secrets are references to deployment environment only. */
@Service
class Registry {
 enum ProviderType { OPENAI, GEMINI, ANTHROPIC, LOCAL }
 enum Transport { API, CODEX_CLI, GEMINI_CLI, LOCAL, HYBRID }
 record Provider(@NotBlank @Size(max=100) String name, @NotNull ProviderType type, boolean enabled) {}
 record Model(@NotBlank @Size(max=100) String name, @NotBlank String providerId,
              @NotBlank @Pattern(regexp="[a-zA-Z0-9][a-zA-Z0-9._:/-]{0,149}") String remoteId, boolean enabled) {}
 record Connection(@NotBlank @Size(max=100) String name, @NotBlank String providerId, @NotNull Transport type,
                   @Size(max=300) String endpoint, @Pattern(regexp="NEXTAI_SECRET_[A-Z0-9_]{1,80}|^$") String secretRef,
                   boolean enabled, boolean approved, String primaryConnectionId, String fallbackConnectionId, String fallbackModelId) {}
 record State(Map<String,Provider> providers, Map<String,Model> models, Map<String,Connection> connections) {}
 private State state;
 private final Path file;
 private final ObjectMapper json;
 static final String PUBLIC_LOCAL_ID="ollama-public-local";
 static final String PUBLIC_LOCAL_MODEL="qwen3-06b-ollama";
 static final String PUBLIC_LOCAL_ENDPOINT="http://hcc-nextai-ollama:11434/api/chat";
 static final String PUBLIC_LLAMA_ID="llama-public-local";
 static final String PUBLIC_LLAMA_MODEL="qwen3-06b-llama";
 static final String PUBLIC_LLAMA_ENDPOINT="http://hcc-nextai-llama:8080/v1/chat/completions";
 static final String STRICT_LOCAL_ID="llama-confidential-local";
 static final String STRICT_LARGE_ID="llama-large-confidential-local";
 static final String STRICT_LARGE_MODEL="qwen3-8b-strict-llama";
 static final String STRICT_LARGE_REMOTE="qwen3-8b-strict";
 static final String STRICT_LARGE_ENDPOINT="http://hcc-nextai-llama-large:8080/v1/chat/completions";
 static final String STRICT_LARGE_MODELS_ENDPOINT="http://hcc-nextai-llama-large:8080/v1/models";
 static final String STRICT_LARGE_ROUTE="llama-large-confidential";
 static boolean strictId(String id){return STRICT_LOCAL_ID.equals(id)||STRICT_LARGE_ID.equals(id);}
 static boolean strictLocal(String id,Connection c){
  return c.type()==Transport.LOCAL&&"local".equals(c.providerId())
   &&(STRICT_LOCAL_ID.equals(id)&&PUBLIC_LLAMA_ENDPOINT.equals(c.endpoint())
      ||STRICT_LARGE_ID.equals(id)&&STRICT_LARGE_ENDPOINT.equals(c.endpoint()));
 }
 static boolean strictLargeHost(String endpoint){
  if(endpoint==null)return false;
  try{
   var host=java.net.URI.create(endpoint).getHost();
   return host!=null&&"hcc-nextai-llama-large".equals(host.toLowerCase(Locale.ROOT).replaceAll("\\.+$",""));
  }catch(IllegalArgumentException invalid){return false;}
 }
 static boolean strictLargeReference(String mid,String cid,Model m,Connection c){
  return STRICT_LARGE_MODEL.equals(mid)||STRICT_LARGE_ID.equals(cid)||STRICT_LARGE_REMOTE.equals(m.remoteId())||strictLargeHost(c.endpoint());
 }
 static boolean strictLargeTuple(String mid,String cid,Model m,Connection c){
  return STRICT_LARGE_MODEL.equals(mid)&&STRICT_LARGE_ID.equals(cid)&&STRICT_LARGE_REMOTE.equals(m.remoteId())
   &&"local".equals(m.providerId())&&strictLocal(cid,c)&&STRICT_LARGE_ENDPOINT.equals(c.endpoint())
   &&"".equals(c.secretRef())&&"".equals(c.primaryConnectionId())&&"".equals(c.fallbackConnectionId())&&"".equals(c.fallbackModelId());
 }
 static boolean publicOnly(String id,Connection c){
  if(strictLocal(id,c))return false;
  return PUBLIC_LOCAL_ID.equals(id)||PUBLIC_LOCAL_ENDPOINT.equals(c.endpoint())
   ||PUBLIC_LLAMA_ID.equals(id)||PUBLIC_LLAMA_ENDPOINT.equals(c.endpoint());
 }
 private final Set<String> localEndpoints;
 private final boolean strictLargeEnabled;
 private final State packagedDefaults;
 private final java.util.function.Function<String,String> environment;
 private final String codexWorker, geminiWorker;
 private volatile ModelDiscovery discovery;
 @org.springframework.beans.factory.annotation.Autowired(required=false)
 void setDiscovery(ModelDiscovery discovery){this.discovery=discovery;}
 Registry(ObjectMapper json,String path)throws Exception{this(json,path,"",false);}
 Registry(ObjectMapper json,String path,String localEndpoints)throws Exception{this(json,path,localEndpoints,false);}
 @org.springframework.beans.factory.annotation.Autowired
 Registry(ObjectMapper json, @Value("${nextai.registry.path:.runtime/registry.json}") String path, @Value("${nextai.local.endpoints:}") String localEndpoints, @Value("${nextai.registry.seed-defaults:false}") boolean seedDefaults,
          @Value("${nextai.workers.codex:}") String codexWorker,
          @Value("${nextai.workers.gemini:}") String geminiWorker,
          @Value("${NEXTAI_STRICT_LARGE_ENABLED:false}") boolean strictLargeEnabled) throws Exception {
  this(json,path,localEndpoints,seedDefaults,System::getenv,codexWorker,geminiWorker,strictLargeEnabled);
 }
 Registry(ObjectMapper json,String path,String localEndpoints,boolean seedDefaults)throws Exception {
  this(json,path,localEndpoints,seedDefaults,System::getenv,"","");
 }
 Registry(ObjectMapper json,String path,String localEndpoints,boolean seedDefaults,
          java.util.function.Function<String,String> environment)throws Exception {
  this(json,path,localEndpoints,seedDefaults,environment,"","");
 }
 Registry(ObjectMapper json,String path,String localEndpoints,boolean seedDefaults,
          java.util.function.Function<String,String> environment,String codexWorker,String geminiWorker)throws Exception {
  this(json,path,localEndpoints,seedDefaults,environment,codexWorker,geminiWorker,false);
 }
 Registry(ObjectMapper json,String path,String localEndpoints,boolean seedDefaults,
          java.util.function.Function<String,String> environment,String codexWorker,String geminiWorker,boolean strictLargeEnabled)throws Exception {
  this.codexWorker=codexWorker;this.geminiWorker=geminiWorker;
  this.strictLargeEnabled=strictLargeEnabled;
  this.localEndpoints=new HashSet<>(Arrays.asList(localEndpoints.split(",")));
  this.environment=environment;
  this.json=json;file=Path.of(path).toAbsolutePath();
  if(seedDefaults){
   try(var in=Registry.class.getResourceAsStream("/default-catalog.json")){
    if(in==null)throw new IllegalStateException("default_catalog_missing");
    packagedDefaults=json.readValue(in,State.class);
   }
  }else packagedDefaults=new State(Map.of(),Map.of(),Map.of());
  if(Files.exists(file)) state=json.readValue(file.toFile(),State.class);
  else{
   state=new State(new TreeMap<>(packagedDefaults.providers()),new TreeMap<>(packagedDefaults.models()),
                   new TreeMap<>(packagedDefaults.connections()));
   if(seedDefaults)persist(state);
  }
 }
 boolean strictLargeEnabled(){return strictLargeEnabled&&localEndpoints.contains(STRICT_LARGE_ENDPOINT);}
 synchronized State snapshot(){
  var connections=new TreeMap<>(state.connections());
  packagedDefaults.connections().forEach((id,defaults)->{
   // Only unedited shipped definitions receive managed defaults. Never override an operator's changed record.
   if(!defaults.equals(connections.get(id)))return;
   boolean configured=switch(defaults.type()){
    case LOCAL -> localEndpoints.contains(defaults.endpoint());
    case API -> present(environment.apply(defaults.secretRef()));
    case CODEX_CLI -> DesktopCliBridgeValidator.isDesktopCliConfigured(codexWorker,present(environment.apply(defaults.secretRef())));
    case GEMINI_CLI -> DesktopCliBridgeValidator.isDesktopCliConfigured(geminiWorker,present(environment.apply(defaults.secretRef())));
    case HYBRID -> false; // Hybrid approval and fallback are always explicit.
   };
   if(configured)connections.put(id,new Connection(defaults.name(),defaults.providerId(),defaults.type(),
    defaults.endpoint(),defaults.secretRef(),true,true,defaults.primaryConnectionId(),
    defaults.fallbackConnectionId(),defaults.fallbackModelId()));
  });
  var models=new TreeMap<>(state.models());
  packagedDefaults.models().forEach(models::putIfAbsent);
  var currentDiscovery=discovery;
  if(currentDiscovery!=null){
   for(var dm:currentDiscovery.discoveredModels()){
    if(!STRICT_LARGE_MODEL.equals(dm.id())&&!STRICT_LARGE_REMOTE.equals(dm.remoteId())&&state.providers().containsKey(dm.providerId())){
     models.putIfAbsent(dm.id(),new Model(dm.name(),dm.providerId(),dm.remoteId(),dm.authenticated()));
    }
   }
  }
  if(localEndpoints.contains(PUBLIC_LOCAL_ENDPOINT)&&state.providers().containsKey("ollama")){
   models.putIfAbsent(PUBLIC_LOCAL_MODEL,new Model("Qwen3 0.6B · Ollama","ollama","qwen3:0.6b",true));
   connections.putIfAbsent(PUBLIC_LOCAL_ID,new Connection("Ollama · Public","ollama",Transport.LOCAL,PUBLIC_LOCAL_ENDPOINT,"",true,true,"","",""));
  }
  if(localEndpoints.contains(PUBLIC_LLAMA_ENDPOINT)&&state.providers().containsKey("local")){
   models.putIfAbsent(PUBLIC_LLAMA_MODEL,new Model("Qwen3 0.6B · llama.cpp","local","qwen3-06b",true));
   connections.putIfAbsent(PUBLIC_LLAMA_ID,new Connection("llama.cpp · Public","local",Transport.LOCAL,PUBLIC_LLAMA_ENDPOINT,"",true,true,"","",""));
   connections.putIfAbsent(STRICT_LOCAL_ID,new Connection("llama.cpp · Confidential (strict)","local",Transport.LOCAL,PUBLIC_LLAMA_ENDPOINT,"",true,true,"","",""));

  }
  // The reserved destination is derived only from operator configuration; imported registry data cannot seed it.
  models.entrySet().removeIf(entry->STRICT_LARGE_MODEL.equals(entry.getKey())||STRICT_LARGE_REMOTE.equals(entry.getValue().remoteId()));
  connections.entrySet().removeIf(entry->STRICT_LARGE_ID.equals(entry.getKey())||strictLargeHost(entry.getValue().endpoint()));
  if(strictLargeEnabled()&&state.providers().containsKey("local")){
   models.put(STRICT_LARGE_MODEL,new Model("Qwen3 8B · llama.cpp · strict","local",STRICT_LARGE_REMOTE,true));
   connections.put(STRICT_LARGE_ID,new Connection("llama.cpp 8B · Confidential (strict)","local",Transport.LOCAL,STRICT_LARGE_ENDPOINT,"",true,true,"","",""));
  }
  return new State(Map.copyOf(state.providers()),Map.copyOf(models),Map.copyOf(connections));
 }
 private static boolean present(String value){return value!=null&&!value.isBlank();}
 synchronized Object save(String kind,String id,Object value){
  if(!id.matches("[a-z0-9][a-z0-9-]{0,63}"))throw bad("invalid_id");
  var p=new TreeMap<>(state.providers());var m=new TreeMap<>(state.models());var c=new TreeMap<>(state.connections());
  switch(kind){
   case "providers" -> {Provider v=(Provider)value; Provider old=p.get(id);if(old!=null&&old.type()!=v.type()&&(m.values().stream().anyMatch(x->x.providerId().equals(id))||c.values().stream().anyMatch(x->x.providerId().equals(id))))throw bad("provider_type_in_use");p.put(id,v);}
   case "models" -> {Model v=(Model)value;
    if(STRICT_LARGE_MODEL.equals(id)||STRICT_LARGE_REMOTE.equals(v.remoteId()))throw bad("reserved_strict_large_model");if(!p.containsKey(v.providerId()))throw bad("provider_missing");if(p.get(v.providerId()).type()==ProviderType.GEMINI&&!v.remoteId().matches("[a-zA-Z0-9][a-zA-Z0-9._-]{0,149}"))throw bad("invalid_gemini_model_id");m.put(id,v);}
   case "connections" -> {Connection v=(Connection)value;
    if(STRICT_LARGE_ID.equals(id)||strictLargeHost(v.endpoint()))throw bad("reserved_strict_large_connection");if(!p.containsKey(v.providerId()))throw bad("provider_missing");
    var pt=p.get(v.providerId()).type();
    if(v.type()==Transport.LOCAL&&pt!=ProviderType.LOCAL||v.type()==Transport.CODEX_CLI&&pt!=ProviderType.OPENAI||v.type()==Transport.GEMINI_CLI&&pt!=ProviderType.GEMINI||v.type()==Transport.API&&pt==ProviderType.LOCAL)throw bad("transport_provider_mismatch");
    if(v.type()==Transport.HYBRID){
     if(v.primaryConnectionId()==null||v.fallbackConnectionId()==null||v.fallbackModelId()==null)throw bad("hybrid_routes_required");
     Connection primary=c.get(v.primaryConnectionId()), fallback=c.get(v.fallbackConnectionId());Model fm=m.get(v.fallbackModelId());
     if(id.equals(v.primaryConnectionId())||id.equals(v.fallbackConnectionId())||primary==null||fallback==null||primary.type()==Transport.HYBRID||fallback.type()==Transport.HYBRID||!primary.providerId().equals(v.providerId())||fm==null||!fm.providerId().equals(fallback.providerId()))throw bad("invalid_hybrid_routes");
    } else if(v.type()==Transport.API||v.type()==Transport.LOCAL){validateEndpoint(v,pt);}
    c.put(id,v);}
   default -> throw bad("invalid_resource");
  }
  // Validate all existing references as updates can otherwise break hybrid routes.
  for(Connection x:c.values())if(x.type()==Transport.HYBRID){var a=c.get(x.primaryConnectionId());var b=c.get(x.fallbackConnectionId());var fm=m.get(x.fallbackModelId());if(a==null||b==null||a.type()==Transport.HYBRID||b.type()==Transport.HYBRID||!a.providerId().equals(x.providerId())||fm==null||!fm.providerId().equals(b.providerId()))throw bad("hybrid_route_in_use");}
  var next=new State(p,m,c); persist(next);state=next;return value;
 }
 private void validateEndpoint(Connection c,ProviderType p){
  String expected=switch(p){case OPENAI->"https://api.openai.com/v1/chat/completions";case GEMINI->"https://generativelanguage.googleapis.com/v1beta";case ANTHROPIC->"https://api.anthropic.com/v1/messages";case LOCAL->null;};
  if(expected!=null&&!expected.equals(c.endpoint()))throw bad("official_endpoint_required");
  if(p==ProviderType.LOCAL){
   if(localEndpoints.contains(c.endpoint())){var allowed=java.net.URI.create(c.endpoint());if(!Set.of("http","https").contains(allowed.getScheme())||allowed.getHost()==null||allowed.getUserInfo()!=null||allowed.getQuery()!=null||allowed.getFragment()!=null||!Set.of("/api/chat","/v1/chat/completions").contains(allowed.getPath()))throw bad("invalid_local_endpoint_configuration");return;}
   try{var u=java.net.URI.create(c.endpoint());if(!"http".equals(u.getScheme())||!Set.of("localhost","127.0.0.1","[::1]").contains(u.getHost())||!"/api/chat".equals(u.getPath())||u.getUserInfo()!=null||u.getQuery()!=null||u.getFragment()!=null)throw bad("local_loopback_endpoint_required");}catch(IllegalArgumentException e){throw bad("invalid_endpoint");}}
 }
 private void persist(State next){try{
  Files.createDirectories(file.getParent());Path tmp=Files.createTempFile(file.getParent(),"registry-",".tmp");
  try{try{Files.setPosixFilePermissions(tmp,PosixFilePermissions.fromString("rw-------"));}catch(UnsupportedOperationException ignored){}
   json.writeValue(tmp.toFile(),next);Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
  }finally{Files.deleteIfExists(tmp);}
 }catch(Exception e){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"registry_write_failed");}}
 static ResponseStatusException bad(String reason){return new ResponseStatusException(HttpStatus.BAD_REQUEST,reason);}
}
