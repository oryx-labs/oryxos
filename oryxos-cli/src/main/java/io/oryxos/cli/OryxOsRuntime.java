package io.oryxos.cli;

import io.oryxos.channel.cli.CliChannel;
import io.oryxos.core.OryxTool;
import io.oryxos.core.a2a.A2aAgentCardService;
import io.oryxos.core.a2a.A2aAgentRef;
import io.oryxos.core.a2a.A2aMessageService;
import io.oryxos.core.a2a.A2aProperties;
import io.oryxos.core.a2a.A2aRemoteClient;
import io.oryxos.core.agent.AgentExecutionService;
import io.oryxos.core.agent.AgentExecutionStore;
import io.oryxos.core.agent.AgentLifecycleService;
import io.oryxos.core.agent.AgentLoader;
import io.oryxos.core.agent.AgentRunEventHub;
import io.oryxos.core.agent.AgentRunEventPublisher;
import io.oryxos.core.agent.AgentRunEventStore;
import io.oryxos.core.agent.AgentScheduler;
import io.oryxos.core.agent.AgentService;
import io.oryxos.core.agent.AgentStore;
import io.oryxos.core.agent.InterruptManager;
import io.oryxos.core.agent.PromptBuilder;
import io.oryxos.core.agent.ReActLoop;
import io.oryxos.core.agent.ScheduledTaskStore;
import io.oryxos.core.agent.ToolExecutor;
import io.oryxos.core.agent.ToolInvocationAuditor;
import io.oryxos.core.agent.WorkspaceWatcher;
import io.oryxos.core.context.ContextLoader;
import io.oryxos.core.memory.MemoryService;
import io.oryxos.core.notify.NotifyChannelRegistry;
import io.oryxos.core.profile.Profile;
import io.oryxos.core.profile.ProfileRegistry;
import io.oryxos.core.provider.LlmCallAuditor;
import io.oryxos.core.provider.PricingStore;
import io.oryxos.core.provider.ProviderDef;
import io.oryxos.core.provider.ProviderRegistry;
import io.oryxos.core.provider.ProviderService;
import io.oryxos.core.sandbox.SandboxWhitelist.Category;
import io.oryxos.core.sandbox.SandboxWhitelistStore;
import io.oryxos.core.session.SessionManager;
import io.oryxos.core.skill.AgentSkillBindingService;
import io.oryxos.core.skill.AgentSkillMigrationService;
import io.oryxos.core.skill.AgentSkillStartupReport;
import io.oryxos.core.skill.InstalledSkillCatalog;
import io.oryxos.core.skill.SkillCatalog;
import io.oryxos.core.skill.SkillLoader;
import io.oryxos.core.skill.SkillRegistry;
import io.oryxos.core.skill.SkillService;
import io.oryxos.core.skill.SkillStore;
import io.oryxos.core.task.TeamTaskOrchestrator;
import io.oryxos.core.task.TeamTaskProperties;
import io.oryxos.memory.LongTermMemoryStore;
import io.oryxos.memory.MarkdownMemoryStore;
import io.oryxos.memory.Mem0MemoryStore;
import io.oryxos.memory.MemoryServiceImpl;
import io.oryxos.memory.SqliteMemoryStore;
import io.oryxos.memory.builtin.MemoryTools;
import io.oryxos.persona.PersonaPresetCatalog;
import io.oryxos.persona.PersonaService;
import io.oryxos.persona.PersonaStore;
import io.oryxos.provider.ProviderChatModelFactory;
import io.oryxos.provider.ProviderRegistryBootstrap;
import io.oryxos.provider.ProviderRegistryValidator;
import io.oryxos.provider.ProvidersProperties;
import io.oryxos.provider.SpringAiProviderServiceImpl;
import io.oryxos.provider.ToolSchemaAdapter;
import io.oryxos.storage.AgentExecutionRepository;
import io.oryxos.storage.AgentRunEventRepository;
import io.oryxos.storage.ApiKeyRepository;
import io.oryxos.storage.ApiKeyService;
import io.oryxos.storage.AuthEventRecorder;
import io.oryxos.storage.AuthEventRepository;
import io.oryxos.storage.IdentityMappingRepository;
import io.oryxos.storage.IdentityMappingService;
import io.oryxos.storage.JpaAgentExecutionStore;
import io.oryxos.storage.JpaAgentRunEventStore;
import io.oryxos.storage.JpaLlmCallAuditor;
import io.oryxos.storage.JpaNotifyChannelRegistry;
import io.oryxos.storage.JpaPricingStore;
import io.oryxos.storage.JpaProviderRegistry;
import io.oryxos.storage.JpaSandboxWhitelistStore;
import io.oryxos.storage.JpaScheduledTaskStore;
import io.oryxos.storage.JpaSessionManager;
import io.oryxos.storage.JpaToolInvocationAuditor;
import io.oryxos.storage.LlmCallRepository;
import io.oryxos.storage.LlmPricingRepository;
import io.oryxos.storage.LlmProviderRepository;
import io.oryxos.storage.MemoryEntryRepository;
import io.oryxos.storage.NotifyChannelRepository;
import io.oryxos.storage.SandboxWhitelistRepository;
import io.oryxos.storage.ScheduledTaskRepository;
import io.oryxos.storage.SessionRepository;
import io.oryxos.storage.TaskExecutionRepository;
import io.oryxos.storage.ToolInvocationRepository;
import io.oryxos.storage.WebSessionRepository;
import io.oryxos.storage.WebSessionService;
import io.oryxos.storage.WebUserRepository;
import io.oryxos.storage.WebUserService;
import io.oryxos.tool.ToolRegistry;
import io.oryxos.tool.builtin.A2aSendTools;
import io.oryxos.tool.builtin.DelegateAgentProperties;
import io.oryxos.tool.builtin.DelegateAgentTools;
import io.oryxos.tool.builtin.ExecuteCodeProperties;
import io.oryxos.tool.builtin.ExecuteCodeTools;
import io.oryxos.tool.builtin.FileTools;
import io.oryxos.tool.builtin.FormatTools;
import io.oryxos.tool.builtin.HttpTools;
import io.oryxos.tool.builtin.InteractionTools;
import io.oryxos.tool.builtin.NotifyTools;
import io.oryxos.tool.builtin.ShellTools;
import io.oryxos.tool.builtin.UtilTools;
import io.oryxos.tool.builtin.WebSearchTools;
import io.oryxos.tool.interaction.ConsoleUserInteraction;
import io.oryxos.tool.interaction.UnsupportedUserInteraction;
import io.oryxos.tool.interaction.UserInteraction;
import io.oryxos.tool.mcp.McpClientService;
import io.oryxos.tool.mcp.McpConfigLoader;
import io.oryxos.tool.notify.DingTalkNotifyAdapter;
import io.oryxos.tool.notify.DiscordNotifyAdapter;
import io.oryxos.tool.notify.EmailNotifyAdapter;
import io.oryxos.tool.notify.FeishuNotifyAdapter;
import io.oryxos.tool.notify.GoogleChatNotifyAdapter;
import io.oryxos.tool.notify.MatrixNotifyAdapter;
import io.oryxos.tool.notify.MattermostNotifyAdapter;
import io.oryxos.tool.notify.NotifyChannelAdapter;
import io.oryxos.tool.notify.NotifyPoster;
import io.oryxos.tool.notify.QqNotifyAdapter;
import io.oryxos.tool.notify.SlackNotifyAdapter;
import io.oryxos.tool.notify.TeamsNotifyAdapter;
import io.oryxos.tool.notify.TelegramNotifyAdapter;
import io.oryxos.tool.notify.WeComNotifyAdapter;
import io.oryxos.tool.notify.WebhookNotifyAdapter;
import io.oryxos.tool.notify.WhatsAppNotifyAdapter;
import io.oryxos.tool.sandbox.AgentAwareProcessStarter;
import io.oryxos.tool.sandbox.CidfileProcessWrapper;
import io.oryxos.tool.sandbox.DockerProcessStarter;
import io.oryxos.tool.sandbox.ExecutionBackendProperties;
import io.oryxos.tool.sandbox.FileSandboxProperties;
import io.oryxos.tool.sandbox.HttpSandboxProperties;
import io.oryxos.tool.sandbox.LocalProcessStarter;
import io.oryxos.tool.sandbox.ProcessStarter;
import io.oryxos.tool.sandbox.Sandbox;
import io.oryxos.tool.sandbox.ShellSandboxProperties;
import io.oryxos.tool.sandbox.SmtpSandboxProperties;
import io.oryxos.tool.sandbox.SshExecutionProperties;
import io.oryxos.tool.sandbox.SshProcessStarter;
import io.oryxos.tool.sandbox.WhitelistSandbox;
import io.oryxos.tool.sandbox.WorkspacePathMapper;
import io.oryxos.tool.web.DuckDuckGoSearchProvider;
import java.net.http.HttpClient;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.WebApplicationContext;

/**
 * 重命令（chat/serve/gateway）的 Spring 装配。轻命令不进这里（课件坑二：为列个目录不值得等 4 秒）。
 *
 * <p>课件坑四：{@code scanBasePackages} 只管普通 Bean，不会带动 JPA 仓库与实体扫描跟着跨模块——
 * 存储在独立模块（io.oryxos.storage），必须显式 @EnableJpaRepositories + @EntityScan， 否则 "Found 0 JPA repository
 * interfaces"，审计与会话静默写不进去。
 *
 * <p>运行链全部 @Bean 显式装配：16/17 节交付的类保持纯 POJO 零框架依赖；Provider 显式映射（宪法 III）。
 */
@SpringBootApplication(scanBasePackages = "io.oryxos")
@EnableJpaRepositories(basePackages = "io.oryxos.storage")
@EntityScan(basePackages = "io.oryxos.storage")
@EnableConfigurationProperties({
  ProvidersProperties.class,
  FileSandboxProperties.class,
  ShellSandboxProperties.class,
  HttpSandboxProperties.class,
  SmtpSandboxProperties.class,
  ExecutionBackendProperties.class,
  ExecuteCodeProperties.class,
  DelegateAgentProperties.class,
  SshExecutionProperties.class,
  TeamTaskProperties.class,
  A2aProperties.class,
  io.oryxos.core.cluster.ClusterProperties.class,
  io.oryxos.core.policy.ApprovalPolicyProperties.class,
  io.oryxos.core.flow.FlowEngineProperties.class,
  io.oryxos.core.eval.EvalProperties.class,
  io.oryxos.core.cost.CostProperties.class,
  io.oryxos.core.routing.RoutingProperties.class,
  OtelProperties.class
})
public class OryxOsRuntime {

  private static final org.slf4j.Logger LOG =
      org.slf4j.LoggerFactory.getLogger(OryxOsRuntime.class);

  // 工作区根目录默认 ./.oryxos；可用属性 oryxos.root 覆盖（集成测试指向临时工作区，默认行为不变）。
  // 从 Spring Environment 解析（而非 JVM 静态捕获 System property）：使每个上下文各持自己的根，
  // 支持同一 JVM 内多套 hermetic 测试上下文并存（各自的 @DynamicPropertySource / SpringApplicationBuilder 根互不干扰）。
  @org.springframework.beans.factory.annotation.Autowired
  private io.oryxos.core.workspace.WorkspaceStorage workspaceStorage;

  private Path oryxosRoot() {
    return workspaceStorage.root();
  }

  private Path nativeWorkspaceRoot() {
    try {
      return workspaceStorage.nativePath(workspaceStorage.root());
    } catch (java.io.IOException failure) {
      throw new java.io.UncheckedIOException("Workspace execution view unavailable", failure);
    }
  }

  @Bean
  ProviderRegistryValidator providerRegistryValidator() {
    return new ProviderRegistryValidator();
  }

  @Bean
  ProviderRegistryBootstrap providerRegistryBootstrap(ProviderRegistryValidator validator) {
    return new ProviderRegistryBootstrap(validator);
  }

  /** 31 节：Provider 动态注册表（SQLite）。YAML 仅首次播种数据库中缺失且有效的条目；之后数据库为唯一事实源。 */
  @Bean
  ProviderRegistry providerRegistry(
      LlmProviderRepository repository,
      ProvidersProperties properties,
      ProviderRegistryBootstrap bootstrap,
      io.oryxos.core.secret.SecretCipher secretCipher,
      io.oryxos.storage.SecretMigration secretMigration) {
    // 022：注册表收口加解密；依赖 SecretMigration 保证「守卫+存量迁移」先于 YAML 播种与一切读写
    ProviderRegistry registry = new JpaProviderRegistry(repository, secretCipher);
    bootstrap.seedMissing(registry, properties);
    return registry;
  }

  @Bean
  io.oryxos.core.cost.CostLedgerStore costLedgerStore(
      io.oryxos.storage.CostLedgerEntryRepository repository) {
    return new io.oryxos.storage.JpaCostLedgerStore(repository);
  }

  @Bean
  io.oryxos.core.cost.AuditLlmCostSource auditLlmCostSource(LlmCallRepository repository) {
    return new io.oryxos.storage.JpaAuditLlmCostSource(repository);
  }

  @Bean
  io.oryxos.core.cost.CostLedgerService costLedgerService(
      io.oryxos.core.cost.CostProperties costProperties,
      io.oryxos.core.cost.CostLedgerStore costLedgerStore,
      io.oryxos.core.cost.AuditLlmCostSource auditLlmCostSource) {
    return new io.oryxos.core.cost.CostLedgerService(
        costProperties, costLedgerStore, auditLlmCostSource);
  }

  @Bean
  io.oryxos.core.routing.RoutingDecisionStore routingDecisionStore(
      io.oryxos.core.routing.RoutingProperties routingProperties) {
    return new io.oryxos.core.routing.InMemoryRoutingDecisionStore(
        routingProperties.getDecisionLogSize());
  }

  @Bean
  io.oryxos.core.routing.ModelRoutingService modelRoutingService(
      io.oryxos.core.routing.RoutingProperties routingProperties,
      io.oryxos.core.routing.RoutingDecisionStore routingDecisionStore,
      PricingStore pricingStore,
      io.oryxos.core.cost.CostLedgerService costLedgerService) {
    io.oryxos.core.routing.ModelRoutingService svc =
        new io.oryxos.core.routing.ModelRoutingService(
            routingProperties, routingDecisionStore, pricingStore);
    svc.setCostLedgerService(costLedgerService);
    return svc;
  }

