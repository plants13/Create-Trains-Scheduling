# 参与贡献（Contributing）

感谢你愿意为 **Create: Trains Scheduling** 出力。本项目是一个 NeoForge 1.21.1 的 Create 附属模组，
使用 **MPL-2.0** 许可证；提交贡献即表示你同意以同一许可证发布你的改动。

本文面向代码、文档与本地化贡献者。开始之前，建议先读：

- [README_ZH.md](README_ZH.md) —— 功能、命令、配置与权限的用户向说明
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) —— 模块划分、数据流、mixin 与 payload 清单
- [docs/TESTING.md](docs/TESTING.md) —— 自动化与手工验证范围
- [SECURITY.md](SECURITY.md) —— 安全模型、已知的已接受风险与漏洞报告方式
- [docs/RELEASE.md](docs/RELEASE.md) —— 发布流程（维护者）

## 1. 开发环境

| 组件 | 要求 |
| --- | --- |
| JDK | 21（Gradle toolchain 固定为 21） |
| 构建 | NeoForge ModDevGradle `2.0.91`（见 [build.gradle](build.gradle)） |
| Minecraft / NeoForge | 1.21.1 / 21.1.219（`neo_version_range=[21.1.219,21.2)`，loader `[4,5)`；已测试 21.1.219 与 21.1.267） |
| Create | 6.0.10（`[6.0.10,6.1)`） |
| CRN / DragonLib | 硬依赖；CRN `[0.10.0-C6,)`（**无数字上界**，原因见下；已测试 0.10.0-C6 与 0.10.1-beta），DragonLib 3.0.28+（已测试 3.0.28 与 3.1.0-beta.2；`crn_version` / `dragonlib_version` 在 `gradle.properties` 中，可用 `-Pcrn_version=...` 覆盖） |

> 依赖范围收在"实际测试过的组合"所在的 minor 线内（见 `gradle.properties` 与 `neoforge.mods.toml`）；这些模组的内部实现/注入目标是版本敏感的，
> 放宽范围前请先在目标版本上复测。可选集成（Xaero / JourneyMap）的声明范围同样以 `mods.toml` 为准。
>
> **CRN 不能写数字上界**：CRN 在 0.10.1 换过版本号方案，旧版 `1.21.1-beta-0.10.0-C6` 以 MC 版本号开头，
> 按 Maven 语义比任何 `0.10.x` / `0.11` 都大，写成 `[0.10.0-C6,0.11)` 会直接拒绝 0.10.0（已验证会启动失败）。
> 因此 `mods.toml` 对 CRN 保持 `[0.10.0-C6,)`，行为门控交给 `CrnVersion`（≥ 0.10.1 停用本站 FIFO 补偿）。
> 已测试 0.10.0-C6 与 0.10.1-beta；超出该范围请先复测再宣称支持。可选集成声明范围：Xaero 世界地图 `[1.45.0,1.46)`、JourneyMap `[6.0.9,6.1)`。

首次打开或修改依赖后，可先运行 `./gradlew build` 让 Gradle 下载依赖并生成运行环境。
项目使用 Gradle configuration cache；代理等机器相关设置请放在**用户级** Gradle 属性文件里，
不要写进仓库的 `gradle.properties`（否则 CI 会尝试使用一个不存在的代理）。

## 2. 构建与验证

提交前至少运行以下三项；CI 会运行其中对应的部分（见 [.github/workflows/build.yml](.github/workflows/build.yml)）。

### 2.1 构建

```bash
./gradlew build
```

产物位于 `build/libs/create_trains_scheduling-<mod_version>.jar`。
**不要把 `build/`、`run/` 等生成目录或只留在本地的个人草稿加入提交**——生成物已被 `.gitignore` 忽略。

### 2.2 数据运行 + 自检（`runData`）

```bash
./gradlew runData --console=plain 2>&1 | tee selftest.log
```

`data` 运行默认带 `-Dcts.selftest=true -Dcts.verifyMixin=true`（见 `build.gradle` 的 `runs.data`）：

- `-Dcts.selftest=true`：执行**时刻表 JSON ↔ Schedule 往返自检**与**校验器接受样例自检**（`ScheduleSelfTest`：多条目、循环时刻表、
  条件链 `ScheduledDelay → DoorCloseDelayCondition`，并验证 `ScheduleJsonValidator` 接受该样例）以及 **CRN 版本号解析自检**（`CrnVersion`），
  日志以 `[CTS selftest] ... PASS` / `FAIL` / `CRASHED` 输出；
