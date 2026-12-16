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
 private final Set<String> localEndpoints;
 private final State packagedDefaults;
 private final java.util.function.Function<String,String> environment;
 Registry(ObjectMapper json,String path)throws Exception{this(json,path,"",false);}
 Registry(ObjectMapper json,String path,String localEndpoints)throws Exception{this(json,path,localEndpoints,false);}
 @org.springframework.beans.factory.annotation.Autowired
 Registry(ObjectMapper json, @Value("${nextai.registry.path:.runtime/registry.json}") String path, @Value("${nextai.local.endpoints:}") String localEndpoints, @Value("${nextai.registry.seed-defaults:false}") boolean seedDefaults) throws Exception {
  this(json,path,localEndpoints,seedDefaults,System::getenv);
 }
 Registry(ObjectMapper json,String path,String localEndpoints,boolean seedDefaults,
          java.util.function.Function<String,String> environment)throws Exception {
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
 synchronized State snapshot(){
  var connections=new TreeMap<>(state.connections());
  packagedDefaults.connections().forEach((id,defaults)->{
   // Only unedited shipped definitions receive managed defaults. Never override an operator's changed record.
   if(!defaults.equals(connections.get(id)))return;
   boolean configured=switch(defaults.type()){
    case LOCAL -> localEndpoints.contains(defaults.endpoint());
    case API -> present(environment.apply(defaults.secretRef()));
    default -> false; // Workers and hybrids require an explicit operator setup.
   };
   if(configured)connections.put(id,new Connection(defaults.name(),defaults.providerId(),defaults.type(),
    defaults.endpoint(),defaults.secretRef(),true,true,defaults.primaryConnectionId(),
    defaults.fallbackConnectionId(),defaults.fallbackModelId()));
  });
  return new State(Map.copyOf(state.providers()),Map.copyOf(state.models()),Map.copyOf(connections));
 }
 private static boolean present(String value){return value!=null&&!value.isBlank();}
 synchronized Object save(String kind,String id,Object value){
  if(!id.matches("[a-z0-9][a-z0-9-]{0,63}"))throw bad("invalid_id");
  var p=new TreeMap<>(state.providers());var m=new TreeMap<>(state.models());var c=new TreeMap<>(state.connections());
  switch(kind){
   case "providers" -> {Provider v=(Provider)value; Provider old=p.get(id);if(old!=null&&old.type()!=v.type()&&(m.values().stream().anyMatch(x->x.providerId().equals(id))||c.values().stream().anyMatch(x->x.providerId().equals(id))))throw bad("provider_type_in_use");p.put(id,v);}
   case "models" -> {Model v=(Model)value;if(!p.containsKey(v.providerId()))throw bad("provider_missing");if(p.get(v.providerId()).type()==ProviderType.GEMINI&&!v.remoteId().matches("[a-zA-Z0-9][a-zA-Z0-9._-]{0,149}"))throw bad("invalid_gemini_model_id");m.put(id,v);}
   case "connections" -> {Connection v=(Connection)value;if(!p.containsKey(v.providerId()))throw bad("provider_missing");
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
