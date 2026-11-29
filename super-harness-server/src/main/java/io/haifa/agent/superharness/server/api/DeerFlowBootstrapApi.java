package io.haifa.agent.superharness.server.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import io.haifa.agent.auth.localmodel.WindowsCredentialManagerClient;
import io.haifa.agent.superharness.server.api.dto.AuthMeResponse;
import io.haifa.agent.superharness.server.api.dto.FeaturesResponse;
import io.haifa.agent.superharness.server.api.dto.HealthResponse;
import io.haifa.agent.superharness.server.api.dto.SetupStatusResponse;
import java.net.InetAddress;
import io.haifa.agent.sdk.tool.JavaTool;
import io.haifa.agent.superharness.server.channels.feishu.FeishuAgentBridge;
import io.haifa.agent.superharness.server.channels.feishu.FeishuChannelCatalog;
import io.haifa.agent.superharness.server.channels.feishu.FeishuChannelWorker;
import io.haifa.agent.superharness.server.channels.feishu.FeishuChatThreadStore;
import io.haifa.agent.superharness.server.channels.feishu.FeishuTransport;
import io.haifa.agent.superharness.server.channels.feishu.ImmediateFeishuTransport;
import io.haifa.agent.superharness.server.channels.feishu.InProcessFeishuAgentBridge;
import io.haifa.agent.superharness.server.channels.feishu.LarkSdkFeishuTransport;
import io.haifa.agent.superharness.server.channels.wechat.WechatChannelWorker;
import io.haifa.agent.superharness.server.channels.wechat.WechatQrLogin;
import io.haifa.agent.superharness.server.channels.wechat.WechatTransport;
import io.haifa.agent.superharness.server.config.ChannelConnectionStore;
import io.haifa.agent.superharness.server.config.ChannelRuntimeConfigStore;
import io.haifa.agent.superharness.server.config.LocalServerConfiguration;
import io.haifa.agent.superharness.server.config.McpConfigStore;
import io.haifa.agent.superharness.server.config.McpRunTools;
import io.haifa.agent.superharness.server.config.SchedulerRunConfiguration;
import io.haifa.agent.superharness.server.config.SkillConfigStore;
import io.haifa.agent.superharness.server.config.SkillRunTools;
import io.haifa.agent.superharness.server.config.SubagentCatalogStore;
import io.haifa.agent.superharness.server.plan.PlanAuthoringResources;
import io.haifa.agent.superharness.server.prompt.AgentPromptContext;
import io.haifa.agent.superharness.server.run.HaifaRunBridge;
import io.haifa.agent.superharness.server.schedule.ScheduleDispatchService;
import io.haifa.agent.superharness.server.schedule.ScheduleStore;
import io.haifa.agent.superharness.server.tool.agent.ProductionSetupAgentTool;
import io.haifa.agent.superharness.server.tool.agent.ProductionUpdateAgentTool;
import io.haifa.agent.superharness.server.tool.clarification.ProductionAskClarificationTool;
import io.haifa.agent.superharness.server.tool.file.FileToolSession;
import io.haifa.agent.superharness.server.tool.file.ProductionGlobTool;
import io.haifa.agent.superharness.server.tool.file.ProductionGrepTool;
import io.haifa.agent.superharness.server.tool.file.ProductionListUploadedFilesTool;
import io.haifa.agent.superharness.server.tool.file.ProductionLsTool;
import io.haifa.agent.superharness.server.tool.file.ProductionPresentFilesTool;
import io.haifa.agent.superharness.server.tool.file.ProductionReadFileTool;
import io.haifa.agent.superharness.server.tool.file.ProductionStrReplaceTool;
import io.haifa.agent.superharness.server.tool.file.ProductionViewImageTool;
import io.haifa.agent.superharness.server.tool.file.ProductionWriteFileTool;
import io.haifa.agent.superharness.server.tool.web.ProductionImageSearchTool;
import io.haifa.agent.superharness.server.tool.web.ProductionWebFetchTool;
import io.haifa.agent.superharness.server.tool.web.ProductionWebSearchTool;
import io.haifa.agent.superharness.server.tool.web.WebToolConfig;
import io.haifa.agent.superharness.workspace.PersistentProjectWorkspaceService;
import io.haifa.agent.superharness.workspace.RestrictedWorkspaceService;
import io.haifa.agent.superharness.workspace.WorkspaceChangeLimits;
import io.haifa.agent.superharness.workspace.WorkspaceLimits;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/** Minimal HTTP compatibility surface consumed during frozen DeerFlow UI bootstrap. */
public final class DeerFlowBootstrapApi implements AutoCloseable {
    static final String CONTINUATION_KEY_REFERENCE_ENVIRONMENT =
            "HAIFA_SUPER_HARNESS_CONTINUATION_KEY_REF";
    static final String DEFAULT_CONTINUATION_KEY_REFERENCE =
            "os://HAIFA_SUPER_HARNESS_CONTINUATION_KEY";
    public static final String DEFAULT_USER_ID = "default";
    static final String DEFAULT_SYSTEM_ROLE = "admin";
    static final String DEFAULT_USER_EMAIL = "default@test.local";
    public static final List<String> DEFAULT_PERMISSIONS =
            List.of(
                    "threads:read",
                    "threads:write",
                    "threads:delete",
                    "runs:create",
                    "runs:read",
                    "runs:cancel",
                    "projects:read",
                    "projects:write",
                    "projects:delete");

    private final io.javalin.Javalin javalin;
    private final io.haifa.agent.superharness.server.auth.LocalAuthService localAuth;
    private final String bindHost;
    private final int bindPort;
    private final ExecutorService executor;
    private final ObjectMapper objectMapper;
    private final DeerFlowThreadRunApi threadRunApi;
    private final DeerFlowConfigurationApi configurationApi;
    private final SubagentCatalogStore subagentCatalog;
    private final DeerFlowMcpApi mcpApi;
    private final DeerFlowChannelsApi channelsApi;
    private final FeishuChannelWorker feishuWorker;
    private final WechatChannelWorker wechatWorker;
    private final DeerFlowSkillsApi skillsApi;
    private final DeerFlowLarkIntegrationsApi larkIntegrationsApi;
    private final DeerFlowWorkspaceApi workspaceApi;
    private final DeerFlowProjectApi projectApi;
    private final DeerFlowTrashApi trashApi;
    private final DeerFlowInputPolishApi inputPolishApi;
    private final DeerFlowSuggestionsApi suggestionsApi;
    private final ScheduleStore scheduleStore;
    private final ScheduleDispatchService scheduler;
    private final DeerFlowScheduledTasksApi scheduledTasksApi;

    private DeerFlowBootstrapApi(
            String bindHost,
            int bindPort,
            ExecutorService executor,
            Path dataDirectory,
            SecretKey continuationKey,
            Function<JsonNode, HaifaRunBridge.ModelBinding> testRunModelResolver,
            List<? extends JavaTool<?, ?>> testRunTools,
            DeerFlowSuggestionsApi.Settings suggestionsSettings,
            SkillConfigStore testSkillStore)
            throws IOException {
        this(bindHost, bindPort, executor, dataDirectory, continuationKey, testRunModelResolver, testRunTools,
                suggestionsSettings, testSkillStore,
                io.haifa.agent.superharness.server.config.SubagentRunConfiguration.Settings.defaults());
    }

