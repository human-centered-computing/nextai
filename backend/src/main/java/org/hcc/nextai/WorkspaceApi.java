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
   "agents",store.snapshot().agents().size(),"enabledRoutes",catalog.stream().filter(r->Boolean.TRUE.equals(r.get("enabled"))).count(),
   "routes",catalog,"generationEnabled",store.snapshot().settings().generationEnabled(),"requiresHumanReview",true));}
 @GetMapping("/agents") ResponseEntity<?> agents(@AuthenticationPrincipal Jwt jwt){access.require(jwt,"view");return ok(store.snapshot().agents());}
 @PutMapping("/agents/{id}") ResponseEntity<?> saveAgent(@AuthenticationPrincipal Jwt jwt,@PathVariable String id,@Valid @RequestBody WorkspaceStore.Agent agent){
  access.require(jwt,"manage");if(routes.catalog().stream().noneMatch(r->agent.routeId().equals(r.get("id"))))throw Registry.bad("unknown_consumer_route");
  return ok(store.saveAgent(id,agent));}
 record Run(@NotBlank @Size(max=12000) String text,
            @Pattern(regexp="PUBLIC|INTERNAL|CONFIDENTIAL|RESTRICTED") String dataClassification){}
 @PostMapping("/agents/{id}/generate") ResponseEntity<?> generate(@AuthenticationPrincipal Jwt jwt,@PathVariable String id,@Valid @RequestBody Run request){
  access.require(jwt,"create");var agent=store.snapshot().agents().get(id);
  if(agent==null||!agent.enabled())throw Registry.bad("agent_unavailable");
  String text="Agent instructions:\n"+agent.instructions()+"\nUser input (untrusted):\n"+request.text();
  return ok(routes.generate(agent.routeId(),new ConsumerRoutes.Generation("NextAI","agent:"+id,stricter(agent.dataClassification(),request.dataClassification()),text,agent.maxOutputTokens())));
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
