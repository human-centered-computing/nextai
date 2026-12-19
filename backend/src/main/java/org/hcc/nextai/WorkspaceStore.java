package org.hcc.nextai;

import tools.jackson.databind.ObjectMapper;
import jakarta.validation.constraints.*;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

/** Single-writer institutional workspace; never stores prompts, responses or secrets; explicit agent grants store only identity references. */
@Service
class WorkspaceStore {
 record Settings(boolean generationEnabled, boolean externalEnabled,
                 @Min(1) @Max(16000) int maxInputCharacters, @Min(1) @Max(8192) int maxOutputTokens, Boolean localMaskingEnabled) {
  Settings {localMaskingEnabled=Boolean.TRUE.equals(localMaskingEnabled);}
  Settings(boolean generationEnabled,boolean externalEnabled,int maxInputCharacters,int maxOutputTokens){this(generationEnabled,externalEnabled,maxInputCharacters,maxOutputTokens,false);}
  static Settings defaults(){return new Settings(true,true,16000,8192);}
 }
 record Agent(@NotBlank @Size(max=100) String name, @NotBlank @Size(max=2000) String instructions,
              @NotBlank @Pattern(regexp="[a-z0-9][a-z0-9-]{0,63}") String routeId,
              @NotNull @Pattern(regexp="PUBLIC|INTERNAL|CONFIDENTIAL") String dataClassification,
              @Min(1) @Max(8192) int maxOutputTokens, boolean enabled,
              @Size(max=5) List<@NotBlank @Pattern(regexp="[a-z0-9][a-z0-9-]{0,63}") String> fallbackRouteIds, @Size(max=320) String description,
              @Size(max=100) List<@Pattern(regexp="[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}") String> allowedSubjects,
              @Size(max=100) List<@Pattern(regexp="/[^/\\p{Cntrl}]+(?:/[^/\\p{Cntrl}]+)*") @Size(max=255) String> allowedGroups) {
  Agent {
   allowedSubjects=clean(allowedSubjects);allowedGroups=clean(allowedGroups);
   description=description==null?"":description.strip();
   if(fallbackRouteIds==null||fallbackRouteIds.isEmpty()) fallbackRouteIds=List.of();
   else {
    var clean=new LinkedHashSet<String>();
    for(String id:fallbackRouteIds){if(id!=null&&!id.isBlank()&&!id.equals(routeId))clean.add(id);}
    fallbackRouteIds=List.copyOf(clean);
   }
  }
  private static List<String> clean(List<String> entries){
   return entries==null?List.of():entries.stream().map(v->v==null?"":v.strip()).distinct().toList();
  }
  Agent(String name,String instructions,String routeId,String dataClassification,int maxOutputTokens,boolean enabled,List<String> fallbackRouteIds,String description){
   this(name,instructions,routeId,dataClassification,maxOutputTokens,enabled,fallbackRouteIds,description,List.of(),List.of());
  }
  Agent(String name,String instructions,String routeId,String dataClassification,int maxOutputTokens,boolean enabled,List<String> fallbackRouteIds){
   this(name,instructions,routeId,dataClassification,maxOutputTokens,enabled,fallbackRouteIds,"");
  }
  Agent(String name,String instructions,String routeId,String dataClassification,int maxOutputTokens,boolean enabled){
   this(name,instructions,routeId,dataClassification,maxOutputTokens,enabled,List.of(),"");
  }
 }
 record Event(String requestId,String checkedAt,String module,String modelId,String connectionId,
              boolean success,boolean fallbackUsed,long latencyMs,int inputCharacters,int outputCharacters,String code) {}
 record Usage(long requests,long successes,long failures,long latencyMs,long inputCharacters,long outputCharacters,
              String since,List<Event> recent) {
  Usage {recent=List.copyOf(recent);}
  static Usage empty(){return new Usage(0,0,0,0,0,0,Instant.now().toString(),List.of());}
 }
 record State(Map<String,Agent> agents,Settings settings,Usage usage) {State {agents=Map.copyOf(agents);}}
 private final ObjectMapper json;private final Path file;private State state;private boolean persisted=true;
 WorkspaceStore(ObjectMapper json,@Value("${nextai.registry.path:.runtime/registry.json}") String registryPath)throws Exception {
  this.json=json;file=Path.of(registryPath).toAbsolutePath().resolveSibling("workspace-"+Path.of(registryPath).getFileName());
  state=Files.exists(file)?json.readValue(file.toFile(),State.class):new State(Map.of(),Settings.defaults(),Usage.empty());
 }
 synchronized State snapshot(){return state;}
 synchronized boolean persisted(){return persisted;}
 synchronized Agent saveAgent(String id,Agent value){
  if(!id.matches("[a-z0-9][a-z0-9-]{0,63}"))throw Registry.bad("invalid_id");
  var agents=new TreeMap<>(state.agents());agents.put(id,value);
  commit(new State(Map.copyOf(agents),state.settings(),state.usage()));return value;
 }
 synchronized Settings saveSettings(Settings settings){commit(new State(state.agents(),settings,state.usage()));return settings;}
 synchronized void record(Event event){
  var old=state.usage();var recent=new ArrayList<Event>();recent.add(event);recent.addAll(old.recent());
  if(recent.size()>200)recent.subList(200,recent.size()).clear();
  var usage=new Usage(old.requests()+1,old.successes()+(event.success()?1:0),old.failures()+(event.success()?0:1),
    old.latencyMs()+event.latencyMs(),old.inputCharacters()+event.inputCharacters(),old.outputCharacters()+event.outputCharacters(),old.since(),List.copyOf(recent));
  var next=new State(state.agents(),state.settings(),usage);
  // An observability write must never turn successful generation into a retry and duplicate charge.
  try{commit(next);}catch(ResponseStatusException e){state=next;persisted=false;}
 }
 private void commit(State next){try{
  Files.createDirectories(file.getParent());var tmp=Files.createTempFile(file.getParent(),"workspace-",".tmp");
  try{try{Files.setPosixFilePermissions(tmp,PosixFilePermissions.fromString("rw-------"));}catch(UnsupportedOperationException ignored){}
   json.writeValue(tmp.toFile(),next);Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
  }finally{Files.deleteIfExists(tmp);}
  state=next;persisted=true;
 }catch(Exception e){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"workspace_write_failed");}}
}
