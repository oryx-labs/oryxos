package io.oryxos.web.controller;

import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.oryxos.core.auth.Role;
import io.oryxos.core.policy.AuthorizationService;
import io.oryxos.core.policy.RoleBasedAuthorizationServiceImpl;
import io.oryxos.core.sandbox.SandboxWhitelist;
import io.oryxos.core.sandbox.SandboxWhitelist.Category;
import io.oryxos.storage.ApiKeyService;
import io.oryxos.storage.WebSession;
import io.oryxos.storage.WebSessionService;
import io.oryxos.storage.WebUserService;
import io.oryxos.web.GlobalExceptionHandler;
import io.oryxos.web.config.WebApiKeyProperties;
import io.oryxos.web.config.WebRbacProperties;
import io.oryxos.web.security.ApiKeyAuthFilter;
import io.oryxos.web.security.RbacEnforcer;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * HTTP 层测试（standalone MockMvc）：验证三个端点的路由、动词映射、请求体/查询参数绑定与 400 翻译 （{@link
 * GlobalExceptionHandler}）真正生效——补 {@link SandboxWhitelistControllerTest} 只测控制器逻辑之不足。 oryxos-web
 * 无 @SpringBootApplication，故用 standaloneSetup。接入真实 ApiKeyAuthFilter 与统一权限决策点， 仅会话、账号与白名单存储使用替身。
 */
class SandboxWhitelistWebMvcTest {

  private MockMvc mvc;
  private SandboxWhitelist whitelist;
  private ApiKeyService apiKeyService;
  private WebSessionService sessionService;
  private WebUserService userService;
  private WebApiKeyProperties authProperties;
  private WebRbacProperties rbacProperties;

  private static Cookie adminCookie() {
    return new Cookie("oryxos_session", "admin-session");
  }

  @BeforeEach
  void setUp() {
    whitelist = spy(new InMemoryWhitelist());
    apiKeyService = mock(ApiKeyService.class);
    sessionService = mock(WebSessionService.class);
    userService = mock(WebUserService.class);
    authProperties = new WebApiKeyProperties();
    authProperties.setEnabled(true);
    rbacProperties = new WebRbacProperties();
    rbacProperties.setEnabled(true);
    WebSession session = new WebSession();
    session.setSessionId("admin-session");
    session.setUsername("admin");
    when(sessionService.findValid("admin-session")).thenReturn(Optional.of(session));
    when(userService.rolesOf("admin")).thenReturn(Set.of(Role.ADMIN));
    mvc = buildMvc();
  }

  private MockMvc buildMvc() {
    AuthorizationService authorizationService =
        rbacProperties.isEnabled()
            ? new RoleBasedAuthorizationServiceImpl(Set.of(), Set.of(Role.ADMIN))
            : AuthorizationService.ALLOW_ALL;
    RbacEnforcer enforcer = new RbacEnforcer(authorizationService, rbacProperties);
    ApiKeyAuthFilter filter =
        new ApiKeyAuthFilter(
            apiKeyService,
            sessionService,
            userService,
            authProperties,
            new ObjectMapper(),
            enforcer);
    return MockMvcBuilders.standaloneSetup(new SandboxWhitelistController(whitelist, enforcer))
        .setControllerAdvice(new GlobalExceptionHandler())
        .addFilter(filter, "/api/v1/*")
        .build();
  }

  /** 内存替身：够测 HTTP 契约，不牵扯 tool 实现。 */
  static final class InMemoryWhitelist implements SandboxWhitelist {
    private final Map<Category, List<String>> store = new EnumMap<>(Category.class);

    InMemoryWhitelist() {
      for (Category category : Category.values()) {
        store.put(category, new ArrayList<>());
      }
    }

    @Override
    public List<String> list(Category category) {
      return List.copyOf(store.get(category));
    }

    @Override
    public boolean add(Category category, String value) {
      List<String> entries = store.get(category);
      if (entries.contains(value)) {
        return false;
      }
      entries.add(value);
      return true;
    }

    @Override
    public boolean remove(Category category, String value) {
      return store.get(category).remove(value);
    }
  }

  @Test
  @DisplayName("GET 返回四类白名单_200")
  void getReturnsAllCategories() throws Exception {
    mvc.perform(get("/api/v1/sandbox/whitelist").cookie(adminCookie()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value(0))
        .andExpect(jsonPath("$.data.file").isArray())
        .andExpect(jsonPath("$.data.shell").isArray())
        .andExpect(jsonPath("$.data.http").isArray())
        .andExpect(jsonPath("$.data.smtp").isArray());
  }

  @Test
  @DisplayName("POST 增加域名_200 且回显条目")
  void postAddsDomain() throws Exception {
    mvc.perform(
            post("/api/v1/sandbox/whitelist/http")
                .cookie(adminCookie())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"value\":\"*.example.com\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.changed").value(true))
        .andExpect(jsonPath("$.data.entries[0]").value("*.example.com"));
  }

  @Test
  @DisplayName("DELETE 按 value 查询参数删除_200")
  void deleteRemovesByQueryParam() throws Exception {
    mvc.perform(
            post("/api/v1/sandbox/whitelist/shell")
                .cookie(adminCookie())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"value\":\"ls\"}"))
        .andExpect(status().isOk());

