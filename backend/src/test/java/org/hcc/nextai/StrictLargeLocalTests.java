package org.hcc.nextai;

import java.nio.file.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

class StrictLargeLocalTests {
 @TempDir Path temp;
 final ObjectMapper json=new ObjectMapper();
 Registry registry(String file,String endpoints,boolean enable)throws Exception{
  return new Registry(json,temp.resolve(file).toString(),endpoints,true,key->null,"","",enable);
 }
 @Test void secondRouteNeedsExplicitFlagAndExactAllowlistAndCannotBeRebound()throws Exception{
  String endpoints=Registry.PUBLIC_LLAMA_ENDPOINT+","+Registry.STRICT_LARGE_ENDPOINT;
  assertFalse(registry("disabled",endpoints,false).snapshot().models().containsKey(Registry.STRICT_LARGE_MODEL));
  assertFalse(registry("unlisted",Registry.PUBLIC_LLAMA_ENDPOINT,true).snapshot().connections().containsKey(Registry.STRICT_LARGE_ID));
  var configured=registry("enabled",endpoints,true);
  var catalog=configured.snapshot();
  assertEquals("qwen3-06b",catalog.models().get(Registry.PUBLIC_LLAMA_MODEL).remoteId());
  assertTrue(Registry.strictLargeTuple(Registry.STRICT_LARGE_MODEL,Registry.STRICT_LARGE_ID,
    catalog.models().get(Registry.STRICT_LARGE_MODEL),catalog.connections().get(Registry.STRICT_LARGE_ID)));
  assertFalse(Files.readString(temp.resolve("enabled")).contains(Registry.STRICT_LARGE_ID));
  assertThrows(ResponseStatusException.class,()->configured.save("models","public-alias",
      new Registry.Model("Attempted alias","local",Registry.STRICT_LARGE_REMOTE,true)));
  assertThrows(ResponseStatusException.class,()->configured.save("connections","public-alias",
      new Registry.Connection("Attempted alias","local",Registry.Transport.LOCAL,
        "http://HCC-NEXTAI-LLAMA-LARGE.:8080/v1/chat/completions","",true,true,"","","")));
  var routes=new ConsumerRoutes(configured,new GatewayService(configured,new ModelAdapters(json,"","")),json,"",true);
  assertTrue(routes.catalog().stream().anyMatch(r->Registry.STRICT_LARGE_ROUTE.equals(r.get("id"))&&Boolean.FALSE.equals(r.get("enabled"))));
 }
 @Test void dedicatedModelIsConfidentialOnlyAndShieldAlwaysRunsBeforeTheModel()throws Exception{
  var configured=registry("masked",Registry.PUBLIC_LLAMA_ENDPOINT+","+Registry.STRICT_LARGE_ENDPOINT,true);
  var calls=new AtomicInteger();
  var model=new ModelAdapters(json,"",""){
   @Override String generate(Registry.Provider p,Registry.Model m,Registry.Connection c,String text,int limit,String purpose){
    calls.incrementAndGet();assertEquals(Registry.STRICT_LARGE_REMOTE,m.remoteId());assertEquals(Registry.STRICT_LARGE_ENDPOINT,c.endpoint());
    assertFalse(text.contains("fixture@example.invalid"));assertTrue(text.contains("[masked]"));return "result [masked]";
   }
  };
  var shield=new StrictShield((JavaShieldTransport)null){
   @Override synchronized boolean available(){return true;}
   @Override JavaShieldTransport.Session mask(String original){return new JavaShieldTransport.Session("fixture",original.replace("fixture@example.invalid","[masked]"),original);}
   @Override String restore(JavaShieldTransport.Session session,String text){return text.replace("[masked]","fixture@example.invalid");}
  };
  var unavailable=new GatewayService(configured,model);
  assertThrows(ResponseStatusException.class,()->unavailable.generate(request("CONFIDENTIAL",Registry.STRICT_LARGE_MODEL,Registry.STRICT_LARGE_ID)));
  var gateway=new GatewayService(configured,model,null,null,shield);
  assertThrows(ResponseStatusException.class,()->gateway.generate(request("PUBLIC",Registry.STRICT_LARGE_MODEL,Registry.STRICT_LARGE_ID)));
  assertThrows(ResponseStatusException.class,()->gateway.generate(request("PUBLIC",Registry.STRICT_LARGE_MODEL,Registry.PUBLIC_LLAMA_ID)));
  assertThrows(ResponseStatusException.class,()->gateway.generate(request("CONFIDENTIAL",Registry.PUBLIC_LLAMA_MODEL,Registry.STRICT_LARGE_ID)));
  assertEquals(0,calls.get());
  assertEquals("result fixture@example.invalid",gateway.generate(request("CONFIDENTIAL",Registry.STRICT_LARGE_MODEL,Registry.STRICT_LARGE_ID)).text());
  assertEquals(1,calls.get());
 }
 @Test void modelManifestMustReportSingleLargeModelAndCompletionMustEchoItsExplicitIdentity()throws Exception{
  assertTrue(ModelAdapters.strictLargeManifestMatches(json.readTree(manifest("qwen3-8b-strict","llamacpp","8200000000"))));
  assertFalse(ModelAdapters.strictLargeManifestMatches(json.readTree(manifest("qwen3-06b","llamacpp","8200000000"))));
  assertFalse(ModelAdapters.strictLargeManifestMatches(json.readTree(manifest("qwen3-8b-strict","llamacpp","596049920"))));
  assertFalse(ModelAdapters.strictLargeManifestMatches(json.readTree(manifest("qwen3-8b-strict","unknown","8200000000"))));
  assertFalse(ModelAdapters.strictLargeManifestMatches(json.readTree(manifest("qwen3-8b-strict","llamacpp","\"8200000000\""))));
  assertFalse(ModelAdapters.strictLargeManifestMatches(json.readTree("{\"data\":[{},{}]}")));
  assertTrue(ModelAdapters.strictLargeCompletionMatches(json.readTree("{\"model\":\"qwen3-8b-strict\"}")));
  assertFalse(ModelAdapters.strictLargeCompletionMatches(json.readTree("{\"model\":\"qwen3-06b\"}")));
  assertFalse(ModelAdapters.strictLargeCompletionMatches(json.readTree("{}")));
 }
 private String manifest(String id,String owner,String size){
  return "{\"data\":[{\"id\":\""+id+"\",\"owned_by\":\""+owner+"\",\"meta\":{\"n_params\":"+size+"}}]}";
 }
 private GatewayService.Request request(String clazz,String model,String connection){
  return new GatewayService.Request("NextAI","fixture",clazz,model,connection,"Contact fixture@example.invalid",32);
 }
}