    private DeerFlowBootstrapApi(String bindHost, int bindPort, ExecutorService executor, Path dataDirectory,
            SecretKey continuationKey, Function<JsonNode, HaifaRunBridge.ModelBinding> testRunModelResolver,
            List<? extends JavaTool<?, ?>> testRunTools, DeerFlowSuggestionsApi.Settings suggestionsSettings,
            SkillConfigStore testSkillStore,
            io.haifa.agent.superharness.server.config.SubagentRunConfiguration.Settings delegationSettings) throws IOException {
        this(bindHost, bindPort, executor, dataDirectory, continuationKey, testRunModelResolver, testRunTools,
                suggestionsSettings, testSkillStore, delegationSettings, null, null,
                SchedulerRunConfiguration.defaults(), Instant::now);
    }

    private DeerFlowBootstrapApi(String bindHost, int bindPort, ExecutorService executor, Path dataDirectory,
            SecretKey continuationKey, Function<JsonNode, HaifaRunBridge.ModelBinding> testRunModelResolver,
            List<? extends JavaTool<?, ?>> testRunTools, DeerFlowSuggestionsApi.Settings suggestionsSettings,
            SkillConfigStore testSkillStore,
            io.haifa.agent.superharness.server.config.SubagentRunConfiguration.Settings delegationSettings,
            Supplier<? extends ExecutorService> executionExecutorFactory,
            Long parentWallTimeMillisForTests) throws IOException {
        this(bindHost, bindPort, executor, dataDirectory, continuationKey, testRunModelResolver, testRunTools,
                suggestionsSettings, testSkillStore, delegationSettings, executionExecutorFactory,
                parentWallTimeMillisForTests, SchedulerRunConfiguration.defaults(), Instant::now);
    }

    private DeerFlowBootstrapApi(String bindHost, int bindPort, ExecutorService executor, Path dataDirectory,
            SecretKey continuationKey, Function<JsonNode, HaifaRunBridge.ModelBinding> testRunModelResolver,
            List<? extends JavaTool<?, ?>> testRunTools, DeerFlowSuggestionsApi.Settings suggestionsSettings,
            SkillConfigStore testSkillStore,
            io.haifa.agent.superharness.server.config.SubagentRunConfiguration.Settings delegationSettings,
            Supplier<? extends ExecutorService> executionExecutorFactory,
            Long parentWallTimeMillisForTests,
            SchedulerRunConfiguration schedulerConfiguration,
            Supplier<Instant> schedulerClock) throws IOException {
        this(bindHost, bindPort, executor, dataDirectory, continuationKey, testRunModelResolver, testRunTools,
                suggestionsSettings, testSkillStore, delegationSettings, executionExecutorFactory,
                parentWallTimeMillisForTests, schedulerConfiguration, schedulerClock, null);
    }

