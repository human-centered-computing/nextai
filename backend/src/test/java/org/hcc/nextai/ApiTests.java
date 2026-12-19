package org.hcc.nextai;
import java.util.*;
import java.time.Instant;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.security.interfaces.RSAPrivateKey;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import tools.jackson.databind.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.context.annotation.*;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.http.MediaType;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test") @Import(ApiTests.Tokens.class)
class ApiTests {
 static final String INSTITUTION="a5bbb209-9809-5982-b8a2-293ab3fd986b",ISSUER="https://identity.example.invalid/realms/test";
 static final RSAKey KEY=key();
 static RSAKey key(){try{var generator=KeyPairGenerator.getInstance("RSA");generator.initialize(2048);var pair=generator.generateKeyPair();return new RSAKey.Builder((RSAPublicKey)pair.getPublic()).privateKey((RSAPrivateKey)pair.getPrivate()).keyID("synthetic-key").build();}catch(Exception e){throw new IllegalStateException(e);}}
 @TestConfiguration static class Tokens {@Bean JwtDecoder jwtDecoder() throws Exception{var decoder=NimbusJwtDecoder.withPublicKey(KEY.toRSAPublicKey()).build();decoder.setJwtValidator(SecurityConfiguration.validators(ISSUER,"nextai-api"));return decoder;}}
 @Autowired MockMvc mvc;@Autowired ObjectMapper json;
 String token(String client,String scope,String...roles){var encoder=new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(KEY)));var claims=JwtClaimsSet.builder().issuer(ISSUER).subject("00112233-4455-6677-8899-aabbccddeeff").audience(List.of("nextai-api")).issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600)).claim("azp",client).claim("institution_id",scope).claim("realm_access",Map.of("roles",List.of(roles))).build();return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(),claims)).getTokenValue();}
 static com.sun.net.httpserver.HttpServer server;static final java.util.concurrent.atomic.AtomicInteger calls=new java.util.concurrent.atomic.AtomicInteger();static final java.util.concurrent.atomic.AtomicInteger code=new java.util.concurrent.atomic.AtomicInteger(200);
 @DynamicPropertySource static void provider(DynamicPropertyRegistry properties)throws Exception{server=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);server.createContext("/chat",exchange->{calls.incrementAndGet();byte[] body="{\"choices\":[{\"message\":{\"content\":\"Synthetic draft requiring human review.\"}}]}".getBytes(java.nio.charset.StandardCharsets.UTF_8);exchange.sendResponseHeaders(code.get(),body.length);exchange.getResponseBody().write(body);exchange.close();});server.createContext("/v1/chat/completions",exchange->{calls.incrementAndGet();byte[] body="{\"choices\":[{\"message\":{\"content\":\"Synthetic agent draft\"}}]}".getBytes(java.nio.charset.StandardCharsets.UTF_8);exchange.sendResponseHeaders(200,body.length);exchange.getResponseBody().write(body);exchange.close();});
 server.createContext("/api/v1/mask",exchange->{byte[] body="{\"masked_text\":\"Synthetic [NS_PII_ABCDEF123456_0001] masked prompt\",\"session_id\":\"synthetic-session-identifier-1234\",\"restore_key\":\"synthetic-restore-capability-key-long-enough-123456\",\"review_required\":true}".getBytes(java.nio.charset.StandardCharsets.UTF_8);exchange.sendResponseHeaders(200,body.length);exchange.getResponseBody().write(body);exchange.close();});
 server.createContext("/api/v1/restore",exchange->{byte[] body="{\"text\":\"Synthetic draft requiring human review.\",\"unresolved_tokens\":[]}".getBytes(java.nio.charset.StandardCharsets.UTF_8);exchange.sendResponseHeaders(200,body.length);exchange.getResponseBody().write(body);exchange.close();});
 server.createContext("/api/v1/sessions",exchange->{byte[] body="{}".getBytes(java.nio.charset.StandardCharsets.UTF_8);exchange.sendResponseHeaders(200,body.length);exchange.getResponseBody().write(body);exchange.close();});
 server.start();
 var routes=java.nio.file.Files.createTempFile("nextai-test-routes-",".json");java.nio.file.Files.writeString(routes,"{\"test-local\":{\"name\":\"Test local\",\"modelId\":\"agent-model\",\"connectionId\":\"agent-local\"}}");routes.toFile().deleteOnExit();
 properties.add("nextai.routes.path",routes::toString);properties.add("nextai.local.endpoints",()->"http://127.0.0.1:"+server.getAddress().getPort()+"/v1/chat/completions");
 properties.add("nextai.shield.url",()->"http://127.0.0.1:"+server.getAddress().getPort());
 properties.add("nextai.shield.token",()->"synthetic-service-secret-for-nextshield-tests-123456789");
 properties.add("nextai.provider.approved",()->"true");properties.add("nextai.provider.model",()->"synthetic-model");properties.add("nextai.provider.endpoint",()->"http://127.0.0.1:"+server.getAddress().getPort()+"/chat");}
 @AfterAll static void stop(){server.stop(0);}@BeforeEach void reset(){calls.set(0);code.set(200);}
 @Test void agentRequestsMayTightenButNeverLowerClassification(){
  assertEquals("CONFIDENTIAL",WorkspaceApi.stricter("PUBLIC","CONFIDENTIAL"));
  assertEquals("CONFIDENTIAL",WorkspaceApi.stricter("CONFIDENTIAL","PUBLIC"));
  assertEquals("RESTRICTED",WorkspaceApi.stricter("RESTRICTED","CONFIDENTIAL"));
  assertEquals("PUBLIC",WorkspaceApi.stricter("PUBLIC",null));
 }
 @Autowired Access access;
 @Test void everyDraftRequiresHumanReviewAndExecutesNoActions()throws Exception{mvc.perform(post("/api/nextai/voice/suggest").header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.create")).contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Synthetic untrusted case text.\",\"language\":\"en\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.requiresHumanReview").value(true)).andExpect(jsonPath("$.verified").value(false)).andExpect(jsonPath("$.executedActions.length()").value(0));assertEquals(1,calls.get());}
 @Test void missingScopeOrPermissionAndProviderFailureAreNotBypassed()throws Exception{for(String denied:List.of(token("nextlife-web",INSTITUTION),token("nextlife-web",UUID.randomUUID().toString(),"nextai.create")))mvc.perform(post("/api/nextai/voice/suggest").header("Authorization","Bearer "+denied).contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Synthetic private case.\",\"language\":\"en\"}")).andExpect(status().isForbidden());assertEquals(0,calls.get());code.set(503);mvc.perform(post("/api/nextai/voice/suggest").header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.create")).contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Synthetic private case.\",\"language\":\"en\"}")).andExpect(status().isServiceUnavailable());}
 @Test void unapprovedProviderCannotReceiveData(){var api=new AssistApi(access,json,false,"http://127.0.0.1:"+server.getAddress().getPort()+"/chat","synthetic","");var jwt=Jwt.withTokenValue("synthetic").header("alg","RS256").subject("synthetic-actor").claim("institution_id",INSTITUTION).claim("realm_access",Map.of("roles",List.of("nextai.create"))).build();assertThrows(org.springframework.web.server.ResponseStatusException.class,()->api.suggest(jwt,new AssistApi.Task("Synthetic case content.","en")));assertThrows(org.springframework.web.server.ResponseStatusException.class,()->api.assist(jwt,new AssistApi.SharedAssistRequest("NextDeveloper","technical_review","INTERNAL","Synthetic case content.","en")));assertEquals(0,calls.get());}
 @Test void sharedProviderRegistryAndAssistPreserveHumanReviewAcrossModules()throws Exception{mvc.perform(get("/api/nextai/providers").header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.view"))).andExpect(status().isOk()).andExpect(jsonPath("$.mode").value("ASSIST")).andExpect(jsonPath("$.requiresHumanReview").value(true)).andExpect(jsonPath("$.supportedModules.length()").value(5));mvc.perform(post("/api/nextai/assist").header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.create")).contentType(MediaType.APPLICATION_JSON).content("{\"module\":\"NextDeveloper\",\"purpose\":\"technical_review\",\"dataClassification\":\"INTERNAL\",\"text\":\"Synthetic factory review input.\",\"language\":\"en\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.module").value("NextDeveloper")).andExpect(jsonPath("$.requiresHumanReview").value(true)).andExpect(jsonPath("$.verified").value(false)).andExpect(jsonPath("$.executedActions.length()").value(0));assertEquals(1,calls.get());}
 @Test void registryManagementRequiresScopedManagementRoleAndValidReferences()throws Exception{
  String payload="{\"name\":\"Synthetic local\",\"type\":\"LOCAL\",\"enabled\":true}";
  mvc.perform(put("/api/nextai/providers/synthetic-local").header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.view")).contentType(MediaType.APPLICATION_JSON).content(payload)).andExpect(status().isForbidden());
  mvc.perform(put("/api/nextai/providers/synthetic-local").header("Authorization","Bearer "+token("nextlife-web",UUID.randomUUID().toString(),"nextai.manage")).contentType(MediaType.APPLICATION_JSON).content(payload)).andExpect(status().isForbidden());
  mvc.perform(put("/api/nextai/providers/synthetic-local").header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.manage")).contentType(MediaType.APPLICATION_JSON).content(payload)).andExpect(status().isOk());
  mvc.perform(get("/api/nextai/registry/providers").header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.view"))).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.synthetic-local.type").value("LOCAL"));
  mvc.perform(put("/api/nextai/models/unknown-provider").header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.manage")).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Model\",\"providerId\":\"missing\",\"remoteId\":\"synthetic\",\"enabled\":true}")).andExpect(status().isBadRequest());
  mvc.perform(post("/api/nextai/connections/missing/test").header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.view")).contentType(MediaType.APPLICATION_JSON).content("{\"modelId\":\"missing\"}")).andExpect(status().isForbidden());
 }
 @Test void gatewayAndLegacyClassificationsFailClosedBeforeTransport()throws Exception{
  mvc.perform(post("/api/nextai/gateway/v1/generate").header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.create")).contentType(MediaType.APPLICATION_JSON).content("{\"module\":\"NextDeveloper\",\"purpose\":\"technical_review\",\"dataClassification\":\"RESTRICTED\",\"modelId\":\"missing\",\"connectionId\":\"missing\",\"text\":\"Synthetic input\",\"maxOutputTokens\":32}")).andExpect(status().isBadRequest());
  mvc.perform(post("/api/nextai/assist").header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.create")).contentType(MediaType.APPLICATION_JSON).content("{\"module\":\"NextDeveloper\",\"purpose\":\"technical_review\",\"dataClassification\":\"CONFIDENTIAL\",\"text\":\"Synthetic confidential input\",\"language\":\"en\"}")).andExpect(status().isBadRequest());
  assertEquals(0,calls.get());
 }

 @Autowired Registry registry;@Autowired WorkspaceStore workspace;
 @Test void workspaceReadsAndWritesRequireInstitutionAndRoles()throws Exception{
  for(String path:List.of("dashboard","usage","settings")){
   mvc.perform(get("/api/nextai/"+path)).andExpect(status().isUnauthorized());
   mvc.perform(get("/api/nextai/"+path).header("Authorization","Bearer "+token("nextlife-web",INSTITUTION))).andExpect(status().isForbidden());
   mvc.perform(get("/api/nextai/"+path).header("Authorization","Bearer "+token("nextlife-web",UUID.randomUUID().toString(),"nextai.view"))).andExpect(status().isForbidden());
   mvc.perform(get("/api/nextai/"+path).header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.view"))).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"));
  }
  mvc.perform(get("/api/nextai/agents").header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.view"))).andExpect(status().isForbidden());
  mvc.perform(get("/api/nextai/agents").header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.manage"))).andExpect(status().isOk());
  mvc.perform(get("/api/nextai/agents/available").header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.view"))).andExpect(status().isForbidden());
  String settings="{\"generationEnabled\":true,\"externalEnabled\":true,\"maxInputCharacters\":16000,\"maxOutputTokens\":8192}";
  mvc.perform(put("/api/nextai/settings").header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.view")).contentType(MediaType.APPLICATION_JSON).content(settings)).andExpect(status().isForbidden());
  mvc.perform(put("/api/nextai/settings").header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.manage")).contentType(MediaType.APPLICATION_JSON).content(settings)).andExpect(status().isOk());
  mvc.perform(put("/api/nextai/settings").header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.manage")).contentType(MediaType.APPLICATION_JSON).content(settings.replace("16000","16001"))).andExpect(status().isBadRequest());
 }
 @Test void savedAgentResolvesRouteOnServerAndRechecksCurrentApproval()throws Exception{
  registry.save("providers","agent-provider",new Registry.Provider("Local",Registry.ProviderType.LOCAL,true));
  registry.save("models","agent-model",new Registry.Model("Local","agent-provider","synthetic",true));
  var connection=new Registry.Connection("Local","agent-provider",Registry.Transport.LOCAL,"http://127.0.0.1:"+server.getAddress().getPort()+"/v1/chat/completions","",true,true,"","","");registry.save("connections","agent-local",connection);
  String manager=token("nextlife-web",INSTITUTION,"nextai.manage"),creator=token("nextlife-web",INSTITUTION,"nextai.create");
  String agent="{\"allowedSubjects\":[\"00112233-4455-6677-8899-aabbccddeeff\"],\"name\":\"Analyst\",\"instructions\":\"Explain uncertainty\",\"routeId\":\"test-local\",\"dataClassification\":\"PUBLIC\",\"maxOutputTokens\":32,\"enabled\":true}";
  mvc.perform(put("/api/nextai/agents/analyst").header("Authorization","Bearer "+creator).contentType(MediaType.APPLICATION_JSON).content(agent)).andExpect(status().isForbidden());
  mvc.perform(put("/api/nextai/agents/analyst").header("Authorization","Bearer "+manager).contentType(MediaType.APPLICATION_JSON).content(agent.replace("test-local","missing"))).andExpect(status().isBadRequest());
  mvc.perform(put("/api/nextai/agents/analyst").header("Authorization","Bearer "+manager).contentType(MediaType.APPLICATION_JSON).content(agent)).andExpect(status().isOk());
  mvc.perform(post("/api/nextai/agents/analyst/generate").header("Authorization","Bearer "+manager).contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Synthetic input\"}")).andExpect(status().isForbidden());
  mvc.perform(post("/api/nextai/agents/analyst/generate").header("Authorization","Bearer "+creator).contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Synthetic input\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.requiresHumanReview").value(true)).andExpect(jsonPath("$.modelId").value("agent-model")).andExpect(jsonPath("$.executedActions.length()").value(0));assertEquals(1,calls.get());
  registry.save("providers","agent-cloud",new Registry.Provider("Cloud",Registry.ProviderType.OPENAI,true));
  registry.save("models","agent-model",new Registry.Model("Cloud","agent-cloud","synthetic",true));
  registry.save("connections","agent-local",new Registry.Connection("Cloud","agent-cloud",Registry.Transport.API,"https://api.openai.com/v1/chat/completions","",true,true,"","",""));
  mvc.perform(post("/api/nextai/agents/analyst/generate").header("Authorization","Bearer "+creator).contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Synthetic confidential input\",\"dataClassification\":\"CONFIDENTIAL\"}")).andExpect(status().isBadRequest());assertEquals(1,calls.get());
  mvc.perform(post("/api/nextai/agents/analyst/generate").header("Authorization","Bearer "+creator).contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Synthetic restricted input\",\"dataClassification\":\"RESTRICTED\"}")).andExpect(status().isBadRequest());assertEquals(1,calls.get());
  registry.save("models","agent-model",new Registry.Model("Local","agent-provider","synthetic",true));
  registry.save("connections","agent-local",new Registry.Connection(connection.name(),connection.providerId(),connection.type(),connection.endpoint(),"",true,false,"","",""));
  mvc.perform(post("/api/nextai/agents/analyst/generate").header("Authorization","Bearer "+creator).contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Synthetic input\"}")).andExpect(status().isServiceUnavailable());assertEquals(1,calls.get());
  mvc.perform(put("/api/nextai/agents/analyst").header("Authorization","Bearer "+manager).contentType(MediaType.APPLICATION_JSON).content(agent.replace("\"enabled\":true","\"enabled\":false"))).andExpect(status().isOk());
  mvc.perform(post("/api/nextai/agents/analyst/generate").header("Authorization","Bearer "+creator).contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Synthetic input\"}")).andExpect(status().isNotFound());assertEquals(1,calls.get());
 }

 @Test void localInventoryAndReadinessAreReadOnlyAndInstitutionScoped() throws Exception {
  for(String suffix:List.of("","/connections")){
   String uri="/api/nextai/discovery"+suffix;
   mvc.perform(get(uri)).andExpect(status().isUnauthorized());
   mvc.perform(get(uri).header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.create")))
    .andExpect(status().isForbidden());
   mvc.perform(get(uri).header("Authorization","Bearer "+token("nextlife-web",UUID.randomUUID().toString(),"nextai.view")))
    .andExpect(status().isForbidden());
   mvc.perform(get(uri).header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.view")))
    .andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"));
  }
  mvc.perform(get("/api/nextai/discovery").header("Authorization","Bearer "+token("nextlife-web",INSTITUTION,"nextai.view")))
   .andExpect(status().isOk()).andExpect(jsonPath("$.configuredTargets").value(0));
  assertEquals(0,calls.get());
 }
}
