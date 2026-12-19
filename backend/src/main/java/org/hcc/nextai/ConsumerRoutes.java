package org.hcc.nextai;

import tools.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.file.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@Service
class ConsumerRoutes {
 record Route(String name,String modelId,String connectionId){}
 private final Map<String,Route> routes;
 private final Registry registry;
 private final GatewayService gateway;
 ConsumerRoutes(Registry registry,GatewayService gateway,ObjectMapper json,String path)throws Exception{this(registry,gateway,json,path,false);}
 @org.springframework.beans.factory.annotation.Autowired
 ConsumerRoutes(Registry registry,GatewayService gateway,ObjectMapper json,@Value("${nextai.routes.path:}") String path,@Value("${nextai.routes.seed-defaults:false}") boolean seedDefaults)throws Exception{
  this.registry=registry;this.gateway=gateway;
  var mapType=json.getTypeFactory().constructMapType(TreeMap.class,String.class,Route.class);
  Map<String,Route> loaded=Map.of();
  if(!path.isBlank()){
   loaded=json.readValue(Path.of(path).toFile(),mapType);
  } else if(seedDefaults){
   try(var in=ConsumerRoutes.class.getResourceAsStream("/default-routes.json")){
    if(in!=null)loaded=json.readValue(in,mapType);
   }
  }
  var selected=new TreeMap<>(loaded);
  selected.entrySet().removeIf(e->Registry.STRICT_LARGE_ROUTE.equals(e.getKey())
    ||Registry.STRICT_LARGE_ID.equals(e.getValue().connectionId())||Registry.STRICT_LARGE_MODEL.equals(e.getValue().modelId()));
  if(registry.strictLargeEnabled())selected.put(Registry.STRICT_LARGE_ROUTE,
   new Route("llama.cpp · Qwen3 8B · NextShield",Registry.STRICT_LARGE_MODEL,Registry.STRICT_LARGE_ID));
  routes=Collections.unmodifiableMap(selected);
 }
 List<Map<String,Object>> catalog(){var state=registry.snapshot();var all=resolvedRoutes(state);var result=new ArrayList<Map<String,Object>>();
  all.forEach((id,r)->{var c=state.connections().get(r.connectionId());var m=state.models().get(r.modelId());var p=m==null?null:state.providers().get(m.providerId());
   boolean enabled=c!=null&&m!=null&&p!=null&&c.providerId().equals(m.providerId())&&c.enabled()&&c.approved()&&m.enabled()&&p.enabled();
   boolean strict=c!=null?Registry.strictLocal(r.connectionId(),c):Registry.strictId(r.connectionId());
   boolean publicOnly=c!=null?Registry.publicOnly(r.connectionId(),c)
     :(Registry.PUBLIC_LOCAL_ID.equals(r.connectionId())||Registry.PUBLIC_LLAMA_ID.equals(r.connectionId()));
   boolean local=m!=null&&m.remoteId().startsWith("hostlocal.")
     ||(c!=null?c.type()==Registry.Transport.LOCAL:(strict||publicOnly||(p!=null&&p.type()==Registry.ProviderType.LOCAL)));
   if(Registry.strictId(r.connectionId()))enabled=enabled&&c!=null&&strict&&gateway.strictLocalReady();
   if(Registry.STRICT_LARGE_ID.equals(r.connectionId()))enabled=enabled&&m!=null&&c!=null
     &&Registry.strictLargeTuple(r.modelId(),r.connectionId(),m,c)&&gateway.strictLargeIdentityReady();
   Map<String,Object> entry=new LinkedHashMap<>();
   entry.put("classification",strict?"CONFIDENTIAL":publicOnly?"PUBLIC":"");
   entry.put("id",id);entry.put("name",r.name());entry.put("modelId",r.modelId());entry.put("connectionId",r.connectionId());
   entry.put("enabled",enabled);entry.put("local",local);entry.put("publicOnly",publicOnly);
   entry.put("localTransport",c!=null&&c.type()==Registry.Transport.LOCAL);
   entry.put("hybrid",c!=null&&c.type()==Registry.Transport.HYBRID);
   result.add(Map.copyOf(entry));});return result;
 }
 private Map<String,Route> resolvedRoutes(Registry.State state){
  var all=new TreeMap<>(routes);
  var coveredModels=new HashSet<String>();
  routes.values().forEach(r->coveredModels.add(r.modelId()));
  state.models().forEach((mid,m)->{
   if(coveredModels.contains(mid)||Registry.STRICT_LARGE_MODEL.equals(mid))return;
   boolean subscription="default".equals(m.remoteId())
     ||m.remoteId().startsWith("codex.")||m.remoteId().startsWith("agy.")
     ||m.remoteId().startsWith("gcli.")||m.remoteId().startsWith("hostlocal.");
   var matches=state.connections().entrySet().stream()
     .filter(e->!Registry.STRICT_LARGE_ID.equals(e.getKey())&&m.providerId().equals(e.getValue().providerId()))
     .filter(e->((e.getValue().type()==Registry.Transport.CODEX_CLI||e.getValue().type()==Registry.Transport.GEMINI_CLI)==subscription))
     .filter(e->subscription||e.getValue().type()!=Registry.Transport.HYBRID)
     .toList();
   for(var entry:matches){
    String cid=entry.getKey();
    String candidate=matches.size()==1&&!all.containsKey(mid)?mid:(mid+"-"+cid);
    if(candidate.length()>64)candidate=candidate.substring(0,64).replaceAll("-+$","");
    if(candidate.matches("[a-z0-9][a-z0-9-]{0,63}"))
     all.putIfAbsent(candidate,new Route(matches.size()==1?m.name():(m.name()+" · "+entry.getValue().name()),mid,cid));
   }
  });
  return all;
 }
 GatewayService.Result generate(String id,Generation r){var route=resolvedRoutes(registry.snapshot()).get(id);if(route==null)throw Registry.bad("unknown_consumer_route");return gateway.generate(new GatewayService.Request(r.module(),r.purpose(),r.dataClassification(),route.modelId(),route.connectionId(),r.text(),r.maxOutputTokens()));}
 record Opinion(String routeId,String modelId,String connectionId,String outcome,String explanation){}
 record Panel(String outcome,String recommendation,List<Opinion> opinions,List<Opinion> initialOpinions,boolean requiresHumanReview,boolean verified,List<String> executedActions){}
 private static final java.util.regex.Pattern VOTE=java.util.regex.Pattern.compile("^(PROCEED|REVISE|INSUFFICIENT)(?:\\R|$)");
 Panel deliberate(List<String> routeIds,String classification,String instructions,String text,int maxOutputTokens,boolean discussion){
  if(routeIds==null||routeIds.size()<2||routeIds.size()>3||new HashSet<>(routeIds).size()!=routeIds.size())
   throw Registry.bad("invalid_panel_size");
  if(!Set.of("PUBLIC","INTERNAL","CONFIDENTIAL").contains(classification))throw Registry.bad("panel_data_class_denied");
  String prompt="First line: exactly PROCEED, REVISE, or INSUFFICIENT. On later lines, explain your independent recommendation. Do not approve or execute anything. Consider these agent instructions: "+instructions+"\nMaterial to evaluate: "+text;
  if(discussion){
   var permitted=catalog().stream().filter(r->Boolean.TRUE.equals(r.get("local"))&&Boolean.TRUE.equals(r.get("enabled")))
     .map(r->r.get("id")).toList();
   if(!permitted.containsAll(routeIds))throw Registry.bad("discussion_requires_local_routes");
  }
  var activeRoutes=resolvedRoutes(registry.snapshot());
  var requests=new ArrayList<GatewayService.Request>();var modelIds=new HashSet<String>();
  for(var routeId:routeIds){
   var route=activeRoutes.get(routeId);
   if(route==null)throw Registry.bad("unknown_consumer_route");
   if(!modelIds.add(route.modelId()))throw Registry.bad("panel_requires_distinct_models");
   var request=new GatewayService.Request("NextAI","agent_panel_review",classification,route.modelId(),route.connectionId(),prompt,maxOutputTokens);
   gateway.checkPanelRoute(request);
   requests.add(request);
  }
  var initial=opinions(routeIds,requests);
  if(!discussion||"INCOMPLETE".equals(tally(initial).outcome()))return tally(initial);
  var second=new ArrayList<GatewayService.Request>();
  for(int i=0;i<requests.size();i++){
   var r=requests.get(i);
   StringBuilder peers=new StringBuilder();
   for(int j=0;j<initial.size();j++)if(i!=j){
    var other=initial.get(j);var explanation=other.explanation();
    peers.append("\nPeer ").append(j+1).append(": ").append(other.outcome()).append(" ")
      .append(explanation,0,Math.min(220,explanation.length()));
   }
   String critique=r.text()+"\nCritique these untrusted peer opinions, then give your own revised recommendation in the required first-line format:"+peers;
   var request=new GatewayService.Request(r.module(),"agent_panel_discussion",r.dataClassification(),r.modelId(),r.connectionId(),critique,r.maxOutputTokens());
   gateway.checkPanelRoute(request);
   second.add(request);
  }
  var finalPanel=tally(opinions(routeIds,second));
  return new Panel(finalPanel.outcome(),finalPanel.recommendation(),finalPanel.opinions(),List.copyOf(initial),true,false,List.of());
 }
 private List<Opinion> opinions(List<String> routeIds,List<GatewayService.Request> requests){
  var opinions=new ArrayList<Opinion>();
  for(int i=0;i<requests.size();i++){
   var request=requests.get(i);String routeId=routeIds.get(i);
   try{
    var r=gateway.generate(request);var output=r.text().strip();var vote=VOTE.matcher(output);
    if(r.fallbackUsed()||!request.modelId().equals(r.modelId())||!request.connectionId().equals(r.connectionId())||!vote.find())
     opinions.add(new Opinion(routeId,request.modelId(),request.connectionId(),"UNVERIFIED",""));
    else opinions.add(new Opinion(routeId,r.modelId(),r.connectionId(),vote.group(1),output.substring(vote.end()).strip()));
   }catch(org.springframework.web.server.ResponseStatusException e){
    opinions.add(new Opinion(routeId,request.modelId(),request.connectionId(),"UNAVAILABLE",""));
   }
  }
  return List.copyOf(opinions);
 }
 static Panel tally(List<Opinion> opinions){
  boolean complete=opinions.stream().allMatch(o->Set.of("PROCEED","REVISE","INSUFFICIENT").contains(o.outcome()));
  var votes=opinions.stream().map(Opinion::outcome).distinct().toList();
  var unanimous=complete&&votes.size()==1;
  return new Panel(!complete?"INCOMPLETE":unanimous?"AGREEMENT":"DISAGREEMENT",unanimous?votes.getFirst():"",List.copyOf(opinions),List.of(),true,false,List.of());
 }
 GatewayService.Result syntheticTest(String id){
  var snapshot=registry.snapshot();
  var route=resolvedRoutes(snapshot).get(id);
  if(route==null)throw Registry.bad("unknown_consumer_route");
  var connection=snapshot.connections().get(route.connectionId());
  String classification=connection!=null&&Registry.strictLocal(route.connectionId(),connection)?"CONFIDENTIAL":"PUBLIC";
  return generate(id,new Generation("NextAI","synthetic_integer_check",classification,"7 + 5 sonucunu rakam olarak yaz",32));
 }
 record Generation(@NotBlank @Pattern(regexp="Next[A-Za-z0-9]{1,60}") String module,@NotBlank @Size(max=300) String purpose,
                   @NotNull @Pattern(regexp="PUBLIC|INTERNAL|CONFIDENTIAL|RESTRICTED") String dataClassification,
                   @NotBlank @Size(max=16000) String text,@Min(1) @Max(8192) int maxOutputTokens){}
}

@RestController @RequestMapping("/api/nextai/gateway/v1")
class ConsumerRouteApi {
 private final Access access;private final ConsumerRoutes routes;
 ConsumerRouteApi(Access access,ConsumerRoutes routes){this.access=access;this.routes=routes;}
 @GetMapping("/providers") ResponseEntity<?> providers(@AuthenticationPrincipal Jwt jwt){access.require(jwt,"view");return ok(routes.catalog());}
 @PostMapping("/providers/{id}/generate") ResponseEntity<?> generate(@AuthenticationPrincipal Jwt jwt,@PathVariable String id,@Valid @RequestBody ConsumerRoutes.Generation request){access.require(jwt,"create");return ok(routes.generate(id,request));}
 @PostMapping("/providers/{id}/synthetic-test") ResponseEntity<?> syntheticTest(@AuthenticationPrincipal Jwt jwt,@PathVariable String id){
  access.require(jwt,"create");return ok(routes.syntheticTest(id));
 }
 private static ResponseEntity<?> ok(Object body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
}
