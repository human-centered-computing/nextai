package org.hcc.nextai;
import java.nio.file.Path;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

class ModelDiscoveryTests {
 @TempDir Path dir;
 final ObjectMapper json=new ObjectMapper();
 @Test void recordsOnlyAllowlistedLocalInventoryWithoutEnablingConnections()throws Exception {
  var allowed="https://outside.invalid/api/chat,"+Registry.PUBLIC_LLAMA_ENDPOINT;
  var count=new AtomicInteger();
  var next=new ModelDiscovery(json,dir.resolve("registry.json").toString(),allowed,uri->{
   assertEquals("http://hcc-nextai-llama:8080/v1/models",uri.toString());count.incrementAndGet();
   return json.readTree("{\"data\":[{\"id\":\"qwen3-06b\"},{\"id\":\"qwen3-06b\"},{\"id\":\"invalid model\"}]}");
  });
  next.refresh();
  assertEquals(1,count.get());assertEquals(1,next.report().configuredTargets());assertEquals(1,next.report().models().size());
  assertTrue(next.report().models().getFirst().detected());
  var rest=new ModelDiscovery(json,dir.resolve("registry.json").toString(),allowed,uri->{throw new IOException("offline");});
  rest.refresh();
  assertEquals("qwen3-06b",rest.report().models().getFirst().modelId());assertFalse(rest.report().models().getFirst().detected());
  assertFalse(dir.resolve("registry.json").toFile().exists());
 }
 @Test void doesNotProbeAnUnapprovedOrUnknownHost()throws Exception {
  var next=new ModelDiscovery(json,dir.resolve("registry.json").toString(),"http://169.254.169.254/api/chat",uri->{fail("unexpected request");return null;});
  next.refresh();assertEquals(0,next.report().configuredTargets());assertTrue(next.report().models().isEmpty());
 }
 @Test void automaticallyIntegratesCrossPlatformHostAndLocalModelsIntoCatalog()throws Exception {
  String regPath=dir.resolve("auto-reg.json").toString();
  String workerUrl="http://host.docker.internal:8217/v1/execute";
  java.util.function.Function<String,String> env=k->"NEXTAI_SECRET_HOST_CLI".equals(k)?"synthetic-bridge-token":null;
  var discovery=new ModelDiscovery(json,regPath,"http://hcc-ollama:11434/api/chat",workerUrl,workerUrl,env,
   uri->json.readTree("{\"models\":[{\"name\":\"gemma3:12b\"}]}"),
   (uri,token)->{
    assertEquals("http://host.docker.internal:8217/v1/models?refresh=1",uri.toString());
    assertEquals("synthetic-bridge-token",token);
    return json.readTree("""
      {"platform":"windows","models":[
       {"id":"chatgpt-gpt-6-3-astra","name":"ChatGPT · Codex · GPT-6.3-Astra","providerId":"openai","transport":"CODEX_CLI","remoteId":"codex.gpt-6.3-astra","runtime":"ChatGPT · Codex CLI","authenticated":true,"local":false},
       {"id":"agy-gemini-4-carbon","name":"Antigravity · Gemini 4 Carbon","providerId":"gemini","transport":"GEMINI_CLI","remoteId":"agy.gemini-4-carbon-medium","runtime":"Antigravity CLI","authenticated":true,"local":false},
       {"id":"gcli-unauth","name":"Gemini CLI · Unauth","providerId":"gemini","transport":"GEMINI_CLI","remoteId":"gcli.auto","runtime":"Gemini CLI","authenticated":false,"local":false}
      ]}""");
   });
  discovery.refreshNow();
  var registry=new Registry(json,regPath,"http://hcc-ollama:11434/api/chat",true,env,workerUrl,workerUrl);
  registry.setDiscovery(discovery);
  var routes=new ConsumerRoutes(registry,new GatewayService(registry,new ModelAdapters(json,workerUrl,workerUrl)),json,"",true);
  var catalog=routes.catalog();
  assertTrue(catalog.stream().anyMatch(r->"chatgpt-gpt-6-3-astra".equals(r.get("id"))&&Boolean.TRUE.equals(r.get("enabled"))&&"codex-cli".equals(r.get("connectionId"))));
  assertTrue(catalog.stream().anyMatch(r->"agy-gemini-4-carbon".equals(r.get("id"))&&Boolean.TRUE.equals(r.get("enabled"))&&"gemini-cli".equals(r.get("connectionId"))));
  assertTrue(catalog.stream().anyMatch(r->"gcli-unauth".equals(r.get("id"))&&Boolean.FALSE.equals(r.get("enabled"))));
  assertTrue(catalog.stream().anyMatch(r->"local-ollama-gemma3-12b".equals(r.get("id"))&&Boolean.TRUE.equals(r.get("enabled"))&&Boolean.TRUE.equals(r.get("local"))));
 }
}