    mvc.perform(
            delete("/api/v1/sandbox/whitelist/shell").cookie(adminCookie()).param("value", "ls"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.changed").value(true))
        .andExpect(jsonPath("$.data.entries").isEmpty());
  }

  @Test
  @DisplayName("未知类别_400")
  void unknownCategoryReturns400() throws Exception {
    mvc.perform(
            post("/api/v1/sandbox/whitelist/dns")
                .cookie(adminCookie())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"value\":\"x\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(400));
  }

  @Test
  @DisplayName("空值增加_400")
  void blankValueReturns400() throws Exception {
    mvc.perform(
            post("/api/v1/sandbox/whitelist/http")
                .cookie(adminCookie())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"value\":\"\"}"))
        .andExpect(status().isBadRequest());
  }

  @ParameterizedTest
  @CsvSource({"file,D:/workspace", "shell,ls", "http,api.example.com", "smtp,smtp.example.com"})
  void adminCanAddQueryAndDeleteEveryCategoryIdempotently(String category, String value)
      throws Exception {
    String path = "/api/v1/sandbox/whitelist/" + category;
    String body = new ObjectMapper().writeValueAsString(Map.of("value", value));
    for (boolean changed : List.of(true, false)) {
      mvc.perform(
              post(path)
                  .cookie(adminCookie())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(body))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.changed").value(changed))
          .andExpect(jsonPath("$.data.entries.length()").value(1));
    }
    mvc.perform(get("/api/v1/sandbox/whitelist").cookie(adminCookie()))
        .andExpect(jsonPath("$.data." + category + "[0]").value(value));
    for (boolean changed : List.of(true, false)) {
      mvc.perform(delete(path).cookie(adminCookie()).param("value", value))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.changed").value(changed))
          .andExpect(jsonPath("$.data.entries").isEmpty());
    }
  }

  @Test
  void categoryIsCaseInsensitive() throws Exception {
    mvc.perform(
            post("/api/v1/sandbox/whitelist/HTTP")
                .cookie(adminCookie())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"value\":\"api.example.com\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.category").value("http"));
  }

  @Test
  void missingCredentialsAndForgedRoleHeadersAreRejected() throws Exception {
    assertAllRejected(
        401,
        request -> {
          request.addHeader("X-Role", "ADMIN");
          request.addHeader("X-Username", "admin");
          return request;
        });
  }

  @Test
  void expiredSessionIsRejected() throws Exception {
    when(sessionService.findValid("admin-session")).thenReturn(Optional.empty());
    assertAllRejected(
        401,
        request -> {
          request.setCookies(adminCookie());
          return request;
        });
  }

  @ParameterizedTest
  @EnumSource(
      value = Role.class,
      names = {"VIEWER", "EDITOR"})
  void nonAdminSessionCannotReadOrWrite(Role role) throws Exception {
    when(userService.rolesOf("admin")).thenReturn(Set.of(role));
    assertAllRejected(
        403,
        request -> {
          request.setCookies(adminCookie());
          return request;
        });
  }

  @Test
  void revokingAdminTakesEffectOnNextRequest() throws Exception {
    mvc.perform(get("/api/v1/sandbox/whitelist").cookie(adminCookie())).andExpect(status().isOk());
    clearInvocations(whitelist);
    when(userService.rolesOf("admin")).thenReturn(Set.of(Role.VIEWER));
    assertAllRejected(
        403,
        request -> {
          request.setCookies(adminCookie());
          return request;
        });
  }

  @Test
  void apiKeyCannotManagePoliciesEvenWithDefaultAdminRole() throws Exception {
    when(apiKeyService.verify("test-key")).thenReturn(true);
    when(apiKeyService.findNameByPlaintext("test-key")).thenReturn("automation");
    assertAllRejected(
        403,
        request -> {
          request.addHeader("Authorization", "Bearer test-key");
          return request;
        });
  }

  @ParameterizedTest
  @CsvSource({"false,false", "false,true", "true,false"})
  void disablingSecurityCannotExposeWhitelist(boolean authentication, boolean authorization)
      throws Exception {
    authProperties.setEnabled(authentication);
    rbacProperties.setEnabled(authorization);
    mvc = buildMvc();
    assertAllRejected(
        401,
        request -> {
          request.setCookies(adminCookie());
          return request;
        });
  }

  @ParameterizedTest
  @ValueSource(strings = {"{}", "{\"value\":null}", "{\"value\":\" \"}", "{", ""})
  void invalidBodyDoesNotTouchWhitelist(String body) throws Exception {
    mvc.perform(
            post("/api/v1/sandbox/whitelist/http")
                .cookie(adminCookie())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().isBadRequest());
    verifyNoInteractions(whitelist);
  }

  @Test
  void deleteRequiresNonBlankValue() throws Exception {
    mvc.perform(delete("/api/v1/sandbox/whitelist/http").cookie(adminCookie()))
        .andExpect(status().isBadRequest());
    mvc.perform(delete("/api/v1/sandbox/whitelist/http").cookie(adminCookie()).param("value", " "))
        .andExpect(status().isBadRequest());
    verifyNoInteractions(whitelist);
  }

  private void assertAllRejected(int expectedStatus, RequestPostProcessor credentials)
      throws Exception {
    List<MockHttpServletRequestBuilder> requests =
        List.of(
            get("/api/v1/sandbox/whitelist"),
            post("/api/v1/sandbox/whitelist/http")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"value\":\"api.example.com\"}"),
            delete("/api/v1/sandbox/whitelist/http").param("value", "api.example.com"));
    for (MockHttpServletRequestBuilder request : requests) {
      var result = mvc.perform(request.with(credentials)).andExpect(status().is(expectedStatus));
      if (expectedStatus == 401) {
        result.andExpect(jsonPath("$.code").value(401));
      }
    }
    verifyNoInteractions(whitelist);
  }
}
