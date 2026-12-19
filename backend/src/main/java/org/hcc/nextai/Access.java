package org.hcc.nextai;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
@Component class Access {
 final UUID institution;
 Access(@Value("${nextai.institution-id}") String institution){this.institution=UUID.fromString(institution);}
 void require(Jwt jwt,String action){
  if(!allows(jwt,action))throw new ResponseStatusException(HttpStatus.FORBIDDEN);
 }
 boolean allows(Jwt jwt,String action){
  if(jwt==null)return false;
  Object realm=jwt.getClaims().get("realm_access");
  Object roleValues=realm instanceof Map<?,?> m?m.get("roles"):null;
  Object scopes=jwt.getClaims().get("institution_ids");
  return roleValues instanceof Collection<?> roles && roles.contains("nextai."+action)
    && (institution.toString().equals(jwt.getClaims().get("institution_id"))
      || scopes instanceof Collection<?> values && values.contains(institution.toString()));
 }
}