    private DeerFlowBootstrapApi(String bindHost, int bindPort, ExecutorService executor, Path dataDirectory,
            SecretKey continuationKey, Function<JsonNode, HaifaRunBridge.ModelBinding> testRunModelResolver,
            List<? extends JavaTool<?, ?>> testRunTools, DeerFlowSuggestionsApi.Settings suggestionsSettings,
            SkillConfigStore testSkillStore,
            io.haifa.agent.superharness.server.config.SubagentRunConfiguration.Settings delegationSettings,
            Supplier<? extends ExecutorService> executionExecutorFactory,
            Long parentWallTimeMillisForTests,
            SchedulerRunConfiguration schedulerConfiguration,
            Supplier<Instant> schedulerClock,
            Map<String, String> environment) throws IOException {
        this.localAuth = io.haifa.agent.superharness.server.auth.LocalAuthService.takePending();
        this.bindHost = bindHost;
        this.bindPort = bindPort;
        this.executor = executor;
        this.objectMapper = new ObjectMapper();
        this.javalin = io.javalin.Javalin.create(config -> {
            config.showJavalinBanner = false;
            config.useVirtualThreads = true;
            config.jsonMapper(new io.javalin.json.JavalinJackson(objectMapper, true));
        });
        this.configurationApi = new DeerFlowConfigurationApi(objectMapper, dataDirectory);
        this.subagentCatalog = new SubagentCatalogStore(objectMapper, dataDirectory);
        McpConfigStore mcpStore = new McpConfigStore(objectMapper, dataDirectory);
        this.mcpApi = new DeerFlowMcpApi(objectMapper, mcpStore);
        ChannelRuntimeConfigStore channelRuntimeStore =
                new ChannelRuntimeConfigStore(objectMapper, dataDirectory);
        ChannelConnectionStore channelConnectionStore =
                new ChannelConnectionStore(objectMapper, dataDirectory);
        SkillConfigStore skillStore = testSkillStore == null
                ? new SkillConfigStore(
                        objectMapper, dataDirectory, SkillConfigStore.repositoryRootFromWorkingDirectory())
                : testSkillStore;
        PersistentProjectWorkspaceService projects = new PersistentProjectWorkspaceService(
                dataDirectory.resolve("workspace"), WorkspaceLimits.defaults(), WorkspaceChangeLimits.defaults());
        RestrictedWorkspaceService toolWorkspace = new RestrictedWorkspaceService(
                dataDirectory.resolve("workspace"), WorkspaceLimits.defaults());
        Function<JsonNode, HaifaRunBridge.ModelBinding> modelResolver =
                testRunModelResolver == null
                        ? configurationApi::resolveRunModel
                        : testRunModelResolver;
        var skillScreening = new io.haifa.agent.superharness.server.config.SkillPackageScreening(objectMapper, dataDirectory);
        if (testSkillStore == null) skillStore.configureWriteScreening(skillScreening.writes(modelResolver));
        PlanAuthoringResources.verifyResources();
        this.threadRunApi = new DeerFlowThreadRunApi(
                objectMapper,
                modelResolver,
                projectId -> projects.projectExists(
                        io.haifa.agent.superharness.server.auth.AccessOwner.current(), projectId),
                projects,
                dataDirectory,
                continuationKey,
                scope -> promptReadyTools(testRunTools, projects, toolWorkspace, scope, configurationApi,
                        skillStore, skillScreening, localAuth, environment),
                new DeerFlowConversationService.McpProjectionProvider() {
                    @Override
                    public McpRunTools.Projection forRun(JsonNode body) {
                        return McpRunTools.projection(
                                mcpStore.servers(),
                                configurationApi.resolveMcpPluginSelection(body),
                                new java.util.ArrayList<>());
                    }

                    @Override
                    public McpRunTools.Projection forSelection(McpRunTools.Selection selection) {
                        return McpRunTools.projection(
                                mcpStore.servers(), selection, new java.util.ArrayList<>());
                    }
                },
                testRunModelResolver != null && testSkillStore == null
                        ? DeerFlowConversationService.SkillProjectionProvider.none()
                        : new DeerFlowConversationService.SkillProjectionProvider() {
                            @Override
                            public SkillRunTools.Projection forRun(JsonNode body) {
                                return skillStore.projection(configurationApi.resolveSkillSelection(body));
                            }

                            @Override
                            public SkillRunTools.Projection forRun(
                                    JsonNode body, io.haifa.agent.sdk.api.SdkCaller caller) {
                                return skillStore.projection(configurationApi.resolveSkillSelection(body), caller);
                            }

                            @Override
                            public SkillRunTools.Projection forRecovery(SkillRunTools.Selection selection) {
                                return skillStore.recoveryProjection(selection);
                            }

                            @Override
                            public SkillRunTools.Projection forRecovery(SkillRunTools.Selection selection, Map<String, String> versions) {
                                return skillStore.recoveryProjection(selection, versions);
                            }

                            @Override
                            public SkillRunTools.Projection forRecovery(SkillRunTools.Selection selection,
                                    Map<String, String> versions, io.haifa.agent.sdk.api.SdkCaller caller) {
                                return skillStore.recoveryProjection(selection, versions, caller);
                            }
                        },
                new DeerFlowUploadContext(toolWorkspace),
                configurationApi::resolveAgentPromptContext,
                HaifaRunBridge::frozenInstructionDiagnostic,
                (body, parent) -> {
                    if (!DeerFlowConfigurationApi.subagentEnabled(body)) {
                        return io.haifa.agent.superharness.server.config.SubagentRunConfiguration.disabled();
                    }
                    SubagentCatalogStore.RuntimeSnapshot catalog;
                    try {
                        catalog = subagentCatalog.runtimeSnapshot();
                    } catch (IOException unavailable) {
                        // Only an unreadable directory can disable delegation. Selected Agent,
                        // Child model and declaration errors retain their admission failure.
                        System.getLogger(DeerFlowBootstrapApi.class.getName()).log(System.Logger.Level.WARNING,
                                "Subagent configuration unavailable; admitting Run without delegation");
                        return io.haifa.agent.superharness.server.config.SubagentRunConfiguration.disabled();
                    }
                    return io.haifa.agent.superharness.server.config.SubagentRunConfiguration.project(
                            catalog, configurationApi.resolveAllowedSubagents(body),
                            parent, configurationApi::resolveChildModel, delegationSettings);
                }, new io.haifa.agent.runtime.api.ChildRunCapacity(delegationSettings.runningCapacity()),
                executionExecutorFactory, parentWallTimeMillisForTests, environment, configurationApi::modelContextWindow);
        this.scheduleStore = new ScheduleStore(objectMapper, dataDirectory);
        // The shared conversation service owns the in-process background launch seam: it is the only
        // component that can build the public SDK bridge from private state (Thread/session/model
        // binding). The HTTP adapter and the Feishu bridge share that same instance.
        this.scheduler = new ScheduleDispatchService(scheduleStore, threadRunApi.conversations(),
                schedulerConfiguration, schedulerClock);
        this.scheduledTasksApi = new DeerFlowScheduledTasksApi(
                objectMapper,
                scheduleStore,
                scheduler,
                schedulerConfiguration,
                threadId -> threadRunApi.conversations().hasThread(threadId)
                        && threadRunApi.conversations().threadVisibleToCurrentOwner(threadId),
                configurationApi::agentExists,
                schedulerClock);
        // createForTests injects a model resolver: use the no-network transport so REST fixtures
        // never open a real Feishu WebSocket. Production create() uses the official Lark SDK.
        FeishuTransport.Factory transportFactory = testRunModelResolver != null
                ? ImmediateFeishuTransport::new
                : LarkSdkFeishuTransport::new;
        // Same RestrictedWorkspaceService as DeerFlowUploadContext / tool assembly so Feishu
        // attachments land in the Thread uploads area the web composer uses.
        FeishuChannelCatalog feishuCatalog = new FeishuChannelCatalog() {
            @Override
            public java.util.List<String> listExecutableModelNames() {
                return configurationApi.listExecutableModelNames();
            }

            @Override
            public java.util.List<FeishuAgentBridge.AgentListItem> listAgents() {
                return configurationApi.listAgentCatalog().stream()
                        .map(item -> new FeishuAgentBridge.AgentListItem(item.name(), item.description()))
                        .toList();
            }

            @Override
            public boolean agentExists(String name) {
                return configurationApi.agentExists(name);
            }
        };
        FeishuAgentBridge feishuAgentBridge =
                new InProcessFeishuAgentBridge(
                        objectMapper, threadRunApi.conversations(), toolWorkspace, feishuCatalog);
        var lark = io.haifa.agent.superharness.server.integrations.lark.LarkIntegrationService.production(
                objectMapper, dataDirectory, skillStore);
        this.feishuWorker = new FeishuChannelWorker(
                channelConnectionStore,
                new FeishuChatThreadStore(objectMapper, dataDirectory),
                feishuAgentBridge,
                transportFactory,
                lark,
                environment == null ? null : environment.get(FeishuChannelWorker.PUBLIC_WEB_URL_ENV));
        WechatTransport wechatTransport = testRunModelResolver == null ? WechatTransport.http(objectMapper) : null;
        this.wechatWorker = wechatTransport == null ? null : new WechatChannelWorker(
                objectMapper, wechatTransport, channelConnectionStore, dataDirectory,
                (owner, thread, text) -> {
                    var result = feishuAgentBridge.runTurn(owner, thread, Map.of("channel", "wechat"), text);
                    if (result.pending() != null) {
                        return "这条对话需要确认，请在 Super Harness 网页打开会话处理。";
                    }
                    String reply = result.assistantText();
                    return reply == null || reply.isBlank() ? "本轮没有文本回复，请在网页查看会话。" : reply;
                });
        this.channelsApi = new DeerFlowChannelsApi(
                objectMapper, channelRuntimeStore, channelConnectionStore, feishuWorker,
                true, true, wechatWorker,
                wechatTransport == null ? null : new WechatQrLogin(objectMapper, wechatTransport));
        this.workspaceApi = new DeerFlowWorkspaceApi(
                objectMapper, dataDirectory.resolve("workspace"), threadRunApi.conversations()::hasThread);
        this.skillsApi = new DeerFlowSkillsApi(objectMapper, skillStore, workspaceApi);
        this.larkIntegrationsApi = new DeerFlowLarkIntegrationsApi(objectMapper, lark);
        this.projectApi = new DeerFlowProjectApi(objectMapper, projects, threadRunApi.conversations(), workspaceApi);
        this.trashApi = new DeerFlowTrashApi(objectMapper, projects);
        this.inputPolishApi = new DeerFlowInputPolishApi(objectMapper, modelResolver);
        this.suggestionsApi = new DeerFlowSuggestionsApi(
                objectMapper, modelResolver, threadRunApi.conversations()::hasThread, suggestionsSettings);
        registerRoutes();
    }