- `-Dcts.verifyMixin=true`：强制加载服务端可加载的 mixin 目标类——`Train`、`Navigation`、`SignalBoundary`、`SignalEdgeGroup`、
  `ScheduleRuntime`、`SlidingDoorMovementBehaviour`——让注入点不匹配尽早以 `InjectionError` 暴露（日志里的 `[CTS] forced load of ... succeeded`）。
  客户端专用的 `StationScreen` / Xaero `GuiMap` 无法在 data run 里以这种方式验证；CRN `TrainSeparationCondition` 只有在 CRN < 0.10.1（补偿启用）时才会被加载验证。

判定通过的条件（与 CI 相同）：

- 日志中至少出现一行 `[CTS selftest] ... PASS`；
- **没有** `[CTS selftest] ... FAIL` / `CRASHED`；
- **没有** `InjectionError` 或 `Mixin apply failed`。

> CI 的 `compat` job 还会分别在 CRN 0.10.0（`rlsRwxq3`）与 0.10.1（`yutkbx5l`）下各跑一次 `runData -Pcrn_version=...`，
> 除上述判定外还断言日志里的 `[CTS] CRN version '...': station FIFO workaround enabled|disabled` 与版本匹配
> （0.10.0 → `enabled`，0.10.1 → `disabled`）。本地可用同样的 `-Pcrn_version=...` 复现。

> `runData` 同时也在做数据生成并写入 `src/generated/resources/`（该目录已作为资源目录）。运行后请检查
> `git status`：生成的资源若发生变化，应确认是预期改动并一并提交（或还原无关生成物）。
> `runData` 只在数据生成环境验证部分 mixin 目标，**不等于**完整游戏内验证，见 [docs/TESTING.md](docs/TESTING.md)。

### 2.3 单元测试（`test`）

```bash
./gradlew test
```

单元测试位于 `src/test/java`，使用 JUnit 5（ModDevGradle 的 `neoForge.unitTest` 环境，不启动客户端/服务器）；
当前 4 个测试类、40 个用例，覆盖**不依赖运行中游戏**的纯逻辑：

- `NbtJsonTest`（14 个用例）：带类型标记的 NBT ↔ JSON 无损往返与非法输入拒绝；
- `ScheduleJsonValidatorTest`（15 个用例）：条目 / 条件数量、字符串、注册 id 等校验规则；
- `CrnVersionTest`（7 个用例）：新旧两种版本号写法的解析与 `0.10.1` FIFO 阈值判定；
- `ClientClipboardConsentTest`（4 个用例）：菜单点击后一次性授权窗口（约 10 秒、消费一次、清理）。

CI 的 `test` job 会运行 `./gradlew test`；`build` job 执行 `./gradlew build` 时也会运行单元测试。新增纯逻辑（校验器、解析器、编解码、路径/限制计算等）
时请同时补单元测试。需要注册表、世界或客户端的逻辑不属于单元测试范围，请写入手工冒烟清单（[docs/TESTING.md](docs/TESTING.md)）并在 PR 中说明验证方式。

### 2.4 本地运行

```bash
./gradlew runClient
./gradlew runServer
```

用于手工验证地图叠加层、菜单、GUI、提示、CRN 行为等自动化覆盖不到的部分。`runClient` 需要可用的图形环境。

## 3. 代码在哪里

源码根：`src/main/java/com/plants13/createtrainsscheduling/`；资源：`src/main/resources/`。

