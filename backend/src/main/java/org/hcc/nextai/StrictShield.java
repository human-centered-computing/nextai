package org.hcc.nextai;

import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Separate private mTLS transport. It cannot fall back to a synthetic or external shield. */
@Component
class StrictShield {
 private final JavaShieldTransport transport;
 private boolean ready=false;
 private long expiresAt;
 @org.springframework.beans.factory.annotation.Autowired
 StrictShield(@Value("${NEXTAI_JAVA_SHIELD_URL:}") String endpoint,
              @Value("${NEXTAI_JAVA_SHIELD_CLIENT:}") String clientStore,
              @Value("${NEXTAI_JAVA_SHIELD_TRUST:}") String trustStore,
              @Value("${NEXTAI_JAVA_SHIELD_PASSWORD_FILE:}") String password){
  this(load(endpoint,clientStore,trustStore,password));
 }
 StrictShield(JavaShieldTransport transport){this.transport=transport;}
 private static JavaShieldTransport load(String base,String client,String trust,String password){
  if(base.isBlank()||client.isBlank()||trust.isBlank()||password.isBlank())return null;
  try{return new JavaShieldTransport(base,JavaShieldTransport.tls(Path.of(client),Path.of(password),Path.of(trust),Path.of(password)));}
  catch(Exception invalid){return null;}
 }
 synchronized boolean available(){
  if(System.nanoTime()<expiresAt)return ready;
  ready=false;
  if(transport!=null){
   try{
    String sample="Synthetic fixture contact: ada@example.invalid";
    var s=transport.mask(sample);
    ready=!s.maskedText().contains("ada@example.invalid")
      &&s.maskedText().contains("[NS_PII_")
      &&sample.equals(transport.restore(s,s.maskedText()));
   }catch(RuntimeException rejected){ready=false;}
  }
  expiresAt=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
  return ready;
 }
 JavaShieldTransport.Session mask(String text){
  if(transport==null)throw NextShieldClient.unavailable();
  return transport.mask(text);
 }
 String restore(JavaShieldTransport.Session session,String text){
  if(transport==null)throw NextShieldClient.unavailable();
  return transport.restore(session,text);
 }
}