  @Bean
  LlmCallAuditor llmCallAuditor(
      LlmCallRepository repository,
      io.oryxos.core.cost.CostLedgerService costLedgerService,
      PricingStore pricingStore) {
    LlmCallAuditor jpa = new JpaLlmCallAuditor(repository);
    return new io.oryxos.core.cost.CostAwareLlmCallAuditor(jpa, costLedgerService, pricingStore);
  }

  @Bean
  ToolInvocationAuditor toolInvocationAuditor(
      ToolInvocationRepository repository,
      io.oryxos.core.cost.CostLedgerService costLedgerService) {
    ToolInvocationAuditor jpa = new JpaToolInvocationAuditor(repository);
    return new io.oryxos.core.cost.CostAwareToolInvocationAuditor(jpa, costLedgerService);
  }

  @Bean
  PricingStore pricingStore(LlmPricingRepository repository) {
    return new JpaPricingStore(repository);
  }

  /** 022：主密钥两档解析（ORYXOS_MASTER_KEY 优先，缺省 {oryxos.root}/master.key）。首启自动生成的那把先只在内存里。 */
  @Bean
  io.oryxos.core.secret.MasterKeyResolver masterKeyResolver() {
    return new io.oryxos.core.secret.MasterKeyResolver(oryxosRoot());
  }

  /** 022：落库凭证加解密（cipher 用启动期解析出的钥匙；此时它可能还没落盘，见下面的 secretMigration）。 */
  @Bean
  io.oryxos.core.secret.SecretCipher secretCipher(
      io.oryxos.core.secret.MasterKeyResolver masterKeyResolver) {
    return new io.oryxos.core.secret.LocalMasterKeyCipher(
        masterKeyResolver.resolveForStartup().key());
  }

  /**
   * 022：存量明文迁移 + 密钥守卫（幂等；密钥不匹配拒启指路）。025 起表结构由 Flyway 收敛，迁移完才跑。
   *
   * <p>顺序即契约：<b>守卫 → 首启新钥匙落盘 → 迁移明文</b>。反过来的「先落盘、再守卫」会在钥匙丢失时留下一个刚生成的、 解不开任何东西的
   * master.key，拒启提示让运维去「找回原密钥」时，他会找到一个文件——那正是本次启动自己写的。
   */
  @Bean
  @DependsOn("flywayInitializer")
  io.oryxos.storage.SecretMigration secretMigration(
      LlmProviderRepository providerRepository,
      NotifyChannelRepository channelRepository,
      io.oryxos.core.secret.SecretCipher secretCipher,
      io.oryxos.core.secret.MasterKeyResolver masterKeyResolver) {
    io.oryxos.storage.SecretMigration migration =
        new io.oryxos.storage.SecretMigration(providerRepository, channelRepository, secretCipher);
    try {
      migration.guard();
    } catch (IllegalStateException refusal) {
      // 拒绝启动时把「这次到底发生了什么」补上：钥匙是哪来的、有没有落下新文件
      throw new IllegalStateException(
          refusal.getMessage() + "\n" + keyRefusalAdvice(masterKeyResolver), refusal);
    }
    masterKeyResolver.persistIfGenerated(); // 守卫通过才落盘：首启的新钥匙此时才存在
    migration.migratePlaintext();
    return migration;
  }

  /** 拒启时按钥匙来源补一句运维看得懂的说明（尤其别让「找回 master.key」指向本次自己生成的文件）。 */
  private static String keyRefusalAdvice(
      io.oryxos.core.secret.MasterKeyResolver masterKeyResolver) {
    io.oryxos.core.secret.MasterKeyResolver.ResolvedMasterKey resolved =
        masterKeyResolver.resolveForStartup();
    java.nio.file.Path keyFile = masterKeyResolver.keyFile();
    return switch (resolved.origin()) {
      case ENV ->
          "本次启动使用的密钥来自 "
              + io.oryxos.core.secret.MasterKeyResolver.ENV_VAR
              + " 环境变量，它解不开库里的密文：请确认变量值是否被更换，找回与库匹配的原密钥。";
      case FILE -> "本次启动使用的密钥来自 " + keyFile + "：文件存在但内容与库中密文不匹配。请找回与库匹配的原密钥。";
      case GENERATED ->
          "本次启动 "
              + io.oryxos.core.secret.MasterKeyResolver.ENV_VAR
              + " 未设置、"
              + keyFile
              + " 也不存在，临时生成的密钥没有写入磁盘——该文件现在不存在，不要去那里找原密钥。"
              + "若你手上有原密钥的备份，请从备份取回；不要为了重新生成而删除备份。"
              + "恢复：从备份取回原密钥（设置 "
              + io.oryxos.core.secret.MasterKeyResolver.ENV_VAR
              + " 或放回 "
              + keyFile
              + "），或经管理台删除并重新录入凭证。";
    };
  }

  /** 023：业务指标——serve 场景（actuator 在类路径且有 MeterRegistry）落 Micrometer；chat 等无监控上下文 NOOP 兜底。 */
  @Bean
  io.oryxos.core.metrics.MetricsRecorder metricsRecorder(
      org.springframework.beans.factory.ObjectProvider<io.micrometer.core.instrument.MeterRegistry>
          meterRegistry) {
    io.micrometer.core.instrument.MeterRegistry registry = meterRegistry.getIfAvailable();
    return registry == null
        ? io.oryxos.core.metrics.MetricsRecorder.NOOP
        : new MicrometerMetricsRecorder(registry);
  }

  @Bean
  ProviderService providerService(
      ProviderRegistry providerRegistry,
      LlmCallAuditor auditor,
      PricingStore pricingStore,
      io.oryxos.core.metrics.MetricsRecorder metricsRecorder,
      io.oryxos.core.metrics.SpanRecorder spanRecorder,
      io.oryxos.core.cost.CostLedgerService costLedgerService,
      io.oryxos.core.routing.ModelRoutingService modelRoutingService) {
    // 动态解析（31 节）：按名从注册表取参数、经工厂即时建/缓存 ChatModel（宪法 III 显式映射，只是运行时可变）
    ProviderChatModelFactory factory = new ProviderChatModelFactory();
    SpringAiProviderServiceImpl service =
        new SpringAiProviderServiceImpl(
            providerRegistry,
            def -> factory.buildOne(def.name(), def.apiKey(), def.baseUrl()),
            new ToolSchemaAdapter(),
            auditor,
            pricingStore,
            metricsRecorder); // 023：LLM 调用/token/切换指标
    service.setSpanRecorder(spanRecorder); // 039：LLM span（未配 otel.endpoint 时为 NOOP）
    service.setCostLedgerService(costLedgerService); // 050 / #476
    service.setModelRoutingService(modelRoutingService); // 051 / #477
    return service;
  }

  @Bean
  AgentLoader agentLoader(ProviderRegistry providerRegistry, Map<String, OryxTool> tools) {
    // 29 节：一个目录 = 一个 Agent——扫 .oryxos/agents/ 逐个 AGENT.md 派生 Profile。
    // provider 名单用注册表实时视图：运行时新增 provider 后，新建/改的 Agent 立刻能引用它（不拍照）。
    return new AgentLoader(
        oryxosRoot().resolve("agents"), liveProviderNames(providerRegistry), tools.keySet());
  }

  /** provider 名的实时视图（backed by 注册表）：增删 provider 立即反映到 Agent 派生校验。 */
  private static java.util.Set<String> liveProviderNames(ProviderRegistry registry) {
    return new java.util.AbstractSet<>() {
      @Override
      public boolean contains(Object o) {
        return (o instanceof String) && registry.exists((String) o);
      }

      @Override
      public java.util.Iterator<String> iterator() {
        return registry.list().stream().map(ProviderDef::name).iterator();
      }

      @Override
      public int size() {
        return registry.list().size();
      }
    };
  }

  @Bean
  ProfileRegistry profileRegistry(
      AgentLoader agentLoader, AgentSkillStartupReport ignoredSkillStartupReport) {
    // 启动全量扫；30 节 WorkspaceWatcher 负责启动后的实时变更（同一段 register）
    return agentLoader.loadAll();
  }

  @Bean
  AgentStore agentStore() {
    return new AgentStore(oryxosRoot());
  }

  /** 025 人格库：默认人格预设目录（12 个 agency-agents-zh 专家源文件随 jar 内置，Web/CLI 导入的预置内容种子）。 */
  @Bean
  PersonaPresetCatalog personaPresetCatalog() {
    return new PersonaPresetCatalog();
  }

  /** 025 人格库：自定义人格的工作区 store（{@code .oryxos/personas/} 扁平 .md，只放用户自建，不播种内置）。 */
  @Bean
  PersonaStore personaStore() {
    return new PersonaStore(oryxosRoot());
  }

  /** 025 人格库：只读内置 + 可 CRUD 自定义的统一编排（copy-in 模板库，仍非按名引用的人格市场）。 */
  @Bean
  PersonaService personaService(
      PersonaPresetCatalog personaPresetCatalog,
      PersonaStore personaStore,
      io.oryxos.core.cluster.WorkspaceVersionNotifier workspaceVersionNotifier) {
    PersonaService service = new PersonaService(personaPresetCatalog, personaStore);
    service.setWorkspaceVersionNotifier(workspaceVersionNotifier);
    return service;
  }

  /** 30 节：Agent 生命周期编排。创建脚手架的 AGENT.md 模板里 provider 缺省取最终注册表按名称大小写不敏感的最小项。 */
  @Bean
  AgentLifecycleService agentLifecycleService(
      AgentLoader agentLoader,
      ProfileRegistry profileRegistry,
      AgentScheduler agentScheduler,
      AgentStore agentStore,
      ProviderService providerService,
      ProviderRegistry providerRegistry,
      Map<String, OryxTool> tools,
      NotifyChannelRegistry notifyChannelRegistry,
      io.oryxos.core.mcp.McpServerAdmin mcpServerAdmin,
      SkillRegistry skillRegistry,
      AgentSkillBindingService skillBindings,
      SkillCatalog skillCatalog,
      io.oryxos.core.knowledge.KnowledgeService knowledgeService,
      io.oryxos.core.cluster.WorkspaceVersionNotifier workspaceVersionNotifier,
      @Value("${oryxos.author.provider:}") String authorProvider,
      @Value("${oryxos.author.model:}") String authorModel) {
    String defaultProvider =
        providerRegistry.list().stream()
            .map(ProviderDef::name)
            .filter(name -> name != null && !name.isBlank())
            // 大小写不敏感取最小项：ASCII 排序会先排大写，让「大写开头的本地 provider（如 Qwen3.8-27B-gptq-w4a16）」
            // 顶掉真正的默认 deepseek——这里统一按大小写无关的最小名取确定性默认。
            .min(String::compareToIgnoreCase)
            .orElse(null);
    // 生成用 provider 缺省取最终注册表的确定性默认；显式 oryxos.author.provider 仍按原行为覆盖。
    String genProvider =
        authorProvider == null || authorProvider.isBlank() ? defaultProvider : authorProvider;
    // 30 节：把真实工具清单 + notify 渠道注入作者提示词，让"一句话生成"只用真实能力、可直接运行
    // 31 节：再把已连接 MCP server 目录也喂给它，生成的 AGENT.md 才可能正确带上 mcp_servers
    // 014：再把已有知识库名单（name → description）也喂给它，生成的草稿才可能带出正确的绑定建议（FR-018）
    AgentLifecycleService service =
        new AgentLifecycleService(
            agentLoader,
            profileRegistry,
            agentScheduler,
            agentStore,
            providerService,
            defaultProvider,
            genProvider,
            authorModel,
            tools,
            notifyChannelRegistry,
            mcpServerAdmin,
            skillRegistry,
            skillBindings,
            skillCatalog,
            () ->
                knowledgeService.listBases().stream()
                    .collect(
                        java.util.stream.Collectors.toMap(
                            io.oryxos.core.knowledge.model.KnowledgeBaseInfo::name,
                            io.oryxos.core.knowledge.model.KnowledgeBaseInfo::description,
                            (a, b) -> a,
                            java.util.LinkedHashMap::new)));
    service.setWorkspaceVersionNotifier(workspaceVersionNotifier);
    return service;
  }

  /**
   * 039：trace span 导出——endpoint 未配置（默认）注入 NOOP：零 SDK 初始化零连接零导出（FR-008）； 配置后 OTLP gRPC 批量导出，traceId
   * 与 021 审计同源。destroyMethod 自动识别 close（flush + shutdown）。
   */
  @Bean
  io.oryxos.core.metrics.SpanRecorder spanRecorder(OtelProperties otelProperties) {
    if (!otelProperties.enabled()) {
      return io.oryxos.core.metrics.SpanRecorder.NOOP;
    }
    io.opentelemetry.exporter.otlp.trace.OtlpGrpcSpanExporter exporter =
        io.opentelemetry.exporter.otlp.trace.OtlpGrpcSpanExporter.builder()
            .setEndpoint(otelProperties.getEndpoint())
            .build();
    return new OtelSpanRecorder(
        io.opentelemetry.sdk.trace.export.BatchSpanProcessor.builder(exporter).build(),
        otelProperties.getSamplerRatio());
  }

  /** 027 FR-011：手动刷新工作区——集群档 bump 全域（副本轮询生效）；单机档本地全量重载。 */
  @Bean
  io.oryxos.core.cluster.WorkspaceRefreshService workspaceRefreshService(
      io.oryxos.core.cluster.ClusterProperties clusterProperties,
      io.oryxos.core.cluster.WorkspaceVersionNotifier workspaceVersionNotifier,
      AgentLifecycleService agentLifecycleService,
      SkillRegistry skillRegistry,
      SkillLoader skillLoader,
      io.oryxos.knowledge.index.KnowledgeIndexService knowledgeIndexService) {
    Runnable localReload =
        () -> {
          agentLifecycleService.reconcileAll();
          skillRegistry.replaceAll(skillLoader.loadAll().all());
          java.nio.file.Path knowledgeDir = oryxosRoot().resolve("knowledge");
          if (java.nio.file.Files.isDirectory(knowledgeDir)) {
            try (java.util.stream.Stream<java.nio.file.Path> bases =
                java.nio.file.Files.list(knowledgeDir)) {
              bases
                  .filter(java.nio.file.Files::isDirectory)
                  .sorted()
                  .forEach(
                      base -> knowledgeIndexService.reconcile(String.valueOf(base.getFileName())));
            } catch (java.io.IOException e) {
              throw new java.io.UncheckedIOException("刷新时扫描知识库目录失败", e);
            }
          }
        };
    return new io.oryxos.core.cluster.WorkspaceRefreshService(
        clusterProperties.isEnabled(), workspaceVersionNotifier, localReload);
  }