| 包 / 路径 | 职责 |
| --- | --- |
| `CreateTrainsScheduling`、`Config`、`StartupConfig`、`ConfigAccess` | 入口、配置注册、启动期注册决策、配置读取兜底 |
| `dispatch/` | 调度业务（`DispatchService`）、越红灯授权（`SignalOverrideManager`）、一次性时刻表与精确导航追踪 |
| `server/` | 命令（`DispatchCommands`）、剪贴板交换（`ClipboardExchange`）、时刻表编辑器 / 列车时刻表导入导出、发车半径服务端逻辑、事件与节流 |
| `permissions/` | 功能权限枚举、判定与 `SavedData` 持久化 |
| `network/` | 全部 payload、注册与处理（`DispatchNetwork`）、通道检查（`ChannelCheck`） |
| `schedule/`、`schedule/condition/` | JSON ↔ NBT ↔ Schedule、校验、目录、路线构造、自检、关门条件与 `DoorCloseGate` |
| `display/` | 发车倒计时显示源与倒计时计算 |
| `station/` | 车站开门半径的方块实体持久化读写 |
| `audit/` | 审计日志（JSON Lines） |
| `compat/crn/`、`compat/snr/`、`compat/cc/` | CRN 桥与版本门、SnR 运行时检测、CC 外设 |
| `client/` | 地图叠加层共享层、Xaero 菜单、JourneyMap 插件、剪贴板与权限缓存、客户端事件 |
| `mixin/`、`mixin/xaero/` | 对 Create / CRN 的注入与 Xaero 注入，`CtsMixinPlugin` 条件开关 |
| `src/main/resources/assets/create_trains_scheduling/lang/` | `en_us.json`、`zh_cn.json`（键集合必须一致） |
| `schedule-editor.html` | 离线单文件时刻表 JSON 编辑器（不访问服务器、不执行粘贴内容） |
| `docs/`、`.github/` | 开发/发布/测试文档、issue/PR 模板、CI |

## 4. 编码约定

以下约定来自既有实现与维护经验，请尽量遵守；若确需偏离，请在 PR 里说明理由。

### 4.1 许可证与来源

- **每个源文件**（Java、以及新增的脚本/配置源文件）顶部加 SPDX 头：`// SPDX-License-Identifier: MPL-2.0`。
- 不复制 LGPL / 闭源项目的代码；第三方依赖只在 `NOTICE` 里登记，并按其许可证使用公开 API。
  - Create（MIT）是必需依赖；CRN（LGPL-3.0）只调用公开 addon API；Xaero 世界地图与 JourneyMap 是闭源/专有软件，
    只做运行时集成（mixin / 官方 API），**不打包、不复制其类**；CC:Tweaked 仅编译期依赖其公开外设 API；
    SnR 仅在运行时通过指令 id 检测，不导入任何类。
  - 新增第三方组件时同步更新 [NOTICE](NOTICE)。

### 4.2 不新增方块与物品

- 本项目**不注册新的方块、物品、实体或方块实体**。需要挂接能力时复用 Create 既有对象
  （例如 CC 外设挂在 `AllBlockEntityTypes.TRACK_STATION` 上；显示源只加到 `AllBlocks.TRACK_STATION`）。
- 持久化优先使用 `SavedData`（世界存档）或既有方块实体的 persistent data；网络优先于注册表。
- 注册表项会影响客户端进服兼容性（例如 `create:display_source` 是同步注册表），新增前先想清楚兼容与开关。

### 4.3 网络

- 所有 payload 通过 `DispatchNetwork.register` 的 `event.registrar("1").optional()` 注册为**可选通道**。
  新增 payload 必须保持 `optional()`。
- **发送前必须检查通道**：服务端 → 客户端用 `ChannelCheck.canSendTo(player, TYPE)`；
  客户端 → 服务端用 `ClientChannelCheck.canSendToServer(TYPE)`。未检查就发送会被 NeoForge 拒绝并抛异常。
- payload handler 内用 `context.enqueueWork(...)` 切回主线程，再做权限、参数、状态校验。
- **服务端权威**：客户端只发意图；所有权限、列车/站点存在性、数量上限、大小限制都在服务端重新校验。
  客户端缓存（`PermissionCache`、`TrainStatusCache`、`CircuitInfoCache`）只用于显示/灰显，不能作为安全依据。
- 修改已有 payload 的字段/顺序/语义属于**协议破坏性变更**：必须同步更新
  [COMPATIBILITY.md](COMPATIBILITY.md) / [COMPATIBILITY_ZH.md](COMPATIBILITY_ZH.md)（协议组、矩阵、功能码）并在发布说明中写清。
- 客户端收到的服务端数据同样要防御：剪贴板读写必须走确认流程（`ClientClipboardConsent` / `ClientScheduleEditorHandler`），
  **不要**在新增的服务端请求里绕过确认直接访问剪贴板，也不要把服务端下发的文本当命令执行。

### 4.4 CRN 边界与软依赖

