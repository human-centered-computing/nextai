package org.hcc.nextai;

import tools.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.web.server.ResponseStatusException;

class InstitutionConfigLifecycleTests {
 @TempDir Path directory;

 private static Registry.Connection enabled(Registry.Connection current, boolean enabled) {
  return new Registry.Connection(current.name(), current.providerId(), current.type(), current.endpoint(),
      current.secretRef(), enabled, current.approved(), current.primaryConnectionId(),
      current.fallbackConnectionId(), current.fallbackModelId());
 }

 @Test void institutionsKeepIndependentSettingsAndActivationAfterRestart() throws Exception {
  var json = new ObjectMapper();
  var first = directory.resolve("institution-a/registry.json").toString();
  var second = directory.resolve("institution-b/registry.json").toString();
  var a = new Registry(json, first, "http://hcc-ollama:11434/api/chat", true);
  var b = new Registry(json, second, "http://hcc-ollama:11434/api/chat", true);
  a.save("connections", "ollama-local", enabled(a.snapshot().connections().get("ollama-local"), false));
  a.save("providers", "institution-local", new Registry.Provider("Synthetic A", Registry.ProviderType.LOCAL, true));
  var restoredA = new Registry(json, first, "http://hcc-ollama:11434/api/chat", true);
  var restoredB = new Registry(json, second, "http://hcc-ollama:11434/api/chat", true);
  assertFalse(restoredA.snapshot().connections().get("ollama-local").enabled());
  assertTrue(restoredB.snapshot().connections().get("ollama-local").enabled());
  assertFalse(restoredB.snapshot().providers().containsKey("institution-local"));
  assertEquals(a.snapshot(), restoredA.snapshot());
  assertEquals(b.snapshot(), restoredB.snapshot());
  restoredA.save("connections", "ollama-local", enabled(restoredA.snapshot().connections().get("ollama-local"), true));
  assertTrue(new Registry(json, first, "http://hcc-ollama:11434/api/chat", true).snapshot().connections().get("ollama-local").enabled());
 }

 @Test void aNewTemplateDoesNotActivateLocalDisabledConnection() throws Exception {
  var json = new ObjectMapper();
  var file = directory.resolve("registry.json");
  var routesFile = directory.resolve("routes.json");
  var registry = new Registry(json, file.toString(), "http://hcc-ollama:11434/api/chat", true);
  registry.save("connections", "ollama-local", enabled(registry.snapshot().connections().get("ollama-local"), false));
  var before = Files.readAllBytes(file);
  Files.writeString(routesFile, """
      {"updated-route":{"name":"Synthetic template v2","modelId":"qwen3-8b-ollama","connectionId":"ollama-local"}}
      """);
  var loaded = new Registry(json, file.toString(), "http://hcc-ollama:11434/api/chat", true);
  var calls = new AtomicInteger();
  var adapters = new ModelAdapters(json, "", "") {
   @Override String generate(Registry.Provider p, Registry.Model m, Registry.Connection c, String prompt, int max, String purpose) {
    calls.incrementAndGet();
    return "Synthetic result";
   }
  };
  var routes = new ConsumerRoutes(loaded, new GatewayService(loaded, adapters), json, routesFile.toString());
  assertEquals("updated-route", routes.catalog().getFirst().get("id"));
  assertEquals(false, routes.catalog().getFirst().get("enabled"));
  assertThrows(ResponseStatusException.class, () -> routes.generate("updated-route",
      new ConsumerRoutes.Generation("NextDeveloper", "synthetic_check", "CONFIDENTIAL", "Synthetic", 32)));
  assertEquals(0, calls.get());
  assertArrayEquals(before, Files.readAllBytes(file));
 }
}
