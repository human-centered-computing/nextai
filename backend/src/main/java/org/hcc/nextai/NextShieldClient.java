package org.hcc.nextai;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.JsonNode;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.io.InputStream;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

/**
 * Internal-only reversible tokenization. The vault capability is NEVER sent to a model.
 * An absent/unavailable shield blocks external provider calls (fail closed).
 */
@Component
class NextShieldClient {
 record Session(String id, String key, String maskedText, JavaShieldTransport.Session javaSession) {
  Session(String id, String key, String maskedText){this(id,key,maskedText,null);}
 }
 private final ObjectMapper json;
 private final String baseUrl, token;
 private final StrictShield strictShield;
 private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
        .followRedirects(HttpClient.Redirect.NEVER).build();

 NextShieldClient(ObjectMapper json, String baseUrl, String token) {
  this(json, baseUrl, token, null);
 }
 @org.springframework.beans.factory.annotation.Autowired
 NextShieldClient(ObjectMapper json,
                  @Value("${nextai.shield.url:}") String baseUrl,
                  @Value("${nextai.shield.token:}") String token,
                  StrictShield strictShield) {
  this.json=json; this.baseUrl=baseUrl == null ? "" : baseUrl.replaceAll("/+$","");
  this.token=token == null ? "" : token;
  this.strictShield=strictShield;
 }

 private boolean legacyConfigured(){
  try{endpoint("/api/v1/mask");return true;}
  catch(ResponseStatusException unavailable){return false;}
 }

 boolean configured(){
  return legacyConfigured() || (strictShield!=null && strictShield.available());
 }

 Session mask(String prompt) {
  if(!legacyConfigured() && strictShield!=null && strictShield.available()){
   var js=strictShield.mask(prompt);
   return new Session("java-mtls","",js.maskedText(),js);
  }
  var node=post("/api/v1/mask",Map.of("text",prompt));
  String masked=node.path("masked_text").asText();
  String id=node.path("session_id").asText();
  String key=node.path("restore_key").asText();
  if(masked.isBlank()||id.length()<16||key.length()<32||!node.path("review_required").asBoolean(true))
   throw unavailable();
  return new Session(id,key,masked);
 }

 String restore(Session s,String maskedResponse) {
  if(s.javaSession()!=null){
   if(strictShield==null)throw unavailable();
   return strictShield.restore(s.javaSession(),maskedResponse);
  }
  var node=post("/api/v1/restore",Map.of("text",maskedResponse,"session_id",s.id(),"restore_key",s.key()));
  if(!node.has("text")||!node.path("unresolved_tokens").isArray()||node.path("unresolved_tokens").size()!=0)
   throw unavailable();
  String restored=node.path("text").asText();
  if(restored.isBlank()||restored.length()>48000)throw unavailable();
  return restored;
 }

 void clear(Session s) {
  if(s.javaSession()!=null)return;
  try {
   var req=HttpRequest.newBuilder(endpoint("/api/v1/sessions/"+s.id())).timeout(Duration.ofSeconds(5))
       .header("Authorization","Bearer "+token).header("X-NextShield-Session-Key",s.key())
       .DELETE().build();
   http.send(req,HttpResponse.BodyHandlers.discarding());
  } catch(Exception ignored) { /* No prompt, session secret or original value logging. */ }
 }

 private JsonNode post(String path,Object body) {
  try {
   var req=HttpRequest.newBuilder(endpoint(path)).timeout(Duration.ofSeconds(8))
       .header("Content-Type","application/json")
       .header("Authorization","Bearer "+token)
       .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
   var response=http.send(req,HttpResponse.BodyHandlers.ofInputStream());
   try(InputStream stream=response.body()) {
    byte[] bytes=stream.readNBytes(131073);
    if(response.statusCode()!=200||bytes.length>131072)throw unavailable();
    return json.readTree(bytes);
   }
  } catch(InterruptedException e){Thread.currentThread().interrupt();throw unavailable();}
    catch(ResponseStatusException e){throw e;}
    catch(Exception e){throw unavailable();}
 }

 private URI endpoint(String path){
  if(baseUrl.isBlank()||token.length()<32)throw unavailable();
  URI base;
  try{base=URI.create(baseUrl);}catch(Exception e){throw unavailable();}
  if(!Set.of("http","https").contains(base.getScheme())||
      !Set.of("hcc-nextshield-api","localhost","127.0.0.1").contains(base.getHost())||
      base.getUserInfo()!=null||base.getRawQuery()!=null||base.getRawFragment()!=null||
      !Set.of("","/").contains(base.getPath()))throw unavailable();
  return URI.create(baseUrl+path);
 }

 static ResponseStatusException unavailable(){
  return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"nextshield_unavailable");
 }
}
