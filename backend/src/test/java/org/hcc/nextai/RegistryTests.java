package org.hcc.nextai;

import tools.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.web.server.ResponseStatusException;

class RegistryTests {
 @TempDir Path directory;
 Registry registry; FakeAdapters adapters; GatewayService gateway;
 static class FakeAdapters extends ModelAdapters {
  int calls;boolean fail;
  FakeAdapters(){super(new ObjectMapper(),"","");}
  @Override String generate(Registry.Provider p,Registry.Model m,Registry.Connection c,String prompt,int max,String purpose){calls++;if(fail&&c.name().equals("Primary"))throw unavailable();return "Synthetic draft";}
 }
 @BeforeEach void setup()throws Exception{
  registry=new Registry(new ObjectMapper(),directory.resolve("registry.json").toString());adapters=new FakeAdapters();gateway=new GatewayService(registry,adapters);
  registry.save("providers","local",new Registry.Provider("Ollama",Registry.ProviderType.LOCAL,true));
  registry.save("models","local-model",new Registry.Model("Local model","local","synthetic",true));
  registry.save("connections","primary",local("Primary",true));registry.save("connections","backup",local("Backup",true));
 }
 Registry.Connection local(String name,boolean approved){return new Registry.Connection(name,"local",Registry.Transport.LOCAL,"http://127.0.0.1:11434/api/chat","",true,approved,"","","");}
 GatewayService.Request request(String classification,String cid){return new GatewayService.Request("NextDeveloper","technical_review",classification,"local-model",cid,"Synthetic input",32);}
 @Test void persistsAndReloadsWithoutSecrets()throws Exception{var restored=new Registry(new ObjectMapper(),directory.resolve("registry.json").toString());assertEquals(registry.snapshot(),restored.snapshot());assertThrows(UnsupportedOperationException.class,()->restored.snapshot().providers().clear());}
 @Test void rejectsArbitraryHostsAndDanglingReferences(){
  assertThrows(ResponseStatusException.class,()->registry.save("connections","evil",new Registry.Connection("Bad","local",Registry.Transport.LOCAL,"http://169.254.169.254/api/chat","",true,true,"","","")));
  assertThrows(ResponseStatusException.class,()->registry.save("models","bad",new Registry.Model("Bad","missing","x",true)));
 }
 @Test void failClosedOnApprovalAndRestrictedData(){registry.save("connections","primary",local("Primary",false));assertThrows(ResponseStatusException.class,()->gateway.generate(request("PUBLIC","primary")));assertThrows(ResponseStatusException.class,()->gateway.generate(request("RESTRICTED","backup")));assertEquals(0,adapters.calls);}
 @Test void confidentialUsesLocalAndNeverExecutesActions(){var result=gateway.generate(request("CONFIDENTIAL","primary"));assertTrue(result.requiresHumanReview());assertFalse(result.verified());assertTrue(result.executedActions().isEmpty());}
 @Test void hybridFallbackReportsActualTargetAndCannotBypassApproval(){
  registry.save("connections","hybrid",new Registry.Connection("Hybrid","local",Registry.Transport.HYBRID,"","",true,true,"primary","backup","local-model"));
  adapters.fail=true;var result=gateway.generate(request("PUBLIC","hybrid"));assertTrue(result.fallbackUsed());assertEquals("backup",result.connectionId());assertEquals(2,adapters.calls);
  registry.save("connections","backup",local("Backup",false));adapters.calls=0;assertThrows(ResponseStatusException.class,()->gateway.generate(request("PUBLIC","hybrid")));assertEquals(0,adapters.calls);
 }
 @Test void rejectsNestedHybridsAndBrokenModelUpdates(){registry.save("connections","hybrid",new Registry.Connection("Hybrid","local",Registry.Transport.HYBRID,"","",true,true,"primary","backup","local-model"));assertThrows(ResponseStatusException.class,()->registry.save("connections","primary",new Registry.Connection("Nested","local",Registry.Transport.HYBRID,"","",true,true,"backup","hybrid","local-model")));}
 @Test void disabledProviderBlocksAllItsModels(){registry.save("providers","local",new Registry.Provider("Ollama",Registry.ProviderType.LOCAL,false));assertFalse((boolean)gateway.test("primary","local-model").get("healthy"));assertEquals(0,adapters.calls);}
 @Test void mixedLocalCloudHybridPreservesActualModelAndConfidentialPolicy(){
  registry.save("providers","cloud",new Registry.Provider("OpenAI",Registry.ProviderType.OPENAI,true));
  registry.save("models","cloud-model",new Registry.Model("Cloud model","cloud","synthetic-cloud",true));
  registry.save("connections","cloud-connection",new Registry.Connection("Cloud","cloud",Registry.Transport.API,"https://api.openai.com/v1/chat/completions","NEXTAI_SECRET_TEST",true,true,"","",""));
  registry.save("connections","mixed",new Registry.Connection("Mixed","local",Registry.Transport.HYBRID,"","",true,true,"primary","cloud-connection","cloud-model"));
  assertThrows(ResponseStatusException.class,()->gateway.generate(request("CONFIDENTIAL","mixed")));assertEquals(0,adapters.calls);
  adapters.fail=true;assertThrows(ResponseStatusException.class,()->gateway.generate(request("INTERNAL","mixed")));assertEquals(1,adapters.calls); // Local primary failed; unconfigured shield blocked cloud fallback.
 }

