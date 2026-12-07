# Haifa Super Harness

Haifa Super Harness 是一个可在本地部署的 AI 助手工作台，帮助你通过对话完成资料检索、文件处理和多步骤任务。
你可以选择模型、启用技能与外部工具，让助手执行任务或委派给子智能体，并在同一界面查看执行进展、审批操作和下载成果。

本项目复用 DeerFlow 的界面与交互方式，由 [Haifa Agent SDK](https://github.com/haifa-agent/haifa-agent) 驱动任务执行，持续完善工具、技能与任务协作体验。

> [DeerFlow](https://github.com/bytedance/deer-flow) 是由字节跳动开发并开源的 AI 智能体框架，通过协同子智能体、工具与技能完成研究、编程和内容创作等复杂任务。

<table>
  <tr>
    <td width="33%"><a href="assets/images/welcome.png"><img src="assets/images/welcome.png" alt="欢迎页" width="100%"></a></td>
    <td width="33%"><a href="assets/images/setting.png"><img src="assets/images/setting.png" alt="设置页" width="100%"></a></td>
    <td width="33%"><a href="assets/images/capability.png"><img src="assets/images/capability.png" alt="能力展示" width="100%"></a></td>
  </tr>
</table>

## 架构边界

本仓库是独立的 Java 21 产品工程，仅通过 Maven 仓库中已发布的
`io.haifa:haifa-agent-bom:0.1.6-SNAPSHOT` 及公开 JAR 消费 Haifa Agent，不依赖其源码目录。
DeerFlow 固定为 `bytedance/deer-flow@e545c28ac301e6f9feae247c513d8ea8f83df294`，不随 `main` 漂移；
项目直接复用该版本前端，以 Haifa Agent 作为唯一 Agent Runtime，兼容其真实 REST/SSE/WS/文件/auth 协议。

Super Harness 是产品、兼容与集成层，不是第二套 Agent Runtime。可复用的 Runtime 能力（Run/Loop、
Memory、Tool/Skill、MCP、Sandbox、Approval、Artifact、Checkpoint、Parent/Child 等）归 Haifa Agent；
Super Harness 负责冻结 DeerFlow 协议映射、产品语义、UI/BFF、业务集成与控制面展示。新增基础能力前须按
[Runtime / Product Boundary](docs/runtime-product-boundary.md) 做归属判断；如果缺的是通用 Runtime 能力，
应先补 Haifa Agent 公开 API/SPI，再由本项目消费。

## 模块

- `super-harness-app`：最小应用基础，验证公开 SDK 的 `Run → Java 类型化 Tool → Artifact` 链路。
- `super-harness-events`：事件投影核心，把 SDK Run 事件投影为冻结 UI 可消费的兼容事件。
- `super-harness-workspace`：受限工作区与文件快照，承载 Run 变更的发布与恢复。
- `super-harness-server`：DeerFlow 兼容网关，承载 HTTP/REST/SSE/WS 协议、BFF 目标与全部产品能力。
- `super-harness-harness`：最小化、失败即关闭的证据校验器；必需用例缺失、显式失败或标为 PASS 却无证据时校验失败。

## 能力概貌

- **协议与界面**：复用冻结 DeerFlow 前端，提供 REST/SSE/WS、文件与身份兼容接口。
- **对话与委托**：支持 Agent 身份与 SOUL、子智能体委托、模型与思考配置、流式输出及运行诊断。
- **工具与扩展**：接入文件、Web、Skill 和 MCP；宿主 Shell 与技能脚本工具默认关闭，启用后须审批。
- **成果与恢复**：通过 Haifa Agent 承载审批、Artifact、持久化与重连恢复。

能力配置、限制与已知差异见[开发与运行手册](docs/development-manual.md#能力配置与限制)。

## 目录结构

- `super-harness-*/`：Java 模块，见上。
- `scripts/`：常用入口 `test-targeted.ps1`、`verify-full.ps1`、`start-main-super-harness.ps1`，其余按前端、
  协议、资源、doctor、UI、MCP、证据与治理分类，共用函数在 `scripts/lib/`。完整说明见
  [scripts/README.md](scripts/README.md)。
- `tests/`：`tests/checks/` 保存脚本与校验器回归，`tests/ui/` 按 `smoke/`、`files/`、`dual-backend/`
  保存浏览器用例与夹具；Java 测试在各模块 `src/test/java/`。说明见 [tests/README.md](tests/README.md)。
- `docs/`：稳定的开发与使用手册。
- `dist-support/`：对外发布包基础设施（`scripts/`、`templates/`，以及不入库的 `outputs/`、`releases/`），
  说明见 [dist-support/README.md](dist-support/README.md)。
- `contracts/`、`third-party/`、`resources/`、`frontend/`、`deer-flow/`：冻结协议、资源、前端与来源校验。
- `private-docs/`：提示词、roadmap、评审与交付报告，正文不在本 README 展开。

旧 worktree 分支与 `main` 历史不连通时，可用
`python scripts/governance/audit_disconnected_branches.py` 批量核对内容：先验证新旧主线的完整文件树桥接，
再检查祖先关系、精确文件变更和内容/模式，输出已确认项与待核对差异。脚本只读 Git，不调用模型或删除分支；
参数、判定边界和复现命令见 [脚本目录的治理说明](scripts/README.md#governance--shpm-治理与门禁建议)。

## 构建与验证

使用 Java 21、Maven 3.9.15 和 PowerShell 7，也可使用仓库 Maven Wrapper（首次需下载分发包）。
全仓门禁入口为 `pwsh -NoProfile -File scripts/verify-full.ps1`，脚本回归入口为 `pwsh -NoProfile -File scripts/verify-scripts.ps1`。
门禁先执行预检，再按 Java 输入指纹复用已有结果或运行离线构建，摘要保存在 `local-tmp/verify-full/`。
详细命令、构建缓存、资源选择与证据复用规则见[开发与运行手册](docs/development-manual.md#构建与验证)。

## 发布包（dist-support）

对外下载的单前缀发布包与安装/服务化基础设施位于 `dist-support/`：`package-release.py` 生成
`releases/super-harness-<version>.tar.gz`（含预构建 JAR、冻结资源与前端产物），包内
`scripts/install-service.py` 把应用注册为 Linux systemd 或 Windows WinSW 服务。
命令、目录布局、密钥/数据约定与已知边界见 [dist-support/README.md](dist-support/README.md)。

## 定向测试与 SDK 版本选择

涉及 W15 静态扫描的测试和门禁，先按 [AGENTS.md 的虚拟环境说明](AGENTS.md#w15-静态扫描的-python-虚拟环境) 配置并验证扫描器解释器。

定向测试使用 `pwsh -NoProfile -File scripts/test-targeted.ps1 -Test <测试类>`，可加 `-Module`、`-LowMemory` 或 `-Slow`，匹配 0 个测试算失败。
测试日志保存在 `local-tmp/test-targeted/`，入口输出 JSON 汇总，默认跳过标注为 `slow` 的用例。
`main` 只消费 `0.1.6-SNAPSHOT`，工作包候选 SDK 由主控通过该 worktree 的 `local-tmp/sdk-selection.json` 指定，执行者不得自行换版或直接传 `-Dhaifa.version`。
测试示例、SDK 摘要、基线检查与交付辅助命令见[开发与运行手册](docs/development-manual.md#定向测试与-sdk-版本选择)。

Lark 办公插件的冻结界面定向验收使用现有 UI runner 的 `-W20Lark`，只消费主控提供的真实产品安装种子和官方归档；范围与命令见[开发手册](docs/development-manual.md#lark-办公插件定向-ui-验收)。此用例证明技能展示、启用和真实 Skill 加载，真实 OAuth 与办公文档 Run 仍须单独验收。

部署飞书聊天渠道时，在 Gateway 环境配置 `HAIFA_SUPER_HARNESS_PUBLIC_WEB_URL` 为用户能打开的 Super Harness 前端地址，例如 `https://harness.example.com`。使用本机调试地址时可填 `http://127.0.0.1:35618`。原 Bot 的个人办公操作返回缺失权限时，授权卡会用该地址打开已填好缺失权限的插件页。用户完成飞书授权后，回原消息点「继续原任务」。Gateway 检查当前个人权限并在原对话启动续做，写操作使用既有审批。配置前端地址后重启 Gateway 生效。

## 冻结前端本地准备与启动

产品展示名称统一为 `Haifa Agent Super Harness`。名称、描述和项目链接集中在
`frontend/src/core/branding.ts`，中英文界面、登录页、首页、工作区、浏览器标签页和关于页引用同一来源。
侧栏折叠时显示 `HA`，完整名称保留在辅助说明中。项目主页和支持入口使用本项目 GitHub 仓库，
聊天分享使用当前部署的 origin。

品牌修改作为冻结前端的可复现补丁登记，保留上游固定提交、版权和许可记录。
`DEER_FLOW_*` 配置键、协议字段、浏览器存储键与历史数据路径保持兼容；内置文档和演示记录保留上游来源，
其中的 DeerFlow 部署说明不代表本产品的部署方式。修改品牌后须更新补丁、来源清单并重建前端，不能直接修改构建产物。

每个验收 worktree 使用独立的 `frontend/node_modules`、`.next`、端口和数据目录；冻结来源按固定 DeerFlow
提交校验。先确认 Corepack pnpm 版本精确为 `10.26.2`，再离线安装：

```powershell
$env:COREPACK_ENABLE_NETWORK='0'
corepack pnpm --version
corepack pnpm install --offline --frozen-lockfile
```

安装输出须为 `downloaded 0`。以下命令只校验冻结前端、已记录的最小 BFF 补丁、仅连接 Haifa 的 loopback
配置与固定 Node/pnpm 工具链，不启动服务：

```powershell
pwsh -NoProfile -File scripts/frontend/start-haifa-frontend.ps1 `
  -DryRun -SourceRepository D:\workspace\haifa-agent-super-harness\deer-flow
pwsh -NoProfile -File tests/checks/frontend/verify-haifa-frontend-profile.ps1
```

不带 `-DryRun` 正式启动时，脚本会在前端就绪后自动后台预热工作区路由（`/`、`/workspace` 及 `chats`、`agents`、`scheduled-tasks`、`capabilities`、`trash`），把 Next.js 首次动态渲染的冷启动成本从用户首次点击移到启动阶段；日志写入 `<DataDirectory>/logs/frontend-warmup-*.log`，可用 `-NoWarmup` 关闭。

Gateway 的可执行 JAR 内置 SLF4J 日志实现。运行失败时，可用会话中的诊断 ID 对照 Gateway 日志里的 `event=runtime.failure`，查看 `errorCode`、`failureTypes` 和 `contextFailure`；仅凭同一时刻的搜索投影警告不能认定失败根因。

打包产物的日志可用定向探针验证：`python scripts/diagnostics/verify_packaged_run_failure.py --jar super-harness-server/target/super-harness-server-0.1.0-SNAPSHOT-exec.jar --evidence local-tmp/packaged-log-probe`。先构建当前源码的 exec JAR；探针使用独立新数据目录及本地拒绝请求的模型服务，核对失败 Run 的诊断 ID 是否出现在 JAR 进程的 stderr，并保留日志、JAR SHA-256 和清理结果，不调用真实模型。

### W08 真实委托 UI profile

`scripts/ui/run-w18-ui-smoke.ps1` 新增 `-W08LiveDelegation` 开关，运行 `tests/ui/smoke/w08-delegation-live.spec.cjs`
的三个真实模型用例（UI-06 单 Child 完成+刷新、UI-09 两个物理并发 Child、UI-10 运行中停止+终态刷新）。
该开关自动复用真实 DeepSeek 托管模型（等效 `-LiveDeepSeek`），会真实调用 `https://api.deepseek.com`，
仅限已授权轮次、独立 data-root，且不与其他 profile 并用：

```powershell
pwsh -NoProfile -File scripts/ui/run-w18-ui-smoke.ps1 `
  -AgentSlot 1 -GatewayPort 20618 -FrontendPort 25618 `
  -W08LiveDelegation -SourceRepository <冻结 DeerFlow checkout 的绝对路径> `
  -DataDirectory local-tmp/slot-1-w08-real-profile/data/<run>
```

每个 case 超时 120 秒，Child `timeout_seconds=90`；保持产品的 2048 tokens 输出预算，runner 不改写这些限制。

## 启动主工作树供人工验收

构建完成后，使用 `pwsh -NoProfile -File scripts/start-main-super-harness.ps1` 启动主工作树，人工访问入口为 <http://127.0.0.1:33018/>，Gateway 固定为 `18018`。
默认数据目录为 `local-tmp/main-service-data`，重启时须保留原数据与 continuation key。
启动脚本校验冻结来源、工具链和服务就绪状态，端口被占用时拒绝启动；主线合入后用 `scripts/refresh-main-service.ps1` 刷新并做 smoke。
启动参数、Gateway 单独重启、生产前端与服务刷新规则见[开发与运行手册](docs/development-manual.md#启动主工作树供人工验收)。

## 本地登录 profile

默认启动保持免登录：Gateway 与前端都设置 `DEER_FLOW_AUTH_DISABLED=1`，`/api/v1/auth/me` 仍返回合成管理员。
本地登录是另一条 profile，必须显式传入独立于 `local-tmp/main-service-data` 的 `-DataDirectory`，并使用独立端口，不占用主工作树的 `18018`/`33018`。已有免登录 Runtime 或 `owners/default`、且还没有 `auth/users.json` 的目录会被拒绝：

```powershell
pwsh -NoProfile -File scripts/start-main-super-harness.ps1 -LocalAuth -AllowSlot `
  -GatewayPort 40618 -FrontendPort 45618 `
  -DataDirectory local-tmp/slot3/local-auth-data
```

该 profile 设置 `HAIFA_SUPER_HARNESS_LOCAL_AUTH=1`，清掉 `DEER_FLOW_AUTH_DISABLED`，并把
`HAIFA_SUPER_HARNESS_AUTH_ALLOWED_ORIGINS` 设为该槽位的前端 Origin。浏览器 Origin 只和这个允许列表比较。
空 data-root 会打开初始化页。账号、口令和会话写在该 data-root 的 `auth/` 下，不写进 Runtime SQLite。

### 管理临时验收账号

启用本地登录后，管理员可用自己的登录 Cookie 和匹配的 `X-CSRF-Token` 调用以下管理 API。公开注册可保持关闭。

| 操作 | 请求 | 成功响应 |
| --- | --- | --- |
| 创建临时普通账号 | `POST /api/v1/auth/admin/temporary-users`，JSON 正文包含 `email` 和 `password` | HTTP 201 返回 `id`、`email`、`system_role=user`。临时用户通过正常登录页登录，管理员继续使用原会话。 |
| 回收临时普通账号 | `DELETE /api/v1/auth/admin/temporary-users/{id}` | HTTP 204，后续请求中的该用户会话失效，同邮箱重新创建会分配新的账号 ID。 |

匿名请求返回 401，普通账号或缺失 CSRF 的写请求返回 403。回收既有正式账号、管理员或不存在的 ID 均返回 404。测试结束时先用临时账号清理创建的会话和记忆，再按创建时返回的 ID 回收账号。降级到旧版前也应先回收所有临时账号。旧版重写账号文件时会丢弃临时标记，重新升级后这些账号将按正式账号保护。

### 账号会话的兼容回退

本地登录模式下，新会话默认以登录账号绑定 Haifa SDK 身份。已有会话沿用其已保存的绑定。Gateway 进程变量
`HAIFA_SUPER_HARNESS_ACCOUNT_SDK_BIND_NEW_THREADS` 接受 `true` 或 `false`，仅决定新建会话的绑定；
`false` 下仍按原归属恢复已有的账号会话。长期记忆保持关闭。

首次部署该能力前，先用 `codex/w13-account-identity-rollback` 的兼容构建
`eac00996d9a4f50a50126b62f6cdd83f8002d826` 启动 Gateway，核对登录和既有会话后保留该 JAR。再部署默认开启绑定的版本。
这两个构建都应保持该变量未设置，由构建默认值决定新建会话的绑定。需要回退时，使用该兼容 JAR，保留同一
data-root 和 continuation 凭据引用。兼容构建默认关闭新建会话的账号绑定，原账号仍可读已绑定会话，其他账号仍不可读。
未包含兼容逻辑的旧 JAR 无法读取账号绑定的新会话。

### 本地试用跨会话记忆

记忆默认关闭。本地验收时，在同一个 PowerShell 进程中设置
`$env:HAIFA_SUPER_HARNESS_MEMORY_ENABLED='true'`，并按上文的 `-LocalAuth` 方式使用独立数据目录启动 Gateway。
退出登录会完整加载首页并结束当前浏览器页面，以免同一浏览器换号时继续使用上一个账号的内存缓存。
新会话账号绑定须保持开启。登录后可在「设置 → 记忆」保存、纠正、删除及清空自己的事实，在新聊天中取用。同一浏览器换号后，其他标签页的记忆面板也会切换到新账号。
首版接受 `context` 和 `preference`，手动条目置信度固定为 `0.8`。可以导出当前账号的记忆，导入会返回 501。
清除进程变量并重启可关闭管理和新聊天召回。已保存的会话历史与记忆数据可留在原数据目录。生产配置保持关闭。

## 微信单聊

管理员可以在网页的「设置 → 渠道」中打开微信配置，使用个人微信扫一扫并确认。页面随后会显示一次性 `/connect <code>`，将它发送到扫码打开的 ClawBot 对话，即可绑定当前网页账号。绑定成功后，在该单聊连续发送文本，回复会回到微信，同一绑定的两轮消息也可在网页同一个会话中查看。启动 Gateway 前确保已有可用的默认模型，并能出站访问微信 iLink。

## 默认 Web 工具的环境代理

在启动 Gateway 的同一 PowerShell 会话配置进程级变量，然后启动或重启 Gateway，优先使用产品键：

```powershell
$env:HAIFA_SUPER_HARNESS_TOOL_HTTP_PROXY='http://<代理主机>:<端口>'
$env:NO_PROXY='127.0.0.1,localhost'
```

产品键非空时覆盖通用代理变量、`NO_PROXY` 与 JDK 默认代理；未配置产品键时按协议读取 `HTTP_PROXY` /
`HTTPS_PROXY`，再回退 `ALL_PROXY` 与 JDK 默认选择器（通用变量小写形式优先）。代理地址使用
`http://host:port`，HTTPS 目标经 CONNECT 转发；不支持 SOCKS、HTTPS 代理地址或代理认证。`NO_PROXY`
使用逗号分隔的主机/域名，不使用通配符或 CIDR。只设置启动进程的环境变量，不自动读取 WinINET，不修改用户、
系统或 JVM 全局代理。Web 工具只消费这些变量，不改变 MCP、模型 Provider 或审批配置。

## 项目管理（SHPM）

项目的任务状态、派工、checkpoint、验收证据和客户演示门禁由 SHPM（Super Harness Project Manager）维护，
人工可在 http://127.0.0.1:8787/ 只读查看；只有主控通过 `shpm` 写入，子智能体不写 SHPM。提示词、roadmap、
交付报告和原始证据正文仍在 `private-docs`、`contracts` 与各 worktree 的 `local-tmp`，SHPM 只保存路径。
SHPM 的治理侧交付任务上限为 32（人工 2026-10-09 决策）；已登记的任务 `prompt_path` 接受仓库内相对路径（按仓库根解析）
和绝对路径（按原路径解析），缺失路径严格失败。
证据聚合回归只在 SHPM 导出副本内建立受控演示和派工基线；原始导出与真实审计保留各自状态，不修改真实数据库。

派工和门禁证据登记使用 SHPM 原生 `shpm task dispatch` / `shpm verify ingest`，不再维护仓库内的薄封装脚本。
槽位 1–6 的 Gateway/Frontend 端口由仓库根目录跟踪的 `.shpm/slots.json` 解析；新检出缺失时运行
`shpm slot init --template default` 生成并提交，再用 `shpm slot set 4 --gateway-port 11618 --frontend-port 16618` 修正模板的槽位 4。远程模式设置 `SHPM_SERVER='http://<host>:8787'`，CLI 通过
`/api/v1` 调度并自动复用 `~/.shpm/auth.json` 或 `SHPM_TOKEN`；本地模式不设置该变量。环境准备和完整操作流程见
[SHPM 使用手册](docs/shpm-manual.md)。

```powershell
$env:SHPM_DB='C:\Users\wangr\.shpm\data\project.db'
# 远程模式才设置：$env:SHPM_SERVER='http://127.0.0.1:8787'
shpm doctor --json
shpm status --json
pwsh -NoProfile -File scripts/governance/audit-work-package-delivery.ps1
```

## 相关文档

- [开发与运行手册](docs/development-manual.md)
- [Runtime / Product Boundary](docs/runtime-product-boundary.md)
- [SHPM 使用手册](docs/shpm-manual.md)
- [scripts/README.md](scripts/README.md)、[tests/README.md](tests/README.md)
- [W08 委托兼容手册](docs/w08-delegation-transcript.md)
- [验收 .cjs 脚本功能与运行说明](docs/engineering/001-cjs-scripts.md)
- [功能交付流程（纯产品与跨 SDK 协同）](docs/engineering/002-feature-delivery-workflows.md)：最终门禁前 rebase，按改动范围和 Oracle 验收；SDK 切回基线后重新构建并回归，再由主控合入与结算。
- [验收交接模板](docs/acceptance-handoff-template.md)
- [SDK 消费记录](docs/todo.md)

同一模型轮次的并行 Tool 结果按原请求顺序向各 SSE 观察者投影，实时与重放使用同一规则；Child 生命周期事件仍独立推进。

W08 参考差分使用 `scripts/ui/run-w18-dual-backend.ps1 -Backend reference -W08Catalog` 或 `-W08Delegation`，指定冻结 `-SourceRepository` 和已核验的 `-ReferencePython`；使用槽位 3 的 40618/45618/46618 全端口组和每轮新的 `-DataDirectory`，只作为参考验收，不替代 Haifa 后端。受控委派与真实模型 UI 门禁分开登记。

参考 W08 进行中 SSE 可显式加 `-ReferenceIdentityEncoding`，通过请求 `Accept-Encoding: identity` 避免压缩缓冲；此参数只允许参考 W08 profile，不改冻结来源、响应或模型请求。已逐项人工批准的参考差异在 SHPM 登记：UI07 结束前验真实 SSE/卡片步骤，结束后仍验持久化、精确前缀和重载；UI15 验真实写入的字节及无审批；UI10 用原生事件/状态替代不存在的 Haifa 专属字段，其 Child HTTP 取消缺陷保留 `FAIL`、后续依赖断言保留 `NOT_RUN`，按人工裁决作为非阻断参考风险。Haifa 对应全部严格断言保留；其余参考失败不能据此豁免，脚本不自动提升阶段结果或 `GO`。

## 审批级别（`HAIFA_SUPER_HARNESS_APPROVAL_MODE`）

Gateway 在启动时读取进程变量 `HAIFA_SUPER_HARNESS_APPROVAL_MODE`，决定交给 SDK 的审批策略数据集：

- `ask`（默认）：逐次审批，与之前行为逐字节一致。
- `auto`：对齐上游 CodingAgent 的 `--approval auto`——`write_file`、宿主 `execution_run`、非只读 MCP 与技能脚本不再逐个弹审批，直接执行。
- `deny`：上述 side-effect 能力直接拒绝。

缺省、空、`ask` 或任何非法值一律保持 `ask`，拼错不会放大权限。`ask` 与 `auto`/`deny` 都保留 CRITICAL 风险 DENY；`auto`
下凭据 `REAUTHENTICATE` 仍要求审批，工作区约束、Broker 与 Sandbox 不变。该值只在 Gateway 启动时读取，对之后新建的 Run
生效，已在等待的审批按原级别处理。

`auto` 是信任扩大，只适用于可信本地主机，不得用作验收或演示证据，也不得据此放宽任何 Oracle。逐项说明与开关清单见
[开发手册](docs/development-manual.md)。

`ask` 下设置 `HAIFA_SUPER_HARNESS_WEB_READ_APPROVAL=ask`，可让新建 Run 的 `web_search` 和
`web_fetch` 进入标准网络审批。默认沿用这两个只读网络工具的免逐次审批策略。

## 定时任务调度（`HAIFA_SUPER_HARNESS_SCHEDULER_ENABLED`）

Gateway 在启动时读取进程变量 `HAIFA_SUPER_HARNESS_SCHEDULER_ENABLED`：缺省（或 `0`/`false`/`no`）时调度器保持
关闭，已有定时任务不会自动运行，REST 手动触发仍可用；设为 `1`/`true`/`yes` 时启动单实例后台调度线程，按任务的
cron / interval / once 计划自动触发 Run，到期未运行的任务在首个轮询周期补跑一次。发布包安装与模板默认保持关闭（`0`），可通过安装参数 `--scheduler-enabled 1` 或在 `config/gateway.env` 中显式配置启用，以服务方式部署时由 `config/gateway.env` 生效，修改后需重启 Gateway。可选调优键：`HAIFA_SUPER_HARNESS_SCHEDULER_POLL_SECONDS`
（默认 5）、`HAIFA_SUPER_HARNESS_SCHEDULER_MIN_ONCE_DELAY_SECONDS`（默认 60）、
`HAIFA_SUPER_HARNESS_SCHEDULER_MAX_CONCURRENT_RUNS`（默认 3）、`HAIFA_SUPER_HARNESS_SCHEDULER_QUEUE_TIMEOUT_SECONDS`
（默认 3600）。
