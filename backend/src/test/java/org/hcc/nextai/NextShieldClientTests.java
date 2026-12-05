package org.hcc.nextai;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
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
}
