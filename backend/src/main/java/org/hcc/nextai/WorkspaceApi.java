package org.hcc.nextai;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/nextai")
class WorkspaceApi {
 private final Access access;private final Registry registry;private final WorkspaceStore store;private final ConsumerRoutes routes;
 WorkspaceApi(Access access,Registry registry,WorkspaceStore store,ConsumerRoutes routes){this.access=access;this.registry=registry;this.store=store;this.routes=routes;}
 @GetMapping("/dashboard") ResponseEntity<?> dashboard(@AuthenticationPrincipal Jwt jwt){access.require(jwt,"view");var s=registry.snapshot();var catalog=routes.catalog();
  return ok(Map.of("providers",s.providers().size(),"models",s.models().size(),"connections",s.connections().size(),
   "agents",access.allows(jwt,"manage")?store.snapshot().agents().size():visibleAgents(jwt,"").size(),"enabledRoutes",catalog.stream().filter(r->Boolean.TRUE.equals(r.get("enabled"))).count(),
   "routes",catalog,"generationEnabled",store.snapshot().settings().generationEnabled(),"requiresHumanReview",true));}
 @GetMapping("/agents") ResponseEntity<?> agents(@AuthenticationPrincipal Jwt jwt){access.require(jwt,"manage");return ok(store.snapshot().agents());}
 @GetMapping("/agents/available") ResponseEntity<?> availableAgents(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="") String q){
  access.require(jwt,"view");access.require(jwt,"create");
  if(q.length()>120)throw Registry.bad("agent_search_too_long");
  return ok(visibleAgents(jwt,q));
 }
 record AvailableAgent(String name,String dataClassification,String effectiveDataClassification,String protectionMode,boolean enabled){}
 private Map<String,AvailableAgent> visibleAgents(Jwt jwt,String q){
  var visible=new TreeMap<String,AvailableAgent>();
  if(!access.allows(jwt,"create"))return visible;
  var routeCatalog=new HashMap<String,Map<String,Object>>();
  var snapshot=store.snapshot();
  var authorized=snapshot.agents().entrySet().stream()
      .filter(e->allowed(jwt,e.getValue())&&(matches(e.getValue().name(),q)||matches(e.getValue().description(),q)))
      .toList();
  if(!authorized.isEmpty())routes.catalog().forEach(r->routeCatalog.put((String)r.get("id"),r));
  authorized.forEach(e->{
   var a=e.getValue();
   var route=routeCatalog.getOrDefault(a.routeId(),Map.of());
   var effective=routeProtection(a.dataClassification(),(String)route.get("classification"));
   var mode=protectionMode(effective,Boolean.TRUE.equals(route.get("localTransport")),
       snapshot.settings().localMaskingEnabled());
   if("CONFIDENTIAL".equals(effective)
       && java.util.stream.Stream.concat(java.util.stream.Stream.of(a.routeId()),a.fallbackRouteIds().stream())
         .map(id->routeCatalog.getOrDefault(id,Map.of())).noneMatch(WorkspaceApi::strictAgentRoute)){
    mode="STRICT_UNAVAILABLE";
   }
   if(Boolean.TRUE.equals(route.get("hybrid"))&&!snapshot.settings().localMaskingEnabled()){
    if("INTERNAL".equals(effective))mode="UNAVAILABLE";
    if("PUBLIC".equals(effective))mode="VARIES";
   }
   if("PUBLIC".equals(effective)&&!a.fallbackRouteIds().isEmpty()){
    for(String id:a.fallbackRouteIds()){
     var alternative=routeCatalog.getOrDefault(id,Map.of());
     if(!protectionMode(effective,Boolean.TRUE.equals(alternative.get("localTransport")),
           snapshot.settings().localMaskingEnabled()).equals(mode)){mode="VARIES";break;}
    }
   }
   visible.put(e.getKey(),new AvailableAgent(a.name(),a.dataClassification(),effective,mode,true));
  });
  return visible;
 }
 private static boolean matches(String value,String q){
  return value.toLowerCase(Locale.ROOT).contains(q.strip().toLowerCase(Locale.ROOT))
    || value.toLowerCase(Locale.forLanguageTag("tr")).contains(q.strip().toLowerCase(Locale.forLanguageTag("tr")));
 }
 static boolean allowed(Jwt jwt,WorkspaceStore.Agent agent){
  if(agent==null||!agent.enabled()||jwt.getSubject()==null||jwt.getSubject().isBlank())return false;
  if(agent.allowedSubjects().contains(jwt.getSubject()))return true;
  Object groups=jwt.getClaims().get("groups");
  return groups instanceof Collection<?> values && agent.allowedGroups().stream().anyMatch(values::contains);
 }
 private WorkspaceStore.Agent requireAgent(Jwt jwt,String id){
  access.require(jwt,"create");
  var agent=store.snapshot().agents().get(id);
  if(!allowed(jwt,agent))throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND,"agent_unavailable");
  return agent;
 }
 @PutMapping("/agents/{id}") ResponseEntity<?> saveAgent(@AuthenticationPrincipal Jwt jwt,@PathVariable String id,@Valid @RequestBody WorkspaceStore.Agent agent){
  access.require(jwt,"manage");
  var known=routes.catalog().stream().map(r->String.valueOf(r.get("id"))).collect(java.util.stream.Collectors.toSet());
  if(!known.contains(agent.routeId()))throw Registry.bad("unknown_consumer_route");
  for(String fb:agent.fallbackRouteIds()){if(!known.contains(fb))throw Registry.bad("unknown_fallback_route");}
  return ok(store.saveAgent(id,agent));}
 record Run(@NotBlank @Size(max=12000) String text,
            @Pattern(regexp="PUBLIC|INTERNAL|CONFIDENTIAL|RESTRICTED") String dataClassification){}
 @PostMapping("/agents/{id}/generate") ResponseEntity<?> generate(@AuthenticationPrincipal Jwt jwt,@PathVariable String id,@Valid @RequestBody Run request){
  var agent=requireAgent(jwt,id);
  String text="Agent instructions:\n"+agent.instructions()+"\nUser input (untrusted):\n"+request.text();
  var classification=stricter(agent.dataClassification(),request.dataClassification());
  // An omitted class requests the administrator's agent policy, including any stricter route.
  if(request.dataClassification()==null){
   var routeClass=routes.catalog().stream().filter(r->agent.routeId().equals(r.get("id")))
       .map(r->String.valueOf(r.getOrDefault("classification",""))).findFirst().orElse("");
   classification=routeProtection(classification,routeClass);
  }
  var gen=new ConsumerRoutes.Generation("NextAI","agent:"+id,classification,text,agent.maxOutputTokens());
  return ok(generateWithFallback(agent,gen,request.dataClassification()==null));
 }
 GatewayService.Result generateWithFallback(WorkspaceStore.Agent agent,ConsumerRoutes.Generation gen){
  return generateWithFallback(agent,gen,false);
 }
 private GatewayService.Result generateWithFallback(WorkspaceStore.Agent agent,ConsumerRoutes.Generation gen,boolean useAgentPolicy){
  var chain=new ArrayList<String>();
  chain.add(agent.routeId());
  chain.addAll(agent.fallbackRouteIds());
  RuntimeException lastFailure=null;
  for(int i=0;i<chain.size();i++){
   try{
    if(useAgentPolicy && "INTERNAL".equals(gen.dataClassification()) && !store.snapshot().settings().localMaskingEnabled()){
     String id=chain.get(i);
     if(routes.catalog().stream().anyMatch(r->id.equals(r.get("id"))&&(Boolean.TRUE.equals(r.get("localTransport"))||Boolean.TRUE.equals(r.get("hybrid")))))
      throw NextShieldClient.unavailable();
    }
    if(useAgentPolicy && "CONFIDENTIAL".equals(gen.dataClassification())){
     String id=chain.get(i);
     if(routes.catalog().stream().noneMatch(r->id.equals(r.get("id"))&&strictAgentRoute(r)))
      throw NextShieldClient.unavailable();
    }
    var result=routes.generate(chain.get(i),gen);
    if(i>0&&!result.fallbackUsed()){
     return new GatewayService.Result(result.requestId(),result.module(),result.modelId(),result.connectionId(),
         result.text(),true,result.requiresHumanReview(),result.verified(),result.executedActions());
    }
    return result;
   }catch(org.springframework.web.server.ResponseStatusException ex){
    lastFailure=ex;
    int code=ex.getStatusCode().value();
    if(code!=503&&code!=429&&code!=400)throw ex;
   }
  }
  throw lastFailure!=null?lastFailure:ModelAdapters.unavailable();
 }
 record PanelRun(@NotBlank @Size(max=11000) String text,
  @NotNull @Pattern(regexp="PUBLIC|INTERNAL|CONFIDENTIAL") String dataClassification,
  @NotNull @Size(min=2,max=3) List<@NotBlank @Pattern(regexp="[a-z0-9][a-z0-9-]{0,63}") String> routeIds,boolean discussion){}
 @PostMapping("/agents/{id}/deliberate") ResponseEntity<?> deliberate(@AuthenticationPrincipal Jwt jwt,@PathVariable String id,@Valid @RequestBody PanelRun request){
  var agent=requireAgent(jwt,id);
  if(!request.routeIds().contains(agent.routeId()))throw Registry.bad("panel_requires_profile_route");
  return ok(routes.deliberate(request.routeIds(),stricter(agent.dataClassification(),request.dataClassification()),agent.instructions(),request.text(),agent.maxOutputTokens(),request.discussion()));
 }
 private static boolean strictAgentRoute(Map<String,Object> route){
  return "CONFIDENTIAL".equals(route.get("classification"))
   && Boolean.TRUE.equals(route.get("localTransport")) && Boolean.TRUE.equals(route.get("enabled"));
 }
 static String protectionMode(String classification,boolean localTransport,boolean localMasking){
  return switch(classification){
   case "RESTRICTED" -> "BLOCKED";
   case "CONFIDENTIAL" -> "STRICT";
   case "PUBLIC" -> localTransport&&!localMasking?"NONE":"STANDARD";
   default -> localTransport&&!localMasking?"UNAVAILABLE":"STANDARD";
  };
 }
 static String routeProtection(String profile,String routeClass){
  return "CONFIDENTIAL".equals(routeClass)?stricter(profile,routeClass):profile;
 }
 static String stricter(String profile,String requested){
  var levels=List.of("PUBLIC","INTERNAL","CONFIDENTIAL","RESTRICTED");
  return requested==null?profile:levels.get(Math.max(levels.indexOf(profile),levels.indexOf(requested)));
 }
 @GetMapping("/settings") ResponseEntity<?> settings(@AuthenticationPrincipal Jwt jwt){access.require(jwt,"view");return ok(store.snapshot().settings());}
 record SettingsUpdate(boolean generationEnabled,boolean externalEnabled,@Min(1) @Max(16000) int maxInputCharacters,@Min(1) @Max(8192) int maxOutputTokens,Boolean localMaskingEnabled) {}
 @PutMapping("/settings") ResponseEntity<?> saveSettings(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody SettingsUpdate settings){access.require(jwt,"manage");return ok(store.saveSettings(new WorkspaceStore.Settings(settings.generationEnabled(),settings.externalEnabled(),settings.maxInputCharacters(),settings.maxOutputTokens(),settings.localMaskingEnabled()==null?store.snapshot().settings().localMaskingEnabled():settings.localMaskingEnabled())));}
 @GetMapping("/usage") ResponseEntity<?> usage(@AuthenticationPrincipal Jwt jwt){access.require(jwt,"view");return ok(Map.of("usage",store.snapshot().usage(),"persisted",store.persisted(),"billingVerified",false,"scope","gateway"));}
 private static ResponseEntity<?> ok(Object body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
}
