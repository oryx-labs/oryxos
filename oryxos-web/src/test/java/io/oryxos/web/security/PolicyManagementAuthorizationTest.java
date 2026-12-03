package io.oryxos.web.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.oryxos.core.auth.Principal;
import io.oryxos.core.auth.Role;
import io.oryxos.core.policy.Action;
import io.oryxos.core.policy.AuthorizationService;
import io.oryxos.core.policy.ResourceRef;
import io.oryxos.core.policy.RoleBasedAuthorizationServiceImpl;
import io.oryxos.core.sandbox.SandboxWhitelist;
import io.oryxos.storage.AuthzEventRecorder;
import io.oryxos.web.config.WebRbacProperties;
import io.oryxos.web.controller.SandboxWhitelistController;
import io.oryxos.web.controller.SandboxWhitelistController.WhitelistEntryRequest;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.mock.web.MockHttpServletRequest;

/** 不经过认证 Filter，验证 Controller 自身仍不可被全局开关绕过。 */
class PolicyManagementAuthorizationTest {

  private final SandboxWhitelist whitelist = mock(SandboxWhitelist.class);
  private final AuthzEventRecorder recorder = mock(AuthzEventRecorder.class);
  private final WebRbacProperties properties = new WebRbacProperties();
  private final MockHttpServletRequest request =
      new MockHttpServletRequest("GET", "/api/v1/sandbox/whitelist");

  @Test
  void anonymousIsDeniedEvenWhenAnonymousAndGlobalAuthorizationAreDisabled() {
    properties.setDenyAnonymous(false);
    assertAllDenied(AuthorizationService.ALLOW_ALL, 401);
  }

  @Test
  void disabledAuthorizationCannotAllowEvenAnAdminPrincipal() {
    PrincipalHolder.set(request, Principal.user("admin", "admin", Set.of(Role.ADMIN)));
    assertAllDenied(AuthorizationService.ALLOW_ALL, 403);
  }

  @ParameterizedTest
  @EnumSource(
      value = Role.class,
      names = {"VIEWER", "EDITOR"})
  void nonAdminsCannotReadOrWrite(Role role) {
    properties.setEnabled(true);
    PrincipalHolder.set(request, Principal.user("user", "user", Set.of(role)));
    assertAllDenied(new RoleBasedAuthorizationServiceImpl(Set.of(), Set.of()), 403);
  }

  @Test
  void adminApiKeyCannotManagePolicies() {
    properties.setEnabled(true);
    PrincipalHolder.set(request, Principal.apiKey("key", "key", Set.of(Role.ADMIN)));
    assertAllDenied(new RoleBasedAuthorizationServiceImpl(Set.of(), Set.of()), 403);
  }

  @Test
  void rejectionUsesExistingAuditRecorder() {
    properties.setEnabled(true);
    RbacEnforcer enforcer = new RbacEnforcer(AuthorizationService.ALLOW_ALL, properties, recorder);
    PolicyManagementAccessException error =
        assertThrows(
            PolicyManagementAccessException.class, () -> enforcer.requirePolicyManagement(request));
    verify(recorder)
        .record(
            Principal.anonymous(),
            Action.MANAGE_POLICIES,
            ResourceRef.policy(),
            error.getMessage(),
            "GET",
            "/api/v1/sandbox/whitelist");
  }

  private void assertAllDenied(AuthorizationService authorizationService, int expectedStatus) {
    SandboxWhitelistController controller =
        new SandboxWhitelistController(
            whitelist, new RbacEnforcer(authorizationService, properties, recorder));
    assertEquals(
        expectedStatus,
        assertThrows(PolicyManagementAccessException.class, () -> controller.list(request))
            .statusCode());
    assertEquals(
        expectedStatus,
        assertThrows(
                PolicyManagementAccessException.class,
                () -> controller.add("http", new WhitelistEntryRequest("api.example.com"), request))
            .statusCode());
    assertEquals(
        expectedStatus,
        assertThrows(
                PolicyManagementAccessException.class,
                () -> controller.remove("http", "api.example.com", request))
            .statusCode());
    verifyNoInteractions(whitelist);
  }
}