    /**
     * The frozen lead prompt names default tools. Test assemblies keep their explicit overrides
     * and receive the remaining production defaults so reconciliation uses the actual catalog.
     */
    private static List<? extends JavaTool<?, ?>> promptReadyTools(
            List<? extends JavaTool<?, ?>> configured,
            PersistentProjectWorkspaceService projects,
            RestrictedWorkspaceService toolWorkspace,
            DeerFlowConversationService.ThreadToolScope scope,
            DeerFlowConfigurationApi configuration,
            SkillConfigStore skills,
            io.haifa.agent.superharness.server.config.SkillPackageScreening skillScreening,
            io.haifa.agent.superharness.server.auth.LocalAuthService localAuth,
            Map<String, String> environment) {
        List<JavaTool<?, ?>> tools = new java.util.ArrayList<>(configured);
        for (JavaTool<?, ?> tool : fileTools(scope, projects, toolWorkspace, environment)) {
            if (tools.stream().noneMatch(existing -> existing.spec().name().equals(tool.spec().name()))) {
                tools.add(tool);
            }
        }
        AgentPromptContext agent = scope.agentPrompt();
        java.util.function.Consumer<com.fasterxml.jackson.databind.node.ObjectNode> validateCandidate = candidate -> {
            SkillRunTools.Selection selectedSkills = SkillRunTools.Selection.fromJson(candidate.get("skills"));
            selectedSkills.names().ifPresent(names -> names.forEach(name -> {
                if (skills.detail(name).isEmpty()) throw new IllegalArgumentException("Skill is not installed");
            }));
            AgentPromptContext nextAgent = new AgentPromptContext(
                    candidate.path("name").asText(), false, candidate.path("soul").asText());
            var nextScope = new DeerFlowConversationService.ThreadToolScope(
                    scope.threadId(), scope.projectId(), scope.currentRunUploads(), nextAgent, scope.sdkCaller());
            // Pure M2 composition checks the complete registered catalog and SDK instruction limit
            // before the existing ConfigurationStore performs its single atomic replacement.
            HaifaRunBridge.promptSignatureFor(
                    promptReadyTools(configured, projects, toolWorkspace, nextScope, configuration, skills,
                            skillScreening, localAuth, environment),
                    skills.projection(selectedSkills, scope.sdkCaller()), nextAgent);
        };
        java.util.function.BooleanSupplier configAdmin = () -> localAuth == null
                || localAuth.allowsGlobalConfigMutation(
                        io.haifa.agent.superharness.server.auth.ThreadOwners.of(scope.threadId()));
        if (agent.bootstrap()) {
            tools.add(new ProductionSetupAgentTool(agent.agentName(), input -> {
                configuration.setupAgentForTool(agent.agentName(), input, validateCandidate);
                return new ProductionSetupAgentTool.Output(true,
                        "Agent '" + agent.agentName() + "' created successfully!");
            }, configAdmin, scope.sdkCaller()));
        } else if (agent.agentName() != null) {
            tools.add(new ProductionUpdateAgentTool(agent.agentName(), input -> {
                configuration.updateAgentForTool(agent.agentName(), input, validateCandidate);
                return new ProductionUpdateAgentTool.Output(true,
                        "Agent '" + agent.agentName() + "' updated successfully!");
            }, configAdmin, scope.sdkCaller()));
        }
        if (tools.stream().noneMatch(tool -> tool.spec().name().equals("skill_manage"))) {
            tools.add(new io.haifa.agent.superharness.server.tool.skill.ProductionSkillManageTool(
                    skills, scope.threadId(), configAdmin, scope.sdkCaller()));
        }
        if (tools.stream().noneMatch(tool -> tool.spec().name().equals("review_skill_package"))) {
            tools.add(new io.haifa.agent.superharness.server.tool.skill.ProductionReviewSkillPackageTool(skills, skillScreening, path -> {
                try { return DeerFlowWorkspaceApi.readSkillReviewTarget(projects, toolWorkspace, scope.threadId(), path); }
                catch (IOException invalid) { throw new java.io.UncheckedIOException(invalid); }
            }, scope.sdkCaller()));
        }
        return tools;
    }

    /**
     * The frozen DeerFlow default tool set for one Thread: the eight frozen default file tools
     * ({@code read_file}, {@code write_file}, {@code str_replace}, {@code ls}, {@code glob},
     * {@code grep}, {@code list_uploaded_files}, {@code present_files}) plus the side-effect-free
     * {@code ask_clarification} and the three frozen default web tools ({@code web_search},
     * {@code web_fetch}, {@code image_search}). The read/write/str_replace trio shares one
     * READ-BEFORE-WRITE session so a {@code read_file} mark is visible to the write tools; the web
     * tools share one {@link WebToolConfig} whose endpoint defaults are the real public providers.
     */
    static List<? extends JavaTool<?, ?>> fileTools(
            DeerFlowConversationService.ThreadToolScope scope,
            PersistentProjectWorkspaceService projects,
            RestrictedWorkspaceService workspace) {
        return fileTools(scope, projects, workspace, System.getenv());
    }

    private static List<? extends JavaTool<?, ?>> fileTools(
            DeerFlowConversationService.ThreadToolScope scope,
            PersistentProjectWorkspaceService projects,
            RestrictedWorkspaceService workspace,
            Map<String, String> environment) {
        FileToolSession session = new FileToolSession();
        WebToolConfig web = WebToolConfig.fromEnvironment(environment == null ? System.getenv() : environment);
        return List.of(
                new ProductionWriteFileTool(
                        scope.threadId(), scope.artifactProjectRef(), projects, workspace, session, scope.sdkCaller()),
                new ProductionReadFileTool(scope.threadId(), projects, workspace, session, scope.sdkCaller()),
                new ProductionViewImageTool(scope.threadId(), projects, workspace, scope.sdkCaller()),
                new ProductionStrReplaceTool(
                        scope.threadId(), scope.artifactProjectRef(), projects, workspace, session, scope.sdkCaller()),
                new ProductionLsTool(scope.threadId(), projects, workspace, scope.sdkCaller()),
                new ProductionGlobTool(scope.threadId(), projects, workspace, scope.sdkCaller()),
                new ProductionGrepTool(scope.threadId(), projects, workspace, scope.sdkCaller()),
                new ProductionListUploadedFilesTool(
                        scope.threadId(), projects, workspace, scope.currentRunUploads(), scope.sdkCaller()),
                new ProductionPresentFilesTool(
                        scope.threadId(), scope.artifactProjectRef(), projects, workspace, scope.sdkCaller()),
                new ProductionAskClarificationTool(scope.sdkCaller()),
                new ProductionWebSearchTool(web, scope.sdkCaller()),
                new ProductionWebFetchTool(web, scope.sdkCaller()),
                new ProductionImageSearchTool(web, scope.sdkCaller()));
    }

    public static DeerFlowBootstrapApi create(LocalServerConfiguration configuration)
            throws IOException {
        return create(
                configuration,
                Path.of(".super-harness", "data").toAbsolutePath(),
                System.getenv());
    }

