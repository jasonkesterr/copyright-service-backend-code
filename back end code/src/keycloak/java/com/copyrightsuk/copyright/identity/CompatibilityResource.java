package com.copyrightsuk.copyright.identity;

import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import org.keycloak.credential.CredentialProvider;
import org.keycloak.credential.OTPCredentialProvider;
import org.keycloak.email.EmailSenderProvider;
import org.keycloak.events.EventBuilder;
import org.keycloak.models.*;
import org.keycloak.protocol.oidc.TokenManager;
import org.keycloak.services.util.DefaultClientSessionContext;

@jakarta.ws.rs.ext.Provider
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public final class CompatibilityResource {
  private final KeycloakSession session;
  private final RealmModel realm;
  private final ClientModel client;

  public CompatibilityResource(KeycloakSession session) {
    this.session = session;
    realm = session.getContext().getRealm();
    String header = session.getContext().getRequestHeaders().getHeaderString("Authorization");
    if (header == null || !header.startsWith("Basic ")) throw denied();
    String[] basic;
    try {
      basic =
          new String(Base64.getDecoder().decode(header.substring(6)), StandardCharsets.UTF_8)
              .split(":", 2);
    } catch (IllegalArgumentException ex) {
      throw denied();
    }
    client = realm.getClientByClientId(basic[0]);
    if (!realm.isEnabled()
        || client == null
        || basic.length != 2
        || !client.isEnabled()
        || client.isPublicClient()
        || !"true".equals(client.getAttribute("copyright.compat"))
        || !client.validateSecret(basic[1])) throw denied();
    session.getContext().setClient(client);
  }

  private static WebApplicationException denied() {
    return new WebApplicationException(401);
  }

  private static String required(Map<String, Object> body, String field) {
    if (body == null
        || !(body.get(field) instanceof String value)
        || value.isBlank()
        || value.length() > 2048) throw new BadRequestException();
    return value;
  }

  private String code(UserModel user, String purpose, int seconds) {
    byte[] random = new byte[32];
    new SecureRandom().nextBytes(random);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
    session
        .singleUseObjects()
        .put(key(purpose, token), seconds, Map.of("user", user.getId(), "email", user.getEmail()));
    return token;
  }

  private String key(String purpose, String token) {
    try {
      return realm.getId()
          + ":"
          + client.getId()
          + ":"
          + purpose
          + ":"
          + HexFormat.of()
              .formatHex(
                  MessageDigest.getInstance("SHA-256")
                      .digest(token.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private UserModel consume(String purpose, String token) {
    var data = session.singleUseObjects().remove(key(purpose, token));
    if (data == null) throw new WebApplicationException(410);
    var user = session.users().getUserById(realm, data.get("user"));
    if (user == null || !user.isEnabled() || !data.get("email").equals(user.getEmail()))
      throw new WebApplicationException(410);
    return user;
  }

  private void email(UserModel user, String purpose) {
    int ttl = realm.getActionTokenGeneratedByUserLifespan();
    if (ttl <= 0) throw new ServiceUnavailableException();
    String token = code(user, purpose, ttl);
    try {
      session
          .getProvider(EmailSenderProvider.class)
          .send(
              realm.getSmtpConfig(),
              user,
              purpose.equals("verify") ? "Verify your email" : "Reset your password",
              "Enter this single-use code in the Copyrights UK "
                  + purpose
                  + " form within "
                  + ttl
                  + " seconds.\n\n"
                  + token,
              null);
    } catch (org.keycloak.email.EmailException e) {
      session.getTransactionManager().setRollbackOnly();
      throw new ServiceUnavailableException();
    }
  }

  private void change(UserModel user, String password) {
    try {
      if (!user.credentialManager().updateCredential(UserCredentialModel.password(password)))
        throw new ModelException("Password rejected");
    } catch (ModelException e) {
      session.getTransactionManager().setRollbackOnly();
      throw new BadRequestException();
    }
  }

  @POST
  @Path("register")
  public Response register(Map<String, Object> body) {
    String email = required(body, "email").toLowerCase(Locale.ROOT),
        name = required(body, "name"),
        password = required(body, "password");
    if (session.users().getUserByEmail(realm, email) != null)
      throw new WebApplicationException(409);
    UserModel user = session.users().addUser(realm, email);
    user.setEnabled(true);
    user.setEmail(email);
    user.setFirstName(name);
    user.setEmailVerified(false);
    var role = realm.getRole("USER");
    if (role == null) throw new ServiceUnavailableException();
    user.grantRole(role);
    change(user, password);
    email(user, "verify");
    return Response.status(201)
        .entity(Map.of("accountId", user.getId(), "status", "PENDING_VERIFICATION"))
        .build();
  }

  @POST
  @Path("password-reset/request")
  public Response request(Map<String, Object> body) {
    var user = session.users().getUserByEmail(realm, required(body, "email"));
    if (user != null && user.isEnabled() && user.isEmailVerified()) email(user, "reset");
    // Keycloak requires a media type on non-204 responses, including accepted resets.
    return Response.accepted(Map.of("accepted", true)).type(MediaType.APPLICATION_JSON_TYPE).build();
  }

  @POST
  @Path("password-reset/confirm")
  public Response confirm(Map<String, Object> body) {
    String password = required(body, "newPassword");
    var user = consume("reset", required(body, "token"));
    change(user, password);
    session.sessions().removeUserSessions(realm, user);
    return Response.noContent().build();
  }

  @POST
  @Path("verify-email")
  public Response verify(Map<String, Object> body) {
    var user = consume("verify", required(body, "token"));
    user.setEmailVerified(true);
    user.removeRequiredAction(UserModel.RequiredAction.VERIFY_EMAIL);
    return Response.noContent().build();
  }

  private void eligible(UserModel user) {
    if (user == null
        || !user.isEnabled()
        || !user.isEmailVerified()
        || user.getRequiredActionsStream().findAny().isPresent()
        || user.getServiceAccountClientLink() != null) throw denied();
  }

  @POST
  @Path("login")
  public Object login(Map<String, Object> body) {
    var user = session.users().getUserByEmail(realm, required(body, "email"));
    eligible(user);
    if (!user.credentialManager().isValid(UserCredentialModel.password(required(body, "password"))))
      throw denied();
    if (user.credentialManager().isConfiguredFor("otp"))
      return Map.of(
          "status", "MFA_REQUIRED", "expiresIn", 120, "challengeId", code(user, "mfa", 120));
    if ("true".equals(client.getAttribute("copyright.require-otp"))) throw denied();
    return tokens(user, false);
  }

  @POST
  @Path("mfa/verify")
  public Object mfa(Map<String, Object> body) {
    var user = consume("mfa", required(body, "challengeId"));
    eligible(user);
    // The API does not select an authenticator. Use the same default as the hosted OTP form.
    var provider = session.getProvider(CredentialProvider.class, "keycloak-otp");
    if (!(provider instanceof OTPCredentialProvider otp)) throw new ServiceUnavailableException();
    var credential = otp.getDefaultCredential(session, realm, user);
    if (credential == null) throw denied();
    var input = new UserCredentialModel(credential.getId(), otp.getType(), required(body, "otp"));
    if (!user.credentialManager().isValid(input)) throw denied();
    return tokens(user, true);
  }

  private Object tokens(UserModel user, boolean mfa) {
    var live =
        session
            .sessions()
            .createUserSession(
                realm,
                user,
                user.getUsername(),
                session.getContext().getConnection().getRemoteAddr(),
                "openid-connect",
                false,
                null,
                null);
    var clientSession = session.sessions().createClientSession(realm, client, live);
    clientSession.setNote(
        org.keycloak.protocol.oidc.OIDCLoginProtocol.ISSUER,
        org.keycloak.services.Urls.realmIssuer(
            session.getContext().getUri().getBaseUri(), realm.getName()));
    clientSession.setProtocol("openid-connect");
    clientSession.setTimestamp(org.keycloak.common.util.Time.currentTime());
    var scope =
        DefaultClientSessionContext.fromClientSessionAndScopeParameter(
            clientSession, "openid profile email", session);
    var event =
        new EventBuilder(realm, session, session.getContext().getConnection())
            .client(client)
            .user(user)
            .session(live);
    var builder =
        new TokenManager()
            .responseBuilder(realm, client, event, session, live, scope)
            .generateAccessToken();
    var access = builder.getAccessToken();
    access.addAudience(client.getClientId());
    access.setAuth_time(java.time.Instant.now().getEpochSecond());
    access.setOtherClaims("amr", mfa ? List.of("pwd", "otp") : List.of("pwd"));
    var result = builder.generateRefreshToken().build();
    return Map.of(
        "status",
        "AUTHENTICATED",
        "tokens",
        Map.of(
            "accessToken",
            result.getToken(),
            "refreshToken",
            result.getRefreshToken(),
            "expiresIn",
            result.getExpiresIn()));
  }
}
