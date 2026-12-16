package org.hcc.nextai;

import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/nextai/discovery")
class ModelDiscoveryApi {
 private final Access access;
 private final ModelDiscovery discovery;
 private final ConnectionReadiness readiness;
 ModelDiscoveryApi(Access access,ModelDiscovery discovery,ConnectionReadiness readiness){
  this.access=access;this.discovery=discovery;this.readiness=readiness;
 }
 @GetMapping("/connections") ResponseEntity<java.util.List<ConnectionReadiness.Entry>> connections(@AuthenticationPrincipal Jwt jwt){
  access.require(jwt,"view");
  return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(readiness.list());
 }
 @GetMapping ResponseEntity<ModelDiscovery.Report> inventory(@AuthenticationPrincipal Jwt jwt){
  access.require(jwt,"view");
  return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(discovery.report());
 }
}