    public static DeerFlowBootstrapApi create(LocalServerConfiguration configuration, Path dataDirectory)
            throws IOException {
        return createWithKey(
                configuration,
                dataDirectory,
                generateContinuationKey(),
                null,
                DeerFlowSuggestionsApi.Settings.defaults());
    }

    public static DeerFlowBootstrapApi create(
            LocalServerConfiguration configuration,
            Path dataDirectory,
            Map<String, String> environment)
            throws IOException {
        io.haifa.agent.superharness.server.auth.LocalAuthService.prepare(dataDirectory, environment);
        try {
            return createWithKey(
                    configuration,
                    dataDirectory,
                    continuationKey(environment, dataDirectory),
                    null,
                    DeerFlowSuggestionsApi.Settings.fromEnvironment(environment),
                    io.haifa.agent.superharness.server.config.SubagentRunConfiguration.Settings.fromEnvironment(environment),
                    null,
                    null,
                    SchedulerRunConfiguration.fromEnvironment(environment),
                    Instant::now,
                    environment);
        } finally {
            io.haifa.agent.superharness.server.auth.LocalAuthService.discardPending();
        }
    }

    private static DeerFlowBootstrapApi createWithKey(
            LocalServerConfiguration configuration,
            Path dataDirectory,
            SecretKey continuationKey,
            Function<JsonNode, HaifaRunBridge.ModelBinding> runModelResolver,
            DeerFlowSuggestionsApi.Settings suggestionsSettings)
            throws IOException {
        return createWithKey(configuration, dataDirectory, continuationKey, runModelResolver, suggestionsSettings,
                io.haifa.agent.superharness.server.config.SubagentRunConfiguration.Settings.defaults());
    }

    private static DeerFlowBootstrapApi createWithKey(LocalServerConfiguration configuration,
            Path dataDirectory, SecretKey continuationKey,
            Function<JsonNode, HaifaRunBridge.ModelBinding> runModelResolver,
            DeerFlowSuggestionsApi.Settings suggestionsSettings,
            io.haifa.agent.superharness.server.config.SubagentRunConfiguration.Settings delegationSettings) throws IOException {
        return createWithKey(configuration, dataDirectory, continuationKey, runModelResolver, suggestionsSettings,
                delegationSettings, null, null);
    }

    private static DeerFlowBootstrapApi createWithKey(LocalServerConfiguration configuration,
            Path dataDirectory, SecretKey continuationKey,
            Function<JsonNode, HaifaRunBridge.ModelBinding> runModelResolver,
            DeerFlowSuggestionsApi.Settings suggestionsSettings,
            io.haifa.agent.superharness.server.config.SubagentRunConfiguration.Settings delegationSettings,
            SchedulerRunConfiguration schedulerConfiguration) throws IOException {
        return createWithKey(configuration, dataDirectory, continuationKey, runModelResolver, suggestionsSettings,
                delegationSettings, null, null, schedulerConfiguration, Instant::now);
    }

    private static DeerFlowBootstrapApi createWithKey(LocalServerConfiguration configuration,
            Path dataDirectory, SecretKey continuationKey,
            Function<JsonNode, HaifaRunBridge.ModelBinding> runModelResolver,
            DeerFlowSuggestionsApi.Settings suggestionsSettings,
            io.haifa.agent.superharness.server.config.SubagentRunConfiguration.Settings delegationSettings,
            Supplier<? extends ExecutorService> executionExecutorFactory,
            Long parentWallTimeMillisForTests) throws IOException {
        return createWithKey(configuration, dataDirectory, continuationKey, runModelResolver, suggestionsSettings,
                delegationSettings, executionExecutorFactory, parentWallTimeMillisForTests,
                SchedulerRunConfiguration.defaults(), Instant::now);
    }

    private static DeerFlowBootstrapApi createWithKey(LocalServerConfiguration configuration,
            Path dataDirectory, SecretKey continuationKey,
            Function<JsonNode, HaifaRunBridge.ModelBinding> runModelResolver,
            DeerFlowSuggestionsApi.Settings suggestionsSettings,
            io.haifa.agent.superharness.server.config.SubagentRunConfiguration.Settings delegationSettings,
            Supplier<? extends ExecutorService> executionExecutorFactory,
            Long parentWallTimeMillisForTests,
            SchedulerRunConfiguration schedulerConfiguration,
            Supplier<Instant> schedulerClock) throws IOException {
        return createWithKey(configuration, dataDirectory, continuationKey, runModelResolver, suggestionsSettings,
                delegationSettings, executionExecutorFactory, parentWallTimeMillisForTests,
                schedulerConfiguration, schedulerClock, null);
    }

    private static DeerFlowBootstrapApi createWithKey(LocalServerConfiguration configuration,
            Path dataDirectory, SecretKey continuationKey,
            Function<JsonNode, HaifaRunBridge.ModelBinding> runModelResolver,
            DeerFlowSuggestionsApi.Settings suggestionsSettings,
            io.haifa.agent.superharness.server.config.SubagentRunConfiguration.Settings delegationSettings,
            Supplier<? extends ExecutorService> executionExecutorFactory,
            Long parentWallTimeMillisForTests,
            SchedulerRunConfiguration schedulerConfiguration,
            Supplier<Instant> schedulerClock,
            Map<String, String> environment) throws IOException {
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        return new DeerFlowBootstrapApi(
                configuration.bindAddress().getHostAddress(),
                configuration.port(),
                executor,
                dataDirectory,
                continuationKey,
                runModelResolver,
                List.of(),
                suggestionsSettings,
                null,
                delegationSettings,
                executionExecutorFactory, parentWallTimeMillisForTests,
                schedulerConfiguration, schedulerClock,
                environment);
    }

    /**
     * Test-only host bootstrap for the physical-execution seam: real environment-derived
     * continuation key (so the same data-root can be reopened) plus an optional SDK
     * execution-executor factory and Parent wall-time declaration. Production entry
     * points never supply these test overrides; timeout settlement stays in the SDK.
     */
    public static DeerFlowBootstrapApi createForExecutorTests(
            LocalServerConfiguration configuration,
            Path dataDirectory,
            Map<String, String> environment,
            Function<JsonNode, HaifaRunBridge.ModelBinding> runModelResolver,
            Supplier<? extends ExecutorService> executionExecutorFactory,
            Long parentWallTimeMillisForTests)
            throws IOException {
        return createWithKey(
                configuration,
                dataDirectory,
                continuationKey(environment, dataDirectory),
                runModelResolver,
                DeerFlowSuggestionsApi.Settings.fromEnvironment(environment),
                io.haifa.agent.superharness.server.config.SubagentRunConfiguration.Settings.fromEnvironment(environment),
                executionExecutorFactory, parentWallTimeMillisForTests,
                SchedulerRunConfiguration.defaults(), Instant::now,
                environment);
    }

    public static DeerFlowBootstrapApi createForTests(
            LocalServerConfiguration configuration,
            Path dataDirectory,
            Function<JsonNode, HaifaRunBridge.ModelBinding> runModelResolver)
            throws IOException {
        return createForTests(configuration, dataDirectory, runModelResolver, generateContinuationKey());
    }

