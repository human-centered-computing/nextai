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
  if(!path.isBlank()){
   routes=Collections.unmodifiableMap(json.readValue(Path.of(path).toFile(),mapType));
  } else if(seedDefaults){
   try(var in=ConsumerRoutes.class.getResourceAsStream("/default-routes.json")){
    routes=in==null?Map.of():Collections.unmodifiableMap(json.readValue(in,mapType));
   }
  } else {
   routes=Map.of();
  }
 }
 List<Map<String,Object>> catalog(){var state=registry.snapshot();var result=new ArrayList<Map<String,Object>>();
  routes.forEach((id,r)->{var c=state.connections().get(r.connectionId());var m=state.models().get(r.modelId());var p=m==null?null:state.providers().get(m.providerId());
   boolean enabled=c!=null&&m!=null&&p!=null&&c.providerId().equals(m.providerId())&&c.enabled()&&c.approved()&&m.enabled()&&p.enabled();
   result.add(Map.of("id",id,"name",r.name(),"modelId",r.modelId(),"connectionId",r.connectionId(),"enabled",enabled,"local",c!=null&&c.type()==Registry.Transport.LOCAL));});return result;
 }
 GatewayService.Result generate(String id,Generation r){var route=routes.get(id);if(route==null)throw Registry.bad("unknown_consumer_route");return gateway.generate(new GatewayService.Request(r.module(),r.purpose(),r.dataClassification(),route.modelId(),route.connectionId(),r.text(),r.maxOutputTokens()));}
 GatewayService.Result answer(String id, String text) {
  // Public UI does not classify the payload. The backend applies the institutional default
  // and retains the existing fail-closed NextShield boundary for protected routes.
  return generate(id, new Generation("NextAI", "text_answer", "INTERNAL", text, 2048));
 }
 record TextInput(@NotBlank @Size(max=10000) String text) {}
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
 @PostMapping("/providers/{id}/answer") ResponseEntity<?> answer(@AuthenticationPrincipal Jwt jwt,@PathVariable String id,@Valid @RequestBody ConsumerRoutes.TextInput request){
  access.require(jwt,"create");return ok(routes.answer(id,request.text()));
 }
 private static ResponseEntity<?> ok(Object body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
}
