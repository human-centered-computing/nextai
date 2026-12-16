package org.hcc.nextai;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DesktopCliBridgeValidatorTest {
 @Test void acceptsOnlyTheDedicatedExecuteEndpointWithABridgeToken(){
  for(var url: java.util.List.of("http://localhost:8217/v1/execute","http://127.0.0.1:8217/v1/execute",
      "http://[::1]:8217/v1/execute","http://host.docker.internal:8217/v1/execute"))
   assertTrue(DesktopCliBridgeValidator.isDesktopCliConfigured(url,true),url);
  for(var url: java.util.List.of("https://localhost:8217/v1/execute","http://localhost/v1/execute",
      "http://localhost:8217/release","http://localhost:8217/path/v1/execute","http://localhost:8217/v1/execute?",
      "http://localhost:8217/v1/execute#x","http://user@localhost:8217/v1/execute",
      "http://example.invalid:8217/v1/execute","http://localhost:70000/v1/execute"))
   assertFalse(DesktopCliBridgeValidator.isDesktopCliConfigured(url,true),url);
  assertFalse(DesktopCliBridgeValidator.isDesktopCliConfigured("http://localhost:8217/v1/execute",false));
 }
}
