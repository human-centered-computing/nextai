package org.hcc.nextai;

import tools.jackson.databind.ObjectMapper;
import java.nio.file.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ConsumerRouteTests {
 @TempDir Path directory;
 @Test void aliasesResolveOnlyThroughCurrentApprovedRegistryState()throws Exception{
  var json=new ObjectMapper();var registry=new Registry(json,directory.resolve("registry.json").toString());
  registry.save("providers","local",new Registry.Provider("Local",Registry.ProviderType.LOCAL,true));
  registry.save("models","qwen",new Registry.Model("Qwen","local","synthetic",true));
  registry.save("connections","local",new Registry.Connection("Local","local",Registry.Transport.LOCAL,"http://127.0.0.1:11434/api/chat","",true,true,"","",""));
  var adapters=new ModelAdapters(json,"",""){@Override String generate(Registry.Provider p,Registry.Model m,Registry.Connection c,String prompt,int max,String purpose){return "Synthetic result";}};
  var file=directory.resolve("routes.json");Files.writeString(file,"{\"local-llm\":{\"name\":\"Qwen\",\"modelId\":\"qwen\",\"connectionId\":\"local\"}}");
  var routes=new ConsumerRoutes(registry,new GatewayService(registry,adapters),json,file.toString());
  assertEquals(true,routes.catalog().getFirst().get("enabled"));
  var request=new ConsumerRoutes.Generation("NextDeveloper","analyst_assist","CONFIDENTIAL","Synthetic input",32);
  assertEquals("qwen",routes.generate("local-llm",request).modelId());
  assertThrows(org.springframework.web.server.ResponseStatusException.class,()->routes.generate("unknown",request));
  registry.save("providers","local",new Registry.Provider("Local",Registry.ProviderType.LOCAL,false));
  assertEquals(false,routes.catalog().getFirst().get("enabled"));assertThrows(org.springframework.web.server.ResponseStatusException.class,()->routes.generate("local-llm",request));
 }

 @Test void loadsDefaultRoutesWhenPathBlankAndSeedingEnabled()throws Exception{
  var json=new ObjectMapper();
  var registry=new Registry(json,directory.resolve("default-reg.json").toString(),"http://hcc-ollama:11434/api/chat",true);
  var adapters=new ModelAdapters(json,"","");
  var routes=new ConsumerRoutes(registry,new GatewayService(registry,adapters),json,"",true);
  assertTrue(routes.catalog().stream().anyMatch(r->"nextai-gateway".equals(r.get("id"))&&"ollama-local".equals(r.get("connectionId"))&&Boolean.TRUE.equals(r.get("enabled"))));
  assertTrue(routes.catalog().stream().anyMatch(r->"ollama-public".equals(r.get("id"))&&Boolean.TRUE.equals(r.get("local"))&&Boolean.TRUE.equals(r.get("publicOnly"))&&"PUBLIC".equals(r.get("classification"))));
  registry.save("models","custom-ollama",new Registry.Model("Custom Qwen 14B","ollama","qwen3:14b",true));
  assertTrue(routes.catalog().stream().anyMatch(r->"custom-ollama".equals(r.get("id"))&&"custom-ollama".equals(r.get("modelId"))&&Boolean.TRUE.equals(r.get("enabled"))&&Boolean.TRUE.equals(r.get("local"))));
 }
}
