package org.hcc.nextai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class AdapterTests {
 HttpServer server;String endpoint;final AtomicReference<String> response=new AtomicReference<>();final AtomicReference<String> body=new AtomicReference<>();final AtomicReference<String> auth=new AtomicReference<>();
 @BeforeEach void start()throws Exception{server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.createContext("/",e->{body.set(new String(e.getRequestBody().readAllBytes()));auth.set(e.getRequestHeaders().getFirst("Authorization"));byte[] bytes=response.get().getBytes();e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);e.close();});server.start();endpoint="http://127.0.0.1:"+server.getAddress().getPort();}
 @AfterEach void stop(){server.stop(0);}
 ModelAdapters adapter(){return new ModelAdapters(new ObjectMapper(),endpoint+"/generate",endpoint+"/generate"){@Override String secret(Registry.Connection c){return "synthetic-secret";}};}
 String call(Registry.ProviderType type,Registry.Transport transport){return adapter().generate(new Registry.Provider("Synthetic",type,true),new Registry.Model("Model","p","synthetic",true),new Registry.Connection("Connection","p",transport,endpoint,"NEXTAI_SECRET_TEST",true,true,"","",""),"Synthetic input",32);}
 @Test void normalizesAllApiResponsesWithoutTools(){
  response.set("{\"choices\":[{\"message\":{\"content\":\"OpenAI draft\"}}]}");assertEquals("OpenAI draft",call(Registry.ProviderType.OPENAI,Registry.Transport.API));assertEquals("Bearer synthetic-secret",auth.get());assertTrue(body.get().contains("max_completion_tokens"));assertFalse(body.get().contains("tools"));
  response.set("{\"content\":[{\"text\":\"Claude draft\"}]}");assertEquals("Claude draft",call(Registry.ProviderType.ANTHROPIC,Registry.Transport.API));
  response.set("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Gemini draft\"}]}}]}");assertEquals("Gemini draft",call(Registry.ProviderType.GEMINI,Registry.Transport.API));assertTrue(body.get().contains("generationConfig"));
  response.set("{\"message\":{\"content\":\"Local draft\"}}");assertEquals("Local draft",call(Registry.ProviderType.LOCAL,Registry.Transport.LOCAL));assertNull(auth.get());
 }
 @Test void cliWorkersReceiveFixedProtocolAndNoToolPermission(){response.set("{\"text\":\"CLI draft\"}");for(var transport:new Registry.Transport[]{Registry.Transport.CODEX_CLI,Registry.Transport.GEMINI_CLI}){assertEquals("CLI draft",call(Registry.ProviderType.OPENAI,transport));assertTrue(body.get().contains("nextai.cli.v1"));assertTrue(body.get().contains("\"toolsAllowed\":false"));}}
 @Test void rejectsEmptyAndOversizeResponses(){response.set("{}");assertThrows(org.springframework.web.server.ResponseStatusException.class,()->call(Registry.ProviderType.LOCAL,Registry.Transport.LOCAL));response.set("x".repeat(262145));assertThrows(org.springframework.web.server.ResponseStatusException.class,()->call(Registry.ProviderType.LOCAL,Registry.Transport.LOCAL));}
 @Test void localOpenAiFormatDoesNotSendACloudKey(){
  response.set("{\"choices\":[{\"message\":{\"content\":\"Local compatible draft\"}}]}");
  var result=adapter().generate(new Registry.Provider("Local",Registry.ProviderType.LOCAL,true),new Registry.Model("Qwen","p","synthetic",true),new Registry.Connection("Llama","p",Registry.Transport.LOCAL,endpoint+"/v1/chat/completions","",true,true,"","",""),"Synthetic input",32);
  assertEquals("Local compatible draft",result);assertNull(auth.get());assertTrue(body.get().contains("max_tokens"));assertTrue(body.get().contains("enable_thinking"));
 }

 @Test void existingSubscriptionBridgeIsOnlyUsedForDefaultModelAndPreservesRole(){
  response.set("{\"output\":\"Subscription draft\"}");
  var adapter=new ModelAdapters(new ObjectMapper(),endpoint+"/v1/execute",endpoint+"/v1/execute"){@Override String secret(Registry.Connection c){return "synthetic-secret";}};
  var provider=new Registry.Provider("OpenAI",Registry.ProviderType.OPENAI,true);var connection=new Registry.Connection("Codex","p",Registry.Transport.CODEX_CLI,"","NEXTAI_SECRET_HOST_CLI",true,true,"","","");
  assertEquals("Subscription draft",adapter.generate(provider,new Registry.Model("Subscription","p","default",true),connection,"Synthetic input",32,"developer_assist"));
  assertTrue(body.get().contains("\"role\":\"DEVELOPER\""));assertTrue(body.get().contains("\"providerId\":\"codex-cli\""));
  assertThrows(org.springframework.web.server.ResponseStatusException.class,()->adapter.generate(provider,new Registry.Model("Wrong model","p","unselected-model",true),connection,"Synthetic input",32));
 }

 @Test void ollamaQwenThinkingIsDisabledWithoutChangingOtherOllamaModels(){
  response.set("{\"message\":{\"content\":\"Ollama draft\"}}");
  var provider=new Registry.Provider("Ollama",Registry.ProviderType.LOCAL,true);var connection=new Registry.Connection("Ollama","p",Registry.Transport.LOCAL,endpoint+"/api/chat","",true,true,"","","");
  assertEquals("Ollama draft",adapter().generate(provider,new Registry.Model("Qwen","p","qwen3-nextai:8b",true),connection,"Synthetic",32));assertTrue(body.get().contains("\"think\":false"));assertNull(auth.get());
  adapter().generate(provider,new Registry.Model("Other","p","synthetic",true),connection,"Synthetic",32);assertFalse(body.get().contains("think"));
 }

}