    public static DeerFlowBootstrapApi createForTests(
            LocalServerConfiguration configuration,
            Path dataDirectory,
            Map<String, String> environment,
            Function<JsonNode, HaifaRunBridge.ModelBinding> runModelResolver)
            throws IOException {
        SecretKey key = environment != null && environment.containsKey(CONTINUATION_KEY_REFERENCE_ENVIRONMENT)
                ? continuationKey(environment, dataDirectory)
                : generateContinuationKey();
        return createForTests(configuration, dataDirectory, environment, runModelResolver, key);
    }

    public static DeerFlowBootstrapApi createForTests(
            LocalServerConfiguration configuration,
            Path dataDirectory,
            Map<String, String> environment,
            Function<JsonNode, HaifaRunBridge.ModelBinding> runModelResolver,
            SecretKey continuationKey)
            throws IOException {
        Map<String, String> env = environment == null ? Map.of() : environment;
        return createWithKey(
                configuration,
                dataDirectory,
                continuationKey != null ? continuationKey : generateContinuationKey(),
                runModelResolver,
                DeerFlowSuggestionsApi.Settings.fromEnvironment(env),
                io.haifa.agent.superharness.server.config.SubagentRunConfiguration.Settings.fromEnvironment(env),
                null, null,
                SchedulerRunConfiguration.fromEnvironment(env), Instant::now,
                env);
    }

    /**
     * Scheduler test bootstrap: a deterministic model resolver plus an explicit scheduler
     * configuration and clock so dispatch, queue-timeout and recovery boundaries are reproducible.
     * Production never supplies a clock; the worker always uses the real system clock.
     */
    public static DeerFlowBootstrapApi createForSchedulerTests(
            LocalServerConfiguration configuration,
            Path dataDirectory,
            SecretKey continuationKey,
            Function<JsonNode, HaifaRunBridge.ModelBinding> runModelResolver,
            SchedulerRunConfiguration schedulerConfiguration,
            Supplier<Instant> schedulerClock)
            throws IOException {
        return createWithKey(
                configuration,
                dataDirectory,
                continuationKey,
                runModelResolver,
                DeerFlowSuggestionsApi.Settings.defaults(),
                io.haifa.agent.superharness.server.config.SubagentRunConfiguration.Settings.defaults(),
                null,
                null,
                schedulerConfiguration,
                schedulerClock);
    }

    public static DeerFlowBootstrapApi createForTests(
            LocalServerConfiguration configuration,
            Path dataDirectory,
            Function<JsonNode, HaifaRunBridge.ModelBinding> runModelResolver,
            DeerFlowSuggestionsApi.Settings suggestionsSettings)
            throws IOException {
        return createWithKey(
                configuration, dataDirectory, generateContinuationKey(), runModelResolver, suggestionsSettings);
    }

    public static DeerFlowBootstrapApi createForInteractionTests(
            LocalServerConfiguration configuration,
            Path dataDirectory,
            Function<JsonNode, HaifaRunBridge.ModelBinding> runModelResolver,
            List<? extends JavaTool<?, ?>> tools)
            throws IOException {
        return createForInteractionTests(
                configuration, dataDirectory, generateContinuationKey(), runModelResolver, tools);
    }

    public static DeerFlowBootstrapApi createForInteractionTests(
            LocalServerConfiguration configuration,
            Path dataDirectory,
            SecretKey continuationKey,
            Function<JsonNode, HaifaRunBridge.ModelBinding> runModelResolver,
            List<? extends JavaTool<?, ?>> tools)
            throws IOException {
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        return new DeerFlowBootstrapApi(
                configuration.bindAddress().getHostAddress(),
                configuration.port(),
                executor,
                dataDirectory,
                continuationKey,
                runModelResolver,
                tools,
                DeerFlowSuggestionsApi.Settings.defaults(),
                null);
    }

    public static DeerFlowBootstrapApi createForTests(
            LocalServerConfiguration configuration,
            Path dataDirectory,
            Function<JsonNode, HaifaRunBridge.ModelBinding> runModelResolver,
            SecretKey continuationKey)
            throws IOException {
        return createWithKey(
                configuration,
                dataDirectory,
                continuationKey,
                runModelResolver,
                DeerFlowSuggestionsApi.Settings.defaults());
    }

    public static DeerFlowBootstrapApi createForSkillTests(
            LocalServerConfiguration configuration,
            Path dataDirectory,
            SecretKey continuationKey,
            Function<JsonNode, HaifaRunBridge.ModelBinding> runModelResolver,
            List<? extends JavaTool<?, ?>> tools,
            SkillConfigStore skillStore)
            throws IOException {
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        return new DeerFlowBootstrapApi(
                configuration.bindAddress().getHostAddress(),
                configuration.port(),
                executor,
                dataDirectory,
                continuationKey,
                runModelResolver,
                tools,
                DeerFlowSuggestionsApi.Settings.defaults(),
                skillStore);
    }

    private static SecretKey continuationKey(Map<String, String> environment, Path dataDirectory) {
        return continuationKey(
                environment, dataDirectory, WindowsCredentialManagerClient.defaultClient());
    }

    static SecretKey continuationKey(
            Map<String, String> environment,
            Path dataDirectory,
            WindowsCredentialManagerClient credentials) {
        boolean explicitReference = environment.containsKey(CONTINUATION_KEY_REFERENCE_ENVIRONMENT);
        String reference = environment.getOrDefault(
                CONTINUATION_KEY_REFERENCE_ENVIRONMENT, DEFAULT_CONTINUATION_KEY_REFERENCE);
        String encoded;
        if (reference.startsWith("env://")) {
            String name = credentialName(reference, "env://");
            encoded = environment.get(name);
            if (encoded == null || encoded.isBlank()) {
                throw new IllegalStateException("continuation key credential is unavailable");
            }
        } else if (reference.startsWith("os://")) {
            String name = credentialName(reference, "os://");
            if (reference.equals(DEFAULT_CONTINUATION_KEY_REFERENCE)) {
                name = defaultOsCredentialName(dataDirectory);
            }
            String target = "haifa:os:" + name;
            Optional<String> stored = credentials.read(target).filter(value -> !value.isBlank());
            if (stored.isPresent()) {
                encoded = stored.orElseThrow();
            } else if (explicitReference) {
                throw new IllegalStateException("continuation key credential is unavailable");
            } else {
                Optional<String> legacy = credentials
                        .read("haifa:os:" + legacyOsCredentialName(dataDirectory))
                        .filter(value -> !value.isBlank());
                if (legacy.isPresent()) {
                    // Reuse the pre-existing per-data-root key without changing it. The legacy
                    // target is left untouched so every existing Runtime database stays readable;
                    // only fresh data-roots provision the single fixed target.
                    encoded = legacy.orElseThrow();
                } else {
                    Path database = dataDirectory.toAbsolutePath()
                            .normalize()
                            .resolve("runtime")
                            .resolve("haifa-agent.sqlite");
                    if (java.nio.file.Files.exists(database)) {
                        throw new IllegalStateException(
                                "continuation key credential is unavailable for the existing Runtime database");
                    }
                    credentials.write(
                            target, Base64.getEncoder().encodeToString(generateContinuationKey().getEncoded()));
                    // Concurrent first-time starters can race on the shared fixed target; adopt
                    // whichever value ends up stored so they converge on a single key.
                    encoded = credentials
                            .read(target)
                            .filter(value -> !value.isBlank())
                            .orElseThrow(() -> new IllegalStateException(
                                    "continuation key credential could not be verified after provisioning"));
                }
            }
        } else {
            throw new IllegalArgumentException(
                    CONTINUATION_KEY_REFERENCE_ENVIRONMENT + " must use env:// or os://");
        }
        try {
            byte[] key = Base64.getDecoder().decode(encoded.trim());
            if (key.length != 32) {
                throw new IllegalArgumentException("continuation key credential must contain a 256-bit key");
            }
            return new SecretKeySpec(key, "AES");
        } catch (IllegalArgumentException invalid) {
            if (invalid.getMessage() != null && invalid.getMessage().startsWith("continuation key credential")) {
                throw invalid;
            }
            throw new IllegalArgumentException("continuation key credential is not valid Base64", invalid);
        }
    }

