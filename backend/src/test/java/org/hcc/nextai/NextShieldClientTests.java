package org.hcc.nextai;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

class NextShieldClientTests {
 @Test void tokenizationRestorationAndDeletionUseOnlyLocalService() throws Exception {
  var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  var json=new ObjectMapper();var deleted=new AtomicBoolean();String id="session-id-0123456789",key="restore-key-012345678901234567890123456789";
  server.createContext("/api/v1/",x->{
   assertEquals("Bearer "+"s".repeat(40),x.getRequestHeaders().getFirst("Authorization"));
   String path=x.getRequestURI().getPath();String response;
   if(path.endsWith("/mask")){
    var body=json.readTree(x.getRequestBody());assertEquals("Contact ada@example.invalid",body.path("text").asText());
    response=json.writeValueAsString(Map.of("masked_text","Contact [NS_PII_TEST]","session_id",id,"restore_key",key,"review_required",true));
   }else if(path.endsWith("/restore")){
    var body=json.readTree(x.getRequestBody());assertEquals(id,body.path("session_id").asText());assertEquals(key,body.path("restore_key").asText());
    response="{\"text\":\"Hello ada@example.invalid\",\"unresolved_tokens\":[]}";
   }else{assertEquals("DELETE",x.getRequestMethod());assertEquals(key,x.getRequestHeaders().getFirst("X-NextShield-Session-Key"));deleted.set(true);response="{}";}
   byte[] bytes=response.getBytes(StandardCharsets.UTF_8);x.sendResponseHeaders(200,bytes.length);x.getResponseBody().write(bytes);x.close();
  });server.start();
  try{
   var client=new NextShieldClient(json,"http://127.0.0.1:"+server.getAddress().getPort(),"s".repeat(40));
   var session=client.mask("Contact ada@example.invalid");assertFalse(session.maskedText().contains("ada@example.invalid"));
   assertEquals("Hello ada@example.invalid",client.restore(session,"Hello [NS_PII_TEST]"));client.clear(session);assertTrue(deleted.get());
  }finally{server.stop(0);}
 }
 @Test void missingConfigurationUnapprovedHostAndUnresolvedTokensFailClosed() throws Exception {
  var json=new ObjectMapper();
  for(String url:new String[]{"","https://external.example","http://localhost/path","http://localhost?token=bad"})
   assertThrows(ResponseStatusException.class,()->new NextShieldClient(json,url,"s".repeat(40)).mask("private"));
  var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  server.createContext("/",x->{byte[] bytes="{\"text\":\"unrestored\",\"unresolved_tokens\":[\"unknown\"]}".getBytes(StandardCharsets.UTF_8);x.sendResponseHeaders(200,bytes.length);x.getResponseBody().write(bytes);x.close();});server.start();
  try{
   var client=new NextShieldClient(json,"http://127.0.0.1:"+server.getAddress().getPort(),"s".repeat(40));
   assertThrows(ResponseStatusException.class,()->client.restore(new NextShieldClient.Session("id","key","text"),"response"));
  }finally{server.stop(0);}
 }
 @Test void maskRequiresTheTypedWebServiceContract() throws Exception {
  var json=new ObjectMapper();
  var reply=new java.util.concurrent.atomic.AtomicReference<byte[]>();
  var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  server.createContext("/api/v1/mask",x->{
   byte[] bytes=reply.get();
   x.sendResponseHeaders(200,bytes.length);x.getResponseBody().write(bytes);x.close();
  });
  server.start();
  try {
   var client=new NextShieldClient(json,"http://127.0.0.1:"+server.getAddress().getPort(),"s".repeat(40));
   var valid=Map.<String,Object>of("masked_text","synthetic masked text","session_id","A".repeat(20),
        "restore_key","B".repeat(35),"review_required",true);
   reply.set(json.writeValueAsBytes(valid));
   assertEquals("synthetic masked text",client.mask("synthetic input").maskedText());

   var missing=new java.util.HashMap<>(valid);missing.remove("review_required");
   reply.set(json.writeValueAsBytes(missing));
   assertUnavailable(()->client.mask("synthetic input"));

   var invalid=Map.<String,Object>of("review_required",false,"masked_text",17,
         "session_id",List.of("invalid"),"restore_key","B".repeat(129));
   for(var field:invalid.entrySet()){
    var different=new java.util.HashMap<>(valid);different.put(field.getKey(),field.getValue());
    reply.set(json.writeValueAsBytes(different));
    assertUnavailable(()->client.mask("synthetic input"));
   }
   var wrongBoolean=new java.util.HashMap<>(valid);wrongBoolean.put("review_required","true");
   reply.set(json.writeValueAsBytes(wrongBoolean));
   assertUnavailable(()->client.mask("synthetic input"));
   reply.set("[]".getBytes(StandardCharsets.UTF_8));
   assertUnavailable(()->client.mask("synthetic input"));
  }finally{server.stop(0);}
 }
 @Test void restoreRequiresTextAndAnExplicitEmptyUnresolvedList() throws Exception {
  var reply=new java.util.concurrent.atomic.AtomicReference<String>();
  var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  server.createContext("/api/v1/restore",x->{
   byte[] bytes=reply.get().getBytes(StandardCharsets.UTF_8);
   x.sendResponseHeaders(200,bytes.length);x.getResponseBody().write(bytes);x.close();
  });
  server.start();
  try {
   var client=new NextShieldClient(new ObjectMapper(),"http://127.0.0.1:"+server.getAddress().getPort(),"s".repeat(40));
   var session=new NextShieldClient.Session("A".repeat(20),"B".repeat(35),"synthetic mask");
   for(String body:List.of("{\"text\":23,\"unresolved_tokens\":[]}",
       "{\"text\":\"valid string\"}","{\"text\":\" \",\"unresolved_tokens\":[]}")){
    reply.set(body);
    assertUnavailable(()->client.restore(session,"synthetic response"));
   }
   reply.set("{\"text\":\"synthetic result\",\"unresolved_tokens\":[]}");
   assertEquals("synthetic result",client.restore(session,"synthetic response"));
  }finally{server.stop(0);}
 }
 private static void assertUnavailable(org.junit.jupiter.api.function.Executable action){
  var e=assertThrows(ResponseStatusException.class,action);
  assertEquals(503,e.getStatusCode().value());
  assertEquals("nextshield_unavailable",e.getReason());
 }
}