- CRN 是**硬依赖**。`import de.mrjulsen.crn.*` 只允许出现在：
  1. `compat/crn/` 包；
  2. **直接以 CRN 类为注入目标**的 mixin（目前是 `ScheduleRuntimeSeparationMixin`、`TrainSeparationQueueMixin`）。
  其余业务代码一律通过 `CrnBridge` 等 `compat/crn` 接口消费 CRN 数据。
- CRN 内部 API 可能随版本变动：`CrnBridge` 里对不稳定的调用要做 `try/catch` 降级；
  影响行为的版本差异用 `CrnVersion` 判定（参考 `0.10.1` FIFO 门）。
- 软依赖在运行时用 `ModList.isLoaded(...)` 检测（`compat/snr/SnrCompat`、CC、Xaero）；**不要**从共享类里直接引用
  可选模组的类（Xaero 尤其只能通过 mixin 字符串 target + 访问器接口接触）。
- **不要在 `neoforge.mods.toml` 里声明带版本范围检查的可选依赖**。SnR 的版本号（如 `0.3.0-beta.x`）与
  `ordering`/版本谓词容易互相打架，所以 SnR 只做运行时检测；Xaero / JourneyMap 作为可选客户端依赖声明，
   仅在对应模组存在时加载接入类。
- mixin 插件阶段只能用 `LoadingModList`（`ModList` 尚未就绪，会返回 null）和 **JVM 系统属性**（配置尚未加载），
  不要读 `Config` / `ModConfigSpec`。

### 4.5 Mixin

- **功能 mixin**（注入 Create/CRN 核心行为）用 `require = 1`（或在 `@Inject` 上显式 `require = 1`），注入点不匹配就**大声失败**，
  避免功能静默失效。
- **软集成 mixin**（Xaero）要能优雅降级：单独放在 `create_trains_scheduling.xaero.mixins.json`，
  `defaultRequire: 0`，`CtsMixinPlugin` 按 `xaeroworldmap` 是否加载决定是否应用；运行时异常用一次性闩锁关闭叠加层。
- 优先注入**目标方法本身**（HEAD/RETURN）而不是调用点或 lambda 内部；Create 的 `Navigation#tick` 就是反例（扫描在 lambda 里）。
- mixin 类不能被普通类直接引用。需要访问私有成员时用 `@Accessor` / `@Invoker` 接口（见 `AbstractStationScreenAccessor`、
  `ScreenWidgetAccessor`），需要把值传给共享层时用普通参数（见 `XaeroOverlay.render`）。
- `ThreadLocal` 之类的上下文必须 `try/finally` 清理（见 `NavigationTickMixin`）。
- 注入只做最小收窄/消费：例如门相关 mixin 只在 `shouldOpenAt` 返回 `true` 时把它收窄为 `false`，不改变其它逻辑。

### 4.6 日志与国际化

- 日志统一加前缀 `[CTS]`（例如 `LOGGER.info("[CTS] ...")`）。避免每 tick 刷屏；诊断类输出放在 `debugLogging` 之后。
- **所有玩家可见文本**（聊天、命令反馈、GUI、物品提示、条件摘要、显示源）都必须走语言键，并在
  `en_us.json` 与 `zh_cn.json` **同时**添加、键名完全一致、数量一致（当前各 138 个键）。不要在 Java 里硬编码英文或中文句子。
  格式占位符（`%s`）两边保持一致；颜色/格式用 `Component` 的 style，不要靠语言文件里的 `§`。
- 日志可以英文；不要把玩家隐私、剪贴板原文、token 等写进日志。

### 4.7 权限、审计与节流

- 新增玩家操作时，**先决定权限模型**：服务端用 `PermissionManager.has(player, ModPermission.XXX)` 校验；
  需要新权限类型时在 `ModPermission` 中增加并更新 `en_us/zh_cn` 与文档。
- 客户端 `PermissionCache` 只负责灰显菜单项；不能替代服务端校验。
- **例外（既定设计，不要"顺手修掉"）**：车站开门半径（`station_door_radius_query/set`）**不做权限检查、不写审计**，
  只校验目标在已加载区块内、距车站 ≤64 格，并有 100 ms/玩家的节流。安全性依赖领地/保护类模组。
  同样，越红灯授权（override）**没有占用联锁、没有二次确认**，这是有意的操作风险，详见 [SECURITY.md](SECURITY.md)。
  若你认为这些设计需要改变，请先开 issue 讨论，不要在无关 PR 里改动。
