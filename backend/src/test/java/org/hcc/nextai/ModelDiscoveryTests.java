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
  var allowed="https://outside.invalid/api/chat,"+"http://hcc-nextai-llama:8080/v1/chat/completions";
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
 @Test void disabledDiscoveryNeitherReadsExistingInventoryNorWritesRegistry()throws Exception {
  var cache=dir.resolve("discovery-registry.json");
  java.nio.file.Files.writeString(cache,"not valid inventory");
  var next=new ModelDiscovery(json,dir.resolve("registry.json").toString(),"",uri->{fail("unexpected request");return null;});
  next.refresh();
  assertEquals(0,next.report().configuredTargets());
  assertTrue(next.report().models().isEmpty());
  assertEquals("not valid inventory",java.nio.file.Files.readString(cache));
  assertFalse(java.nio.file.Files.exists(dir.resolve("registry.json")));
 }
}
