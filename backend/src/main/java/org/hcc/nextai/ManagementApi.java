package org.hcc.nextai;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/nextai")
class ManagementApi {
 private final Access access;private final Registry registry;private final GatewayService gateway;
 ManagementApi(Access access,Registry registry,GatewayService gateway){this.access=access;this.registry=registry;this.gateway=gateway;}
 @GetMapping("/registry/providers") ResponseEntity<?> providers(@AuthenticationPrincipal Jwt jwt){access.require(jwt,"view");return ok(registry.snapshot().providers());}
 @GetMapping("/models") ResponseEntity<?> models(@AuthenticationPrincipal Jwt jwt){access.require(jwt,"view");return ok(registry.snapshot().models());}
 @GetMapping("/connections") ResponseEntity<?> connections(@AuthenticationPrincipal Jwt jwt){access.require(jwt,"view");return ok(registry.snapshot().connections());}
 @PutMapping({"/registry/providers/{id}","/providers/{id}"}) ResponseEntity<?> provider(@AuthenticationPrincipal Jwt jwt,@PathVariable String id,@Valid @RequestBody Registry.Provider value){access.require(jwt,"manage");return ok(registry.save("providers",id,value));}
 @PutMapping("/models/{id}") ResponseEntity<?> model(@AuthenticationPrincipal Jwt jwt,@PathVariable String id,@Valid @RequestBody Registry.Model value){access.require(jwt,"manage");return ok(registry.save("models",id,value));}
 @PutMapping("/connections/{id}") ResponseEntity<?> connection(@AuthenticationPrincipal Jwt jwt,@PathVariable String id,@Valid @RequestBody Registry.Connection value){access.require(jwt,"manage");return ok(registry.save("connections",id,value));}
 record TestRequest(@NotBlank String modelId){}
 @PostMapping("/connections/{id}/test") ResponseEntity<?> test(@AuthenticationPrincipal Jwt jwt,@PathVariable String id,@Valid @RequestBody TestRequest request){access.require(jwt,"manage");return ok(gateway.test(id,request.modelId()));}
 @PostMapping("/gateway/v1/generate") ResponseEntity<?> generate(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody GatewayService.Request request){access.require(jwt,"create");return ok(gateway.generate(request));}
 private static ResponseEntity<?> ok(Object body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
}