- 新的调度类操作应调用 `AuditLog.record(...)`；但注意**审计日志目前只覆盖部分操作**（见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)），
  文档与 PR 中不要声称"全部操作都有审计"或"全部操作都经过权限检查"。
- 只读/诊断命令（`/cts trains`、`/cts stations`、`/cts getcrn`、`/cts getsch`）按设计对任意玩家开放，
  但服务端用 `ServerRateLimits` 限频；新增类似只读入口时请一并限频并考虑放大攻击面。
- 定时授权、队列、门控窗口等**仅内存**状态在 `ServerEvents.onServerStopped` 里集中清理；
  按玩家保存的 token/冷却/节流记录在 `onPlayerLogout` 清理。新增这类状态时别忘了登记。

### 4.8 配置

- 通过 `ConfigAccess.get(...)` 读取配置，保证数据生成、mixin 早期或独立进程里配置未就绪时回退默认值。
- 启动配置（`StartupConfig`）在注册事件之前读取，只允许在启动时决定"是否注册"；修改需重启。
- 不要保留不再被读取的"死配置"；删除配置项时同步更新 README 的配置表与发布说明。
- 配置项注释用英文（面向国际用户）。

### 4.9 SavedData 与状态

- `SavedData` 的 `DATA_NAME` 一旦发布就视为稳定标识，不要重命名；`load` 要容忍损坏条目（跳过而不是崩溃），
  修改数据后调用 `setDirty()`。
- 新增按世界持久化的数据时，在 `ServerStartedEvent` 绑定/恢复，在 `ServerStoppedEvent` 解除引用（参考 `OneOffScheduleTracker.bind`）。

## 5. 如何安全地新增一个 mixin

1. **确认目标与版本**：目标属于 Create 还是 CRN？CRN 目标必须满足 §4.4 的边界；查阅目标 jar / 反编译确认方法签名与描述符
   （`@Inject` 的 `method` 是完整描述符，改名/改签名会直接导致注入失败）。
2. **选注入点**：优先方法 HEAD/RETURN；避免重定向 lambda 内调用；用 `@WrapMethod` 时保证 `try/finally` 清理。
3. **新建类**：放在 `mixin/`（CRN/Create 通用目标）或 `mixin/xaero/`（Xaero，仅客户端）。
   `@Mixin(value = Target.class, remap = false)`（Create/CRN 方法名不参与混淆时用 `remap = false`；
   如目标为 MC 类需按现有写法处理）。
4. **写 `require`**：功能注入 `require = 1`；软集成注入允许 `require = 0` 并捕获异常降级。
5. **注册**：把类名加入 `src/main/resources/create_trains_scheduling.mixins.json` 的 `mixins` / `client` / `server` 数组，
   或 Xaero 的 `create_trains_scheduling.xaero.mixins.json` 的 `client`。写错数组（如客户端专用放进 `mixins`）会在专用服务端崩。
6. **按需条件化**：在 `CtsMixinPlugin.shouldApplyMixin` 里按 `LoadingModList`（模组是否加载）或版本（`CrnVersion.hasSeparationFifo`）
   决定是否应用；**不要**读配置对象。需要调试开关时用 JVM 系统属性（并记得在文档里写明）。
7. **访问私有成员**：用 `@Accessor` / `@Invoker` 接口或 `@Shadow`；普通类需要数据时由 mixin 以参数传入。
8. **验证**：
   - `./gradlew runData`：检查没有 `InjectionError` / `Mixin apply failed`；
   - 注意 `-Dcts.verifyMixin=true` 只强制加载 6 个服务端可加载的 Create 类（`Train`、`Navigation`、`SignalBoundary`、`SignalEdgeGroup`、
     `ScheduleRuntime`、`SlidingDoorMovementBehaviour`），**不会**覆盖客户端专用的 `StationScreen` / 访问器、Xaero `GuiMap`，也不会在没有启用补偿的 CRN 版本下加载
     `TrainSeparationCondition`；CRN 目标的门控另见下文 `-Pcrn_version` 的验证；
   - 其它目标必须在 `runClient` / `runServer` 中实际触发对应功能，并查看日志；
   - CRN 目标的门控可用 `./gradlew runData -Pcrn_version=rlsRwxq3`（0.10.0）与 `-Pcrn_version=yutkbx5l`（0.10.1）各跑一次，确认
     `[CTS] CRN version '...': station FIFO workaround enabled|disabled` 日志符合预期（CI 的 `compat` job 亦会检查）；
   - 在 PR 里写明你在哪些环境（单人 / 多人、是否装 Xaero / JourneyMap / SnR、CRN 版本）验证过。