 @Test void onlyOperatorAllowlistedLocalServicesCanUseOpenAiFormat()throws Exception{
  var configured=new Registry(new ObjectMapper(),directory.resolve("allowlist.json").toString(),"http://hcc-llama-cpp:8080/v1/chat/completions");
  configured.save("providers","local",new Registry.Provider("Local",Registry.ProviderType.LOCAL,true));
  var connection=new Registry.Connection("Llama","local",Registry.Transport.LOCAL,"http://hcc-llama-cpp:8080/v1/chat/completions","",true,true,"","","");
  assertThrows(ResponseStatusException.class,()->registry.save("connections","llama",connection));
  configured.save("connections","llama",connection);assertEquals(connection,configured.snapshot().connections().get("llama"));
 }

 @Test void geminiVersionDotsAreValidButPathSegmentsAreNot(){
  registry.save("providers","gemini",new Registry.Provider("Gemini",Registry.ProviderType.GEMINI,true));
  registry.save("models","gemini-flash",new Registry.Model("Gemini","gemini","gemini-3.5-flash-lite",false));
  assertThrows(ResponseStatusException.class,()->registry.save("models","bad-gemini",new Registry.Model("Bad","gemini","models/../secret",true)));
 }

 @Test void seedsDefaultCatalogWhenEnabledOnMissingFile()throws Exception{
  var seededPath=directory.resolve("seeded-registry.json");
  var seeded=new Registry(new ObjectMapper(),seededPath.toString(),"",true);
  assertTrue(Files.exists(seededPath));
  assertTrue(seeded.snapshot().providers().containsKey("ollama"));
  assertFalse(seeded.snapshot().connections().get("ollama-local").enabled());
  assertEquals(8,seeded.snapshot().connections().size());
  assertFalse(seeded.snapshot().connections().get("openai-api").enabled());
 }

 @Test void seededApisOnlyAppearConfiguredWithTheirKeyAndKeepOperatorChanges()throws Exception{
  var path=directory.resolve("managed.json");
  var allow="http://hcc-ollama:11434/api/chat";
  var seeded=new Registry(new ObjectMapper(),path.toString(),allow,true,
    name -> name.equals("NEXTAI_SECRET_GEMINI") ? "synthetic-not-used" : null);
  assertTrue(seeded.snapshot().connections().get("gemini-api").enabled());
  assertFalse(seeded.snapshot().connections().get("openai-api").enabled());
  assertTrue(seeded.snapshot().connections().get("ollama-local").enabled());
  assertFalse(seeded.snapshot().connections().get("gemini-cli").enabled());
  var restart=new Registry(new ObjectMapper(),path.toString(),"",true,name -> null);
  assertFalse(restart.snapshot().connections().get("gemini-api").enabled());
  var old=restart.snapshot().connections().get("gemini-api");
  restart.save("connections","gemini-api",new Registry.Connection("Operator-disabled Gemini",old.providerId(),
   old.type(),old.endpoint(),old.secretRef(),false,false,"","",""));
  var changedRestart=new Registry(new ObjectMapper(),path.toString(),"",true,name -> "synthetic-not-used");
  assertFalse(changedRestart.snapshot().connections().get("gemini-api").enabled());
 }
}