    private static String credentialName(String reference, String prefix) {
        String name = reference.substring(prefix.length());
        if (!name.matches("[A-Za-z_][A-Za-z0-9_-]*")) {
            throw new IllegalArgumentException("continuation key credential reference is invalid");
        }
        return name;
    }

    static String defaultOsCredentialName(Path dataDirectory) {
        // Single fixed OS credential shared by every data-root. The previous per-data-root
        // SHA-256 slot name wrote one credential per data-root and eventually filled the
        // Windows Credential Manager; see W18-ContinuationKeyOsCredentialLeak.
        return "HAIFA_SUPER_HARNESS_CONTINUATION_KEY";
    }

    static String legacyOsCredentialName(Path dataDirectory) {
        // Pre-fix per-data-root target, still read as a fallback so existing Runtime
        // databases stay decryptable: HAIFA_SUPER_HARNESS_CONTINUATION_KEY_<sha256(data-root)[:16]>.
        String canonicalIdentity = dataDirectory.toAbsolutePath()
                .normalize()
                .toString()
                .toLowerCase(java.util.Locale.ROOT);
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(canonicalIdentity.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return "HAIFA_SUPER_HARNESS_CONTINUATION_KEY_" + java.util.HexFormat.of().formatHex(digest, 0, 8);
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is required", impossible);
        }
    }

    private static SecretKey generateContinuationKey() {
        try {
            KeyGenerator generator = KeyGenerator.getInstance("AES");
            generator.init(256, new SecureRandom());
            return generator.generateKey();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("AES-256 is required", exception);
        }
    }

    public void start() {
        javalin.start(bindHost, bindPort);
        // Reopen Feishu WS when runtime-config.json still has credentials (DeerFlow ChannelService
        // merges runtime config at startup). Call after HTTP bind and after test transport overrides.
        channelsApi.restorePersistedFeishuWorker();
        channelsApi.restorePersistedWechatWorker();
        // A disabled scheduler stays inert; an enabled one starts its single daemon worker.
        scheduler.start();
    }

    public InetSocketAddress address() {
        try {
            return new InetSocketAddress(InetAddress.getByName(bindHost), javalin.port());
        } catch (Exception e) {
            return new InetSocketAddress(bindHost, javalin.port());
        }
    }

    public DeerFlowThreadRunApi threadRunApi() {
        return threadRunApi;
    }

    public ScheduleDispatchService scheduler() {
        return scheduler;
    }

    /** Package/test-visible Feishu worker (L1b). */
    FeishuChannelWorker feishuWorker() {
        return feishuWorker;
    }

    DeerFlowChannelsApi channelsApi() {
        return channelsApi;
    }

    /** Read-only product definitions for the public SDK assembly; no execution state. */
    public SubagentCatalogStore.RuntimeSnapshot subagentCatalogSnapshot() throws IOException {
        return subagentCatalog.runtimeSnapshot();
    }

    int cachedRunCount() {
        return threadRunApi.conversations().cachedRunCount();
    }

    void resetTurnPageReads(String threadId) {
        threadRunApi.conversations().resetTurnPageReads(threadId);
    }

    long turnPageReads(String threadId) {
        return threadRunApi.conversations().turnPageReads(threadId);
    }

    public boolean hasAttachedBridge(String threadId) {
        return threadRunApi.conversations().hasAttachedBridge(threadId);
    }

    @Override
    public void close() {
        try {
            // Stop dispatching before the Run bridge and Thread API are torn down.
            scheduler.close();
        } catch (RuntimeException ignored) {
            // Best-effort bounded stop; teardown continues.
        }
        try {
            feishuWorker.close();
            if (wechatWorker != null) {
                wechatWorker.close();
            }
        } catch (RuntimeException ignored) {
            // Best-effort worker stop before tearing down the HTTP server.
        }
        javalin.stop();
        threadRunApi.close();
        executor.close();
    }

    private static final List<io.javalin.http.HandlerType> HTTP_METHODS =
            java.util.Arrays.stream(io.javalin.http.HandlerType.values())
                    .filter(io.javalin.http.HandlerType::isHttpMethod)
                    .toList();

