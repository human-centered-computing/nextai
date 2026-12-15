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
  assertEquals("Synthetic result",routes.answer("local-llm","Synthetic text only").text());
  assertThrows(org.springframework.web.server.ResponseStatusException.class,()->routes.generate("unknown",request));
  registry.save("providers","local",new Registry.Provider("Local",Registry.ProviderType.LOCAL,false));
  assertEquals(false,routes.catalog().getFirst().get("enabled"));assertThrows(org.springframework.web.server.ResponseStatusException.class,()->routes.generate("local-llm",request));
  assertThrows(org.springframework.web.server.ResponseStatusException.class,()->routes.answer("local-llm","Synthetic text only"));
 }

 @Test void loadsDefaultRoutesWhenPathBlankAndSeedingEnabled()throws Exception{
  var json=new ObjectMapper();
  var registry=new Registry(json,directory.resolve("default-reg.json").toString(),"",true);
  var adapters=new ModelAdapters(json,"","");
  var routes=new ConsumerRoutes(registry,new GatewayService(registry,adapters),json,"",true);
  assertTrue(routes.catalog().stream().anyMatch(r->"nextai-gateway".equals(r.get("id"))&&"ollama-local".equals(r.get("connectionId"))&&Boolean.TRUE.equals(r.get("enabled"))));
 }
}
