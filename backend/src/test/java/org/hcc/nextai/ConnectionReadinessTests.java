package org.hcc.nextai;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

class ConnectionReadinessTests{
 @TempDir Path path;
 @Test void listsOnlyMissingPrerequisitesAndNeverDisclosesSecrets()throws Exception{
  var json=new ObjectMapper();
  var registry=new Registry(json,path.resolve("registry.json").toString(),"",true);
  var shield=new NextShieldClient(json,"http://hcc-nextshield-api:8188","");
  var missing=new ConnectionReadiness(registry,shield,"","",name->null).list();
  assertTrue(missing.stream().filter(e->e.type().equals("API")).allMatch(e->e.missing().contains("API_KEY")));
  assertTrue(missing.stream().filter(e->e.type().endsWith("_CLI")).allMatch(e->e.missing().contains("DESKTOP_BRIDGE")));
  assertTrue(missing.stream().allMatch(e->e.missing().contains("NEXTSHIELD_SERVICE")));
  var provided=new ConnectionReadiness(registry,shield,"","",name->"secret-do-not-disclose").list();
  assertFalse(json.writeValueAsString(provided).contains("secret-do-not-disclose"));
  assertTrue(provided.stream().allMatch(e->e.state().equals("BLOCKED")));
 }
}