  /** 027：工作区版本总线的写端——集群档递增对应域版本号（自吞异常不影响写路径主链路），单机档 NOOP 零写入。 */
  @Bean
  io.oryxos.core.cluster.WorkspaceVersionNotifier workspaceVersionNotifier(
      io.oryxos.core.cluster.ClusterProperties clusterProperties,
      io.oryxos.core.cluster.CoordinationStore coordinationStore) {
    if (!clusterProperties.isEnabled()) {
      return io.oryxos.core.cluster.WorkspaceVersionNotifier.NOOP;
    }
    String owner = clusterProperties.owner();
    org.slf4j.Logger notifierLog =
        org.slf4j.LoggerFactory.getLogger(io.oryxos.core.cluster.WorkspaceVersionNotifier.class);
    return domain -> {
      try {
        coordinationStore.bumpWorkspaceVersion(domain, owner);
      } catch (RuntimeException e) {
        // 静态消息 + throwable：不拼动态串（CRLF 纪律）；domain 见异常堆栈上下文
        notifierLog.warn("工作区版本号递增失败（其他副本感知将延迟到下次变更/手动刷新）", e);
      }
    };
  }

  /** 30 节 WorkspaceWatcher 专用守护线程执行器（跟 25 节调度线程池同类，不手工 new Thread）。 */
  @Bean
  ThreadPoolTaskExecutor workspaceWatcherExecutor() {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(1);
    executor.setMaxPoolSize(1);
    executor.setThreadNamePrefix("oryxos-workspace-watcher-");
    executor.setDaemon(true); // chat 跑完进程要能退出；serve/gateway 常驻靠主线程保活
    executor.initialize();
    return executor;
  }

  /**
   * #332：ContextClosedEvent 先于 SmartLifecycle 停机发布（AbstractApplicationContext.doClose 顺序）， 在此关闭两个
   * WatchService → 监听循环退出 → 执行器「运行中任务数」归零 → 其 stop 回调即时触发， 生命周期停机不再等满 30s latch 超时。不关的话
   * watchService.take() 无事件/中断/关闭三者不醒。
   */
  @Bean
  ApplicationListener<ContextClosedEvent> watcherGracefulShutdown(
      org.springframework.beans.factory.ObjectProvider<WorkspaceWatcher> workspaceWatcher,
      org.springframework.beans.factory.ObjectProvider<io.oryxos.knowledge.watch.KnowledgeWatcher>
          knowledgeWatcher,
      org.springframework.beans.factory.ObjectProvider<
              io.oryxos.core.cluster.WorkspaceVersionPoller>
          workspaceVersionPoller) {
    return event -> {
      workspaceWatcher.ifAvailable(WorkspaceWatcher::stop);
      knowledgeWatcher.ifAvailable(io.oryxos.knowledge.watch.KnowledgeWatcher::stop);
      workspaceVersionPoller.ifAvailable(io.oryxos.core.cluster.WorkspaceVersionPoller::stop);
    };
  }