    private void registerRoutes() {
        javalin.before(ctx -> {
            String remoteAddr = ctx.req().getRemoteAddr();
            try {
                InetAddress addr = InetAddress.getByName(remoteAddr != null ? remoteAddr : "127.0.0.1");
                if (!addr.isLoopbackAddress()
                        && !io.haifa.agent.superharness.server.auth.LocalAuthService.sessionAuthActive()) {
                    ctx.status(403)
                            .contentType("application/json")
                            .header("Cache-Control", "no-store")
                            .header("X-Content-Type-Options", "nosniff")
                            .result(objectMapper.writeValueAsBytes(
                                    Map.of("detail", "Local profile accepts loopback clients only")));
                    ctx.skipRemainingHandlers();
                }
            } catch (Exception e) {
                ctx.status(403)
                        .contentType("application/json")
                        .header("Cache-Control", "no-store")
                        .header("X-Content-Type-Options", "nosniff")
                        .result(objectMapper.writeValueAsBytes(
                                Map.of("detail", "Local profile accepts loopback clients only")));
                ctx.skipRemainingHandlers();
            }
        });

        registerExactGet("/health", new HealthResponse("ok"));
        if (localAuth == null) {
            registerExactGet(
                    "/api/v1/auth/setup-status",
                    new SetupStatusResponse(false, false));
            registerExactGet(
                    "/api/v1/auth/me",
                    new AuthMeResponse(
                            DEFAULT_USER_ID,
                            DEFAULT_USER_EMAIL,
                            DEFAULT_SYSTEM_ROLE,
                            false,
                            null,
                            DEFAULT_PERMISSIONS));
        } else {
            localAuth.install(javalin);
        }
        registerExactGet("/api/features", FeaturesResponse.defaults());

        if (localAuth != null) {
            threadRunApi.conversations().memories().ifPresent(memory ->
                    bindPrefix(DeerFlowMemoryApi.PATH, new DeerFlowMemoryApi(objectMapper, memory)));
        }
        bindPrefix("/api/models", configurationApi);
        bindPrefix("/api/managed-models", configurationApi, true);
        bindPrefix("/api/agents", configurationApi, true);
        // Frozen DeerFlow exposes the bundled capability catalog as inert read-only metadata.
        bindPrefix(DeerFlowCapabilityCatalogApi.PATH, new DeerFlowCapabilityCatalogApi(objectMapper));
        bindPrefix(
                "/api/subagents",
                new DeerFlowSubagentCatalogApi(
                        objectMapper,
                        subagentCatalog,
                        configurationApi::isConfiguredModel,
                        ignored -> io.haifa.agent.superharness.server.auth.AccessOwner.admin()));
        bindPrefix("/api/mcp", mcpApi, true);
        // Admin is enforced inside DeerFlowChannelsApi for runtime-config only;
        // ordinary owners must POST connect and DELETE their connections.
        bindPrefix("/api/channels", channelsApi);
        bindPrefix("/api/skills", skillsApi, true);
        // Only POST /install is administrator-gated, inside the handler, mirroring the frozen
        // router; per-user config/OAuth must stay self-service.
        bindPrefix("/api/integrations", larkIntegrationsApi);
        bindPrefix(DeerFlowInputPolishApi.PATH, inputPolishApi);
        bindPrefix("/api/suggestions", suggestionsApi);
        bindPrefix("/api/projects", projectApi);
        bindPrefix("/api/trash", trashApi);
        bindPrefix("/api/scheduled-tasks", scheduledTasksApi);
        bindPrefix(
                "/api/threads",
                exchange -> {
                    if (!workspaceApi.tryHandle(exchange)
                            && !suggestionsApi.tryHandle(exchange)
                            && !scheduledTasksApi.tryHandle(exchange)) {
                        threadRunApi.handle(exchange);
                    }
                });

        javalin.error(404, ctx -> {
            String contentType = ctx.res().getHeader("Content-Type");
            boolean hasJson = contentType != null && contentType.startsWith("application/json");
            if (!ctx.res().isCommitted() && !hasJson) {
                ctx.status(404)
                        .contentType("application/json")
                        .header("Cache-Control", "no-store")
                        .header("X-Content-Type-Options", "nosniff")
                        .result(objectMapper.writeValueAsBytes(Map.of("detail", "Not Found")));
            }
        });

        javalin.error(405, ctx -> {
            String contentType = ctx.res().getHeader("Content-Type");
            boolean hasJson = contentType != null && contentType.startsWith("application/json");
            if (!ctx.res().isCommitted() && !hasJson) {
                ctx.status(405)
                        .header("Allow", "GET")
                        .contentType("application/json")
                        .header("Cache-Control", "no-store")
                        .header("X-Content-Type-Options", "nosniff")
                        .result(objectMapper.writeValueAsBytes(Map.of("detail", "Method Not Allowed")));
            }
        });

        // An unhandled failure previously produced Javalin's default 500 with no server-side
        // record. Log a bounded WARNING (method, path, exception class and reason/message - never
        // the request body, file contents or credentials) and keep the existing 500 semantics.
        // Explicit 4xx responses are not exceptions and keep their own handlers.
        javalin.exception(Exception.class, (exception, ctx) -> {
            System.getLogger(DeerFlowBootstrapApi.class.getName())
                    .log(System.Logger.Level.WARNING, uncaughtFailureMessage(exception, ctx));
            if (!ctx.res().isCommitted()) {
                ctx.status(500).result("Server Error");
            }
        });
    }

    private static String uncaughtFailureMessage(Exception exception, io.javalin.http.Context ctx) {
        String reason = exception instanceof java.nio.file.FileSystemException fileSystem
                ? fileSystem.getReason()
                : null;
        String detail = reason != null && !reason.isBlank() ? reason : exception.getMessage();
        StringBuilder message = new StringBuilder("Unhandled request failure ")
                .append(ctx.method())
                .append(' ')
                .append(ctx.path())
                .append(": ")
                .append(exception.getClass().getName());
        if (detail != null && !detail.isBlank()) {
            message.append(" (").append(detail).append(')');
        }
        return message.toString();
    }

    private void registerExactGet(String path, Object body) {
        javalin.get(path, ctx -> {
            ctx.status(200)
                    .contentType("application/json")
                    .header("Cache-Control", "no-store")
                    .header("X-Content-Type-Options", "nosniff")
                    .result(objectMapper.writeValueAsBytes(body));
        });
        for (io.javalin.http.HandlerType type : HTTP_METHODS) {
            if (type != io.javalin.http.HandlerType.GET) {
                javalin.addHttpHandler(type, path, ctx -> {
                    ctx.status(405)
                            .header("Allow", "GET")
                            .contentType("application/json")
                            .header("Cache-Control", "no-store")
                            .header("X-Content-Type-Options", "nosniff")
                            .result(objectMapper.writeValueAsBytes(Map.of("detail", "Method Not Allowed")));
                });
            }
        }
    }

    private void bindPrefix(String prefix, HttpHandler handler) {
        bindPrefix(prefix, handler, false);
    }

    private void bindPrefix(String prefix, HttpHandler handler, boolean adminMutations) {
        for (io.javalin.http.HandlerType type : HTTP_METHODS) {
            javalin.addHttpHandler(type, prefix, ctx -> dispatch(ctx, handler, adminMutations));
            javalin.addHttpHandler(type, prefix + "/<*subpath>", ctx -> dispatch(ctx, handler, adminMutations));
        }
    }

    private void dispatch(io.javalin.http.Context ctx, HttpHandler handler, boolean adminMutations) throws IOException {
        if (adminMutations && localAuth != null && ctx.method() != io.javalin.http.HandlerType.GET
                && !io.haifa.agent.superharness.server.auth.AccessOwner.admin()) {
            ctx.status(403)
                    .contentType("application/json")
                    .header("Cache-Control", "no-store")
                    .header("X-Content-Type-Options", "nosniff")
                    .result(objectMapper.writeValueAsBytes(Map.of("detail", "Admin privileges are required.")));
            return;
        }
        try (JavalinHttpExchange exchange = new JavalinHttpExchange(ctx)) {
            handler.handle(exchange);
        }
    }

    static boolean isLoopbackPeer(HttpExchange exchange) {
        return exchange.getRemoteAddress() != null
                && exchange.getRemoteAddress().getAddress() != null
                && exchange.getRemoteAddress().getAddress().isLoopbackAddress();
    }

    private void send(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] payload = objectMapper.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, payload.length);
        try (var responseBody = exchange.getResponseBody()) {
            responseBody.write(payload);
        }
    }

    private static Map<String, Object> orderedMap(Object... entries) {
        if (entries.length % 2 != 0) {
            throw new IllegalArgumentException("orderedMap requires key/value pairs");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        for (int index = 0; index < entries.length; index += 2) {
            result.put((String) entries[index], entries[index + 1]);
        }
        return result;
    }
}