9. **更新文档**：在 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) 的 mixin 清单里登记目标、注入点、原因与开关。

> 已知脆弱点：Create / CRN 的内部方法、字段与静态类型表都可能在新版本变动。注入失败时先确认目标版本的方法签名，
> 不要用 `require = 0` 把功能注入"藏起来"；CRN 行为差异（例如 0.10.1 的 FIFO）必须通过 `CrnVersion` 门控，
> 不能在 CRN 已自行处理时继续叠加补偿。

## 6. 如何新增一个时刻表条件

1. 在 `schedule/condition/` 新建类，继承合适的 Create 条件基类（定时类可继承 `ScheduledDelay`，参考
   `DoorCloseDelayCondition`），或直接继承 `ScheduleWaitCondition`；实现 `getId()` 返回
   `ResourceLocation.fromNamespaceAndPath(MODID, "your_condition")`，以及 `tickCompletion`、`getSummary`、
   `getWaitingStatus` 等。
2. 在 `CreateTrainsScheduling.commonSetup` 里（或专用注册方法）把 `Pair.of(id, YourCondition::new)` 加入
   `Schedule.CONDITION_TYPES`。这是 Create 的公开可变静态列表，**必须等 common setup** 再注册。
3. **兼容性决策**：条件在时刻表 NBT 里按 id 保存。使用该条件的时刻表：
   - 旧版本无法读取（除非对方也注册了同 id）；
   - 不同步注册表，但**客户端与服务端都必须注册**，否则结果不一致。
   若条件改变了时刻表的可读性，请像 `door_close_delay` 一样用 `StartupConfig` 增加开关（默认开、
   关闭时跳过注册），并在 [COMPATIBILITY_ZH.md](COMPATIBILITY_ZH.md) / [COMPATIBILITY.md](COMPATIBILITY.md) 和 README 中说明。
   如果客户端/服务端配置可能不一致，在能力握手（`ServerCapabilitiesPayload`）里带上对应布尔值并提示。
4. 语言文件补全条件名、摘要、等待状态（`en_us.json` + `zh_cn.json`）；图标尽量复用既有物品（例如列车门）。
5. 服务端 `tickCompletion` 之外不要做客户端副作用；按条件语义使用服务端 `gameTime` 或世界时间。
6. 因条件会加入 `Schedule.CONDITION_TYPES`，`ScheduleCatalog` 的目录与 `ScheduleJsonValidator` 的"已注册 id"校验会自动包含它；
   JSON 往返自检（`ScheduleSelfTest`）如覆盖新条件类型，请扩展样例并保持 PASS。
7. 更新 `docs/ARCHITECTURE.md` 中"关门条件"或对应数据流章节；若引入了新的持久状态，按 §4.7 / §4.9 清理与持久化。

## 7. 如何新增一个 payload（网络消息）

1. 在 `network/` 新建 `XxxPayload` record，`implements CustomPacketPayload`：
   - `TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MODID, "snake_case_name"))`；
   - `CODEC` 用 `StreamCodec.composite(...)` 或 `ByteBufCodecs`；集合字段给硬上限（参考 `SetRoutePayload.MAX_STATIONS = 512`）；
   - `type()` 返回 `TYPE`。
   - ID 一旦发布就不要改名/复用（旧客户端按 id 识别通道）。
2. 在 `DispatchNetwork.register` 用 `registrar.playToServer(...)` / `playToClient(...)` 注册（`optional()` 已统一设置）。
3. 服务端 handler：`context.enqueueWork(() -> { ... })` → 取 `ServerPlayer` → **权限检查** → 校验参数/上限/状态 → 调业务 →
   按需 `AuditLog.record` → 回复 `Component` 消息。需要节流的高频请求接入 `ServerRateLimits`。
4. 客户端 handler：只更新缓存/触发 UI；遇到服务端请求剪贴板或写剪贴板，必须走确认流程；不要信任 payload 内容。
5. 发送前检查通道：服务端 `ChannelCheck.canSendTo(player, TYPE)`，客户端 `ClientChannelCheck.canSendToServer(TYPE)`。
6. 客户端缓存（`TrainStatusCache` / `CircuitInfoCache` 等）在 `ClientEvents.onClientLogout` 清空。
7. 若改变了协议（新增/修改通道或字段布局）：更新 `COMPATIBILITY.md`、`COMPATIBILITY_ZH.md` 的协议组与矩阵，
   在发布说明中写清兼容性；新增能力时可参考 `ServerCapabilitiesPayload` 的握手做法。
