package org.hcc.nextai;
import tools.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.web.server.ResponseStatusException;

class WorkspaceTests {
 @TempDir Path directory;
 ObjectMapper json=new ObjectMapper();WorkspaceStore store;Registry registry;GatewayService gateway;ConsumerRoutes routes;int calls;String lastPrompt;
 @BeforeEach void setup()throws Exception{
  String path=directory.resolve("registry.json").toString();store=new WorkspaceStore(json,path);registry=new Registry(json,path);
  registry.save("providers","local",new Registry.Provider("Local",Registry.ProviderType.LOCAL,true));
  registry.save("models","qwen",new Registry.Model("Qwen","local","synthetic",true));
  registry.save("connections","local",new Registry.Connection("Local","local",Registry.Transport.LOCAL,"http://127.0.0.1:11434/api/chat","",true,true,"","",""));
  var adapters=new ModelAdapters(json,"",""){@Override String generate(Registry.Provider p,Registry.Model m,Registry.Connection c,String prompt,int max,String purpose){calls++;lastPrompt=prompt;return "Synthetic output";}};
  gateway=new GatewayService(registry,adapters,store);
  var file=directory.resolve("routes.json");Files.writeString(file,"{\"local-llm\":{\"name\":\"Qwen\",\"modelId\":\"qwen\",\"connectionId\":\"local\"}}");
  routes=new ConsumerRoutes(registry,gateway,json,file.toString());
 }
 GatewayService.Request request(String connection){return new GatewayService.Request("NextAI","test","PUBLIC","qwen",connection,"Secret synthetic prompt",32);}
 @Test void profilesSettingsAndUsageSurviveRestartWithoutPromptOrResponse()throws Exception{
  store.saveAgent("analyst",new WorkspaceStore.Agent("Analyst","Explain uncertainty","local-llm","PUBLIC",32,true));
  store.saveSettings(new WorkspaceStore.Settings(true,false,1000,64));gateway.generate(request("local"));
  var restored=new WorkspaceStore(json,directory.resolve("registry.json").toString());assertEquals(store.snapshot(),restored.snapshot());
  String content=Files.readString(directory.resolve("workspace-registry.json"));assertFalse(content.contains("Secret synthetic prompt"));assertFalse(content.contains("Synthetic output"));
  assertEquals(1,restored.snapshot().usage().successes());assertThrows(UnsupportedOperationException.class,()->restored.snapshot().agents().clear());
 }
 @Test void pauseLimitsAndExternalPolicyBlockBeforeTransport(){
  store.saveSettings(new WorkspaceStore.Settings(false,true,16000,8192));assertThrows(ResponseStatusException.class,()->gateway.generate(request("local")));assertEquals(0,calls);
  store.saveSettings(new WorkspaceStore.Settings(true,true,1,8192));assertThrows(ResponseStatusException.class,()->gateway.generate(request("local")));assertEquals(0,calls);
  store.saveSettings(new WorkspaceStore.Settings(true,false,16000,16));assertThrows(ResponseStatusException.class,()->gateway.generate(request("local")));assertEquals(0,calls);
  registry.save("providers","cloud",new Registry.Provider("Cloud",Registry.ProviderType.OPENAI,true));registry.save("models","cloud",new Registry.Model("Cloud","cloud","synthetic",true));
  registry.save("connections","cloud",new Registry.Connection("Cloud","cloud",Registry.Transport.API,"https://api.openai.com/v1/chat/completions","NEXTAI_SECRET_TEST",true,true,"","",""));
  store.saveSettings(new WorkspaceStore.Settings(true,false,16000,8192));
  assertThrows(ResponseStatusException.class,()->gateway.generate(new GatewayService.Request("NextAI","test","PUBLIC","cloud","cloud","Input",32)));assertEquals(0,calls);
  gateway.generate(request("local"));assertEquals(1,calls);assertEquals(4,store.snapshot().usage().failures());
 }
 @Test void recentEventsAreBoundedAndCountersRemainCumulative(){
  for(int n=0;n<205;n++)store.record(new WorkspaceStore.Event("r"+n,"now","NextAI","qwen","local",true,false,5,2,3,"ok"));
  var u=store.snapshot().usage();assertEquals(205,u.requests());assertEquals(200,u.recent().size());assertEquals("r204",u.recent().getFirst().requestId());assertEquals(1025,u.latencyMs());
 }
 @Test void failedRequestIdsCannotStoreArbitraryContent(){assertThrows(ResponseStatusException.class,()->gateway.generate(request("Secret synthetic prompt")));assertEquals("invalid",store.snapshot().usage().recent().getFirst().connectionId());}
 @Test void failedWorkspaceMutationDoesNotChangeMemory()throws Exception{
  Path blocked=directory.resolve("blocked");Files.writeString(blocked,"not a directory");var broken=new WorkspaceStore(json,blocked.resolve("registry.json").toString());
  assertThrows(ResponseStatusException.class,()->broken.saveSettings(new WorkspaceStore.Settings(false,false,10,10)));assertTrue(broken.snapshot().settings().generationEnabled());
  broken.record(new WorkspaceStore.Event("r","now","NextAI","qwen","local",true,false,5,2,3,"ok"));assertFalse(broken.persisted());assertEquals(1,broken.snapshot().usage().successes());
 }
}
