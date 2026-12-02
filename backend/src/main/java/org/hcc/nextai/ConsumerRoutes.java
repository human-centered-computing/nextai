package org.hcc.nextai;

import com.fasterxml.jackson.databind.ObjectMapper;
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
 ConsumerRoutes(Registry registry,GatewayService gateway,ObjectMapper json,@Value("${nextai.routes.path:}") String path)throws Exception{
  this.registry=registry;this.gateway=gateway;
  routes=path.isBlank()?Map.of():Collections.unmodifiableMap(json.readValue(Path.of(path).toFile(),json.getTypeFactory().constructMapType(TreeMap.class,String.class,Route.class)));
 }
 List<Map<String,Object>> catalog(){var state=registry.snapshot();var result=new ArrayList<Map<String,Object>>();
  routes.forEach((id,r)->{var c=state.connections().get(r.connectionId());var m=state.models().get(r.modelId());var p=m==null?null:state.providers().get(m.providerId());
   boolean enabled=c!=null&&m!=null&&p!=null&&c.providerId().equals(m.providerId())&&c.enabled()&&c.approved()&&m.enabled()&&p.enabled();
   result.add(Map.of("id",id,"name",r.name(),"modelId",r.modelId(),"connectionId",r.connectionId(),"enabled",enabled,"local",c!=null&&c.type()==Registry.Transport.LOCAL));});return result;
 }
 GatewayService.Result generate(String id,Generation r){var route=routes.get(id);if(route==null)throw Registry.bad("unknown_consumer_route");return gateway.generate(new GatewayService.Request(r.module(),r.purpose(),r.dataClassification(),route.modelId(),route.connectionId(),r.text(),r.maxOutputTokens()));}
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
 private static ResponseEntity<?> ok(Object body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
}
