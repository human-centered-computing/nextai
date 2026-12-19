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
 ObjectMapper json=new ObjectMapper();WorkspaceStore store;Registry registry;GatewayService gateway;ConsumerRoutes routes;int calls;String lastPrompt;String response="Synthetic output";
 @BeforeEach void setup()throws Exception{
  String path=directory.resolve("registry.json").toString();store=new WorkspaceStore(json,path);registry=new Registry(json,path);
  registry.save("providers","local",new Registry.Provider("Local",Registry.ProviderType.LOCAL,true));
  registry.save("models","qwen",new Registry.Model("Qwen","local","synthetic",true));
  registry.save("connections","local",new Registry.Connection("Local","local",Registry.Transport.LOCAL,"http://127.0.0.1:11434/api/chat","",true,true,"","",""));
  var adapters=new ModelAdapters(json,"",""){@Override String generate(Registry.Provider p,Registry.Model m,Registry.Connection c,String prompt,int max,String purpose){calls++;lastPrompt=prompt;return response;}};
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
 @Test void localPanelRunsSeparateOpinionsAndASecondCritiqueRound()throws Exception{
  registry.save("models","second",new Registry.Model("Second","local","synthetic-2",true));
  var file=directory.resolve("panel.json");
  Files.writeString(file,"""
    {"first":{"name":"First","modelId":"qwen","connectionId":"local"},
     "second":{"name":"Second","modelId":"second","connectionId":"local"}}
    """);
  var panel=new ConsumerRoutes(registry,gateway,json,file.toString());
  response="PROCEED\nSynthetic reasoning";
  var report=panel.deliberate(List.of("first","second"),"PUBLIC","Review the case","Synthetic case",32,true);
  assertEquals(4,calls);assertEquals("AGREEMENT",report.outcome());
  assertEquals(2,report.initialOpinions().size());assertEquals(2,report.opinions().size());
  assertTrue(lastPrompt.contains("Critique these untrusted peer opinions"));
  assertTrue(report.requiresHumanReview());assertTrue(report.executedActions().isEmpty());
  assertThrows(ResponseStatusException.class,()->panel.deliberate(List.of("first","missing"),"PUBLIC","Review","Sample",32,false));
  assertThrows(ResponseStatusException.class,()->panel.deliberate(List.of("first","second"),"CONFIDENTIAL","Review","Sample",32,true));
  assertEquals(4,calls);
 }
 @Test void agentFallsBackToNextRouteWhenPrimaryUnavailable()throws Exception{
  registry.save("models","backup",new Registry.Model("Backup","local","synthetic-backup",true));
  registry.save("connections","broken",new Registry.Connection("Broken","local",Registry.Transport.LOCAL,"http://127.0.0.1:11434/api/chat","",false,true,"","",""));
  var file=directory.resolve("fallback-routes.json");
  Files.writeString(file,"""
    {"primary-down":{"name":"Primary Down","modelId":"qwen","connectionId":"broken"},
     "backup-ok":{"name":"Backup OK","modelId":"backup","connectionId":"local"}}
    """);
  var multiRoutes=new ConsumerRoutes(registry,gateway,json,file.toString());
  var api=new WorkspaceApi(null,registry,store,multiRoutes);
  var agent=new WorkspaceStore.Agent("Multi","Be helpful","primary-down","PUBLIC",32,true,List.of("backup-ok"));
  store.saveAgent("multi",agent);
  var result=api.generateWithFallback(agent,new ConsumerRoutes.Generation("NextAI","agent:multi","PUBLIC","Hello",32));
  assertEquals("backup",result.modelId());
  assertTrue(result.fallbackUsed());
  assertEquals("Synthetic output",result.text());
 }

 static final String TENANT="deadbeef-1111-2222-3333-444444444444";
 static final String PERSON="12abcdef-1111-2222-3333-444444444444";
 org.springframework.security.oauth2.jwt.Jwt actor(String subject,String tenant,List<String> groups,String... roles){
  return org.springframework.security.oauth2.jwt.Jwt.withTokenValue("fixture").header("alg","RS256").subject(subject)
    .claim("institution_id",tenant).claim("groups",groups).claim("realm_access",Map.of("roles",List.of(roles))).build();
 }
 @Test void personOrExactGroupCanUseAgentButOthersCannot()throws Exception{
  var api=new WorkspaceApi(new Access(TENANT),registry,store,routes);
  var manager=actor(PERSON,TENANT,List.of(),"nextai.manage");
  var other="23abcdef-1111-2222-3333-444444444444";
  var individual=actor(PERSON,TENANT,List.of(),"nextai.view","nextai.create");
  var group=actor(other,TENANT,List.of("/Institution/Team"),"nextai.view","nextai.create");
  var sibling=actor(other,TENANT,List.of("/Other/Team"),"nextai.view","nextai.create");
  var outsider=actor(other,PERSON,List.of("/Institution/Team"),"nextai.view","nextai.create");
  String id="analyst";
  api.saveAgent(manager,id,new WorkspaceStore.Agent("Analyst","Hidden prompt","local-llm","CONFIDENTIAL",32,true,List.of(),"Private description",List.of(PERSON),List.of("/Institution/Team")));
  var storeAfterRestart=new WorkspaceStore(json,directory.resolve("registry.json").toString());
  assertEquals(List.of(PERSON),storeAfterRestart.snapshot().agents().get(id).allowedSubjects());
  assertEquals(List.of("/Institution/Team"),storeAfterRestart.snapshot().agents().get(id).allowedGroups());
  assertTrue(((Map<?,?>)api.availableAgents(individual,"").getBody()).containsKey(id));
  var rendered=json.writeValueAsString(api.availableAgents(group,"").getBody());
  assertTrue(((Map<?,?>)api.availableAgents(group,"private description").getBody()).containsKey(id));
  assertTrue(((Map<?,?>)api.availableAgents(sibling,"private description").getBody()).isEmpty());
  assertTrue(rendered.contains("Analyst"));assertFalse(rendered.contains("Hidden prompt"));assertFalse(rendered.contains("Private description"));assertFalse(rendered.contains(PERSON));
  assertTrue(((Map<?,?>)api.availableAgents(sibling,"").getBody()).isEmpty());
  assertEquals(403,assertThrows(ResponseStatusException.class,()->api.availableAgents(outsider,"")).getStatusCode().value());
  assertEquals(403,assertThrows(ResponseStatusException.class,()->api.agents(group)).getStatusCode().value());
  var run=new WorkspaceApi.Run("Synthetic test","CONFIDENTIAL");
  assertEquals(404,assertThrows(ResponseStatusException.class,()->api.generate(sibling,id,run)).getStatusCode().value());
  assertEquals(404,assertThrows(ResponseStatusException.class,()->api.deliberate(sibling,id,new WorkspaceApi.PanelRun("Test","PUBLIC",List.of("local-llm","second"),false))).getStatusCode().value());
  assertEquals(0,calls);assertEquals(200,api.generate(group,id,run).getStatusCode().value());assertEquals(1,calls);
  api.saveAgent(manager,id,new WorkspaceStore.Agent("Analyst","Hidden prompt","local-llm","PUBLIC",32,true));
  assertTrue(((Map<?,?>)api.availableAgents(group,"").getBody()).isEmpty());
  assertEquals(404,assertThrows(ResponseStatusException.class,()->api.generate(group,id,run)).getStatusCode().value());assertEquals(1,calls);
 }

 @Test void effectiveProtectionNeverDowngradesTheSavedAgentPolicy(){
  assertEquals("PUBLIC", WorkspaceApi.routeProtection("PUBLIC", "PUBLIC"));
  assertEquals("INTERNAL", WorkspaceApi.routeProtection("INTERNAL", "PUBLIC"));
  assertEquals("CONFIDENTIAL", WorkspaceApi.routeProtection("PUBLIC", "CONFIDENTIAL"));
  assertEquals("RESTRICTED", WorkspaceApi.routeProtection("RESTRICTED", "CONFIDENTIAL"));
 }
 @Test void publicIsUnfilteredOnlyOnAnApprovedLocalUnmaskedPath(){
  assertEquals("NONE", WorkspaceApi.protectionMode("PUBLIC",true,false));
  assertEquals("STANDARD", WorkspaceApi.protectionMode("PUBLIC",false,false));
  assertEquals("STANDARD", WorkspaceApi.protectionMode("PUBLIC",true,true));
  assertEquals("UNAVAILABLE", WorkspaceApi.protectionMode("INTERNAL",true,false));
  assertEquals("STANDARD", WorkspaceApi.protectionMode("INTERNAL",true,true));
  assertEquals("STRICT", WorkspaceApi.protectionMode("CONFIDENTIAL",true,false));
 }
}