8. 在 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) 的 payload 表里登记方向、字段、处理函数与限制。

## 8. Commit / PR 期望

- **小而聚焦**：一个 PR 只做一件事；不要把重构、格式化与行为改动混在一起。改动尽量局部，便于审查与回滚。
- **分支**：从最新 `main` 开分支，例如 `release-0.1.0-beta`、`feat-door-radius`、`fix-schedule-validation`、`docs-security`。
- **提交信息**：建议采用 `feat(scope): ...` / `fix(scope): ...` / `docs: ...` / `release: <version>` 的格式；
  发布提交沿用 `release: 0.1.0-beta-1.21.1Neo-C6` 风格。
- **CI 必须通过**（三个 job：`test`（单元测试 + `runData` 自检）、`compat`（CRN 0.10.0 / 0.10.1 版本门矩阵）、`build`（依赖前两者，构建并上传 jar）；
  见 [.github/workflows/build.yml](.github/workflows/build.yml)）。未通过 CI 的 PR 不合并；不要绕过检查。
- **用户可见改动必须双语**：
  - 语言文件 `en_us.json` + `zh_cn.json` 同步、键名/数量一致；
  - 功能、命令、配置、权限、限制变化同步更新 `README.md` 与 `README_ZH.md`（两份内容对应）；
  - 协议、注册表、版本混用行为变化同步更新 `COMPATIBILITY.md` 与 `COMPATIBILITY_ZH.md`；
  - 新增/修改混合端行为时更新 `docs/ARCHITECTURE.md`、`docs/TESTING.md`，涉及安全模型时更新 `SECURITY.md`。
- **变更日志规则**：只记录**用户可见**的变化，分为 Added / Changed / Removed；中文与英文各一份；
  不写开发状态、工单/PR 编号、内部工程细节或"计划中"的内容。CHANGELOG 条目由维护者在发布 PR 中统一整理
  （具体格式与流程见 [docs/RELEASE.md](docs/RELEASE.md)）。**不要**自己新建或改动发布说明文件，除非 PR 就是发布 PR。
- **PR 描述**：说明改了什么、为什么、如何测试；附上 `./gradlew runData` 的 PASS 证据或相关日志片段；
  涉及 GUI/地图/门/倒计时等自动化覆盖不到的内容，注明手工验证的版本、环境与结果。
- **不要提交**：只留在本地的个人草稿/笔记、未纳入版本控制的辅助脚本、`build/`、`run/`、`.gradle/`、`.idea/`、
  个人服务器配置或任何密钥（以 `.gitignore` 为准）。
- **发布 PR** 与普通 PR 不同：需要按 [docs/RELEASE.md](docs/RELEASE.md) 完成版本号、README、兼容性矩阵与变更日志的同步。

## 9. 报告安全问题

**不要为安全漏洞开公开 issue 或公开 PR。** 请通过 GitHub 私密 Security Advisory
（<https://github.com/plants13/Create-Trains-Scheduling/security/advisories/new>）或直接联系维护者（GitHub `@plants13`）报告。
详见 [SECURITY.md](SECURITY.md)，其中也列出了**已明确接受的设计风险**（车站开门半径不做权限校验、越红灯无占用联锁等）——
这些属于文档化的既定行为，不是漏洞；但如果你发现能绕过 64 格/已加载区块限制、绕过权限校验、或绕过剪贴板确认流程的方法，请私密报告。

## 10. 给维护者

- 发布流程、版本号规则、检查清单、标签与回滚步骤见 [docs/RELEASE.md](docs/RELEASE.md)。
- 安全模型与对外口径见 [SECURITY.md](SECURITY.md)；修改权限、审计、剪贴板、override、开门半径相关行为时，
  请同步更新该文件与 README 中对应描述，避免文档承诺超出实现。
- 发布前请确认 `README*`、`COMPATIBILITY*`、`CHANGELOG.md` 与实际 `Config` / `StartupConfig` / `ClientConfig` 字段一致，
  并确认公开文档只包含面向用户/开发者的项目信息，没有带入个人草稿或内部过程材料。
