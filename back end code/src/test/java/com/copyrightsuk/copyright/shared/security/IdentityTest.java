package com.copyrightsuk.copyright.shared.security;
import com.copyrightsuk.copyright.account.AccountApi;
import com.copyrightsuk.copyright.account.application.service.SessionService;
import com.copyrightsuk.copyright.account.domain.repository.IdentityProvider;
import com.copyrightsuk.copyright.account.domain.repository.IdentityProvider.Tokens;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.shared.utility.PageResponse;
import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.*;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.*;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.*;
import java.net.*;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class IdentityTest {
 static RSAKey key;
 static HttpServer server;
 static String issuer;
 static Instant now;
 @BeforeAll static void jwks() throws Exception {
  key=new RSAKeyGenerator(2048).keyID("local").generate();
  server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  server.createContext("/",e->{try(e){var bytes=new JWKSet(key.toPublicJWK()).toString().getBytes();e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);}});
  server.start();issuer="http://127.0.0.1:"+server.getAddress().getPort();now=Instant.now();
 }
 @AfterAll static void stop(){server.stop(0);}
 @AfterEach void clean(){SecurityContextHolder.clearContext();}
 String token(String sub,String audience,String nonce,Instant exp,Object roles,boolean verified)throws Exception{
  var claims=new JWTClaimsSet.Builder().subject(sub).audience(audience).issuer(issuer).claim("email","test@example.test").claim("email_verified",verified).claim("nonce",nonce).issueTime(Date.from(now.minusSeconds(600)));
  if(roles!=null)claims.claim("realm_access",Map.of("roles",roles));
  if(exp!=null)claims.expirationTime(Date.from(exp));
  var jwt=new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("local").type(JOSEObjectType.JWT).build(),claims.build());
  jwt.sign(new RSASSASigner(key));return jwt.serialize();
 }
 @Test void oidcSessionAndKeyValidation()throws Exception{
  var security=new SecurityConfiguration();var decoder=security.jwtDecoder(issuer,issuer,"api");var converter=security.jwtAuthenticationConverter();
  byte[] random=new byte[32];new java.security.SecureRandom().nextBytes(random);
  var cipher=new SecretCipher(Base64.getEncoder().encodeToString(random));
  var provider=mock(IdentityProvider.class);var profiles=mock(AccountApi.class);
  var sessions=new SessionService(provider,decoder,converter,cipher,profiles,Clock.systemUTC(),issuer,issuer,"api","/callback",Set.of("/"));
  var req=new MockHttpServletRequest();var res=new MockHttpServletResponse();
  var expiry=now.plusSeconds(600);
  var roles=List.of("USER",1);
  String access=token("a","api",null,expiry,roles,true);
  for(String invalid:List.of(token("a","other",null,expiry,null,true),token("a","api",null,now.minusSeconds(200),null,true),token("a","api",null,null,null,true),token(null,"api",null,expiry,null,true)))
     assertThrows(JwtException.class,()->decoder.decode(invalid));
  assertThrows(JwtException.class,()->security.jwtDecoder("https://different.example.test",issuer,"api").decode(access));
  assertThrows(ApiException.class,()->sessions.logout(req,res));
  assertThrows(ApiException.class,()->sessions.refresh(req,res));
  for(var invalid:List.of(new Tokens(null,"r",null,0),new Tokens(access,null,null,0),new Tokens(token("a","api",null,expiry,roles,false),"r",null,0),new Tokens(token("a","api",null,expiry,null,true),"r",null,0),new Tokens(token("a","api",null,expiry,123,true),"r",null,0)))
     assertThrows(ApiException.class,()->sessions.establish(invalid,req,res));
  assertThrows(ApiException.class,()->sessions.establish(null,req,res));
  assertTrue(sessions.start("/",req).contains("code_challenge_method=S256"));
  var session=req.getSession();
  String state=(String)session.getAttribute("oidcState"),nonce=(String)session.getAttribute("oidcNonce");
  assertThrows(ApiException.class,()->sessions.callback("c","bad",req,res));
  when(provider.exchange(eq("c"),anyString(),eq("/callback"))).thenReturn(new Tokens(access,"refresh",token("a","api",nonce,expiry,roles,true),600));
  assertEquals("/",sessions.callback("c",state,req,res));
  assertThrows(ApiException.class,()->sessions.callback("c",state,req,res));
  assertEquals("a",Actor.current().id());
  assertNotEquals(access,session.getAttribute("identityAccess"));
  assertEquals("refresh",cipher.decrypt((String)session.getAttribute("identityRefresh")));
  when(provider.refresh("refresh")).thenReturn(new Tokens(access,"next",null,600));
  assertEquals(expiry.truncatedTo(java.time.temporal.ChronoUnit.SECONDS),sessions.refresh(req,res));
  SecurityContextHolder.clearContext();
  new BrowserTokenFilter(cipher,decoder,converter).doFilter(req,res,(r,s)->assertEquals("a",Actor.current().id()));
  sessions.logout(req,res);verify(provider).logout("next");assertNull(req.getSession(false));
  for(String mismatch:List.of("subject","nonce","expiry")){
   sessions.start("/",req);
   var s=req.getSession();String challenge=(String)s.getAttribute("oidcState");
   if(mismatch.equals("expiry"))s.setAttribute("oidcExpires",Instant.EPOCH);
   String bad=token(mismatch.equals("subject")?"b":"a","api",mismatch.equals("nonce")?"bad":(String)s.getAttribute("oidcNonce"),expiry,roles,true);
   when(provider.exchange(eq("c"),anyString(),eq("/callback"))).thenReturn(new Tokens(access,"r",bad,600));
   assertThrows(ApiException.class,()->sessions.callback("c",challenge,req,res));
  }
  session=req.getSession();session.setAttribute("identityAccess",cipher.encrypt("invalid"));
  new BrowserTokenFilter(cipher,decoder,converter).doFilter(req,res,(r,s)->fail("forwarded invalid token"));
  assertEquals(401,res.getStatus());
 }
 @Test void sessionBindingsAndPageLimits(){
  assertThrows(ApiException.class,Actor::current);
  for(var age:Arrays.asList(null,now.plusSeconds(50),now.minusSeconds(1000),now)){
   Actor actor=new Actor("a",null,true,"a",Set.of(),null,age,List.of("pwd"));
   assertThrows(ApiException.class,actor::verified);assertThrows(ApiException.class,actor::binding);
   assertThrows(ApiException.class,()->actor.role("USER"));
   assertThrows(ApiException.class,()->actor.stepUp(Clock.systemUTC(),Duration.ofMinutes(5)));
  }
  var bad=new Actor("a"," ",true,"a",Set.of()," ",null,List.of());
  assertThrows(ApiException.class,bad::verified);assertThrows(ApiException.class,bad::binding);
  assertThrows(IllegalArgumentException.class,()->new SecretCipher("AAAA"));
  for(var sort:List.of("other","id,bad","id,asc,desc"))assertThrows(ApiException.class,()->PageResponse.pageable(1,1,sort,Set.of("id")));
  for(int invalid:List.of(0,101))assertThrows(ApiException.class,()->PageResponse.pageable(1,invalid,"id",Set.of("id")));
  assertTrue(PageResponse.pageable(1,1,"id,asc",Set.of("id")).getSort().getOrderFor("id").isAscending());
  assertTrue(PageResponse.pageable(1,1,"id",Set.of("id")).getSort().getOrderFor("id").isDescending());
 }
}