  /**
   * 30 节：实时监听 .oryxos/agents/——守护线程上跑监听循环，启动后的变更走同一段 register。027：集群档不装配（NFS 上 inotify
   * 不可靠，改走版本号轮询）。
   */
  @Bean(initMethod = "start")
  @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
      name = "oryxos.cluster.enabled",
      havingValue = "false",
      matchIfMissing = true)
  WorkspaceWatcher workspaceWatcher(
      AgentLifecycleService agentLifecycleService,
      ThreadPoolTaskExecutor workspaceWatcherExecutor) {
    return new WorkspaceWatcher(agentLifecycleService, oryxosRoot(), workspaceWatcherExecutor);
  }

  /**
   * 027：集群档文件面变更感知——「DB 作通知总线、文件作内容载体」的消费端：agents 域全量对账、 skills 域整体重扫替换、personas 域按需读盘无注册表（no-op）、
   * knowledge 域失效代次缓存。 单机档不装配（watcher 原样，FR-003/FR-010）。
   */
  @Bean(initMethod = "start")
  @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
      name = "oryxos.cluster.enabled",
      havingValue = "true")
  io.oryxos.core.cluster.WorkspaceVersionPoller workspaceVersionPoller(
      io.oryxos.core.cluster.CoordinationStore coordinationStore,
      io.oryxos.core.cluster.ClusterProperties clusterProperties,
      ThreadPoolTaskScheduler taskScheduler,
      AgentLifecycleService agentLifecycleService,
      SkillRegistry skillRegistry,
      SkillLoader skillLoader,
      io.oryxos.knowledge.index.KnowledgeIndexService knowledgeIndexService,
      io.oryxos.core.metrics.MetricsRecorder metricsRecorder) {
    io.oryxos.core.cluster.WorkspaceVersionPoller poller =
        new io.oryxos.core.cluster.WorkspaceVersionPoller(
            coordinationStore, clusterProperties, taskScheduler);
    poller.setMetricsRecorder(metricsRecorder);
    poller.register("agents", agentLifecycleService::reconcileAll);
    poller.register("skills", () -> skillRegistry.replaceAll(skillLoader.loadAll().all()));
    poller.register("personas", () -> {}); // 按需读盘域：共享卷可见即生效（R2 裁决）
    poller.register("knowledge", knowledgeIndexService::invalidateGenerationCache);
    return poller;
  }

  @Bean
  ContextLoader contextLoader(
      AgentSkillBindingService skillBindings,
      io.oryxos.core.knowledge.KnowledgeBindingService knowledgeBindings) {
    return new ContextLoader(oryxosRoot(), skillBindings, knowledgeBindings);
  }

  // ---- 014 知识库：契约在 core、实现经 oryxos-knowledge、按名注册（宪法 III 同款哲学）----

  @Bean
  io.oryxos.core.knowledge.KnowledgeBindingService knowledgeBindingService() {
    return new io.oryxos.core.knowledge.KnowledgeBindingService(oryxosRoot());
  }

  /** 向量索引存储可插拔位（research D1）：默认 sqlite；未知档位明确报错不静默降级。 */
  @Bean
  io.oryxos.knowledge.store.ChunkStore chunkStore(
      @Value("${knowledge.store:sqlite}") String store,
      io.oryxos.storage.KnowledgeDocumentRepository documentRepository,
      io.oryxos.storage.KnowledgeChunkRepository chunkRepository) {
    return switch (store) {
      case "sqlite" ->
          new io.oryxos.knowledge.store.SqliteChunkStore(documentRepository, chunkRepository);
      case "memory" -> new io.oryxos.knowledge.store.InMemoryChunkStore(); // 测试/演示档，重启即失
      default ->
          throw new IllegalStateException("未知的 knowledge.store: " + store + "（支持 sqlite / memory）");
    };
  }

  /**
   * embedding 供给者（015 起全局共享：知识与记忆同用一套向量化配置）：按名从 Provider 注册表取凭证即时构造并缓存。 配置键 {@code
   * embedding.provider/model}，为空时回读旧键 {@code knowledge.embedding.*}（FR-015 兼容别名，
   * 存量部署零改动）。未配置不静默回退——lazy 抛可读异常，由检索降级/导入报错消化（FR-013）。
   */
  @Bean
  java.util.function.Supplier<io.oryxos.core.embedding.TextEmbedder> textEmbedderSupplier(
      ProviderRegistry providerRegistry,
      @Value("${embedding.provider:${knowledge.embedding.provider:}}") String embeddingProvider,
      @Value("${embedding.model:${knowledge.embedding.model:}}") String embeddingModel) {
    io.oryxos.provider.ProviderEmbeddingModelFactory factory =
        new io.oryxos.provider.ProviderEmbeddingModelFactory();
    java.util.concurrent.atomic.AtomicReference<io.oryxos.core.embedding.TextEmbedder> cache =
        new java.util.concurrent.atomic.AtomicReference<>();
    return () -> {
      io.oryxos.core.embedding.TextEmbedder cached = cache.get();
      if (cached != null) {
        return cached;
      }
      if (embeddingProvider == null || embeddingProvider.isBlank()) {
        throw new IllegalArgumentException(
            "未配置 embedding provider（embedding.provider，兼容旧键 knowledge.embedding.provider）："
                + "向量化不可用，请配置支持 embedding 端点的 provider（如 qwen/zhipu）或 mock");
      }
      ProviderDef def =
          providerRegistry
              .find(embeddingProvider)
              .orElseThrow(
                  () ->
                      new IllegalArgumentException(
                          "embedding provider 不存在于 Provider 注册表: " + embeddingProvider));
      io.oryxos.core.embedding.TextEmbedder built =
          factory.buildOne(def.name(), def.apiKey(), def.baseUrl(), embeddingModel);
      cache.set(built);
      return built;
    };
  }

  @Bean
  io.oryxos.knowledge.index.KnowledgeIndexService knowledgeIndexService(
      io.oryxos.knowledge.store.ChunkStore chunkStore,
      java.util.function.Supplier<io.oryxos.core.embedding.TextEmbedder> textEmbedderSupplier,
      @Qualifier("agentExecutionExecutor") ExecutorService agentExecutionExecutor,
      io.oryxos.core.cluster.ClusterProperties clusterProperties,
      io.oryxos.core.cluster.CoordinationStore coordinationStore,
      io.oryxos.core.metrics.MetricsRecorder metricsRecorder) {
    // 两段式导入的后台段跑在虚拟线程执行器上（宪法 VII：同步代码 + 虚拟线程，无异步编程模型）
    io.oryxos.knowledge.index.KnowledgeIndexService service =
        new io.oryxos.knowledge.index.KnowledgeIndexService(
            oryxosRoot().resolve("knowledge"),
            chunkStore,
            textEmbedderSupplier,
            agentExecutionExecutor);
    // 027：集群档启用索引构建 CAS 认领 + 已提交代次；单机档不启用保持现状零协调读写
    if (clusterProperties.isEnabled()) {
      service.enableClusterCoordination(coordinationStore, clusterProperties);
      service.setMetricsRecorder(metricsRecorder);
    }
    return service;
  }

  @Bean
  io.oryxos.knowledge.LocalKnowledgeBackend localKnowledgeBackend(
      io.oryxos.knowledge.store.ChunkStore chunkStore,
      io.oryxos.knowledge.index.KnowledgeIndexService knowledgeIndexService,
      java.util.function.Supplier<io.oryxos.core.embedding.TextEmbedder> textEmbedderSupplier,
      io.oryxos.core.cluster.WorkspaceVersionNotifier workspaceVersionNotifier) {
    io.oryxos.knowledge.LocalKnowledgeBackend backend =
        new io.oryxos.knowledge.LocalKnowledgeBackend(
            oryxosRoot().resolve("knowledge"),
            chunkStore,
            knowledgeIndexService,
            textEmbedderSupplier);
    backend.setWorkspaceVersionNotifier(workspaceVersionNotifier);
    return backend;
  }

  @Bean
  io.oryxos.core.knowledge.KnowledgeBackendRegistry knowledgeBackendRegistry(
      io.oryxos.knowledge.LocalKnowledgeBackend localKnowledgeBackend) {
    io.oryxos.core.knowledge.KnowledgeBackendRegistry registry =
        new io.oryxos.core.knowledge.KnowledgeBackendRegistry();
    registry.register(localKnowledgeBackend);
    return registry;
  }

  /** 知识库热加载专用守护线程执行器（与 WorkspaceWatcher 同款形态）。 */
  @Bean
  ThreadPoolTaskExecutor knowledgeWatcherExecutor() {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(1);
    executor.setMaxPoolSize(1);
    executor.setThreadNamePrefix("oryxos-knowledge-watcher-");
    executor.setDaemon(true);
    executor.initialize();
    return executor;
  }

  /**
   * FR-010：实时监听 .oryxos/knowledge/——启动全量对账 + 运行中增改删收敛到索引（US4）。 027：集群档不装配（NFS 上 inotify 不可靠；上传经 API
   * 即时索引，直接改盘走手动刷新入口）。
   */
  @Bean(initMethod = "start")
  @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
      name = "oryxos.cluster.enabled",
      havingValue = "false",
      matchIfMissing = true)
  io.oryxos.knowledge.watch.KnowledgeWatcher knowledgeWatcher(
      io.oryxos.knowledge.index.KnowledgeIndexService knowledgeIndexService,
      ThreadPoolTaskExecutor knowledgeWatcherExecutor) {
    return new io.oryxos.knowledge.watch.KnowledgeWatcher(
        oryxosRoot(), knowledgeIndexService, knowledgeWatcherExecutor);
  }

  /**
   * FR-010 集群档启动对账：集群档不装配 {@code KnowledgeWatcher}（NFS 上 inotify 不可靠），但「重启后的首轮对账」不能 因此缺席——被重启打断的
   * PENDING/INDEXING 没有在飞任务，也没有别的机制把它拉回终态（手动刷新的运行中对账把 PENDING 视为在飞，不算差异），只能整库 rebuild。单机档由 watcher
   * 的启动对账负责，两条路径各恰好一次。
   */
  @Bean
  @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
      name = "oryxos.cluster.enabled",
      havingValue = "true")
  org.springframework.boot.ApplicationRunner clusterKnowledgeStartupReconciler(
      io.oryxos.knowledge.index.KnowledgeIndexService knowledgeIndexService) {
    io.oryxos.knowledge.watch.KnowledgeBaseReconciler reconciler =
        new io.oryxos.knowledge.watch.KnowledgeBaseReconciler(knowledgeIndexService);
    return args -> reconciler.reconcileAll(oryxosRoot().resolve("knowledge"));
  }

  @Bean
  io.oryxos.core.knowledge.KnowledgeService knowledgeService(
      io.oryxos.core.knowledge.KnowledgeBindingService knowledgeBindingService,
      io.oryxos.core.knowledge.KnowledgeBackendRegistry knowledgeBackendRegistry) {
    return new io.oryxos.core.knowledge.KnowledgeServiceImpl(
        oryxosRoot().resolve("knowledge"), knowledgeBindingService, knowledgeBackendRegistry);
  }

  @Bean
  SkillStore skillStore() {
    return new SkillStore(oryxosRoot());
  }

  @Bean
  SkillLoader skillLoader() {
    return new SkillLoader(oryxosRoot().resolve("skills"));
  }

  /** 32 节：启动全量扫 .oryxos/skills/ 建全局 Skill 索引（CRUD 与它共用同一份注册表）。 */
  @Bean
  SkillRegistry skillRegistry(SkillLoader skillLoader) {
    return skillLoader.loadAll();
  }

  @Bean
  AgentSkillBindingService agentSkillBindingService(
      SkillLoader skillLoader,
      io.oryxos.core.cluster.WorkspaceVersionNotifier workspaceVersionNotifier) {
    AgentSkillBindingService service = new AgentSkillBindingService(oryxosRoot(), skillLoader);
    service.setWorkspaceVersionNotifier(workspaceVersionNotifier);
    return service;
  }

  @Bean
  SkillCatalog skillCatalog(SkillRegistry skillRegistry) {
    return new InstalledSkillCatalog(skillRegistry);
  }

  /** 32 节：全局 Skill 库 CRUD；启动播种内置 Skill（report-format，幂等——用户改过不覆盖）。 */
  @Bean
  SkillService skillService(
      SkillStore skillStore,
      SkillRegistry skillRegistry,
      SkillLoader skillLoader,
      AgentSkillBindingService skillBindings,
      io.oryxos.core.cluster.WorkspaceVersionNotifier workspaceVersionNotifier) {
    SkillService service = new SkillService(skillStore, skillRegistry, skillLoader, skillBindings);
    service.setWorkspaceVersionNotifier(workspaceVersionNotifier);
    service.seedBuiltins();
    return service;
  }

  @Bean
  AgentSkillStartupReport agentSkillStartupReport(
      SkillService ignoredSeededSkills, AgentSkillBindingService skillBindings) {
    return new AgentSkillMigrationService(oryxosRoot(), skillBindings).migrateAll();
  }

  /** 31 节：Sandbox 白名单持久化（SQLite）。运行时增删写穿落库、重启保留。 */
  @Bean
  SandboxWhitelistStore sandboxWhitelistStore(SandboxWhitelistRepository repository) {
    return new JpaSandboxWhitelistStore(repository);
  }

  @Bean
  WhitelistSandbox sandbox(
      SandboxWhitelistStore whitelistStore,
      FileSandboxProperties fileProps,
      ShellSandboxProperties shellProps,
      HttpSandboxProperties httpProps,
      SmtpSandboxProperties smtpProps) {
    // 24 节：真正的白名单校验（宪法 VI 第一档）。空列表 = deny-all。
    // 返回具体类型（而非 Sandbox 接口）：同一实例既是校验墙 Sandbox 又是可管理白名单 SandboxWhitelist，
    // 具体类型让 Spring 同时按两个接口装配（工具注 Sandbox，Web 管理端点注 SandboxWhitelist）。
    // 31 节：从库恢复已落库的三类白名单；运行时增删由 WhitelistSandbox 写穿落库。
    WhitelistSandbox whitelist = new WhitelistSandbox(whitelistStore);
    // 启动播种：把 config/application.yml 的三类白名单插进来（经 add → 幂等 + 落库；库里已有的不重复）。
    // 通过 add 而非直接写库，确保 FILE 的规范形（绝对路径）与 list/删除对齐。
    nullToEmpty(fileProps.allowedPaths()).forEach(p -> whitelist.add(Category.FILE, p));
    nullToEmpty(shellProps.allowedCommands()).forEach(c -> whitelist.add(Category.SHELL, c));
    nullToEmpty(httpProps.allowedDomains()).forEach(d -> whitelist.add(Category.HTTP, d));
    nullToEmpty(smtpProps.allowedEndpoints()).forEach(e -> whitelist.add(Category.SMTP, e));
    // 工作区根永远是 Agent 的家：随 oryxos.root 自动纳入文件白名单（幂等 + 落库）。
    whitelist.add(Category.FILE, workspaceStorage.root().toString());
    whitelist.add(Category.FILE, nativeWorkspaceRoot().toString());
    return whitelist;
  }

  private static List<String> nullToEmpty(List<String> list) {
    return list == null ? List.of() : list;
  }

  /** 工具 HTTP 连接超时（秒）的系统属性名：默认 10，{@code -Doryxos.tool.http.connect-timeout-seconds=N} 覆盖。 */
  static final String TOOL_HTTP_CONNECT_TIMEOUT_PROP = "oryxos.tool.http.connect-timeout-seconds";

  /** 工具 HTTP 读取超时（秒）的系统属性名：默认 30，{@code -Doryxos.tool.http.read-timeout-seconds=N} 覆盖。 */
  static final String TOOL_HTTP_READ_TIMEOUT_PROP = "oryxos.tool.http.read-timeout-seconds";

  private static final long DEFAULT_TOOL_HTTP_CONNECT_TIMEOUT_SECONDS = 10;
  private static final long DEFAULT_TOOL_HTTP_READ_TIMEOUT_SECONDS = 30;

  /**
   * 工具 HTTP 请求工厂：连接/读取超时可经系统属性覆盖，防止远端挂死时永久阻塞 Agent 调用。
   *
   * <p>提取为 static 方法便于单测直接验证超时行为（无需启 Spring 容器），模式同 {@code
   * ProviderChatModelFactory.timeoutFactory()}。
   *
   * <p>同时 {@code followRedirects(NEVER)}：默认 NORMAL 会跟随 302；Mem0 等客户端会附带 {@code
   * Authorization}/{@code X-API-Key}，恶意或被劫持的 {@code memory.mem0.base-url} 可把请求拐到内网/元数据。
   */
  static JdkClientHttpRequestFactory toolHttpRequestFactory() {
    Duration connectTimeout =
        Duration.ofSeconds(
            Long.getLong(
                TOOL_HTTP_CONNECT_TIMEOUT_PROP, DEFAULT_TOOL_HTTP_CONNECT_TIMEOUT_SECONDS));
    Duration readTimeout =
        Duration.ofSeconds(
            Long.getLong(TOOL_HTTP_READ_TIMEOUT_PROP, DEFAULT_TOOL_HTTP_READ_TIMEOUT_SECONDS));
    JdkClientHttpRequestFactory factory =
        new JdkClientHttpRequestFactory(
            HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build());
    factory.setReadTimeout(readTimeout);
    return factory;
  }

  @Bean
  RestClient restClient() {
    return RestClient.builder().requestFactory(toolHttpRequestFactory()).build();
  }

  /** 长期记忆后端：按 memory.backend 选一档（默认 markdown）——这是第 21/22 节"接口墙"的装配落点。 */
  @Bean
  LongTermMemoryStore longTermMemoryStore(
      @org.springframework.beans.factory.annotation.Value("${memory.backend:markdown}")
          String backend,
      MemoryEntryRepository memoryEntryRepository,
      RestClient restClient,
      @org.springframework.beans.factory.annotation.Value("${memory.mem0.base-url:}")
          String mem0BaseUrl,
      @org.springframework.beans.factory.annotation.Value("${memory.mem0.user-id:oryxos}")
          String mem0UserId,
      @org.springframework.beans.factory.annotation.Value("${memory.mem0.api-key:}")
          String mem0ApiKey) {
    return switch (backend) {
      case "sqlite" -> new SqliteMemoryStore(memoryEntryRepository);
      case "mem0" ->
          new Mem0MemoryStore(
              restClient.mutate().baseUrl(mem0BaseUrl).build(), mem0UserId, mem0ApiKey);
      case "markdown" -> new MarkdownMemoryStore(oryxosRoot());
      // 026 顺修：未知值曾静默回落 markdown——配置了却不生效比启动失败更危险（knowledge.store 同口径）
      default ->
          throw new IllegalStateException(
              "未知的 memory.backend: " + backend + "（支持 markdown / sqlite / mem0）");
    };
  }

  /**
   * 015 检索装配（FR-001/013）：embedding 未配置 = 纯关键词旧行为（SC-002 字节级兼容）；已配置 = 三路加权引擎 + 有界异步向量索引（延迟解析
   * embedder——配置错误在调用点转可读降级，不阻断启动）。
   */
  @Bean
  MemoryServiceImpl memoryService(
      LongTermMemoryStore store,
      io.oryxos.storage.MemoryVectorRepository memoryVectorRepository,
      java.util.function.Supplier<io.oryxos.core.embedding.TextEmbedder> textEmbedderSupplier,
      @Value("${embedding.provider:${knowledge.embedding.provider:}}") String embeddingProvider,
      @Value("${memory.recall.weight.semantic:1.0}") double semanticWeight,
      @Value("${memory.recall.weight.keyword:1.0}") double keywordWeight,
      @Value("${memory.recall.weight.recency:1.0}") double recencyWeight,
      @Value("${memory.recall.top-k:20}") int recallTopK) {
    if (embeddingProvider == null || embeddingProvider.isBlank()) {
      return new MemoryServiceImpl(store);
    }
    io.oryxos.core.embedding.TextEmbedder embedder =
        new io.oryxos.memory.DeferredTextEmbedder(textEmbedderSupplier);
    double[] weights = {semanticWeight, keywordWeight, recencyWeight};
    return new MemoryServiceImpl(
        store,
        new io.oryxos.memory.MemoryRecallEngine(
            memoryVectorRepository, embedder, weights, recallTopK),
        io.oryxos.memory.MemoryVectorIndex.withBoundedExecutor(memoryVectorRepository, embedder));
  }

  /** 015 FR-007/SC-006：启动对账——每个已知 Agent + 全局作用域各一次；失败仅告警（索引随写入或下次启动追齐）。 */
  @Bean
  @edu.umd.cs.findbugs.annotations.SuppressFBWarnings(
      value = "CRLF_INJECTION_LOGS",
      justification = "日志中的作用域名与异常消息已经 sanitizeLog() 消去 CR/LF；taint 分析不跨方法追踪该消毒，故局部抑制")
  org.springframework.boot.ApplicationRunner memoryIndexReconciler(
      MemoryServiceImpl memoryService, ProfileRegistry profileRegistry) {
    return args -> {
      java.util.LinkedHashSet<String> scopes = new java.util.LinkedHashSet<>();
      profileRegistry.all().forEach(profile -> scopes.add(profile.name()));
      scopes.add("__global__");
      for (String scope : scopes) {
        try {
          memoryService.reconcileIndex(scope);
        } catch (RuntimeException e) {
          org.slf4j.LoggerFactory.getLogger(OryxOsRuntime.class)
              .warn(
                  "记忆索引启动对账失败（作用域 {}，随写入/下次启动追齐）: {}",
                  sanitizeLog(scope),
                  sanitizeLog(e.getMessage()));
        }
      }
    };
  }

  /** 日志参数消毒：去掉换行，防日志伪造（CRLF injection）。 */
  private static String sanitizeLog(String value) {
    return value == null ? "" : value.replace('\r', '_').replace('\n', '_');
  }

  /** 31 节：MCP server 配置读写（读写 {@code .oryxos/mcp_servers.yaml}），管理台 CRUD 与启动扫描共用同一份。 */
  @Bean
  McpConfigLoader mcpConfigLoader() {
    return new McpConfigLoader(oryxosRoot().resolve("mcp_servers.yaml"));
  }

  /** 31 节：长驻 bean（而非 toolRegistry() 里的一次性局部变量）——管理台增/删一个 server 靠同一个实例的连接状态。 */
  @Bean(destroyMethod = "closeAll")
  McpClientService mcpClientService(McpConfigLoader mcpConfigLoader) {
    return new McpClientService(mcpConfigLoader);
  }

  /**
   * chat（{@code WebApplicationType.NONE}）读控制台；serve/gateway（Servlet web）无人值守，ask_user 必须立刻报不支持，
   * 绝不能堵在服务端 {@code System.in} 上。
   */
  @Bean
  UserInteraction userInteraction(ApplicationContext applicationContext) {
    return resolveUserInteraction(applicationContext instanceof WebApplicationContext);
  }

  /** 可见给单测：Servlet web → 不支持交互；否则 → 控制台。 */
  static UserInteraction resolveUserInteraction(boolean servletWeb) {
    if (servletWeb) {
      return new UnsupportedUserInteraction();
    }
    return new ConsoleUserInteraction();
  }

  @Bean
  ToolRegistry toolRegistry(
      Sandbox sandbox,
      RestClient restClient,
      MemoryService memoryService,
      NotifyChannelRegistry notifyChannelRegistry,
      McpClientService mcpClientService,
      UserInteraction userInteraction,
      io.oryxos.core.knowledge.KnowledgeService knowledgeService,
      ExecutionBackendProperties executionBackendProperties,
      ExecuteCodeProperties executeCodeProperties,
      SshExecutionProperties sshExecutionProperties,
      DelegateAgentProperties delegateAgentProperties,
      A2aProperties a2aProperties,
      org.springframework.beans.factory.ObjectProvider<A2aRemoteClient> a2aRemoteClientProvider,
      org.springframework.beans.factory.ObjectProvider<ProfileRegistry> profileRegistryProvider,
      org.springframework.beans.factory.ObjectProvider<AgentService> agentServiceProvider) {
    ToolRegistry registry = new ToolRegistry();
    // 内置工具走 @Tool 注解管道（schema 自动生成，宪法 II 第二件事）
    registry.registerAnnotated(
        new FileTools(sandbox, workspaceStorage)); // read/write/list/edit/grep/glob
    // 024：执行后端按档位装配（local=现状零变化 / docker=短命容器），白名单 enforce 仍在工具内部前置（FR-007）；
    // US2：全局档为基线，frontmatter sandbox 段按 Agent 覆写（D8 收敛在 AgentAwareProcessStarter）。
    // ProfileRegistry 走 ObjectProvider 惰性解析——直接注入会成环：
    // toolRegistry → profileRegistry → agentLoader → tools → toolRegistry（E2E 实证）；
    // shell 首次执行时上下文必然就绪，getIfAvailable 安全。
    ProcessStarter shellStarter =
        new AgentAwareProcessStarter(
            executionBackendProperties,
            agentName -> {
              ProfileRegistry profiles = profileRegistryProvider.getIfAvailable();
              return profiles == null
                  ? null
                  : profiles.get(agentName).map(Profile::sandbox).orElse(null);
            },
            new LocalProcessStarter(),
            effective ->
                new DockerProcessStarter(
                    effective,
                    new WorkspacePathMapper(nativeWorkspaceRoot()),
                    CidfileProcessWrapper.dockerCliKiller()),
            () -> new SshProcessStarter(sshExecutionProperties));
    registry.registerAnnotated(new ShellTools(sandbox, shellStarter, workspaceStorage));
    registry.registerAnnotated(
        new ExecuteCodeTools(
            sandbox, shellStarter, executionBackendProperties, executeCodeProperties.enabled()));
    registry.registerAnnotated(
        new DelegateAgentTools(
            (agent, msg, caps) -> {
              AgentService svc = agentServiceProvider.getObject();
              return svc.processStateless(agent, msg, caps);
            },
            delegateAgentProperties.enabled(),
            delegateAgentProperties.maxDepth()));
    A2aRemoteClient a2aRemote = a2aRemoteClientProvider.getIfAvailable();
    if (a2aRemote != null) {
      registry.registerAnnotated(new A2aSendTools(a2aRemote, a2aProperties.enabled()));
    }
    registry.registerAnnotated(
        new HttpTools(
            sandbox, restClient, workspaceStorage)); // + http_request/fetch_webpage/download_file
    registry.registerAnnotated(new UtilTools()); // current_time / json_extract（纯计算，无沙箱）
    registry.registerAnnotated(
        new WebSearchTools(sandbox, new DuckDuckGoSearchProvider(restClient, sandbox)));
    registry.registerAnnotated(
        new FormatTools(sandbox)); // format_sql / export_excel（写路径过 FILE 白名单）
    // chat → ConsoleUserInteraction；serve/gateway → UnsupportedUserInteraction（见 userInteraction
    // bean）
    registry.registerAnnotated(new InteractionTools(userInteraction));
    // notify（19 节 OryxTool 形态）直接注册——渠道实现按 channelType 路由；出网经 NotifyPoster 逐跳复检白名单
    NotifyPoster notifyPoster = new NotifyPoster(sandbox);
    Map<String, NotifyChannelAdapter> notifyAdapters = new LinkedHashMap<>();
    notifyAdapters.put("webhook", new WebhookNotifyAdapter(notifyPoster));
    notifyAdapters.put("wecom", new WeComNotifyAdapter(notifyPoster));
    notifyAdapters.put("feishu", new FeishuNotifyAdapter(notifyPoster));
    notifyAdapters.put("dingtalk", new DingTalkNotifyAdapter(notifyPoster));
    notifyAdapters.put("email", new EmailNotifyAdapter(sandbox));
    notifyAdapters.put("slack", new SlackNotifyAdapter(notifyPoster));
    notifyAdapters.put("discord", new DiscordNotifyAdapter(notifyPoster));
    notifyAdapters.put("telegram", new TelegramNotifyAdapter(notifyPoster));
    notifyAdapters.put("whatsapp", new WhatsAppNotifyAdapter(notifyPoster));
    notifyAdapters.put("teams", new TeamsNotifyAdapter(notifyPoster));
    notifyAdapters.put("gchat", new GoogleChatNotifyAdapter(notifyPoster));
    notifyAdapters.put("mattermost", new MattermostNotifyAdapter(notifyPoster));
    notifyAdapters.put("matrix", new MatrixNotifyAdapter(notifyPoster));
    notifyAdapters.put("qq", new QqNotifyAdapter(notifyPoster));
    registry.register(new NotifyTools(notifyAdapters, sandbox, notifyChannelRegistry));
    // 记忆工具：save_memory / recall_memory（补齐 20 节预留的两工具面），只认门面对后端无感
    registry.registerAnnotated(new MemoryTools(memoryService));
    // 知识检索工具（014）：retrieve_knowledge——只认门面，范围由门面按发起 Agent 的绑定圈定
    registry.registerAnnotated(
        new io.oryxos.knowledge.builtin.KnowledgeTools(
            knowledgeService, oryxosRoot().resolve("knowledge")));
    // MCP：失联的 server 只 WARN 跳过，不拖垮启动；31 节起走长驻 bean，管理台 CRUD 复用同一份连接状态
    mcpClientService.connectAll(registry);
    return registry;
  }

  /** 31 节：MCP server 管理台 CRUD 落地实现——core 契约 {@code McpServerAdmin}，web 层只认接口不认这个类。 */
  @Bean
  @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
      prefix = "oryxos.a2a",
      name = "enabled",
      havingValue = "true")
  A2aAgentCardService a2aAgentCardService(
      A2aProperties a2aProperties,
      org.springframework.beans.factory.ObjectProvider<io.oryxos.core.agent.AgentLifecycleService>
          lifecycleProvider) {
    return new A2aAgentCardService(
        a2aProperties,
        () -> {
          io.oryxos.core.agent.AgentLifecycleService life = lifecycleProvider.getIfAvailable();
          if (life == null) {
            return java.util.List.of();
          }
          return life.list().stream()
              .map(p -> new A2aAgentRef(p.name(), p.description() == null ? "" : p.description()))
              .sorted(java.util.Comparator.comparing(A2aAgentRef::name))
              .toList();
        });
  }

  @Bean
  @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
      prefix = "oryxos.a2a",
      name = "enabled",
      havingValue = "true")
  A2aMessageService a2aMessageService(
      A2aProperties a2aProperties,
      AgentService agentService,
      org.springframework.beans.factory.ObjectProvider<io.oryxos.core.agent.AgentLifecycleService>
          lifecycleProvider) {
    return new A2aMessageService(
        a2aProperties,
        agentService::processStateless,
        () -> {
          io.oryxos.core.agent.AgentLifecycleService life = lifecycleProvider.getIfAvailable();
          if (life == null) {
            return java.util.List.of();
          }
          return life.list().stream()
              .map(p -> new A2aAgentRef(p.name(), p.description() == null ? "" : p.description()))
              .sorted(java.util.Comparator.comparing(A2aAgentRef::name))
              .toList();
        });
  }

  @Bean
  @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
      prefix = "oryxos.a2a",
      name = "enabled",
      havingValue = "true")
  A2aRemoteClient a2aRemoteClient(A2aProperties a2aProperties) {
    return A2aRemoteClient.create(
        java.time.Duration.ofSeconds(a2aProperties.clientTimeoutSeconds()),
        uri -> a2aProperties.isRemoteHostAllowed(uri.getHost()),
        a2aProperties::sharedToken,
        a2aProperties.maxHops());
  }

  @Bean
  @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
      prefix = "oryxos.task.team",
      name = "enabled",
      havingValue = "true")
  io.oryxos.core.task.TeamTaskRunStore teamTaskRunStore(
      org.springframework.beans.factory.ObjectProvider<io.oryxos.storage.TeamTaskRunRepository>
          teamTaskRunRepository) {
    io.oryxos.storage.TeamTaskRunRepository repo = teamTaskRunRepository.getIfAvailable();
    if (repo == null) {
      return new io.oryxos.core.task.InMemoryTeamTaskRunStore();
    }
    return new io.oryxos.storage.JpaTeamTaskRunStore(repo);
  }

  @Bean
  @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
      prefix = "oryxos.task.team",
      name = "enabled",
      havingValue = "true")
  TeamTaskOrchestrator teamTaskOrchestrator(
      AgentService agentService,
      TeamTaskProperties teamTaskProperties,
      io.oryxos.core.task.TeamTaskRunStore teamTaskRunStore,
      org.springframework.beans.factory.ObjectProvider<io.oryxos.core.agent.AgentLifecycleService>
          lifecycleProvider,
      org.springframework.beans.factory.ObjectProvider<A2aRemoteClient> a2aRemoteClientProvider,
      io.oryxos.core.policy.ApprovalPolicyService approvalPolicyService,
      io.oryxos.core.durable.DurableTaskService durableTaskService,
      io.oryxos.core.durable.DurableTaskReplay durableTaskReplay) {
    io.oryxos.core.task.TeamAgentCatalog catalog =
        () -> {
          io.oryxos.core.agent.AgentLifecycleService life = lifecycleProvider.getIfAvailable();
          if (life == null) {
            return java.util.List.of();
          }
          return life.list().stream().map(io.oryxos.core.profile.Profile::name).sorted().toList();
        };
    TeamTaskOrchestrator orch =
        new TeamTaskOrchestrator(
            agentService::processStateless,
            teamTaskProperties.coordinator(),
            teamTaskProperties.maxSubtasks(),
            teamTaskProperties.parallel(),
            teamTaskProperties.replanOnFailure(),
            teamTaskProperties.maxReplanRounds(),
            teamTaskRunStore,
            catalog,
            a2aRemoteClientProvider.getIfAvailable(),
            teamTaskProperties.parsedRemotePeers());
    orch.setApprovalPolicy(approvalPolicyService);
    orch.setDurableTasks(durableTaskService);
    durableTaskReplay.setTeamTaskResumer(
        (agentName, argumentsJson) -> {
          String goal = io.oryxos.core.task.TeamTaskApprovalGate.goalFromArgs(argumentsJson);
          if (goal == null || goal.isBlank()) {
            return io.oryxos.core.ToolResult.error("team_task resume missing goal", false);
          }
          String coordinator =
              io.oryxos.core.task.TeamTaskApprovalGate.coordinatorFromArgs(argumentsJson);
          try {
            io.oryxos.core.task.TeamTaskResult result = orch.run(goal, coordinator);
            String summary = result.summary() == null ? "" : result.summary();
            return io.oryxos.core.ToolResult.ok(
                "team-task id=" + result.id() + " summary=" + summary);
          } catch (RuntimeException e) {
            String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            return io.oryxos.core.ToolResult.error("team_task resume failed: " + msg, false);
          }
        });
    return orch;
  }

  @Bean
  io.oryxos.core.mcp.McpServerAdmin mcpServerAdmin(
      McpConfigLoader mcpConfigLoader,
      McpClientService mcpClientService,
      ToolRegistry toolRegistry) {
    return new io.oryxos.tool.mcp.McpServerAdminService(
        mcpConfigLoader, mcpClientService, toolRegistry);
  }

  @Bean
  Map<String, OryxTool> tools(ToolRegistry toolRegistry) {
    // 20 节起：全部来源统一经 ToolRegistry 供给（PromptBuilder 按 Profile.tools 过滤）。
    // 活视图：管理台 MCP CRUD「立即生效」必须打到同一份 Map，不能 copyOf 冻在启动瞬间。
    return toolRegistry.asMap();
  }

  /**
   * 020-tool-policy：工具策略（平台治理层）。ownerLookup 走 ToolRegistry 活视图——MCP server 增删后 {@code server:*}
   * 通配即刻按新归属判定。
   */
  @Bean
  io.oryxos.core.policy.ToolPolicyService toolPolicyService(
      io.oryxos.storage.ToolPolicyRuleRepository repository, ToolRegistry toolRegistry) {
    return new io.oryxos.storage.ToolPolicyServiceImpl(
        repository, name -> toolRegistry.mcpToolOwners().get(name));
  }

  /**
   * 042 / #464: high-risk approval policy. Default {@code oryxos.approval.enabled=false} keeps
   * evaluate() as ALLOW; audit goes to approval_events (NOOP when repo absent).
   */
  @Bean
  io.oryxos.core.policy.ApprovalPolicyService approvalPolicyService(
      io.oryxos.core.policy.ApprovalPolicyProperties properties,
      ToolRegistry toolRegistry,
      org.springframework.beans.factory.ObjectProvider<io.oryxos.core.policy.ApprovalAuditRecorder>
          auditRecorder) {
    java.util.function.Function<String, String> mcpLookup =
        name -> toolRegistry.mcpToolOwners().get(name);
    return new io.oryxos.core.policy.ConfigApprovalPolicyServiceImpl(
        properties.toConfig(),
        new io.oryxos.core.policy.HighRiskActionClassifier(mcpLookup),
        mcpLookup,
        auditRecorder.getIfAvailable(() -> io.oryxos.core.policy.ApprovalAuditRecorder.NOOP));
  }

  @Bean
  io.oryxos.core.policy.ApprovalAuditRecorder approvalAuditRecorder(
      org.springframework.beans.factory.ObjectProvider<io.oryxos.storage.ApprovalEventRepository>
          repository) {
    io.oryxos.storage.ApprovalEventRepository repo = repository.getIfAvailable();
    if (repo == null) {
      return io.oryxos.core.policy.ApprovalAuditRecorder.NOOP;
    }
    return new io.oryxos.storage.JpaApprovalAuditRecorder(repo);
  }

  /** 043 / #465：检查点存储；无 JPA 时进程内（测试/精简装配）。 */
  @Bean
  io.oryxos.core.durable.TaskCheckpointStore taskCheckpointStore(
      org.springframework.beans.factory.ObjectProvider<
              io.oryxos.storage.DurableTaskCheckpointRepository>
          repository) {
    io.oryxos.storage.DurableTaskCheckpointRepository repo = repository.getIfAvailable();
    if (repo == null) {
      return new io.oryxos.core.durable.InMemoryTaskCheckpointStore();
    }
    return new io.oryxos.storage.JpaTaskCheckpointStore(repo);
  }

  @Bean
  io.oryxos.core.durable.DurableTaskService durableTaskService(
      io.oryxos.core.durable.TaskCheckpointStore taskCheckpointStore,
      io.oryxos.core.policy.ApprovalPolicyProperties approvalProperties,
      io.oryxos.core.policy.ApprovalPolicyService approvalPolicyService) {
    boolean enabled = approvalProperties.isEnabled() && approvalProperties.isDurableSuspend();
    return new io.oryxos.core.durable.DurableTaskService(
        taskCheckpointStore, java.time.Clock.systemUTC(), approvalPolicyService, enabled);
  }

  @Bean
  io.oryxos.core.durable.DurableTaskReplay durableTaskReplay(
      io.oryxos.core.durable.DurableTaskService durableTaskService, ToolExecutor toolExecutor) {
    return new io.oryxos.core.durable.DurableTaskReplay(durableTaskService, toolExecutor);
  }

  /** 046 / #468：Flow run 存储；无 JPA 时进程内。 */
  @Bean
  io.oryxos.core.flow.FlowRunStore flowRunStore(
      org.springframework.beans.factory.ObjectProvider<io.oryxos.storage.FlowRunRepository> runRepo,
      org.springframework.beans.factory.ObjectProvider<io.oryxos.storage.FlowStepRepository>
          stepRepo) {
    io.oryxos.storage.FlowRunRepository runs = runRepo.getIfAvailable();
    io.oryxos.storage.FlowStepRepository steps = stepRepo.getIfAvailable();
    if (runs == null || steps == null) {
      return new io.oryxos.core.flow.InMemoryFlowRunStore();
    }
    return new io.oryxos.storage.JpaFlowRunStore(runs, steps);
  }

  /** Direction C：装配层统一能力目录（tools / mcp / skills / knowledge / memory）。 */
  @Bean
  io.oryxos.core.capability.CapabilityCatalog capabilityCatalog(
      java.util.Map<String, io.oryxos.core.OryxTool> tools,
      org.springframework.beans.factory.ObjectProvider<io.oryxos.core.skill.SkillRegistry>
          skillRegistry,
      org.springframework.beans.factory.ObjectProvider<io.oryxos.core.knowledge.KnowledgeService>
          knowledgeService,
      org.springframework.beans.factory.ObjectProvider<io.oryxos.core.mcp.McpServerAdmin>
          mcpAdmin) {
    io.oryxos.core.capability.InMemoryCapabilityCatalog catalog =
        new io.oryxos.core.capability.InMemoryCapabilityCatalog();
    if (tools != null) {
      tools.keySet().stream()
          .filter(n -> n != null && !n.isBlank())
          .forEach(n -> catalog.add(io.oryxos.core.capability.CapabilityRef.tool(n)));
    }
    io.oryxos.core.skill.SkillRegistry skills = skillRegistry.getIfAvailable();
    if (skills != null) {
      skills
          .all()
          .forEach(s -> catalog.add(io.oryxos.core.capability.CapabilityRef.skill(s.name())));
    }
    io.oryxos.core.knowledge.KnowledgeService knowledge = knowledgeService.getIfAvailable();
    if (knowledge != null) {
      knowledge
          .listBases()
          .forEach(b -> catalog.add(io.oryxos.core.capability.CapabilityRef.knowledge(b.name())));
    }
    io.oryxos.core.mcp.McpServerAdmin mcp = mcpAdmin.getIfAvailable();
    if (mcp != null) {
      mcp.status().stream()
          .filter(io.oryxos.core.mcp.McpServerStatus::connected)
          .forEach(s -> catalog.add(io.oryxos.core.capability.CapabilityRef.mcp(s.name())));
    }
    // Memory 能力名约定：semantic / episodic / keyword（与 015 召回形态对齐，先占位可引用）
    catalog.add(io.oryxos.core.capability.CapabilityRef.memory("semantic"));
    catalog.add(io.oryxos.core.capability.CapabilityRef.memory("episodic"));
    catalog.add(io.oryxos.core.capability.CapabilityRef.memory("keyword"));
    return catalog;
  }

  /** Direction C：自然语言 → Flow Markdown 草稿（需 oryxos.author.model）。 */
  @Bean
  io.oryxos.core.flow.FlowDraftAuthor flowDraftAuthor(
      io.oryxos.core.provider.ProviderService providerService,
      ProfileRegistry profileRegistry,
      @Value("${oryxos.author.provider:}") String authorProvider,
      @Value("${oryxos.author.model:}") String authorModel,
      @Value("${oryxos.provider.default:deepseek}") String defaultProvider) {
    String genProvider =
        authorProvider == null || authorProvider.isBlank() ? defaultProvider : authorProvider;
    return new io.oryxos.core.flow.FlowDraftAuthor(
        prompt -> {
          if (authorModel == null || authorModel.isBlank()) {
            throw new IllegalStateException("未配置生成用模型（oryxos.author.model），无法生成 Flow 草稿");
          }
          io.oryxos.core.profile.Profile genProfile =
              new io.oryxos.core.profile.Profile(
                  "flow-author",
                  null,
                  null,
                  new io.oryxos.core.profile.Profile.ProviderRef(genProvider, authorModel, null),
                  java.util.List.of(),
                  java.util.List.of(),
                  java.util.List.of(),
                  java.util.List.of(),
                  java.util.List.of(),
                  java.util.List.of(),
                  io.oryxos.core.profile.Profile.Settings.defaults());
          io.oryxos.core.provider.ProviderResponse resp =
              providerService.chat(
                  "flow-author", genProfile, io.oryxos.core.provider.ProviderRequest.of(prompt));
          return resp == null ? null : resp.text();
        },
        () ->
            profileRegistry.all().stream()
                .map(io.oryxos.core.profile.Profile::name)
                .sorted()
                .toList());
  }

  /** 046 / #468 + 047 / #469：Markdown Flow 执行引擎（engine/compensation 默认 false）。 */
  @Bean
  io.oryxos.core.flow.FlowEngine flowEngine(
      io.oryxos.core.flow.FlowRunStore flowRunStore,
      io.oryxos.core.flow.FlowEngineProperties flowProperties,
      AgentService agentService,
      org.springframework.beans.factory.ObjectProvider<io.oryxos.core.task.TeamTaskOrchestrator>
          teamTaskOrchestrator) {
    // #684 AGENT → AgentService；Direction I TEAM_TASK → TeamTaskOrchestrator（若启用）。
    io.oryxos.core.flow.FlowAgentRunner agentRunner =
        (agentName, userMessage, capabilities) ->
            agentService.processStateless(agentName, userMessage, capabilities);
    io.oryxos.core.flow.FlowNodeHandler nodes =
        new io.oryxos.core.flow.AgentAwareFlowNodeHandler(
            new io.oryxos.core.flow.DefaultFlowNodeHandler(), agentRunner);
    io.oryxos.core.task.TeamTaskOrchestrator orch = teamTaskOrchestrator.getIfAvailable();
    if (orch != null) {
      nodes = new io.oryxos.core.flow.TeamTaskAwareFlowNodeHandler(nodes, orch::run);
    }
    return new io.oryxos.core.flow.FlowEngine(
        flowRunStore,
        nodes,
        java.time.Clock.systemUTC(),
        flowProperties.isEngineEnabled(),
        flowProperties.getDefaultMaxRetries(),
        flowProperties.isCompensationEnabled());
  }

  /** 044 / #466：IM 回调收据；无 JPA 时进程内。 */
  @Bean
  io.oryxos.core.durable.ApprovalCallbackReceiptStore approvalCallbackReceiptStore(
      org.springframework.beans.factory.ObjectProvider<
              io.oryxos.storage.ApprovalCallbackReceiptRepository>
          repository) {
    io.oryxos.storage.ApprovalCallbackReceiptRepository repo = repository.getIfAvailable();
    if (repo == null) {
      return new io.oryxos.core.durable.InMemoryApprovalCallbackReceiptStore();
    }
    return new io.oryxos.storage.JpaApprovalCallbackReceiptStore(repo);
  }

  /** 044 / #466：管理台/IM 审批交互门面（默认 interaction-api-enabled=false）。 */
  @Bean
  io.oryxos.core.durable.ApprovalInteractionService approvalInteractionService(
      io.oryxos.core.durable.DurableTaskService durableTaskService,
      io.oryxos.core.durable.DurableTaskReplay durableTaskReplay,
      io.oryxos.core.durable.TaskCheckpointStore taskCheckpointStore,
      io.oryxos.core.durable.ApprovalCallbackReceiptStore approvalCallbackReceiptStore,
      io.oryxos.core.policy.ApprovalAuditRecorder approvalAuditRecorder,
      io.oryxos.core.policy.ApprovalPolicyProperties approvalProperties) {
    boolean enabled = approvalProperties.isInteractionApiEnabled();
    return new io.oryxos.core.durable.ApprovalInteractionService(
        durableTaskService,
        durableTaskReplay,
        taskCheckpointStore,
        approvalCallbackReceiptStore,
        approvalAuditRecorder,
        java.time.Clock.systemUTC(),
        enabled);
  }

  /**
   * 020：策略加载期告警（未知目标规则 / 有效集全空，WARN 不阻断）。仅 SERVLET 模式（serve/gateway）跑—— CLI 管理命令用
   * WebApplicationType.NONE，不受影响（镜像 018 ApiKeyStartupCheck 的条件口径）。
   */
  @Bean
  @org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication(
      type =
          org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type.SERVLET)
  ToolPolicyStartupCheck toolPolicyStartupCheck(
      io.oryxos.core.policy.ToolPolicyService toolPolicyService,
      ProfileRegistry profileRegistry,
      ToolRegistry toolRegistry) {
    return new ToolPolicyStartupCheck(toolPolicyService, profileRegistry, toolRegistry);
  }

  /** 024 FR-005：docker 档启动校验（CLI/daemon/镜像，fail loud）；local 档零检查零开销。 */
  @Bean
  @org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication(
      type =
          org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type.SERVLET)
  DockerBackendStartupCheck dockerBackendStartupCheck(ExecutionBackendProperties props) {
    return new DockerBackendStartupCheck(props);
  }

  /**
   * 024 US3：执行后端配置快照——web 状态页 controller（组件扫描自动装配）经 core 契约读取； web 与 cli 互不依赖，转换（tool Properties →
   * core Snapshot）只能在同时看得见两者的本模块完成。
   */
  @Bean
  io.oryxos.core.execution.ExecutionBackendSnapshot executionBackendSnapshot(
      ExecutionBackendProperties props) {
    return new io.oryxos.core.execution.ExecutionBackendSnapshot(
        props.backend(),
        props.image(),
        props.memory(),
        props.cpus(),
        props.network(),
        props.user());
  }

  @Bean
  PromptBuilder promptBuilder(
      ContextLoader contextLoader,
      Map<String, OryxTool> tools,
      MemoryService memoryService,
      io.oryxos.core.policy.ToolPolicyService toolPolicyService,
      io.oryxos.core.policy.ApprovalPolicyService approvalPolicyService) {
    // 22 节起：注入 MemoryService，长期记忆段由门面供给（会话历史段仍由 PromptBuilder 独立负责）
    PromptBuilder builder =
        new PromptBuilder(contextLoader, tools, memoryService, java.time.Clock.systemDefaultZone());
    builder.setToolPolicy(toolPolicyService); // 020：事前过滤——被 deny 工具不进模型清单
    builder.setApprovalPolicy(approvalPolicyService); // 042: prompt visibility shares decide
    return builder;
  }

  @Bean
  ToolExecutor toolExecutor(
      Map<String, OryxTool> tools,
      ToolRegistry toolRegistry,
      ProfileRegistry profileRegistry,
      ToolInvocationAuditor auditor,
      AgentRunEventPublisher agentRunEventPublisher,
      io.oryxos.core.policy.ToolPolicyService toolPolicyService,
      io.oryxos.core.policy.ApprovalPolicyService approvalPolicyService,
      io.oryxos.core.durable.DurableTaskService durableTaskService,
      org.springframework.beans.factory.ObjectProvider<io.oryxos.core.policy.AuthorizationService>
          authorizationService,
      io.oryxos.core.metrics.MetricsRecorder metricsRecorder,
      io.oryxos.core.metrics.SpanRecorder spanRecorder) {
    // 31 节：mcp_servers 白名单在此接线。mcpToolOwners() 是活视图，与 tools bean 一样不能在构造时 copyOf。
    ToolExecutor executor =
        new ToolExecutor(
            tools, toolRegistry.mcpToolOwners(), profileRegistry, auditor, agentRunEventPublisher);
    executor.setToolPolicy(toolPolicyService); // 020：事中裁决——防幻觉调用与热更新窗口
    executor.setApprovalPolicy(approvalPolicyService); // 042: execution-side approval gate
    executor.setDurableTaskService(durableTaskService); // 043: durable suspend
    // 039/#527：web 装配注入同一 decide；纯 CLI 无 Bean 时 ALLOW_ALL
    executor.setAuthorizationService(
        authorizationService.getIfAvailable(
            () -> io.oryxos.core.policy.AuthorizationService.ALLOW_ALL));
    executor.setMetricsRecorder(metricsRecorder); // 023：工具调用/策略拦截指标
    executor.setSpanRecorder(spanRecorder); // 039：工具 span（未配 otel.endpoint 时为 NOOP）
    return executor;
  }

  @Bean
  InterruptManager interruptManager() {
    return new InterruptManager();
  }

  @Bean
  ReActLoop reActLoop(
      PromptBuilder promptBuilder,
      ProviderService providerService,
      ToolExecutor toolExecutor,
      AgentRunEventPublisher agentRunEventPublisher,
      InterruptManager interruptManager) {
    return new ReActLoop(
        promptBuilder, providerService, toolExecutor, agentRunEventPublisher, interruptManager);
  }

  @Bean
  SessionManager sessionManager(SessionRepository repository) {
    return new JpaSessionManager(repository);
  }

  /** 012-web-auth：管理台 Basic Auth 账号管理（密码哈希由 PasswordEncoderFactory 的 bean 提供）。 */
  @Bean
  WebUserService webUserService(WebUserRepository repository, PasswordEncoder passwordEncoder) {
    return new WebUserService(repository, passwordEncoder);
  }

  /** 039：授权拒绝审计落库（写失败不抛，不影响裁决）。 */
  @Bean
  io.oryxos.storage.AuthzEventRecorder authzEventRecorder(
      io.oryxos.storage.AuthzEventRepository repository) {
    return new io.oryxos.storage.AuthzEventRecorder(repository);
  }

  /** 040：认证事件审计（LOGIN_* / LOGOUT / MAPPING_*）。 */
  @Bean
  AuthEventRecorder authEventRecorder(AuthEventRepository repository) {
    return new AuthEventRecorder(repository);
  }

  /** 041：资产侧车读写，根目录与 AgentStore 同为 {@code oryxos.root}。 */
  @Bean
  io.oryxos.core.policy.AssetGovernanceStore assetGovernanceStore() {
    return new io.oryxos.core.policy.AssetGovernanceStore(oryxosRoot());
  }

  /** 041：治理侧车变更审计（写失败不回滚已落盘的 YAML）。 */
  @Bean
  io.oryxos.storage.AssetGovernanceEventRecorder assetGovernanceEventRecorder(
      io.oryxos.storage.AssetGovernanceEventRepository repository) {
    return new io.oryxos.storage.AssetGovernanceEventRecorder(repository);
  }

  /** #537：治理全文快照（写失败不回滚侧车）。 */
  @Bean
  io.oryxos.storage.AssetGovernanceRevisionRecorder assetGovernanceRevisionRecorder(
      io.oryxos.storage.AssetGovernanceRevisionRepository repository) {
    return new io.oryxos.storage.AssetGovernanceRevisionRecorder(repository);
  }

  /** 049 / #473：共享内容版本指针（默认关；启用后与 VersionedAssetSource 配合）。 */
  @Bean
  io.oryxos.core.workspace.versioned.VersionedAssetPointerStore versionedAssetPointerStore(
      io.oryxos.storage.WorkspaceAssetVersionRepository versions,
      io.oryxos.storage.WorkspaceAssetActiveRepository active) {
    return new io.oryxos.storage.JpaVersionedAssetPointerStore(versions, active);
  }

  /** 049 / #473：Agent/Skill/Knowledge 版本源（快照 + 原子切换/回滚）。 */
  @Bean
  io.oryxos.core.workspace.versioned.VersionedAssetSource versionedAssetSource(
      io.oryxos.core.workspace.versioned.VersionedAssetPointerStore pointers,
      io.oryxos.core.cluster.ClusterProperties clusterProperties,
      io.oryxos.core.cluster.WorkspaceVersionNotifier workspaceVersionNotifier) {
    return new io.oryxos.core.workspace.versioned.VersionedAssetSource(
        oryxosRoot(), pointers, clusterProperties, workspaceVersionNotifier);
  }

  /** 040：OIDC issuer/sub → 本地 username 映射。 */
  @Bean
  IdentityMappingService identityMappingService(
      IdentityMappingRepository repository,
      WebUserRepository userRepository,
      AuthEventRecorder authEventRecorder) {
    return new IdentityMappingService(repository, userRepository, authEventRecorder);
  }

  /** #535：持久化团队成员（CLI + Principal 合并）；注入 Principal 由 web 侧 flag 控制。 */
  @Bean
  io.oryxos.storage.TeamMembershipService teamMembershipService(
      io.oryxos.storage.TeamMembershipRepository repository, WebUserRepository userRepository) {
    return new io.oryxos.storage.TeamMembershipService(repository, userRepository);
  }

  /** #539 / #554 / #581：团队目录（展示名 + 可选 org_id / parent_team_id）；与成员表解耦，catalog 行可选。 */
  @Bean
  io.oryxos.storage.TeamCatalogService teamCatalogService(
      io.oryxos.storage.TeamRepository repository,
      io.oryxos.storage.OrganizationRepository organizationRepository,
      @org.springframework.beans.factory.annotation.Value(
              "${oryxos.web.asset-governance.max-org-ancestor-depth:16}")
          int maxTeamAncestorDepth) {
    return new io.oryxos.storage.TeamCatalogService(
        repository, organizationRepository, maxTeamAncestorDepth);
  }

  /** #554：组织目录（展示名）；不驱动 AuthorizationService.decide。深度与 decide 祖先匹配共用配置。 */
  @Bean
  io.oryxos.storage.OrganizationCatalogService organizationCatalogService(
      io.oryxos.storage.OrganizationRepository repository,
      io.oryxos.storage.TeamRepository teamRepository,
      @org.springframework.beans.factory.annotation.Value(
              "${oryxos.web.asset-governance.max-org-ancestor-depth:16}")
          int maxOrgAncestorDepth) {
    return new io.oryxos.storage.OrganizationCatalogService(
        repository, teamRepository, maxOrgAncestorDepth);
  }

  /**
   * 012-web-auth US3：浏览器登录 session 管理（create/findValid 惰性清过期/delete）。ttl 走 @Value 读字面量，避免 cli 引
   * oryxos-web 的 WebAuthProperties 类。
   */
  @Bean
  WebSessionService webSessionService(
      WebSessionRepository repository,
      @org.springframework.beans.factory.annotation.Value("${oryxos.web.auth.session-ttl:12h}")
          java.time.Duration sessionTtl) {
    return new WebSessionService(repository, sessionTtl);
  }

  /** 018-rest-api-key：REST API Key 生成/校验/吊销（只存 SHA-256 哈希，明文仅生成时返回一次）。 */
  @Bean
  ApiKeyService apiKeyService(ApiKeyRepository repository) {
    return new ApiKeyService(repository);
  }

  @Bean
  NotifyChannelRegistry notifyChannelRegistry(
      NotifyChannelRepository repository,
      io.oryxos.core.secret.SecretCipher secretCipher,
      io.oryxos.storage.SecretMigration secretMigration) {
    // 022：同 providerRegistry——收口加解密，且迁移先行
    return new JpaNotifyChannelRegistry(repository, secretCipher);
  }

  @Bean
  AgentService agentService(
      ProfileRegistry profileRegistry,
      ReActLoop reActLoop,
      SessionManager sessionManager,
      io.oryxos.core.cluster.TurnCoordinator turnCoordinator,
      io.oryxos.core.metrics.SpanRecorder spanRecorder,
      @org.springframework.beans.factory.annotation.Value("${oryxos.agent.call-timeout:60s}")
          java.time.Duration callTimeout) {
    // 026：单机档 NOOP（零协调开销）、集群档 DB 租约——按 oryxos.cluster.enabled 装配
    AgentService service =
        new AgentService(profileRegistry, reActLoop, sessionManager, turnCoordinator);
    service.setSpanRecorder(spanRecorder); // 039：turn 根 span（未配 otel.endpoint 时为 NOOP）
    service.setCallTimeout(callTimeout); // A6：一次 Agent 调用整体时限（0 = 关闭）
    return service;
  }

  @Bean
  CliChannel cliChannel(
      AgentService agentService,
      SessionManager sessionManager,
      org.springframework.core.env.Environment environment) {
    CliChannel channel = new CliChannel(agentService, sessionManager);
    // 039 / #533：角色取 default-user-roles（与管理台空默认档一致）；不反向依赖 oryxos-web
    channel.setRunRoles(
        parseRoleNames(bindStringList(environment, "oryxos.web.rbac.roles.default-user-roles")));
    return channel;
  }

  private static java.util.List<String> bindStringList(
      org.springframework.core.env.Environment environment, String property) {
    return org.springframework.boot.context.properties.bind.Binder.get(environment)
        .bind(
            property,
            org.springframework.boot.context.properties.bind.Bindable.listOf(String.class))
        .orElse(java.util.List.of());
  }

  private static java.util.Set<io.oryxos.core.auth.Role> parseRoleNames(
      java.util.List<String> raw) {
    java.util.Set<io.oryxos.core.auth.Role> parsed = new java.util.LinkedHashSet<>();
    if (raw == null) {
      return parsed;
    }
    for (String name : raw) {
      if (name == null || name.isBlank()) {
        continue;
      }
      try {
        parsed.add(
            io.oryxos.core.auth.Role.valueOf(name.strip().toUpperCase(java.util.Locale.ROOT)));
      } catch (IllegalArgumentException ignored) {
        // 非法名忽略（与 AuthorizationConfig.parseRoles 同口径）
      }
    }
    return parsed;
  }

  // ── 017：入站 IM 渠道（飞书长连接）────────────────────────────────────────

  @Bean
  io.oryxos.core.channel.ChannelConfigLoader channelConfigLoader() {
    return new io.oryxos.core.channel.ChannelConfigLoader(oryxosRoot().resolve("channels.yaml"));
  }

  @Bean
  io.oryxos.core.channel.MessageDeduplicator messageDeduplicator(
      io.oryxos.core.cluster.ClusterProperties cluster,
      io.oryxos.core.cluster.CoordinationStore store,
      io.oryxos.core.metrics.MetricsRecorder metricsRecorder) {
    // 026：单机档进程内去重（现状）；集群档回执落共享库跨副本判重（两级：本地缓存 + DB 硬闸）
    if (!cluster.isEnabled()) {
      return new io.oryxos.core.channel.InMemoryMessageDeduplicator();
    }
    io.oryxos.core.channel.SharedReceiptDeduplicator dedup =
        new io.oryxos.core.channel.SharedReceiptDeduplicator(store);
    dedup.setMetricsRecorder(metricsRecorder);
    return dedup;
  }

  @Bean
  io.oryxos.core.channel.InboundChannelRegistry inboundChannelRegistry() {
    return new io.oryxos.core.channel.InboundChannelRegistry();
  }

  @Bean
  io.oryxos.core.channel.InboundMessageService inboundMessageService(
      AgentService agentService,
      SessionManager sessionManager,
      ProfileRegistry profileRegistry,
      AgentExecutionService agentExecutionService,
      io.oryxos.core.channel.MessageDeduplicator messageDeduplicator,
      InterruptManager interruptManager,
      io.oryxos.core.metrics.MetricsRecorder metricsRecorder,
      io.oryxos.core.policy.AssetGovernanceStore assetGovernanceStore,
      @org.springframework.beans.factory.annotation.Value("${oryxos.web.rbac.enabled:false}")
          boolean rbacEnabled,
      @org.springframework.beans.factory.annotation.Value(
              "${oryxos.web.asset-governance.enabled:false}")
          boolean assetGovernanceEnabled) {
    return new io.oryxos.core.channel.InboundMessageService(
        agentService,
        sessionManager,
        profileRegistry,
        agentExecutionService,
        messageDeduplicator,
        new io.oryxos.core.channel.DefaultInboundMediaEnricher(
            io.oryxos.cli.WhisperHttpTranscriber.fromEnv(), metricsRecorder),
        java.time.Duration.ofSeconds(15), // 「处理中」提示延迟（Edge Case：先行告知）
        interruptManager,
        io.oryxos.core.policy.InboundAssetGovernanceGate.of(
            assetGovernanceStore, rbacEnabled, assetGovernanceEnabled));
  }

  /** 渠道出站守卫：渠道自建 HTTP 不被沙箱自动拦截，经此显式复用 http 域名白名单（宪法 VI / 017 R7）。 */
  @Bean
  io.oryxos.core.channel.OutboundGuard channelOutboundGuard(WhitelistSandbox sandbox) {
    return url ->
        sandbox.enforce(
            new io.oryxos.tool.sandbox.SandboxAction(
                io.oryxos.tool.sandbox.ActionType.HTTP_REQUEST, url));
  }

  /**
   * 渠道管理：落盘 + 断旧建新即生效（无需重启，复刻 MCP admin 模式）。initMethod=startAll 启动恢复全部渠道， 单条失败登记 ERROR
   * 点名原因不阻断启动；destroyMethod=stopAll 关闭时断开长连接。
   */
  @Bean(initMethod = "startAll", destroyMethod = "stopAll")
  io.oryxos.core.channel.ChannelAdminService channelAdminService(
      io.oryxos.core.channel.ChannelConfigLoader channelConfigLoader,
      io.oryxos.core.channel.InboundChannelRegistry inboundChannelRegistry,
      ProfileRegistry profileRegistry,
      io.oryxos.core.channel.InboundMessageService inboundMessageService,
      io.oryxos.core.channel.OutboundGuard channelOutboundGuard,
      io.oryxos.core.cluster.ClusterProperties clusterProps,
      io.oryxos.core.cluster.CoordinationStore coordinationStore,
      ThreadPoolTaskScheduler taskScheduler,
      io.oryxos.core.metrics.MetricsRecorder channelMetricsRecorder) {
    io.oryxos.core.channel.ChannelAdminService service =
        new io.oryxos.core.channel.ChannelAdminService(
            channelConfigLoader,
            inboundChannelRegistry,
            profileRegistry,
            inboundChannelFactories(
                profileRegistry,
                inboundMessageService,
                channelOutboundGuard,
                nativeWorkspaceRoot()));
    // 026：集群档下独连型渠道（企微）走属主协调——持租约副本建连，属主失效自动接管，永不互踢
    if (clusterProps.isEnabled()) {
      io.oryxos.core.channel.ChannelLeaseCoordinator leaseCoordinator =
          new io.oryxos.core.channel.ChannelLeaseCoordinator(
              coordinationStore, clusterProps, taskScheduler);
      leaseCoordinator.setMetricsRecorder(channelMetricsRecorder);
      service.setChannelLeaseCoordinator(leaseCoordinator);
      // 集群档要求渠道配好调用方校验：多副本生产里，裸奔的入站端点谁都能驱动 Agent 推理（#918）
      service.setRequireCallerVerification(true);
    }
    return service;
  }

  private static Map<
          String,
          java.util.function.Function<
              io.oryxos.core.channel.ChannelConfig, io.oryxos.core.channel.InboundChannelAdapter>>
      inboundChannelFactories(
          ProfileRegistry profileRegistry,
          io.oryxos.core.channel.InboundMessageService inboundMessageService,
          io.oryxos.core.channel.OutboundGuard channelOutboundGuard,
          Path workspaceRoot) {
    Map<
            String,
            java.util.function.Function<
                io.oryxos.core.channel.ChannelConfig, io.oryxos.core.channel.InboundChannelAdapter>>
        factories = new LinkedHashMap<>();
    registerEnterpriseChannelFactories(
        factories, profileRegistry, inboundMessageService, channelOutboundGuard, workspaceRoot);
    registerConsumerChannelFactories(
        factories, profileRegistry, inboundMessageService, channelOutboundGuard, workspaceRoot);
    return factories;
  }

  private static void registerEnterpriseChannelFactories(
      Map<
              String,
              java.util.function.Function<
                  io.oryxos.core.channel.ChannelConfig,
                  io.oryxos.core.channel.InboundChannelAdapter>>
          factories,
      ProfileRegistry profileRegistry,
      io.oryxos.core.channel.InboundMessageService inboundMessageService,
      io.oryxos.core.channel.OutboundGuard channelOutboundGuard,
      Path workspaceRoot) {
    factories.put(
        io.oryxos.channel.feishu.FeishuChannelAdapter.TYPE,
        resolved ->
            new io.oryxos.channel.feishu.FeishuChannelAdapter(
                resolved,
                profileRegistry,
                inboundMessageService,
                channelOutboundGuard,
                workspaceRoot));
    factories.put(
        io.oryxos.channel.wecom.WeComChannelAdapter.TYPE,
        resolved ->
            new io.oryxos.channel.wecom.WeComChannelAdapter(
                resolved,
                profileRegistry,
                inboundMessageService,
                channelOutboundGuard,
                workspaceRoot));
    factories.put(
        io.oryxos.channel.dingtalk.DingTalkChannelAdapter.TYPE,
        resolved ->
            new io.oryxos.channel.dingtalk.DingTalkChannelAdapter(
                resolved,
                profileRegistry,
                inboundMessageService,
                channelOutboundGuard,
                workspaceRoot));
    factories.put(
        io.oryxos.channel.slack.SlackChannelAdapter.TYPE,
        resolved ->
            new io.oryxos.channel.slack.SlackChannelAdapter(
                resolved,
                profileRegistry,
                inboundMessageService,
                channelOutboundGuard,
                workspaceRoot));
    factories.put(
        io.oryxos.channel.discord.DiscordChannelAdapter.TYPE,
        resolved ->
            new io.oryxos.channel.discord.DiscordChannelAdapter(
                resolved,
                profileRegistry,
                inboundMessageService,
                channelOutboundGuard,
                workspaceRoot));
    factories.put(
        io.oryxos.channel.telegram.TelegramChannelAdapter.TYPE,
        resolved ->
            new io.oryxos.channel.telegram.TelegramChannelAdapter(
                resolved,
                profileRegistry,
                inboundMessageService,
                channelOutboundGuard,
                workspaceRoot));
  }

  private static void registerConsumerChannelFactories(
      Map<
              String,
              java.util.function.Function<
                  io.oryxos.core.channel.ChannelConfig,
                  io.oryxos.core.channel.InboundChannelAdapter>>
          factories,
      ProfileRegistry profileRegistry,
      io.oryxos.core.channel.InboundMessageService inboundMessageService,
      io.oryxos.core.channel.OutboundGuard channelOutboundGuard,
      Path workspaceRoot) {
    factories.put(
        io.oryxos.channel.whatsapp.WhatsAppChannelAdapter.TYPE,
        resolved ->
            new io.oryxos.channel.whatsapp.WhatsAppChannelAdapter(
                resolved, profileRegistry, inboundMessageService, channelOutboundGuard));
    factories.put(
        io.oryxos.channel.teams.TeamsChannelAdapter.TYPE,
        resolved ->
            new io.oryxos.channel.teams.TeamsChannelAdapter(
                resolved, profileRegistry, inboundMessageService, channelOutboundGuard));
    factories.put(
        io.oryxos.channel.gchat.GoogleChatChannelAdapter.TYPE,
        resolved ->
            new io.oryxos.channel.gchat.GoogleChatChannelAdapter(
                resolved, profileRegistry, inboundMessageService, channelOutboundGuard));
    factories.put(
        io.oryxos.channel.mattermost.MattermostChannelAdapter.TYPE,
        resolved ->
            new io.oryxos.channel.mattermost.MattermostChannelAdapter(
                resolved,
                profileRegistry,
                inboundMessageService,
                channelOutboundGuard,
                workspaceRoot));
    factories.put(
        io.oryxos.channel.matrix.MatrixChannelAdapter.TYPE,
        resolved ->
            new io.oryxos.channel.matrix.MatrixChannelAdapter(
                resolved,
                profileRegistry,
                inboundMessageService,
                channelOutboundGuard,
                workspaceRoot));
    factories.put(
        io.oryxos.channel.qq.QqChannelAdapter.TYPE,
        resolved ->
            new io.oryxos.channel.qq.QqChannelAdapter(
                resolved,
                profileRegistry,
                inboundMessageService,
                channelOutboundGuard,
                workspaceRoot));
    factories.put(
        io.oryxos.channel.douyin.DouyinChannelAdapter.TYPE,
        resolved ->
            new io.oryxos.channel.douyin.DouyinChannelAdapter(
                resolved, profileRegistry, inboundMessageService, channelOutboundGuard));
    factories.put(
        io.oryxos.channel.weixin.WeixinChannelAdapter.TYPE,
        resolved ->
            new io.oryxos.channel.weixin.WeixinChannelAdapter(
                resolved,
                profileRegistry,
                inboundMessageService,
                channelOutboundGuard,
                workspaceRoot));
    factories.put(
        io.oryxos.channel.weixinkf.WeixinKfChannelAdapter.TYPE,
        resolved ->
            new io.oryxos.channel.weixinkf.WeixinKfChannelAdapter(
                resolved,
                profileRegistry,
                inboundMessageService,
                channelOutboundGuard,
                workspaceRoot));
    factories.put(
        io.oryxos.channel.weixinmp.WeixinMpChannelAdapter.TYPE,
        resolved ->
            new io.oryxos.channel.weixinmp.WeixinMpChannelAdapter(
                resolved, profileRegistry, inboundMessageService, channelOutboundGuard));
    factories.put(
        io.oryxos.channel.weixinmini.WeixinMiniChannelAdapter.TYPE,
        resolved ->
            new io.oryxos.channel.weixinmini.WeixinMiniChannelAdapter(
                resolved, profileRegistry, inboundMessageService, channelOutboundGuard));
    factories.put(
        io.oryxos.channel.alipay.AlipayChannelAdapter.TYPE,
        resolved ->
            new io.oryxos.channel.alipay.AlipayChannelAdapter(
                resolved, profileRegistry, inboundMessageService, channelOutboundGuard));
  }

  /**
   * 定时任务的调度线程池（25 节）。setDaemon(true)：chat 是一次性命令，跑完对话进程应正常退出——非 daemon 的调度线程会挂住 JVM 不退出（spec Edge
   * Case）；serve/gateway 常驻时靠主线程 join 保活，daemon 调度线程照跑。
   */
  @Bean
  ThreadPoolTaskScheduler taskScheduler() {
    ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
    scheduler.setPoolSize(2);
    scheduler.setThreadNamePrefix("oryxos-sched-");
    scheduler.setDaemon(true);
    scheduler.initialize();
    return scheduler;
  }

  /** 026：协调存储恒建（读操作单机档也可答）；写协调只在 cluster.enabled=true 生效。 */
  @Bean
  io.oryxos.core.cluster.CoordinationStore coordinationStore(
      io.oryxos.storage.TurnLeaseRepository turnLeases,
      io.oryxos.storage.ChannelEventReceiptRepository receipts,
      io.oryxos.storage.ChannelLeaseRepository channelLeases,
      io.oryxos.storage.InstanceHeartbeatRepository instances,
      io.oryxos.storage.ScheduledTaskRepository scheduledTasks,
      io.oryxos.storage.WorkspaceVersionRepository workspaceVersions,
      io.oryxos.storage.KnowledgeBuildClaimRepository buildClaims,
      io.oryxos.storage.KnowledgeGenerationRepository generations) {
    return new io.oryxos.storage.JpaCoordinationStore(
        turnLeases,
        receipts,
        channelLeases,
        instances,
        scheduledTasks,
        workspaceVersions,
        buildClaims,
        generations);
  }

  /** 026：轮次互斥——单机档 NOOP（零协调写零变化），集群档 DB 租约（认领「正在执行的一轮」）。 */
  @Bean
  io.oryxos.core.cluster.TurnCoordinator turnCoordinator(
      io.oryxos.core.cluster.ClusterProperties cluster,
      io.oryxos.core.cluster.CoordinationStore store,
      ThreadPoolTaskScheduler taskScheduler,
      AgentExecutionStore agentExecutionStore,
      io.oryxos.core.metrics.MetricsRecorder metricsRecorder) {
    if (!cluster.isEnabled()) {
      return io.oryxos.core.cluster.TurnCoordinator.NOOP;
    }
    io.oryxos.core.cluster.DbTurnCoordinator coordinator =
        new io.oryxos.core.cluster.DbTurnCoordinator(store, cluster, taskScheduler);
    coordinator.setMetricsRecorder(metricsRecorder);
    // 026：抢过期成功 = 前任副本失联——给其悬空轮补失败留痕（不重放，用户重发恢复）
    coordinator.setReclaimedExecutionHandler(
        executionId ->
            agentExecutionStore.finish(
                executionId, null, false, "副本失联，轮次终止（租约过期被接管）", java.time.Instant.now()));
    return coordinator;
  }

  /** 026：心跳循环（仅集群档）——上报存活 + 惰性清理超龄回执与死实例行。 */
  @Bean
  Object clusterHeartbeat(
      io.oryxos.core.cluster.ClusterProperties cluster,
      io.oryxos.core.cluster.CoordinationStore store,
      ThreadPoolTaskScheduler taskScheduler) {
    if (!cluster.isEnabled()) {
      return new Object();
    }
    long epoch = java.lang.management.ManagementFactory.getRuntimeMXBean().getStartTime();
    String instanceId = cluster.effectiveInstanceId();
    java.time.Duration interval = cluster.effectiveHeartbeatInterval();
    return taskScheduler.scheduleAtFixedRate(
        () -> {
          try {
            store.heartbeat(instanceId, epoch);
            store.purgeExpired(
                java.time.Duration.ofHours(12), cluster.getLeaseTtl().multipliedBy(3));
          } catch (RuntimeException e) {
            LOG.warn("心跳/清理失败（下一周期重试）", e);
          }
        },
        interval);
  }

  /** 28 节：定时任务状态与执行历史落库（重启不丢），并支撑管理台的查看/立即执行/启用停用。 */
  @Bean
  ScheduledTaskStore scheduledTaskStore(
      ScheduledTaskRepository taskRepository, TaskExecutionRepository executionRepository) {
    return new JpaScheduledTaskStore(taskRepository, executionRepository);
  }

  /** 第三触发源"钟推"（25 节）：initMethod=registerAll 启动即扫描所有 Profile.schedules 逐条注册。 */
  @Bean(initMethod = "registerAll")
  AgentScheduler agentScheduler(
      ThreadPoolTaskScheduler taskScheduler,
      ProfileRegistry profileRegistry,
      AgentService agentService,
      SessionManager sessionManager,
      ScheduledTaskStore scheduledTaskStore,
      AgentExecutionStore agentExecutionStore,
      AgentExecutionService agentExecutionService,
      io.oryxos.core.cluster.ClusterProperties clusterProperties,
      io.oryxos.core.cluster.CoordinationStore coordinationStore,
      io.oryxos.core.metrics.MetricsRecorder schedulerMetricsRecorder) {
    AgentScheduler scheduler =
        new AgentScheduler(
            taskScheduler,
            profileRegistry,
            agentService,
            sessionManager,
            scheduledTaskStore,
            agentExecutionStore,
            agentExecutionService);
    // 026：集群档启用到点认领（恰好一次）；单机档不注入保持现状零协调写
    if (clusterProperties.isEnabled()) {
      scheduler.enableFireTimeClaim(coordinationStore, clusterProperties.owner());
      scheduler.setMetricsRecorder(schedulerMetricsRecorder); // 027 补 026 遗留埋点
    }
    return scheduler;
  }

  /** 32 节：Agent 执行历史落 SQLite（手动触发 + 定时触发都记，起止时间 / 状态）。 */
  @Bean
  AgentExecutionStore agentExecutionStore(AgentExecutionRepository repository) {
    return new JpaAgentExecutionStore(repository);
  }

  @Bean
  AgentRunEventStore agentRunEventStore(AgentRunEventRepository repository) {
    return new JpaAgentRunEventStore(repository);
  }

  @Bean
  AgentRunEventHub agentRunEventHub() {
    return new AgentRunEventHub();
  }

  @Bean
  AgentRunEventPublisher agentRunEventPublisher(
      AgentRunEventStore agentRunEventStore, AgentRunEventHub agentRunEventHub) {
    return new AgentRunEventPublisher(agentRunEventStore, agentRunEventHub, Clock.systemUTC());
  }

  /** 32 节：异步触发的后台执行器——虚拟线程（宪法 VII：虚拟线程处理并发，非 Reactor/WebFlux）。 */
  @Bean(destroyMethod = "shutdown")
  @SuppressWarnings("PMD.ThreadPoolCreationRule") // Spring 管理完整生命周期；Java 21 虚拟线程无池参数可配置。
  ExecutorService agentExecutionExecutor() {
    return Executors.newVirtualThreadPerTaskExecutor();
  }

  /** Run 工作台 SSE 推流：与 ReAct worker 隔离，避免互相饿死。 */
  @Bean(destroyMethod = "shutdown")
  @SuppressWarnings("PMD.ThreadPoolCreationRule")
  ExecutorService agentRunStreamExecutor() {
    return Executors.newVirtualThreadPerTaskExecutor();
  }

  @Bean(initMethod = "reconcileOnStartup")
  AgentExecutionService agentExecutionService(
      AgentExecutionStore agentExecutionStore,
      @Qualifier("agentExecutionExecutor") ExecutorService agentExecutionExecutor,
      AgentRunEventPublisher agentRunEventPublisher,
      io.oryxos.core.cluster.ClusterProperties clusterProperties) {
    return new AgentExecutionService(
        agentExecutionStore,
        agentExecutionExecutor,
        Clock.systemDefaultZone(),
        agentRunEventPublisher,
        clusterProperties.isEnabled());
  }
}
