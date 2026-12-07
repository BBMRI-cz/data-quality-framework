package eu.bbmri_eric.quality.server.auth.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import eu.bbmri_eric.quality.server.auth.OidcUserInfoService;
import eu.bbmri_eric.quality.server.auth.dto.OidcUserInfo;
import eu.bbmri_eric.quality.server.user.UserRole;
import eu.bbmri_eric.quality.server.user.UserService;
import eu.bbmri_eric.quality.server.user.dto.UserDTO;
import eu.bbmri_eric.quality.server.user.exception.UserNotFoundException;
import java.time.Instant;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationConverterTest {

  private static final String TOKEN_VALUE = "valid.jwt.token";

  @Mock private UserService userService;
  @Mock private JwtValidator jwtValidator;
  @Mock private OidcUserInfoService oidcUserInfoService;

  private JwtAuthenticationConverter converter;

  @BeforeEach
  void setUp() {
    converter = new JwtAuthenticationConverter(userService, jwtValidator, oidcUserInfoService);
  }

  @Test
  void convert_clientCredentialsToken_usesClientIdAsNameAndSkipsUserInfo() {
    Jwt jwt =
        jwtWithClaims().claim("client_id", "agent-client").claim("scope", "dqf-api.scope").build();
    when(userService.findBySubjectId("agent-client")).thenReturn(user(Set.of(UserRole.ADMIN)));

    JwtAuthenticationToken token = converter.convert(jwt);

    assertEquals("agent-client", token.getName());
    assertAuthorities(token, "ROLE_ADMIN");
    verifyNoInteractions(oidcUserInfoService);
  }

  @Test
  void convert_authorizationCodeToken_updatesUsernameAndMapsRoles() {
    Jwt jwt = jwtWithClaims().subject("user-sub").claim("scope", "openid profile").build();
    when(oidcUserInfoService.fetchUserInfo(TOKEN_VALUE))
        .thenReturn(new OidcUserInfo("user-sub", null, null, null, "John", "Doe"));
    when(userService.findBySubjectId("user-sub"))
        .thenReturn(user(Set.of(UserRole.HUMAN_USER, UserRole.ADMIN)));

    JwtAuthenticationToken token = converter.convert(jwt);

    assertEquals("user-sub", token.getName());
    assertAuthorities(token, "ROLE_HUMAN_USER", "ROLE_ADMIN");
    verify(userService).updateUsername("user-sub", "John Doe");
  }

  @Test
  void convert_unknownUser_createsUserWithUserinfoName() {
    Jwt jwt = jwtWithClaims().subject("new-sub").claim("scope", "openid").build();
    when(oidcUserInfoService.fetchUserInfo(TOKEN_VALUE))
        .thenReturn(new OidcUserInfo("new-sub", null, "Johnny", null, null, null));
    when(userService.findBySubjectId("new-sub")).thenThrow(new UserNotFoundException());
    when(userService.createBySubjectId("new-sub", "Johnny")).thenReturn(user(Set.of()));

    JwtAuthenticationToken token = converter.convert(jwt);

    assertEquals("new-sub", token.getName());
    verify(userService).createBySubjectId("new-sub", "Johnny");
  }

  @Test
  void convert_concurrentUserCreation_fallsBackToLookup() {
    Jwt jwt = jwtWithClaims().subject("raced-sub").claim("scope", "openid").build();
    when(oidcUserInfoService.fetchUserInfo(TOKEN_VALUE)).thenReturn(null);
    when(userService.findBySubjectId("raced-sub"))
        .thenThrow(new UserNotFoundException())
        .thenReturn(user(Set.of(UserRole.HUMAN_USER)));
    when(userService.createBySubjectId("raced-sub", "raced-sub"))
        .thenThrow(new DataIntegrityViolationException("duplicate"));

    JwtAuthenticationToken token = converter.convert(jwt);

    assertAuthorities(token, "ROLE_HUMAN_USER");
    verify(userService, times(2)).findBySubjectId("raced-sub");
  }

  @Test
  void convert_authorizationCodeTokenWithoutSubject_throwsIllegalArgumentException() {
    Jwt jwt = jwtWithClaims().claim("scope", "openid").build();

    IllegalArgumentException exception =
        assertThrows(IllegalArgumentException.class, () -> converter.convert(jwt));

    assertTrue(
        exception.getMessage().contains("must contain 'sub' claim"),
        "Unexpected message: " + exception.getMessage());
    verifyNoInteractions(userService);
  }

  @Test
  void convert_userInfoUnavailable_usesSubjectAsUsername() {
    Jwt jwt = jwtWithClaims().subject("anon-sub").claim("scope", "openid").build();
    when(oidcUserInfoService.fetchUserInfo(TOKEN_VALUE)).thenReturn(null);
    when(userService.findBySubjectId("anon-sub")).thenThrow(new UserNotFoundException());
    when(userService.createBySubjectId("anon-sub", "anon-sub")).thenReturn(user(Set.of()));

    converter.convert(jwt);

    verify(userService).createBySubjectId("anon-sub", "anon-sub");
    verify(userService, never()).updateUsername(any(), any());
  }

  @Test
  void convert_userInfoWithoutNames_fallsBackToSubjectUsername() {
    Jwt jwt = jwtWithClaims().subject("sub-42").claim("scope", "openid").build();
    when(oidcUserInfoService.fetchUserInfo(TOKEN_VALUE))
        .thenReturn(new OidcUserInfo("sub-42", null, " ", null, " ", null));
    when(userService.findBySubjectId("sub-42")).thenReturn(user(Set.of()));

    JwtAuthenticationToken token = converter.convert(jwt);

    assertEquals("sub-42", token.getName());
    verify(userService).updateUsername("sub-42", "sub-42");
  }

  @Test
  void convert_updateUsernameForUnknownUser_isIgnored() {
    Jwt jwt = jwtWithClaims().subject("late-sub").claim("scope", "openid").build();
    when(oidcUserInfoService.fetchUserInfo(TOKEN_VALUE))
        .thenReturn(new OidcUserInfo("late-sub", null, null, null, "Jane", "Doe"));
    doThrow(new UserNotFoundException()).when(userService).updateUsername("late-sub", "Jane Doe");
    when(userService.findBySubjectId("late-sub")).thenReturn(user(Set.of()));

    JwtAuthenticationToken token = converter.convert(jwt);

    assertEquals("late-sub", token.getName());
  }

  @Test
  void convert_userWithoutRoles_getsNoAuthorities() {
    Jwt jwt =
        jwtWithClaims().claim("client_id", "agent-client").claim("scope", "dqf-api.scope").build();
    UserDTO roleless = new UserDTO("agent-client", 1L);
    roleless.setRoles(null);
    when(userService.findBySubjectId("agent-client")).thenReturn(roleless);

    JwtAuthenticationToken token = converter.convert(jwt);

    assertTrue(token.getAuthorities().isEmpty());
  }

  @Test
  void convert_validationFailure_propagates() {
    Jwt jwt = jwtWithClaims().subject("user-sub").build();
    doThrow(new IllegalArgumentException("JWT validation failed: expired"))
        .when(jwtValidator)
        .validate(jwt);

    IllegalArgumentException exception =
        assertThrows(IllegalArgumentException.class, () -> converter.convert(jwt));

    assertEquals("JWT validation failed: expired", exception.getMessage());
    verifyNoInteractions(userService);
  }

  private static Jwt.Builder jwtWithClaims() {
    Instant now = Instant.now();
    return Jwt.withTokenValue(TOKEN_VALUE)
        .header("alg", "RS256")
        .issuedAt(now)
        .expiresAt(now.plusSeconds(300));
  }

  private static UserDTO user(Set<UserRole> roles) {
    UserDTO user = new UserDTO("someone", 1L);
    user.setRoles(roles);
    return user;
  }

  private static void assertAuthorities(JwtAuthenticationToken token, String... authorities) {
    Set<String> actual =
        token.getAuthorities().stream()
            .map(GrantedAuthority::getAuthority)
            .collect(Collectors.toUnmodifiableSet());
    assertEquals(Set.of(authorities), actual);
  }
}
