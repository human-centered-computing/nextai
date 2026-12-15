package org.hcc.nextai;
import java.nio.file.*;
import java.util.*;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
class PrivacyPolicyTests {
 @TempDir Path dir;ObjectMapper json=new ObjectMapper();WorkspaceStore store;Registry registry;int calls;String outgoing;
 class Shield extends NextShieldClient {boolean fail;int cleared;Shield(){super(json,"","");} @Override Session mask(String prompt){if(fail)throw unavailable();return new Session("id","key",prompt.replace("ada@example.invalid","[NS_PII_ABCDEF123456_0001]"));} @Override String restore(Session s,String text){return text.replace("[NS_PII_ABCDEF123456_0001]","ada@example.invalid");}@Override void clear(Session s){cleared++;}}
 @BeforeEach void setup()throws Exception{
  store=new WorkspaceStore(json,dir.resolve("registry.json").toString());registry=new Registry(json,dir.resolve("registry.json").toString());
  registry.save("providers","local",new Registry.Provider("Local",Registry.ProviderType.LOCAL,true));registry.save("models","local",new Registry.Model("Local","local","synthetic",true));registry.save("connections","local",new Registry.Connection("Local","local",Registry.Transport.LOCAL,"http://127.0.0.1:11434/api/chat","",true,true,"","",""));
  registry.save("providers","cloud",new Registry.Provider("Cloud",Registry.ProviderType.OPENAI,true));registry.save("models","cloud",new Registry.Model("Cloud","cloud","synthetic",true));registry.save("connections","cloud",new Registry.Connection("Cloud","cloud",Registry.Transport.API,"https://api.openai.com/v1/chat/completions","NEXTAI_SECRET_TEST",true,true,"","",""));
 }
 GatewayService gateway(Shield shield){return new GatewayService(registry,new ModelAdapters(json,"",""){@Override String generate(Registry.Provider p,Registry.Model m,Registry.Connection c,String prompt,int limit,String purpose){calls++;outgoing=prompt;return prompt;}},store,shield);}
 GatewayService.Request request(String target,String classification){return new GatewayService.Request("NextAI","Contact ada@example.invalid",classification,target,target,"Email ada@example.invalid",32);}
 @Test void cloudAlwaysMasksWholePromptAndRestoresEvenWhenLocalOptionIsOff(){var shield=new Shield();var result=gateway(shield).generate(request("cloud","INTERNAL"));assertFalse(outgoing.contains("ada@example.invalid"));assertTrue(result.text().contains("ada@example.invalid"));assertEquals(1,shield.cleared);assertEquals(1,calls);}
 @Test void localOptionControlsMaskingAndMissingShieldNeverBypassesIt(){var shield=new Shield();gateway(shield).generate(request("local","CONFIDENTIAL"));assertTrue(outgoing.contains("ada@example.invalid"));store.saveSettings(new WorkspaceStore.Settings(true,true,16000,8192,true));gateway(shield).generate(request("local","CONFIDENTIAL"));assertFalse(outgoing.contains("ada@example.invalid"));assertEquals(1,shield.cleared);int before=calls;assertThrows(ResponseStatusException.class,()->gateway(null).generate(request("local","CONFIDENTIAL")));assertEquals(before,calls);}
 @Test void shieldFailureAndClassificationPreventAnyCloudCall(){var shield=new Shield();shield.fail=true;assertThrows(ResponseStatusException.class,()->gateway(shield).generate(request("cloud","PUBLIC")));assertThrows(ResponseStatusException.class,()->gateway(shield).generate(request("cloud","CONFIDENTIAL")));assertThrows(ResponseStatusException.class,()->gateway(shield).generate(request("cloud","RESTRICTED")));assertEquals(0,calls);}
 @Test void oldSettingsFilesDefaultToLocalMaskingOffAndNewSettingsPersist()throws Exception{Files.writeString(dir.resolve("workspace-registry.json"),"{\"agents\":{},\"settings\":{\"generationEnabled\":true,\"externalEnabled\":true,\"maxInputCharacters\":16000,\"maxOutputTokens\":8192},\"usage\":"+json.writeValueAsString(WorkspaceStore.Usage.empty())+"}");var migrated=new WorkspaceStore(json,dir.resolve("registry.json").toString());assertFalse(migrated.snapshot().settings().localMaskingEnabled());migrated.saveSettings(new WorkspaceStore.Settings(true,false,1000,100,true));assertTrue(new WorkspaceStore(json,dir.resolve("registry.json").toString()).snapshot().settings().localMaskingEnabled());}
 @Test void legacyAssistRespectsPauseExternalAndSizeSettings(){var access=new Access("a5bbb209-9809-5982-b8a2-293ab3fd986b");var api=new AssistApi(access,json,true,"https://api.openai.com/v1/chat/completions","synthetic","",new Shield(),store);var jwt=org.springframework.security.oauth2.jwt.Jwt.withTokenValue("synthetic").header("alg","none").claim("sub","test").claim("institution_id","a5bbb209-9809-5982-b8a2-293ab3fd986b").claim("realm_access",Map.of("roles",List.of("nextai.create"))).build();
  for(var settings:List.of(new WorkspaceStore.Settings(false,true,16000,8192),new WorkspaceStore.Settings(true,false,16000,8192),new WorkspaceStore.Settings(true,true,1,8192))){store.saveSettings(settings);assertThrows(ResponseStatusException.class,()->api.suggest(jwt,new AssistApi.Task("Synthetic input text","en")));}assertEquals(0,calls);
 }
 @Test void oldSettingsClientsCannotSilentlyDisableLocalMasking(){
  var access=new Access("a5bbb209-9809-5982-b8a2-293ab3fd986b");var api=new WorkspaceApi(access,registry,store,null);
  var jwt=org.springframework.security.oauth2.jwt.Jwt.withTokenValue("synthetic").header("alg","none").claim("sub","test").claim("institution_id","a5bbb209-9809-5982-b8a2-293ab3fd986b").claim("realm_access",Map.of("roles",List.of("nextai.manage"))).build();
  store.saveSettings(new WorkspaceStore.Settings(true,true,16000,8192,true));
  api.saveSettings(jwt,new WorkspaceApi.SettingsUpdate(true,true,1000,100,null));assertTrue(store.snapshot().settings().localMaskingEnabled());
  api.saveSettings(jwt,new WorkspaceApi.SettingsUpdate(true,true,1000,100,false));assertFalse(store.snapshot().settings().localMaskingEnabled());
 }

 @Test void textOnlyRouteDelegatesMaskingToShieldAndDoesNotSendOnShieldFailure() throws Exception {
  var file=dir.resolve("answer-routes.json");
  Files.writeString(file,"""
      {"cloud-text":{"name":"Synthetic external route","modelId":"cloud","connectionId":"cloud"}}
      """);
  var shield=new Shield();
  var routes=new ConsumerRoutes(registry,gateway(shield),json,file.toString());
  assertTrue(routes.answer("cloud-text","Write to ada@example.invalid").text().contains("Write to ada@example.invalid"));
  assertEquals(1,calls);
  assertFalse(outgoing.contains("ada@example.invalid"));
  assertTrue(outgoing.contains("[NS_PII_ABCDEF123456_0001]"));
  assertEquals(1,shield.cleared);
  shield.fail=true;
  assertThrows(ResponseStatusException.class,()->routes.answer("cloud-text","Write to ada@example.invalid"));
  assertEquals(1,calls);
 }
}
