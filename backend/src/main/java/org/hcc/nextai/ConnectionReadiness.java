package org.hcc.nextai;

import java.util.*;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
class ConnectionReadiness {
 record Entry(String name,String type,String state,List<String> missing) {}
 private final Registry registry;
 private final NextShieldClient shield;
 private final Function<String,String> environment;
 private final String codex,gemini;
 @org.springframework.beans.factory.annotation.Autowired
 ConnectionReadiness(Registry registry,NextShieldClient shield,@Value("${nextai.workers.codex:}")String codex,
                     @Value("${nextai.workers.gemini:}")String gemini) {
  this(registry,shield,codex,gemini,System::getenv);
 }
 ConnectionReadiness(Registry registry,NextShieldClient shield,String codex,String gemini,Function<String,String> environment){
  this.registry=registry;this.shield=shield;this.codex=codex;this.gemini=gemini;this.environment=environment;
 }
 List<Entry> list(){
  var state=registry.snapshot();
  var rows=new ArrayList<Entry>();
  var privacy=shield.configured();
  for(var kv:new TreeMap<>(state.connections()).entrySet()){
   var c=kv.getValue();if(c.type()==Registry.Transport.LOCAL||c.type()==Registry.Transport.HYBRID)continue;
   var missing=new ArrayList<String>();
   if(c.type()==Registry.Transport.API){
    if(c.secretRef().isBlank()||!present(environment.apply(c.secretRef())))missing.add("API_KEY");
   }else{
    String url=c.type()==Registry.Transport.CODEX_CLI?codex:gemini;
    if(c.secretRef().isBlank()||!DesktopCliBridgeValidator.isDesktopCliConfigured(url,present(environment.apply(c.secretRef()))))missing.add("DESKTOP_BRIDGE");
   }
   if(!privacy)missing.add("NEXTSHIELD_SERVICE");
   if(!c.approved())missing.add("APPROVAL");
   if(!c.enabled()&&missing.isEmpty())missing.add("ENABLE");
   rows.add(new Entry(c.name(),c.type().name(),missing.isEmpty()?"NEEDS_SYNTHETIC_TEST":"BLOCKED",List.copyOf(missing)));
  }
  return List.copyOf(rows);
 }
 private static boolean present(String value){return value!=null&&!value.isBlank();}
}
