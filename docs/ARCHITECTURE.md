# 架构说明（Architecture）

本文描述 **Create: Trains Scheduling**（下称"本模组"或 CTS）在当前 1.21.1 / NeoForge / Create 6 代码线上的实际结构：
入口、模块地图、各功能的数据流、持久化、网络协议清单、mixin 清单，以及新增功能时的落点与已知脆弱点。

> 文档以代码为准。若你发现文档与实现不一致，欢迎提 issue 或 PR（见 [CONTRIBUTING.md](../CONTRIBUTING.md)）。
> 用户向的功能、命令与配置说明见 [README_ZH.md](../README_ZH.md)；安全模型与已接受风险见 [SECURITY.md](../SECURITY.md)。

## 1. 总览

| 项 | 值 |
| --- | --- |
| 加载器 / 版本 | NeoForge 21.1.x（开发/CI 用 21.1.219，实机/已测试 21.1.267；依赖范围 `[21.1.219,21.2)`，loader `[4,5)`）；Minecraft 1.21.1；Java 21 |
| 运行侧 | 客户端 + 服务端（`side="BOTH"`）；仅客户端功能（地图叠加层、GUI 注入）在 `client` 分发包/客户端 mixin 中 |
| 硬依赖 | Create `[6.0.10,6.1)`、Create Railways Navigator (CRN) `[0.10.0-C6,)`（**无数字上界**：旧版 `1.21.1-beta-0.10.0-C6` 在 Maven 语义下大于任何 `0.10.x`/`0.11`，写上界会拒绝 0.10.0；行为门控由 `CrnVersion` 负责；已测试 0.10.0-C6 与 0.10.1-beta）、DragonLib 3.0.28+（已测试 3.0.28 与 3.1.0-beta.2，由 CRN 带入） |
| 软依赖 | Xaero 世界地图（客户端，mixin；声明 `[1.45.0,1.46)`，即 1.45.x）、JourneyMap（客户端，官方 API v2；声明 `[1.21.1-6.0.9,1.21.1-6.1)`，即 6.0.x）、CC:Tweaked（服务端外设）、Steam 'n' Rails（仅运行时检测，**不在 `mods.toml` 声明**） |
| 注册表新增 | 仅 1 个同步的 `create:display_source` 条目（`create_trains_scheduling:departure_countdown`，可经启动配置关闭）；**不新增方块 / 物品 / 实体** |
| 网络 | 16 个 `CustomPacketPayload`，全部注册为 `optional()`；每条发送前检查通道 |
| 持久化 | SavedData：`create_trains_scheduling_permissions`、`create_trains_scheduling_oneoff`；方块实体 persistent data：`CtsDoorRadius`；另有世界目录下的审计日志文件 |

核心原则：**服务端权威**。客户端只负责渲染、输入与发送"意图"，所有权限、存在性、数量与内容校验都在服务端完成；
客户端缓存只用于界面显示。剪贴板是唯一由"服务端请求 → 客户端确认 → 客户端提供/接受数据"的跨信任边界通道（见 §4）。

## 2. 入口与模块地图

### 2.1 入口 `CreateTrainsScheduling`（`@Mod`）

构造阶段（`CreateTrainsScheduling(IEventBus, ModContainer)`）：

1. 注册 `StartupConfig`（STARTUP）——必须在任何注册表操作之前可用；
2. 读 `StartupConfig.registerDepartureCountdown()`：为 `true` 时创建 `DeferredRegister<DisplaySource>` 并注册
   `departure_countdown` → `DepartureCountdownDisplaySource`；为 `false` 时跳过注册（此时未安装本模组的客户端也能进服，
   代价是所有人的倒计时不可用；**该注册表是同步的**，只要注册了条目，旧版/无模组客户端就会在注册表同步阶段被拒）；
3. 注册事件监听：`commonSetup`、`gatherData`；注册 `Config`（COMMON）与 `ClientConfig`（仅客户端）；
4. 若 `ModList.isLoaded("computercraft")`，调用 `CcCompat.register(modEventBus)`（挂载外设能力）；
5. `runStartupSelfChecks()`：仅由 JVM 系统属性开启（`-Dcts.selftest=true`、`-Dcts.verifyMixin=true`），正常游戏不执行。

`commonSetup`（`FMLCommonSetupEvent`）：把 `DEPARTURE_COUNTDOWN` 绑定到 `AllBlocks.TRACK_STATION` 的显示源；
若 `StartupConfig.registerDoorCloseCondition()` 为真，把 `(door_close_delay, DoorCloseDelayCondition::new)` 加入 Create 的静态可变列表
`Schedule.CONDITION_TYPES`；打印加载日志。

`gatherData`（`GatherDataEvent`，即 `runData`）：触发 `ScheduleSelfTest.run(lookupProvider)` 与 `CrnVersion.selfTest()`；
CI 依赖日志里的 `[CTS selftest] ... PASS`。`ScheduleSelfTest` 当前样例为 2 个条目、`cyclic=true`、一条条件链 `ScheduledDelay → DoorCloseDelayCondition`
与第二条目的 `ScheduledDelay`，并额外验证 `ScheduleJsonValidator` 接受该样例。`-Dcts.verifyMixin=true` 时还会强制加载
`Train`、`Navigation`、`SignalBoundary`、`SignalEdgeGroup`、`ScheduleRuntime`、`SlidingDoorMovementBehaviour`，以触发这些类上的 mixin 应用。

### 2.2 事件订阅者

| 入口 | 事件 | 作用 |
| --- | --- | --- |
| `server/ServerEvents` | `RegisterCommandsEvent` | 注册 `/cts ...` 命令树 |
| | `PlayerLoggedInEvent` | 下发权限快照（`PlayerPermissionsPayload`）与能力握手（`ServerCapabilitiesPayload`）；对旧客户端给出提示 |
| | `PlayerLoggedOutEvent` | 清理该玩家的待处理剪贴板 token、开门半径节流、状态查询限频记录 |
| | `ServerStartedEvent` | 绑定审计日志文件；`OneOffScheduleTracker.bind(server)` 从 SavedData 恢复一次性路线追踪；打印 CRN / SnR 状态 |
| | `ServerStoppedEvent` | 清理全部 per-server 内存状态（override、队列、门控窗口、追踪器、节流、剪贴板交换） |
| | `ServerTickEvent.Post` | 驱动 `OneOffScheduleTracker.tick` 与 `DirectDispatchTracker.tick` |
| `network/DispatchNetwork` | `RegisterPayloadHandlersEvent` | 注册全部 16 个 payload 及其处理函数（`event.registrar("1").optional()`） |
| `client/ClientEvents` | 鼠标 / 键盘 / 屏幕渲染 / 客户端 tick / 登录 / 登出 | 能力握手超时提示、Xaero 地图输入转发、屏幕层渲染、状态轮询、剪贴板提示、客户端缓存清理 |
| `client/journeymap/JourneyMapDispatchPlugin` | JourneyMap `@JourneyMapPlugin`、全屏渲染事件、NeoForge 鼠标/ESC | JourneyMap 叠加层接入（仅装了 JourneyMap 时由 JM 发现并加载） |
| `compat/cc/CcCompat` | `RegisterCapabilitiesEvent` | 给 Create 车站方块实体挂 `PeripheralCapability`（仅装了 CC:T 时） |
| `mixin/CtsMixinPlugin` | Mixin 配置插件 | 条件化应用 mixin：Xaero 包按 `xaeroworldmap` 是否加载；两个 CRN FIFO 补偿按 `CrnVersion` 是否 < 0.10.1 |

### 2.3 包 / 模块地图

```mermaid
flowchart TB
  subgraph Common["通用 / 服务端"]
    core["CreateTrainsScheduling / Config / StartupConfig"]
    net["network: DispatchNetwork / ChannelCheck / 16 payloads"]
    srv["server: DispatchCommands / ClipboardExchange / ScheduleEditorService / TrainScheduleService / StationDoorRadiusService / ServerEvents / ServerRateLimits"]
    disp["dispatch: DispatchService / SignalOverrideManager / OneOffScheduleTracker (+ OneOffScheduleData) / DirectDispatchTracker / ForceReleasePermission"]
    perm["permissions: ModPermission / PermissionManager / PermissionSavedData"]
    sched["schedule: NbtJson / ScheduleJson / ScheduleJsonValidator / ScheduleCatalog / RouteBuilder / ScheduleSelfTest / DoorCloseGate / condition.DoorCloseDelayCondition"]
    dispx["display: DepartureCountdown / DepartureCountdownDisplaySource"]
    station["station: StationDoorRadius"]
    audit["audit: AuditLog"]
    crn["compat/crn: CrnBridge / CrnVersion / SeparationInterop / StationDepartureQueue"]
    snr["compat/snr: SnrCompat"]
    cc["compat/cc: CcCompat / StationPeripheral"]
  end
  subgraph Client["仅客户端"]
    cl["client: ClientEvents / DispatchOverlay / MapProjection / MapScreens / XaeroOverlay / XaeroDispatchMenu / StationSearch / TrainStatusCache / CircuitInfoCache / PermissionCache / StationDoorRadiusClient / ClientScheduleEditorHandler / ClientClipboard / ClientClipboardConsent / ClientConfig / ServerCapabilities"]
    jm["client/journeymap: JourneyMapDispatchPlugin"]
  end
  subgraph Mixin["mixin"]
    mix["mixin: CtsMixinPlugin + 信号 / 门 / 屏幕 / 分离补偿 mixin"]
    xm["mixin/xaero: GuiMapMixin"]
  end

  core --> net
  core --> sched
  core --> dispx
  core --> cc
  net --> disp
  net --> srv
  net --> perm
  net --> audit
  srv --> sched
  srv --> perm
  srv --> station
  disp --> sched
  disp --> perm
  disp --> crn
  dispx --> crn
  crn --> snr
  cl --> net
  cl --> crn
  jm --> cl
  mix -. 注入 .-> sched
  mix -. 注入 .-> disp
  mix -. 注入 .-> crn
  mix -. 注入 .-> station
  xm -. 注入 Xaero .-> cl
```

关键边界：

- **`compat/crn` 是唯一（除直接以 CRN 类为目标的 mixin 外）允许 `import de.mrjulsen.crn.*` 的地方**。
  `ScheduleRuntimeSeparationMixin`、`TrainSeparationQueueMixin` 的 `@Mixin` 目标就是 CRN 类，绕不开引用；
  业务代码一律经 `CrnBridge` / `SeparationInterop` / `StationDepartureQueue`。
- **客户端接入层与共享层分离**：`DispatchOverlay` / `XaeroDispatchMenu` / `MapProjection` 不引用任何地图模组类型；
  `XaeroOverlay`（由 Xaero mixin 调用）与 `JourneyMapDispatchPlugin`（由 JM 发现）各自只做"相机/缩放换算 + 事件转发"。
- `client/` 下的类只在客户端加载（`Dist.CLIENT` 事件、客户端 mixin、或仅由客户端代码/网络处理分支引用）。

## 3. 调度数据流（地图菜单 → payload → DispatchService → Create）

### 3.1 界面与输入（客户端）

1. 地图打开时（Xaero 或 JourneyMap）共享叠加层 `DispatchOverlay` 绘制车站标记、列车车厢高亮与选站框；
   渲染与点击都使用 `MapProjection`（世界坐标 ↔ 屏幕坐标）：
   - Xaero：`mixin/xaero/GuiMapMixin` 在 `xaero.map.gui.GuiMap#render` 的 `GuiGraphics.blit` 调用前注入（与 Create 自带 Xaero 集成的注入点一致），
     读取 `cameraX/cameraZ/scale` 交给 `XaeroOverlay.render`；`ClientEvents` 在 `MouseButton.Pre` 时调用 `XaeroOverlay.onMouseClick`；
   - JourneyMap：`JourneyMapDispatchPlugin` 订阅 `FullscreenEventRegistry.FULLSCREEN_RENDER_EVENT`（仅 `UI.Fullscreen` 且 active），
     用 `fullscreen.getCenterBlockX/Z(true)` 与 `state.blockSize` 构造投影；鼠标与 ESC 走它自己注册的 NeoForge 监听。
2. 点击列车（车厢中心 3.0 格内）打开 `XaeroDispatchMenu`（屏幕空间绘制；`ClientEvents` 在 `ScreenEvent.Render.Post` 调
   `DispatchOverlay.renderScreenLayer`，保证盖在 Create 自带叠加层之上）。菜单状态机：
   `CLOSED → OPEN → PICK_STATION / ROUTE_PICK / CONFIRM_IMPORT`。
3. 菜单项可用性由 `PermissionCache`（服务端下发的权限位）与 `TrainStatusCache`（服务端下发的列车状态）决定；
   **灰显只是 UX**。菜单打开时与打开期间每 20 tick 通过 `RequestTrainStatusPayload` 刷新状态。
4. 叠加层跟随 Create 的 train map overlay 开关（`DispatchOverlay.refreshConfig` 每客户端 tick 读取并缓存；
   关闭时收起菜单）；地图打开期间 `ClientEvents.onClientTick` 主动调用 `TrainMapSyncClient.requestData()`，
   这样即使关掉 Create 自己的叠加层，列车位置数据仍会同步（叠加层优先使用该同步数据计算各车厢中心）。

### 3.2 操作 → 服务端

| 菜单 / 命令动作 | C2S payload / 命令 | 服务端处理 | 权限 |
| --- | --- | --- | --- |
| 设置目的地…（点选一个车站） | `set_destination {trainId, stationId}` | `DispatchNetwork.handleSetDestination` → `DispatchService.setDestination` | `dispatch` |
| 规划进路（依次选站，点"确认"） | `set_route {trainId, stationIds[]}` | `handleSetRoute` → `DispatchService.setRoute` | `dispatch` |
| 允许越过前方红灯 | `grant_override {trainId}` | `handleGrantOverride` → `SignalOverrideManager.grantNextSignal` | `override` |
| 停用 / 恢复时刻表 | `set_schedule_enabled {trainId, enabled}` | `handleSetScheduleEnabled` → `DispatchService.setScheduleEnabled` | `schedule` |
| 导出 / 导入时刻表 | `train_schedule_action {trainId, action}` | `TrainScheduleService.handleAction` | `schedule` |
| `/cts route <train> <stations>` | 命令 | `DispatchCommands.route` → `DispatchService.setDestination`（单站）或 `RouteBuilder.oneOff` + `setSchedule`（多站） | `dispatch` |
| `/cts override <train> [ticks]` | 命令 | `DispatchCommands.override` → `grantNextSignal` 或 `grantTimed` | `override` |
| `/cts clear <train>` | 命令 | `DispatchCommands.clear` → `DispatchService.setScheduleEnabled(train, false)` | `schedule` |
| 查询状态（只读） | `request_train_status {trainId}` | 限频（200 ms/玩家）后回 `train_status` 与 `circuit_info` | 无（任意玩家） |
| `/cts trains`、`/cts stations` | 命令 | 只读列表 | 无（任意玩家；1 秒/来源/命令限频） |

`DispatchNetwork` 里每个 handler 都先 `context.enqueueWork(...)` 回主线程，再取 `ServerPlayer`、做权限检查与存在性校验；
失败通过 `player.displayClientMessage` 回复本地化文本。审计记录见 §8.3。

### 3.3 `DispatchService`：一次性路线

`setDestination(registries, train, targetStation)`：

1. 必须能自动运行：`train.hasForwardConductor() || train.hasBackwardConductor()`；必须 `train.graph != null`。否则失败。
2. **`isAmbiguous`**：站名为空、含 `*` 通配符、或该轨道网络上同名车站数 ≠ 1 → 歧义。
3. **NATIVE（站名唯一）**：`RouteBuilder.oneOff(registries, [name])` 构造**非循环** `Schedule`（一个条目、`DestinationInstruction` 文本为站名），
   `train.runtime.setSchedule(schedule, true)`（自动时刻表），`OneOffScheduleTracker.markDispatched(train)`。
   这条路径与 Create/CRN 的显示屏、旅程预测完全兼容。
4. **EXACT（重名 / 含 `*`）**：绕过时刻表，直接按站点对象导航：
   - 先只读地 `train.navigation.findPathTo(target, Double.MAX_VALUE)`；为 `null` 直接失败（**不动**原有时刻表）；
   - 快照运行时 NBT（`train.runtime.write`），`discardSchedule()`、`DirectDispatchTracker.markCleared`、`paused=false`，
     `train.navigation.startNavigation(path)`；若返回 `< 0` 则 `runtime.read` 回滚并在日志告警；
   - 成功后 `DirectDispatchTracker.mark(train)`。EXACT 行程不会出现在 Create/CRN 的时刻表显示里，需要靠我们自己的状态提示。

`setRoute(registries, train, stations)`：

- 非空、可自动运行、有 graph；`maxRouteStations` 上限由 `Config.maxRouteStations()`（默认 64，1–512）在命令与 payload 处理处校验；
  payload 编解码层另有硬上限 512（`SetRoutePayload.MAX_STATIONS`）。
- **多站进路只走原生 `DestinationInstruction`（按站名匹配）**：任一站歧义即整体拒绝，避免列车去错站。
- `RouteBuilder.oneOff(registries, names, true)`：中间站若 Create 指令表中存在 SnR 的 `railways:waypoint_destination`（按 id 查表构造，
  无编译期 SnR 依赖）则用"通过不停车"途经点指令，否则普通 `DestinationInstruction`；最后一站始终是普通目的地。
  结果同样以 `setSchedule(auto)` 下发并 `markDispatched`。`hasWaypointInstruction()` 为真且站数 > 1 时回复不同文案。
- **命令与地图路径一致**：`/cts route <train> <stations>` 的多站分支同样调用 `RouteBuilder.oneOff(registries, stations, true)`（与 `DispatchService.setRoute` 相同），
  因此装了 SnR 时中间站同样是途经点（通过不停车），没有 SnR 时中间站为普通目的地。单站 `/cts route` 与地图"设置目的地"共用 `DispatchService.setDestination`。
  改动其中一条路径时请同步另一条与兼容性说明。

`setScheduleEnabled(train, enabled)`：

- 无时刻表 → 失败。
- `enabled == true`：`paused = false`（恢复）。
- `enabled == false` 且 `isAutoSchedule`：`discardSchedule()`，清除 `OneOffScheduleTracker` 与 `DirectDispatchTracker` 追踪 → 自动时刻表被清除。
- `enabled == false` 且为手动时刻表：`navigation.cancelNavigation()` + `runtime.paused = true`，**保留时刻表本身**，之后可恢复；
  清除 `DirectDispatchTracker` 追踪。

> 所有下发都在服务端主线程进行。`setDestination` 的 NATIVE 与 `setRoute` 通过 `ScheduleRuntime.setSchedule` 走 Create 原生运行时；
> EXACT 模式则完全绕过 `ScheduleRuntime`。

### 3.4 一次性路线追踪与清理

Create 原版对非循环时刻表跑完的处理是 `paused = true; completed = true`，时刻表仍留在车上。
Steam 'n' Rails 会在同一点把 auto schedule 直接丢弃。本模组的策略（`OneOffScheduleTracker`）：

- `markDispatched(train)` 把列车 UUID 加入内存集合 `ACTIVE` 并写入 SavedData `create_trains_scheduling_oneoff`（`Active` 字符串列表）；
  `markCleared(train)` 同时从两处移除。
- 每个服务端 tick：
  - 列车不存在 / runtime 为空 / 时刻表已不在 → 停止追踪；
  - 未 `completed` → 继续等；
  - 已 `completed`：
    - **装了 SnR（`railways` 已加载）**：先等 `SNR_GRACE_TICKS = 20` tick，让 SnR 的 mixin 丢弃；超过宽限仍未清掉则告警并由我们 `discardSchedule()` 兜底；
    - **未装 SnR**：直接 `discardSchedule()`。
  - 清理成功后写日志并同步从 SavedData 移除。
- `ServerStartedEvent` 调 `OneOffScheduleTracker.bind(server)`：从 `create_trains_scheduling_oneoff` 恢复 `ACTIVE`。
  这样即使服务器在路线完成前重启，恢复后仍会在完成时清掉时刻表（否则会留下 `paused=true, completed=true` 的"孤儿"自动时刻表）。
  0.1.0 起该追踪是持久化的；`DirectDispatchTracker`（EXACT 导航）仍只驻留内存，仅用于日志观察。

`DirectDispatchTracker`：记录 EXACT 模式下发的列车 UUID；每个服务端 tick 检查 `train.navigation.destination == null` 即认为导航结束，
记一条 `[CTS] exact dispatch finished for train ...` 日志并停止追踪；服务器停止时清空。

### 3.5 越红灯授权（override）

`SignalOverrideManager` 维护两种授权（均为**仅内存**，服务器停止时清空）：

- **事件制（默认）**：`NEXT_SIGNAL` 集合。`grantNextSignal` 加入；列车**实际通过**信号后立即失效；
- **时间制**：`TIMED` 映射（列车 UUID → 到期 gameTime）。`/cts override <train> <ticks>`（1–72000）使用 `grantTimed`；
  到期自然失效；`/cts trains` 与状态 payload 会显示剩余时间。

工作原理（三个 mixin 协作）：

1. `NavigationTickMixin` 用 MixinExtras `@WrapMethod` 包住 `Navigation#tick(Level)`：进入时把 `this.train` 放进
   `SignalOverrideManager.TICKING`（ThreadLocal），`finally` 中移除。这样只有"当前正在被 Navigation 扫描信号的列车"会被放行，
   信号灯渲染/状态计算不受影响，异常时也不会泄漏授权。
2. `SignalEdgeGroupMixin` 注入 `SignalEdgeGroup#isOccupiedUnless(Train)` 的 HEAD：若 `SignalOverrideManager.isOverriding(train)` 为真，
   直接返回 `false`（忽略"区段已被占用"）。`SignalBoundaryMixin` 注入 `SignalBoundary#isForcedRed(TrackNode)` 的 HEAD：
   若当前 `TICKING` 的列车持有授权，返回 `false`（忽略红石强制红）。
3. `TrainSignalPassMixin` 在 `Train#frontSignalListener()` / `#backSignalListener()` 的 RETURN 处包装返回的 `IEdgePointListener`：
   当实际通过的边点是 `SignalBoundary` 时调用 `SignalOverrideManager.consumeNextSignal(train)`，消费事件制授权。
   （不能用 Navigation 的"提前扫描"来消费，否则刚授权就会立即失效。）

> **刻意没有占用联锁**：授权只让列车"忽略信号拦截"，**不会**检查下一区段是否被占用；持 `override` 权限的玩家可以强制列车越过红灯
> 进入被占用的区段。`/cts override`、地图菜单按钮与 `grant_override` payload 都没有二次确认。这是已记录的风险与既定行为，详见 [SECURITY.md](../SECURITY.md#accepted-risks--non-goals)。

### 3.6 状态查询

`RequestTrainStatusPayload` → 服务端先 `ServerRateLimits.tryStatusRequest(player)`（同一玩家 200 ms 一次，菜单 1 秒轮询留有充足余量），
再组装：

- `TrainStatusPayload {trainId, flags, overrideMode, overrideTicks}`：`flags` 为 `CAN_AUTO_RUN`（有任一端列车长）、`HAS_SCHEDULE`、
  `PAUSED`、`AUTO_SCHEDULE` 的位组合；`overrideMode` 为 `NONE` / `NEXT_SIGNAL` / `TIMED`（附剩余 tick）。
- `CircuitInfoPayload {trainId, line, terminus, category}`：来自 `CrnBridge.circuitInfo(trainId)`（CRN 的 `RailwayBackendApi.getTrain`
  快照）；CRN 未跟踪该车时发送空串以清空旧值。

二者都先 `ChannelCheck.canSendTo(...)` 再发送；客户端分别存入 `TrainStatusCache` / `CircuitInfoCache`，登出时清空。

## 4. 时刻表编辑器与剪贴板工作流

外部编辑链路：`/cts getcrn`、`/cts getsch`、`/cts writesch` 三个命令 + 地图菜单里的列车时刻表导出/导入 + 单文件
[`schedule-editor.html`](../schedule-editor.html)。所有 JSON 的底层是 Create `Schedule.write()` 的 NBT，经 `NbtJson` 做**带类型标记**的无损 JSON 编码
（`{"t":"int","v":...}` 等；`ScheduleJson` 外层为 `{format:"create-trains-scheduling/schedule", version:1, cyclic, schedule}`）。

### 4.1 目录与导出（服务端 → 客户端写剪贴板）

| 命令 / 动作 | 前置 | 服务端产出 | 客户端行为 |
| --- | --- | --- | --- |
| `/cts getcrn` | 任何玩家；限频 1 秒/来源；需要 `editor_json` 通道 | `ScheduleCatalog.build()`：`format:"create-trains-scheduling/editor-catalog"`, `version:2`, `lines`/`categories`（CRN `GlobalSettings`）、`stations`（CRN 已知车站 ∪ Create 轨道网络车站）、`instructions`/`conditions`（Create 静态类型表 id）→ `editor_json {kind:"catalog", json}` | 走剪贴板**写**确认流程；允许则写入剪贴板并提示；拒绝则提示 `denied.write` |
| `/cts getsch` | 任何玩家；限频；主手须为 `ScheduleItem` 且已有时刻表；需要通道 | `ScheduleJson.toJsonString(schedule)` → `editor_json {kind:"schedule", json}` | 走剪贴板**写**确认流程 |
| 地图菜单"导出时刻表" | 菜单项受 `schedule` 权限灰显；服务端 `TrainScheduleService.handleAction(ACTION_EXPORT)` 再校验；2 秒/玩家冷却；需要通道 | 当前时刻表 NBT（若 `currentEntry > 0` 则写入 `Progress`）；JSON 为 `{format, version, cyclic, schedule}` 并附 `runtime {trainId, trainName, currentEntry, paused, completed, autoSchedule, state}` → `editor_json {kind:"train_schedule", json}` | 走剪贴板**写**确认流程；菜单点击已被视为一次授权（见 §4.3） |

三者都检查长度 `json.length() <= ScheduleJsonValidator.MAX_JSON_CHARS`（32767），超限则报错不发送。
`editor_json` 到达客户端后，由 `ClientScheduleEditorHandler.handleEditorJson` 决定是否真正写剪贴板。

### 4.2 导入（客户端读剪贴板 → 服务端校验写入）

| 入口 | 权限 / 前置 | 服务端 token 与 pending 数据 | 写入目标 |
| --- | --- | --- | --- |
| `/cts writesch` | `schedule` 权限；主手 `ScheduleItem`；需要 `clipboard_request` 通道；2 秒冷却 | `ClipboardExchange<Void>`：`issue(player, null)`，15 秒 TTL | 主手时刻表物品（`AllDataComponents.TRAIN_SCHEDULE` = 规范化后的 `schedule.write()`） |
| 地图菜单"导入时刻表…"→ 选择"继续运行 / 暂停导入" | 菜单项灰显 + 服务端 `TrainScheduleService.handleAction` 校验 `schedule` 权限；2 秒冷却；需要通道 | `ClipboardExchange<PendingImport>`：`issue(player, new PendingImport(trainId, pause))` | 列车运行时（`runtime.setSchedule(schedule, wasAuto)`；若选暂停则 `paused = true`） |

服务端 `ClipboardRequestPayload {token}` 下发后，客户端 `handleClipboardRequest`：

1. 若无法回传（没有 `clipboard_content` 通道）直接返回；
2. `autoAllowed()` 为真（单人游戏，或本模组的菜单点击授权尚未消费）→ 读剪贴板；
   否则在多人游戏中弹出 `ConfirmScreen`（标题"Clipboard access request"，按钮 **Allow / Deny**，文案说明"服务器请求读取剪贴板以导入时刻表"）；
3. 允许后读取剪贴板；若长度 > 32767 则在客户端直接提示过大、**不发送**；否则发送 `clipboard_content {token, text}`；
   拒绝则提示 `denied.read` 并**什么都不发送**（服务端 pending 在 15 秒后自然过期）。

服务端 `handleClipboardContent`（`DispatchNetwork`）依次尝试 `ScheduleEditorService.handleClipboardContent` 与
`TrainScheduleService.handleClipboardContent`（token 按各自 `ClipboardExchange` 匹配；都不匹配则提示超时）。命中后按顺序校验：

1. 一次性 token 匹配且未过期（`consume` 即移除；过期 → 超时提示）；
2. 玩家仍有 `schedule` 权限（在发出请求后、回传前可能被撤销）；
3. 文本非 `null` 且长度 ≤ 32767（空文本会在后续 JSON 解析阶段被拒绝为非法输入）；
4. 写入目标仍有效：编辑器路径要求主手仍是 `ScheduleItem`；列车路径要求列车仍存在；
5. JSON 根必须为对象；`ScheduleJson.readScheduleTag` 用 `NbtJson.fromJson` 解码（拒绝 `TAG_End`、列表元素类型不一致、深度 > 24、
   键为空或 > 128、数组/列表 > 4096、未知类型标记）；随后 `ScheduleJsonValidator.validate`（见 §4.4）；
6. `Schedule.fromTag` 反序列化成功且条目非空；
7. 编辑器路径：`schedule.write()` 得到规范化 NBT 写入手持物品的数据组件，并 `setChanged` + `broadcastChanges`；
   列车路径：`setSchedule(schedule, wasAuto)`（保留原有 auto 标记），`pause` 选项时 `paused = true`。

失败时给玩家发送本地化错误；未预期异常只记 debug 日志并提示 `invalid_json`。**任何情况下剪贴板文本都不会被当命令/代码执行**。

### 4.3 客户端剪贴板确认（0.1.0）

`ClientScheduleEditorHandler` 的 `autoAllowed()` 决定是否跳过确认屏：

- **单人游戏**（`Minecraft#getSingleplayerServer() != null`）：本地集成服务器视为可信，不弹屏；
- **菜单点击授权**：玩家在本模组地图菜单里主动点击导出 / 导入并继续运行 / 导入并暂停时，`XaeroDispatchMenu.sendScheduleAction`
  先调 `ClientClipboardConsent.grant()`（一次性、约 10 秒窗口），随后到达的**那一次**剪贴板访问（`consume()`）被自动允许并立即失效；
- 其它多人游戏场景（例如直接输入 `/cts getcrn`、`/cts getsch`、`/cts writesch`，或服务端在任意时刻主动发来的请求）→ 每次访问都弹出 Allow/Deny 确认屏。

`ClientClipboardConsent` 在登出时清空。`ClientConfig` 的 `clipboardAccessWarning`（默认 `true`）会在前 3 次加入多人游戏时于聊天栏提示一次
（计数器 `clipboardAccessWarningsShown` 0–3，可在客户端配置中关闭提示）。

> **旧客户端（≤ 0.0.12）不弹确认屏**：它们收到 `editor_json` / `clipboard_request` 会直接读写剪贴板。服务端侧的权限、token、冷却、大小与结构校验仍然生效，
> 但客户端确认是 0.1.0 才有的保护。请尽量让客户端升级到 0.1.0+；相关说明见 [SECURITY.md](../SECURITY.md)。

### 4.4 校验上限（`ScheduleJsonValidator` / `NbtJson`）

| 项 | 上限 / 规则 |
| --- | --- |
| JSON 文本总长 | 32767 字符（受 `ByteBufCodecs.STRING_UTF8` 实际上限约束；客户端与服务端都检查） |
| 条目数 | 1–64 |
| 条件"列"（行）数 | ≤ 8 |
| 每列条件数 | ≤ 16 |
| 指令 / 条件 id | 必须已注册在 `Schedule.INSTRUCTION_TYPES` / `Schedule.CONDITION_TYPES`；未知 id 直接拒绝（避免 Create 的 fallback 行为） |
| 字符串 | 每个 ≤ 256 字符；拒绝 `§` 与 `< 0x20` 的控制字符 |
| NBT 深度 / 节点数 | 校验器全量扫描：深度 ≤ 16、节点 ≤ 20000；`NbtJson` 解码时深度 ≤ 24、键 ≤ 128、数组/列表 ≤ 4096 |
| 结构 | 每个条目必须有 `Instruction` 复合标签；根须为 JSON 对象；`format` 若存在必须匹配；条目反序列化后非空 |
| 路线长度 | `SetRoutePayload` 编解码 ≤ 512；`/cts route` 与 `set_route` 另按 `Config.maxRouteStations`（默认 64，1–512）校验 |

### 4.5 能力握手与旧版本提示（0.1.0）

- 服务端在玩家登录时（`ServerEvents.onPlayerLogin`）调用 `DispatchNetwork.sendServerCapabilities(player)`：
  若客户端有 `server_capabilities` 通道 → 发送 `ServerCapabilitiesPayload {protocolVersion:1, modVersion, doorCloseCondition, countdownDisplay}`；
  否则若服务端启用了关门延迟条件且对方仍有旧的 `clipboard_request` 通道（说明是 ≤0.0.12 的本模组旧客户端）→ 发送 `compat.old_client` 提示；
  未安装本模组的客户端不受影响。
- 新客户端 `ServerCapabilities.accept` 对比自身 `StartupConfig.registerDoorCloseCondition()` / `registerDepartureCountdown()`，
  不一致时在聊天栏明确提示；登录后 100 tick 内未收到握手 → 提示服务端可能是旧版本或未安装本模组。

### 4.6 时序示意（`/cts writesch`，多人游戏）

```mermaid
sequenceDiagram
  participant P as 玩家客户端
  participant S as 服务端
  P->>S: /cts writesch
  S->>S: 权限 schedule ✓ / 主手 ScheduleItem ✓ / 通道 ✓ / 2s 冷却 ✓
  S->>P: clipboard_request {token}（token 15s TTL，一次性）
  P->>P: 多人且非菜单点击 → ConfirmScreen "Allow / Deny"
  alt 玩家 Allow
    P->>P: 读剪贴板；长度 > 32767 → 本地提示并中止
    P->>S: clipboard_content {token, text}
    S->>S: 消费 token、查过期、复核权限、大小校验
    S->>S: NbtJson → ScheduleJsonValidator → Schedule.fromTag → 条目非空
    S->>S: 规范化写入手持物品（TRAIN_SCHEDULE 数据组件）
    S-->>P: writesch.success
  else 玩家 Deny
    P-->>P: 提示 denied.read，不发送任何内容
    Note over S: pending 在 15 秒后过期
  end
```

## 5. 权限

- `ModPermission` 枚举：`DISPATCH("dispatch")`、`OVERRIDE("override")`、`SCHEDULE("schedule")`。
- `PermissionManager.has(player, permission)`：**OP（权限等级 ≥ 2）始终拥有全部权限**；否则查持久化授予；
  对 `OVERRIDE`，旧的 `forceReleasePlayers` 配置（玩家名或 UUID，忽略大小写）也视为拥有（`ForceReleasePermission.canForceRelease`）。
- 持久化：`PermissionSavedData`（`SavedData`，`DATA_NAME = "create_trains_scheduling_permissions"`，挂在 overworld 的 `DataStorage`）。
  NBT 结构：`Grants: [{Player:"<uuid>", Mask:<int>}]`，Mask 按 `ModPermission.ordinal()` 置位。`load` 跳过损坏的 UUID 条目；
  `grant` / `revoke` 后 `setDirty()`。只记录非 OP 的显式授予；OP 不落盘。
- 管理命令 `/cts perm grant|revoke|list [player]`：整棵子树 `.requires(source -> source.hasPermission(2))`（仅 OP）；
  `grant`/`revoke` 后若目标在线立即 `DispatchNetwork.syncPermissions` 推送新权限位。
- 同步：登录时与权限变更后发送 `PlayerPermissionsPayload {mask}`；客户端 `PermissionCache` 仅用于菜单灰显。
  每次调度/override/schedule 相关 payload 与命令都在服务端重新检查。
- 命令权限一览：

| 命令 | 权限 |
| --- | --- |
| `/cts trains`、`/cts stations`、`/cts getcrn`、`/cts getsch` | 任意玩家（设计如此），各有 1 秒/来源/命令限频 |
| `/cts selftest` | OP（`hasPermission(2)`），并限频 |
| `/cts route` | `dispatch` |
| `/cts override <train> [ticks]` | `override`（控制台/命令方块视为放行） |
| `/cts clear <train>` | `schedule` |
| `/cts writesch` | `schedule` |
| `/cts perm ...` | OP |

> **`/cts override` 的"提前消费"与其他命令的 `requirePermission`**：`requirePermission` 对非玩家来源（控制台/命令方块）直接放行；
> 地图菜单的 `override` 按钮、`/cts override` 共用 `SignalOverrideManager`。

### 5.1 明确例外：车站开门半径不做权限校验

- 界面：`mixin/StationScreenDoorRadiusMixin` 在 Create `StationScreen#init` 的 TAIL 追加一个 `ScrollInput` + `Label`
  （`create_trains_scheduling.station.door_radius`，范围 0–256，显示 `∞` 当 0）；`removed` 时清理客户端状态。
- 网络：`station_door_radius_query {pos}` / `station_door_radius_set {pos, radius}`（C2S）与 `station_door_radius_sync {pos, radius}`（S2C）。
- 服务端 `StationDoorRadiusService.resolve` 的**全部**校验：同一维度、`isInWorldBounds`、`isLoaded`（绝不触碰未加载区块）、
  与方块中心距离平方 ≤ 64²、每玩家 100 ms 节流、方块实体确实是 `StationBlockEntity`。
  **没有权限检查，没有审计记录**（这是 0.1.0 的既定设计，不要当作漏洞"修复"；见 [SECURITY.md](../SECURITY.md)）。
- 存储：`StationDoorRadius` 把半径存进车站 `StationBlockEntity` 的 persistent data，键 `CtsDoorRadius`，范围 0–256，0 表示不限制；
  `set` 时 `setChanged()`，随方块 NBT 保存。仅服务端持有权威值，操作后同步回发起者。
- 应用：`SlidingDoorRadiusMixin` 在 `SlidingDoorMovementBehaviour#shouldOpenAt` 返回 `true` 时才收窄：
  若 `controller.blockEntity` 是 `StationBlockEntity` 且半径 > 0，而车门与车站方块的水平距离超过半径 → 返回 `false`。
  只影响车站 `DoorControl` 的自动开门；手动开关门与电梯不受影响（详见 §6.3）。

## 6. 发车倒计时、关门条件与 CRN 集成

### 6.1 发车倒计时显示源

- 注册：`DepartureCountdownDisplaySource` 以 `create_trains_scheduling:departure_countdown` 注册进 Create 的**同步**注册表
  `create:display_source`，并只绑定到 `AllBlocks.TRACK_STATION`。`StartupConfig.registerDepartureCountdown` 为 `false` 时完全不注册
  （允许无模组客户端进服；倒计时不可用；修改需重启）。
- 适用目标：仅 CRN 的 `AdvancedDisplayBlockEntity` 且显示类型为 `SIMPLE_TEXT` 或 `RICH_TEXT`（`CrnBridge.isAdvancedDisplayTextTarget`）；
  其它目标返回空。仅在服务端（`ServerLevel`）计算。
- 选择列车：`findNextTrain` 遍历 `Create.RAILWAYS.trains`，取当前停在该站（`candidate.getCurrentStation() == station`）、未脱轨、
  有 runtime 且 `DepartureCountdown.compute` 给出**精确**结果的列车中 `ticks` 最小者；否则退回 `station.getPresentTrain()`。
- `DepartureCountdown.compute(level, train)`：
  - 仅当 `runtime.state == POST_TRANSIT`、时刻表存在、未暂停、未完成、`currentEntry` 合法时计算；否则 `null`（不显示）；
  - 指令不支持条件或没有条件 → `Result(0, exact=true, "", conditionsDone=true)`；
  - 逐"列"遍历条件链：`progress = runtime.conditionProgress.get(column)`；该列已走完 → 返回 `(holdTicks, true, "", true)`；
    否则取当前条件剩余 tick，加上该列后续**可预测定时条件**（`chainAfter`：只累加 `TimedWaitCondition`，跳过 CRN 分离条件；
    遇到不可预测条件即停止累加）。任一当前条件无法预测 → `Result(-1, exact=false, blocker=id, conditionsDone=false)`；
  - 各列取最小值；结果再与 CRN 扣车 `holdTicks` 取 `max`（未完成时 `conditionsDone=false`；全完成时只剩墙钟扣车 `conditionsDone=true`）。
  - 可精确计算的类型：CRN `TrainSeparationCondition`（`CrnBridge.trainSeparationHoldTicks`，注意须在 `ScheduledDelay` 之前判断，它是其子类）、
    `ScheduledDelay`（读条件上下文的 `TotalTicks`/`Time`）、`TimeOfDayCondition`（按 `rotation`/`dayTime` 计算）、`TimedWaitCondition`。
    物品、流体、玩家、红石等世界状态条件无法预测 → 不显示数字。
- 显示逻辑（`provideText`，利用显示链接源配置 `context.sourceConfig()` 持久化 `CtsTrainPresent` / `CtsDepartedAt`）：
  - 有车：整体提前 `DISPLAY_LEAD_TICKS = 20` tick（1 秒）；若 `adjusted <= 0 && conditionsDone` → 显示绿色 `━━━` 并记录 `CtsDepartedAt`；
    否则显示红色秒数 `max(1, ceil(max(adjusted,0) / 20))`（纯数字）；
  - 无车：若上一 tick 有车（`CtsTrainPresent`）→ 记 `CtsDepartedAt`；此后 `DEPARTURE_LINE_TICKS = 200`（10 秒）内显示绿色 `━━━`；否则清空；
  - 提前 1 秒是为了让数字在最后 1 秒直接切到绿线；`conditionsDone` 用于避免"等待 10s → 关门 3s"两段条件交界处剩余时间短暂归零时闪绿再跳回数字。
- 刷新：`getPassiveRefreshTicks() = 20`（1 秒）。显示"下一辆要发车的车"而不是 Create 的最近一列车。

### 6.2 关门延迟条件（`door_close_delay`）与 `DoorCloseGate`

- `DoorCloseDelayCondition extends ScheduledDelay`，id `create_trains_scheduling:door_close_delay`；语义与 Create 的调度延迟一致
  （配置界面、计时相同），唯一区别是**条件求值期间要求车门保持关闭**，因此列车会先关门、再等待这段时间后发车；默认值沿用父类（5 秒）。
  摘要图标改用列车门物品（`AllBlocks.TRAIN_DOOR`）以示区分；`getSummary` / `getWaitingStatus` 走 `condition.door_close_delay.*` 语言键。
- 注册：`commonSetup` 中若 `StartupConfig.registerDoorCloseCondition()`（默认 `true`）为真，把该类型加入 `Schedule.CONDITION_TYPES`。
  该列表是静态类型表而非同步注册表，但时刻表按 id 读写：**客户端与服务端必须一致**，关闭或使用旧版本（≤0.0.11）时带此条件的时刻表无法读取。
  0.1.0 起服务端通过 `ServerCapabilitiesPayload` 握手提示两端启动配置不一致。
- `tickCompletion(level, train, context)`：先调父类 `super.tickCompletion`；仅服务端：
  - 未完成 → `DoorCloseGate.hold(train, gameTime)`：把该列车的"保持关闭窗口"续到 `gameTime + 10` tick（每次条件求值续期，窗口 10 tick）；
  - 已完成（列车即将离站）→ `DoorCloseGate.holdAfterDeparture(train, gameTime)`：续到 `gameTime + 40` tick（离站宽限，避免刚起步车门又弹开）。
  返回父类结果，从而计时与进度仍由父类 `ScheduledDelay` 管理（`Time` 上下文）。
- `DoorCloseGate`：`UUID → holdUntil(gameTime)` 的 `ConcurrentHashMap`（条件在服务端主线程，`shouldOpenAt` 也可能在客户端/渲染侧被调用）。
  `hold` / `holdAfterDeparture` 取 `max(previous, until)` 延长；`isHeld` 到期自动移除并返回 false（用 gameTime，条件暂停 / 时刻表清除 / 列车移除后窗口自然过期，无需额外清理路径）；
  `MAX_ENTRIES = 512` 防御性整体清空；服务器停止时 `clear()`。仅内存，不持久化。
- `SlidingDoorDepartureMixin` 在 `SlidingDoorMovementBehaviour#shouldOpenAt` 的 RETURN 收窄返回值：仅当原值为 `true`、
  `context.contraption.entity` 是 `CarriageContraptionEntity`、能取到 `carriage.train`，且 `DoorCloseGate.isHeld(train, world.getGameTime())` 为真时改为 `false`。
  只影响车站自动开门；电梯没有 `CarriageContraptionEntity`，玩家手动开关门也不经过 `shouldOpenAt`。
- 建议用法：把 `door_close_delay` 放在条目的最后一组条件里（Create 是"前一组满足后才评估后一组"，因此上下客/等待结束后才关门并计时）。

### 6.3 车站开门半径的运行时应用

`SlidingDoorRadiusMixin`（`SlidingDoorMovementBehaviour#shouldOpenAt` RETURN，`require = 1`）：原值非 `true` 直接返回；
`controller.blockEntity` 必须是 `StationBlockEntity`；读 `StationDoorRadius.get(station)`（0 = 不限制）；以车站方块中心 `(x+0.5, z+0.5)`
计算与 `context.position` 的水平距离，超出半径则该车门不自动打开。与 `SlidingDoorDepartureMixin` 注入同一方法，二者都只做"收窄"，
可以叠加（任一要求关闭即关闭）。仅影响车站自动门，手动开关门与电梯不受影响。

### 6.4 CRN 桥、版本门与分离补偿

**硬依赖与边界**：`neoforge.mods.toml` 声明 `createrailwaysnavigator` 必需，版本范围 `[0.10.0-C6,)`（`ordering="AFTER"`）；**不能写数字上界**——
CRN 在 0.10.1 换过版本号方案，旧版 `1.21.1-beta-0.10.0-C6` 以 MC 版本号开头，按 Maven 语义比任何 `0.10.x`/`0.11` 都大，写 `[0.10.0-C6,0.11)` 会直接拒绝 0.10.0（已验证会启动失败）。
所以 `mods.toml` 保持开放上界，已测试 0.10.0-C6 与 0.10.1-beta，超出请先复测；行为上的版本门控由 `CrnVersion` 负责。DragonLib 由 CRN 依赖（已测试 3.0.28 与 3.1.0-beta.2）。
CRN 版本从 `gradle.properties` 的 `crn_version`（Modrinth 版本 ID：默认 `rlsRwxq3` = 0.10.0-C6；CI 用 `yutkbx5l` = 0.10.1-beta 覆盖）解析，DragonLib 从 `dragonlib_version` 解析；两者都可用 Gradle 属性覆盖（如 `-Pcrn_version=...`）以便在 0.10.0 与 0.10.1 上分别验证。
`CrnBridge` 封装所有业务侧访问（`RailwayBackendApi.isActive/getTrackedTrainCount/getKnownStations/getTrain`；`GlobalSettings.getAllTrainLines/getAllTrainCategories`；
`AdvancedDisplayBlockEntity` 显示类型；`TrainSeparationCondition.remainingHoldTicks` 等），对不稳定调用 `try/catch` 降级。

**版本门 `CrnVersion`**：纯 Java、不引用 CRN 类型也不读 FML 列表（mixin 插件阶段即可用；也便于自检）。CRN 用过两种版本号写法：

- 旧式：`1.21.1-beta-0.10.0-C6`（`<MC>-beta-<CRN>-<Create 标签>`）——不能直接交给 Maven 比较（开头的 `1.21.1` 会被误判为更大），需跳过 MC 段；
- 新式：`0.10.1-beta+mc1.21.1`（`<CRN>-<阶段>+mc<MC>`）或纯 `x.y.z`。

`hasSeparationFifo(raw)` = 解析成功且 ≥ `0.10.1`；**解析失败返回 `false`（保留补偿）**。`selfTest()` 覆盖 6 个样例（两种写法、边界、纯版本号），
由 `-Dcts.selftest=true` 与 `runData` 触发并输出 `[CTS selftest] CRN version parsing PASS/FAIL/CRASHED`。

**条件化应用（`CtsMixinPlugin.shouldApplyMixin`）**：

- 包 `...mixin.xaero` → 仅当 `LoadingModList` 中有 `xaeroworldmap` 时应用；
- `ScheduleRuntimeSeparationMixin`、`TrainSeparationQueueMixin` → 仅当 `!CrnVersion.hasSeparationFifo(crnVersion)` 时应用；
  CRN 版本从 `LoadingModList.get().getModFileById("createrailwaysnavigator").versionString()` 读取（此时 `ModList` 不可用），
  结果缓存并打印 `[CTS] CRN version '...': station FIFO workaround enabled|disabled`。
  CI 的 `compat` job 用 `-Pcrn_version=rlsRwxq3`（0.10.0，期望 `enabled`）与 `-Pcrn_version=yutkbx5l`（0.10.1，期望 `disabled`）各跑一次 `runData` 并断言该日志；
  实际多车 FIFO 时序仍需手工验证。

**为什么需要补偿（CRN < 0.10.1）**：CRN 0.10 把 `train_separation` 的扣车改成纯计算，真正的发车记录在 `TrackedTrain#onDeparture` 才写入；
同一车站多辆列车在同一 tick 扣车归零时会一起发车。CRN 0.10.1 起自行按 FIFO 扣车，因此必须停用补偿，否则会额外多等一个间隔。

- `ScheduleRuntimeSeparationMixin`（目标 Create `ScheduleRuntime#tickConditions`，HEAD + RETURN，`require = 1`）：
  在条目前状态为 `POST_TRANSIT` 时记录 `currentEntry`；RETURN 时若本 tick 条目已完成（不再同时满足"仍在 `POST_TRANSIT` 且 `currentEntry` 未变"——
  即状态改变或条目推进）且该条目含 `TrainSeparationCondition` → `SeparationInterop.recordDeparture(entry, train, now)` 提前写入 CRN 的 `DepartureLog`，
  并 `StationDepartureQueue.onDeparted(train, intervalTicks(entry))` 通知车站队列；打印 `[CTS separation] entry complete ...` 日志。
- `TrainSeparationQueueMixin`（目标 CRN `TrainSeparationCondition#remainingHoldTicks`，RETURN cancel，`require = 1`）：
  `original = cir.getReturnValue()` → `StationDepartureQueue.adjust(train, original, interval)`；结果不同则改写返回值。
  这样倒计时（同样读 `remainingHoldTicks`）也显示"轮到本车"的时间。
- `SeparationInterop`：`find(entry)` 找第一个 `TrainSeparationCondition`；`intervalTicks(entry)` 读取条件 NBT 的间隔字段（`TrainSeparationCondition.NBT_TICKS`），多个条件时取最大值；
  `effectiveFilters(entry)`：条件里的自定义站名过滤优先，否则取 `DestinationInstruction.getFilter()` / `PrioritizedDestinationInstruction.getFilters()`；
  `recordDeparture`：用 `TrainManager.getInstance()` 获取当前车站（优先 `TrackedTrain.currentStop` 的车站/线路/种类，回退 `train.getCurrentStation()`），
  往 `DepartureLog.record(...)` 写入当前车站一条，并为每个非站名、非 glob（`* ? [`）的字面量过滤条件各写一条。
- `StationDepartureQueue`：按**车站名**分组的 FIFO。`adjust`：仅对 `POST_TRANSIT`、未暂停/未完成、车站在 `train.getCurrentStation()` 的列车生效；
  维护等待顺序（同一列车只入队一次；单队列最多 64 辆，超限退回原值）；`gap = lastDeparture == MIN ? 0 : max(0, lastDeparture + lastInterval - now)`；
  `base = max(original, gap)`；返回 `min(72000, base + index * interval)`（`index` 为队列前面的列车数，`interval` 为本车间隔）；
  `onDeparted` 移除该车并更新 `lastDeparture = now`、`lastInterval = max(1, interval)`；`prune` 清理不再等待/换站/暂停/完成的列车。
  仅内存，服务器停止时清空。
- 注意：两个补偿 mixin 直接以 CRN 类为注入目标（`TrainSeparationCondition`）或同时引用 CRN 类型；这是 §2.3 边界里允许的例外。

### 6.5 Xaero 世界地图与 JourneyMap

共享层（不引用地图模组类型）：

- `DispatchOverlay`：世界层 `render(graphics, projection, partialTicks)`（车站标记、列车各车厢中心高亮、选站框；站名/列车命中半径 2.5 / 3.0 格）；
  屏幕层 `renderScreenLayer(graphics)`（菜单、选站提示、进路规划搜索框与确认/取消面板）；输入 `onClick`、`onEsc`、`searchKeyPressed`、`searchCharTyped`；
  选站 → `SetDestinationPayload`；进路 → `SetRoutePayload`（按点击顺序，重复站忽略，可撤销）。
- `MapProjection`：`fromXaero(cameraX, cameraZ, mapScale)` = `mapScale / GUI 缩放 / 界面缩放`；`fromJourneyMap(cameraX, cameraZ, blockSize)` = `blockSize / GUI 缩放`；
  提供 `applyTo(PoseStack)`、`screenToWorld*`、`worldToScreen*`。
- `MapScreens`：按屏幕类名前缀判断（`xaero.map.gui.GuiMap`、`journeymap.client.ui.fullscreen.Fullscreen`）。
- 列车各车厢中心位置优先取 Create train map 同步数据（与 Create 逐车厢画图标同源），客户端未加载车厢实体时也可用。

Xaero 接入：

- `mixin/xaero/GuiMapMixin`（`create_trains_scheduling.xaero.mixins.json`，`defaultRequire: 0`，由插件按 `xaeroworldmap` 门控）：
  `@Mixin(targets = "xaero.map.gui.GuiMap")`，`@Shadow` `cameraX/cameraZ/scale`；在 `render(GuiGraphics, int, int, float)` 的 `GuiGraphics.blit(ResourceLocation, int, int, int, int, int, int)` 调用前
  调用 `XaeroOverlay.render(...)`；运行时异常用一次性 `cts$overlayFailed` 闩锁关闭叠加层并记错误日志（优雅降级）。
- `XaeroOverlay`：把 Xaero 相机/缩放换算为 `MapProjection` 并记住最近一次投影；鼠标点击经 `ClientEvents.onMouseButtonPre` 转给 `DispatchOverlay.onClick`。
  `ClientEvents` 只在 `xaeroworldmap` 已加载时触碰 Xaero 相关路径。

JourneyMap 接入：

- `JourneyMapDispatchPlugin`（`@JourneyMapPlugin(apiVersion = "2.0.0")`，实现 `IClientPlugin`）：由 JourneyMap 自动发现加载，其它代码不引用它。
  `initialize` 订阅 `FullscreenEventRegistry.FULLSCREEN_RENDER_EVENT`，仅当 `uiState.ui == UI.Fullscreen && active` 时取 `getCenterBlockX/Z(true)` 与 `state.blockSize` 渲染；
  另注册 NeoForge 鼠标（`MapScreens.isJourneyMap`）与 ESC 监听转发到共享层；异常用一次性 `failed` 闩锁降级。
- 编译期 `compileOnly` JourneyMap API，`mods.toml` 声明 `journeymap` 为可选客户端依赖；未安装时不加载该类。

交互与开关：

- 菜单/选站时 ESC 关闭菜单而不关地图；进路规划搜索框聚焦时按键/字符交给搜索框（`XaeroDispatchMenu.isRoutePicking()`）。
- 跟随 Create 自带 train map overlay 开关：关闭时叠加层不绘制/不响应点击并收起残留菜单（客户端 tick 刷新配置，最多约 1 tick 延迟）。
- 客户端 tick（Xaero 地图打开期间）主动请求 Create 的列车同步数据；菜单打开期间每 20 tick 请求一次列车状态。

## 7. ComputerCraft 外设（软依赖）

- 仅当 `computercraft` 已加载：`CreateTrainsScheduling` 构造里调用 `CcCompat.register(modEventBus)` → 监听 `RegisterCapabilitiesEvent` →
  给 `AllBlockEntityTypes.TRACK_STATION` 注册 `PeripheralCapability.get()` 的 `StationPeripheral`（不新增方块/物品）。
- 类型 `cts_station`；只读，不提供任何写操作；Lua 方法（均 `mainThread = true`）：
  - `getTrains([includeOtherNetworks])`：默认只返回**本站所在轨道网络**上的列车；车站尚未成形（`GlobalStation == null`）时返回**空列表**（不会退回全服）；
    显式传 `true` 才返回全部轨道网络；
  - `getTrain(reference)`：按 UUID 或车名精确匹配（重名返回 `nil`），返回调度状态 map；
  - `getCircuit(reference)`：CRN 交路 `{line, terminus, category, id, name}`（CRN 未跟踪时为空串）；
  - `getVersion()`：本模组版本字符串。
- `trainInfo` 字段：`id`、`name`、`automatic`（有任一端列车长）、`manual`（`manualTick`）、`paused`、`completed`、`hasSchedule`、`autoSchedule`、
  `speed`、`overrideNextSignal`、`overrideSeconds`，若 CRN 有数据另含 `line`、`terminus`、`category`。
- 不重复提供 Create 自带 `Create_Station` 外设已有的车站名、到站/离站事件等；到站/离站事件由 Create 提供。
- 无权限校验（能接触到外设的电脑即可读取）；不写审计；外设字段属于公开信息面。

## 8. 持久化

### 8.1 SavedData（overworld `DataStorage`）

| DATA_NAME | 类 | NBT 结构 | 写入时机 | 备注 |
| --- | --- | --- | --- | --- |
| `create_trains_scheduling_permissions` | `PermissionSavedData` | `Grants: [{Player: uuid-string, Mask: int}]` | `/cts perm grant\|revoke` → `setDirty()` | 只存非 OP 的显式授予；`load` 跳过损坏 UUID；`Mask` 按枚举 ordinal 置位 |
| `create_trains_scheduling_oneoff` | `OneOffScheduleData` | `Active: [uuid-string, ...]` | 下发一次性路线（`markDispatched`）/ 清理（`markCleared`、完成、列车消失）→ `setDirty()` | 0.1.0 新增；`ServerStartedEvent` 时 `OneOffScheduleTracker.bind(server)` 恢复；`load` 跳过损坏 UUID |

### 8.2 其它持久数据

| 位置 | 内容 | 说明 |
| --- | --- | --- |
| 车站 `StationBlockEntity` 的 persistent data，键 `CtsDoorRadius` | 开门半径 int（0–256，0=不限制） | `StationDoorRadius`；随方块 NBT 保存；`setChanged()`；无权限/无审计（§5.1） |
| 显示链接源配置（`context.sourceConfig()`） | `CtsTrainPresent`（boolean）、`CtsDepartedAt`（long gameTime） | 由 `DepartureCountdownDisplaySource` 读写，用于绿线/离站计时（§6.1） |
| `<world>/create_trains_scheduling/audit.log` | 审计日志（JSON Lines，UTF-8 追加） | 位于世界根目录下，随存档备份/删除；**不是** SavedData；由 `ServerEvents.onServerStarted` 绑定路径、`onServerStopped` 解绑 |

仅内存、不持久化的 per-server 状态（`ServerEvents.onServerStopped` 清理）：`SignalOverrideManager`（`TIMED` / `NEXT_SIGNAL`；`TICKING` ThreadLocal 另清）、
`StationDepartureQueue`、`DoorCloseGate`、`DirectDispatchTracker`、`StationDoorRadiusService.LAST_ACTION`、`ServerRateLimits`、`TrainScheduleService` / `ScheduleEditorService` 的 `ClipboardExchange`、`AuditLog` 的路径绑定。
按玩家状态在 `onPlayerLogout` 清理：两个 `ClipboardExchange.forget`、`StationDoorRadiusService.clearFor`、`ServerRateLimits.forget`。
客户端缓存在 `ClientEvents.onClientLogout` 清理：`TrainStatusCache`、`CircuitInfoCache`、`PermissionCache`、`StationDoorRadiusClient`、`ClientClipboardConsent`、`ServerCapabilities`。

### 8.3 审计日志

- 路径：`<world>/create_trains_scheduling/audit.log`（`server.getWorldPath(LevelResource.ROOT)` 下）；每行一条 JSON：
  `{"time":"<Instant>","actor":"<玩家名或 console>","actorId":"<uuid 或空>","action":"...","train":"<uuid 或空>","detail":"...","ok":true|false}`。
  `actor`/`action`/`detail` 经 `escape`（转义 `"`、`\`、换行、制表符、其它控制字符）；`detail` 由调用方去掉换行；追加写入并同步（`synchronized`）；
  写入失败只打 `[CTS] audit log write failed` 警告，不影响游戏逻辑；不轮转、不签名、无防篡改。
- **当前覆盖是部分的（如实记录，不要外推）**：

| 已记录 | 来源 |
| --- | --- |
| `set_destination`（`station=<名> ok=<结果>`） | 地图 `set_destination` payload |
| `set_route`（`stations=[...] ok=<结果>`） | 地图 `set_route` payload |
| `override`（`next_signal`） | 地图 `grant_override` payload、`/cts override <train>` |
| `override`（`timed_ticks=<N>`） | `/cts override <train> <ticks>` |
| `resume_schedule` / `disable_schedule`（`ok=<结果>`） | `set_schedule_enabled` payload；`disable_schedule` 另来自 `/cts clear <train>` |

| 未记录 | 说明 |
| --- | --- |
| `/cts route` | 单站/多站命令下发不写审计 |
| `/cts perm grant`、`revoke` | 权限变更不写审计 |
| 车站开门半径 `station_door_radius_set` | **按设计不记录**（§5.1） |
| 列车时刻表导出 / 导入（`train_schedule_action`、剪贴板读写） | 不写审计 |
| `/cts getcrn`、`/cts getsch`、`/cts writesch`、`/cts trains`、`/cts stations`、`/cts selftest` | 不写审计 |

因此：运维应把审计日志当作**部分线索**，不能当作完整合规记录；需要更强追踪时请结合服务器日志/核心保护（见 [SECURITY.md](../SECURITY.md)）。

## 9. 网络 payload 清单（协议版本 `"1"`，全部 `optional()`）

ID 均为 `create_trains_scheduling:<name>`。全部在 `DispatchNetwork.register` 中以 `event.registrar("1").optional()` 注册；
服务端 → 客户端发送前用 `ChannelCheck.canSendTo`，客户端 → 服务端发送前用 `ClientChannelCheck.canSendToServer`。

### 9.1 调度与状态

| 方向 | ID / 类 | 字段 | 处理 | 权限 / 限制 |
| --- | --- | --- | --- | --- |
| C2S | `set_destination` / `SetDestinationPayload` | `trainId: UUID, stationId: UUID` | `handleSetDestination` → `DispatchService.setDestination` | `dispatch`；记录审计 |
| C2S | `set_route` / `SetRoutePayload` | `trainId: UUID, stationIds: List<UUID>`（编码上限 512） | `handleSetRoute` → `DispatchService.setRoute` | `dispatch`；`maxRouteStations` 上限；记录审计 |
| C2S | `grant_override` / `GrantOverridePayload` | `trainId: UUID` | `handleGrantOverride` → `grantNextSignal` | `override`；记录审计 |
| C2S | `set_schedule_enabled` / `SetScheduleEnabledPayload` | `trainId: UUID, enabled: boolean` | `handleSetScheduleEnabled` → `DispatchService.setScheduleEnabled` | `schedule`；记录审计 |
| C2S | `request_train_status` / `RequestTrainStatusPayload` | `trainId: UUID` | `handleRequestStatus` → 回 `train_status` + `circuit_info` | 任意玩家；200 ms/玩家限频 |
| S2C | `train_status` / `TrainStatusPayload` | `trainId, flags, overrideMode, overrideTicks` | `TrainStatusCache.accept` | 仅当通道存在；flags/override 常量见 `TrainStatusPayload` |
| S2C | `circuit_info` / `CircuitInfoPayload` | `trainId, line, terminus, category` | `CircuitInfoCache.accept` | CRN 数据；未跟踪时为空串 |
| S2C | `player_permissions` / `PlayerPermissionsPayload` | `mask: int`（按 `ModPermission.ordinal()` 置位） | `PermissionCache.accept` | 登录与 grant/revoke 后发送 |
| S2C | `server_capabilities` / `ServerCapabilitiesPayload`（0.1.0 新增） | `protocolVersion=1, modVersion, doorCloseCondition, countdownDisplay` | `ServerCapabilities.accept`（比对启动配置并提示；缺失超时提示） | 登录时发送；旧客户端无此通道——若服务端启用了关门条件且对方有旧 `clipboard_request` 通道，改发旧客户端提示 |

### 9.2 时刻表编辑器与剪贴板

| 方向 | ID / 类 | 字段 | 处理 | 权限 / 限制 |
| --- | --- | --- | --- | --- |
| C2S | `train_schedule_action` / `TrainScheduleActionPayload` | `trainId: UUID, action: int`（`0=EXPORT`，`1=IMPORT_RUN`，`2=IMPORT_PAUSE`） | `TrainScheduleService.handleAction` | `schedule`（先查权限再查列车）；2 秒/玩家冷却；导出/导入走 `editor_json` / `clipboard_request` |
| S2C | `editor_json` / `EditorJsonPayload` | `kind: String`（`catalog` / `schedule` / `train_schedule`）, `json: String` | `ClientScheduleEditorHandler.handleEditorJson`（剪贴板**写**，需确认） | 服务端保证长度 ≤ 32767 |
| S2C | `clipboard_request` / `ClipboardRequestPayload` | `token: UUID` | `ClientScheduleEditorHandler.handleClipboardRequest`（剪贴板**读**，需确认） | token 一次性、15 秒 TTL、2 秒/玩家冷却（`ClipboardExchange`） |
| C2S | `clipboard_content` / `ClipboardContentPayload` | `token: UUID, text: String` | 先 `ScheduleEditorService`、再 `TrainScheduleService` 处理；都不匹配提示超时 | 校验 token/过期/权限/大小/结构（§4.2、§4.4）；文本仅作 JSON 数据 |

> `kind` 为 `catalog`（`/cts getcrn`）、`schedule`（`/cts getsch`）、`train_schedule`（地图菜单导出）；`editor_json` 的语义是"写入剪贴板"，
> `clipboard_request` 的语义是"读取剪贴板"。`ServerCapabilitiesPayload` 的 `protocolVersion` 独立于 payload 注册版本 `"1"`，仅用于能力字段演进。

### 9.3 车站开门半径

| 方向 | ID / 类 | 字段 | 处理 | 限制 |
| --- | --- | --- | --- | --- |
| C2S | `station_door_radius_query` / `StationDoorRadiusQueryPayload` | `pos: BlockPos` | `StationDoorRadiusService.handleQuery` → 回 `station_door_radius_sync` | **无权限检查**；同维度已加载、≤64 格、100 ms/玩家节流 |
| C2S | `station_door_radius_set` / `StationDoorRadiusSetPayload` | `pos: BlockPos, radius: int` | `StationDoorRadiusService.handleSet`（clamp 0–256 后写 BE）→ 回 sync | 同上；**不写审计** |
| S2C | `station_door_radius_sync` / `StationDoorRadiusSyncPayload` | `pos: BlockPos, radius: int` | `StationDoorRadiusClient.accept`（更新已打开的车站 GUI 控件） | 仅当通道存在 |

### 9.4 协议兼容提示

- 所有通道为可选：旧/新客户端互相进服时，未协商的通道不会发送。0.1.0 新增的是可选的 `server_capabilities`（S2C）与 `clipboard_request`/`editor_json` 行为变化（客户端确认）；
  0.1.0 之前已有 `clipboard_request` / `editor_json` / `train_schedule_action` 等通道，但旧客户端（≤0.0.12）**不弹确认屏**。
- 修改 payload 注册版本 `"1"` 或字段布局是破坏性协议变更；版本矩阵、协议组与"两端是否都要升级"的结论维护在
  [COMPATIBILITY_ZH.md](../COMPATIBILITY_ZH.md) / [COMPATIBILITY.md](../COMPATIBILITY.md)。

## 10. 配置一览

| 文件 / 类型 | 键 | 默认 | 说明 |
| --- | --- | --- | --- |
| Startup（`create_trains_scheduling-startup.toml`） | `registerDepartureCountdown` | `true` | 是否向 `create:display_source` 注册 `departure_countdown`。同步注册表条目：关闭后未安装本模组的客户端也能进服，但倒计时不可用；启动时读取，需重启 |
| Startup | `registerDoorCloseCondition` | `true` | 是否向 `Schedule.CONDITION_TYPES` 注册 `door_close_delay`。两端必须一致；关闭后使用该条件的时刻表无法读取；启动时读取，需重启 |
| Common（`create_trains_scheduling-common.toml`） | `forceReleasePlayers` | `[]` | 允许越红灯的玩家名或 UUID 列表（忽略大小写）；等价于 `override` 权限；OP 始终允许 |
| Common | `maxRouteStations` | `64` | 单次进路最大车站数，范围 1–512（命令与地图调度共用；payload 编码另有 512 上限） |
| Common | `debugLogging` | `false` | 输出更多时刻表/调度处理日志（如 CRN 分离相关的诊断输出） |
| Client（`create_trains_scheduling-client.toml`） | `clipboardAccessWarning` | `true` | 前 3 次加入多人游戏时是否提示剪贴板访问事项 |
| Client | `clipboardAccessWarningsShown` | `0` | 提示已显示次数计数器（0–3；设为 3 即不再提示） |

配置通过 `ConfigAccess.get(...)` 读取：配置未就绪（数据生成、mixin 早期、独立工具进程）时回退默认值，不抛异常。
`StartupConfig` 在注册前读取（未就绪时保守按 `true`）。

## 11. 如何新增功能：落点速查

- **新的调度/管理动作**：业务放 `dispatch/` 或 `server/`；在 `DispatchCommands` 或 `DispatchNetwork` 加入口；先做权限与审计决策；
  新增 `ModPermission` 值时同步 `en_us` / `zh_cn`、文档与 `PermissionCache` 使用处。
- **新的地图菜单项**：`XaeroDispatchMenu.buildItems` + 权限灰显 + `PermissionCache`；需要新状态时扩展 `TrainStatusPayload`（注意协议兼容）或新增可选 payload。
- **新的时刻表条件**：`schedule/condition/` + 注册进 `Schedule.CONDITION_TYPES` + 语言键 + 兼容性/开关决策（参考 `DoorCloseDelayCondition`）。
- **新的显示源**：只能加在既有显示源机制上；若新增同步注册表条目，必须先加启动配置开关，否则旧客户端无法进服（参考倒计时显示源）。
- **新的 payload**：`network/XxxPayload` + `DispatchNetwork.register` + 通道检查 + 服务端校验 + 客户端缓存清理 + 协议兼容文档（见 [CONTRIBUTING.md](../CONTRIBUTING.md) §5）。
- **新的持久化**：优先 `SavedData`（在 overworld `DataStorage`），在 `ServerStartedEvent` 绑定 / `ServerStoppedEvent` 清理；不要为简单状态新增注册表。
- **新的兼容层**：CRN 相关放 `compat/crn/`；软依赖检测放 `compat/<name>/`，用 `ModList.isLoaded`，不要从共享类引用可选模组类。
- **新的 mixin**：按 [CONTRIBUTING.md](../CONTRIBUTING.md) §5 的步骤与安全规则，并更新本文 §12。

## 12. Mixin 清单

配置 `create_trains_scheduling.mixins.json`（`defaultRequire: 1`；插件 `CtsMixinPlugin`）与
`create_trains_scheduling.xaero.mixins.json`（`defaultRequire: 0`；同一插件，按 `xaeroworldmap` 门控）。

| Mixin | 目标 | 注入 / 方式 | 开关 | 作用 | require |
| --- | --- | --- | --- | --- | --- |
| `NavigationTickMixin` | Create `Navigation#tick(Level)` | `@WrapMethod`（MixinExtras） | 总是 | 维护 `SignalOverrideManager.TICKING`（当前被 Navigation 扫描的列车），`try/finally` 清理 | 1 |
| `SignalEdgeGroupMixin` | Create `SignalEdgeGroup#isOccupiedUnless(Train)` | `@Inject` HEAD，可取消 | 总是 | 持有 override 的列车忽略"区段被占用" | 1 |
| `SignalBoundaryMixin` | Create `SignalBoundary#isForcedRed(TrackNode)` | `@Inject` HEAD，可取消 | 总是 | 正在扫描且持有 override 的列车忽略红石强制红 | 1 |
| `TrainSignalPassMixin` | Create `Train#frontSignalListener()` / `#backSignalListener()` | `@Inject` RETURN，包装返回的监听器 | 总是 | 列车实际通过 `SignalBoundary` 时消费事件制 override | 1 |
| `ScheduleRuntimeSeparationMixin` | Create `ScheduleRuntime#tickConditions(Level)` | `@Inject` HEAD / RETURN | **仅当 CRN < 0.10.1 或版本号无法解析** | 条目完成的同一 tick 提前写 CRN `DepartureLog` 并通知车站队列（恢复串行发车） | 1 |
| `TrainSeparationQueueMixin` | CRN `TrainSeparationCondition#remainingHoldTicks(Train, ScheduleEntry)` | `@Inject` RETURN，可取消 | **仅当 CRN < 0.10.1 或无法解析** | 叠加车站级 FIFO 等待（`StationDepartureQueue.adjust`） | 1 |
| `SlidingDoorRadiusMixin` | Create `SlidingDoorMovementBehaviour#shouldOpenAt(...)` | `@Inject` RETURN，收窄 | 总是 | 车站自动门超出开门半径时不打开 | 1 |
| `SlidingDoorDepartureMixin` | Create `SlidingDoorMovementBehaviour#shouldOpenAt(...)` | `@Inject` RETURN，收窄 | 总是 | `door_close_delay` 求值/离站宽限窗口内保持自动门关闭 | 1 |
| `StationScreenDoorRadiusMixin` | Create（客户端）`StationScreen#init` / `#removed` | `@Inject` TAIL | 总是（客户端） | 在车站 GUI 增加开门半径 `ScrollInput`；关闭时清理客户端状态 | 1 |
| `AbstractStationScreenAccessor` | Create `AbstractStationScreen` | `@Accessor("blockEntity")` / `@Accessor("background")` | 总是（客户端） | 供 `StationScreenDoorRadiusMixin` 读取 GUI 字段 | — |
| `ScreenWidgetAccessor` | MC `Screen#addRenderableWidget` | `@Invoker` | 总是（客户端） | 在车站 GUI 添加控件（`@Shadow` 不查找父类成员） | — |
| `GuiMapMixin`（xaero 配置） | `xaero.map.gui.GuiMap#render(GuiGraphics, int, int, float)` | `@Inject` 在 `GuiGraphics.blit(...)` 调用前 | **仅当 `xaeroworldmap` 已加载**；`require = 0` | 绘制 CTS 地图叠加层；异常一次性闩锁降级 | 0 |

已移除：临时诊断 mixin `TrainSeparationHoldDebugMixin`（及其 `-Dcts.debugSeparation` 开关）在 0.1.0 中删除；CRN 分离相关诊断日志改由 `debugLogging` 控制（`ScheduleRuntimeSeparationMixin` 内的诊断输出等）。

> `-Dcts.verifyMixin=true` 只强制加载 6 个服务端可加载的 Create 目标类：`Train`、`Navigation`、`SignalBoundary`、`SignalEdgeGroup`、`ScheduleRuntime`、`SlidingDoorMovementBehaviour`。
> 上表中其余目标不会被这一机制覆盖：`StationScreenDoorRadiusMixin` / 两个 accessor（客户端专用）、`GuiMapMixin`（Xaero，客户端）无法在 data run 中验证；
> `TrainSeparationQueueMixin` 的目标 `TrainSeparationCondition` 只在 CRN < 0.10.1（补偿启用）时随 compat 矩阵的 0.10.0 运行被加载验证，CRN 0.10.1 下补偿被禁用、不加载。
> 功能 mixin `require = 1` 会在目标类首次加载时以 `InjectionError` 暴露问题，因此发布前的 `runClient` / `runServer` 手工验证不可省略（见 [TESTING.md](TESTING.md)）。

## 13. 已知脆弱点与注意事项

1. **Create 内部 API / mixin 目标**：`Navigation#tick`、`SignalBoundary#isForcedRed`、`SignalEdgeGroup#isOccupiedUnless`、
   `Train#frontSignalListener/backSignalListener`、`SlidingDoorMovementBehaviour#shouldOpenAt`、`StationScreen#init`、
   `ScheduleRuntime` 的 `state/currentEntry/conditionProgress/conditionContext` 字段、`Schedule.CONDITION_TYPES` / `Schedule.INSTRUCTION_TYPES` 静态列表、
   `AllDataComponents.TRAIN_SCHEDULE`、`StationBlockEntity.getStation()/getPresentTrain()/getPersistentData()` 等都属于 Create 内部实现；
   Create 升级后需逐项复核（开发用 6.0.10；`mods.toml` 声明范围 `[6.0.10,6.1)`，超出前需复测）。
2. **CRN 内部 API**：`TrainSeparationCondition.remainingHoldTicks` 与条件 NBT 字段（`NBT_TICKS` / `NBT_STATION_FILTER` / `NBT_TRAIN_FILTER` 常量）、`TrainManager.getInstance()/getDepartureLog()`、
   `TrackedTrain.currentStop/section`、`GlobalSettings.getAllTrainLines/getAllTrainCategories`、`AdvancedDisplayBlockEntity.getDisplayType()`、
   `TrainSeparationCondition` 的继承关系（`ScheduledDelay` 子类）等。`CrnBridge` / `SeparationInterop` 已尽量用 `try/catch` 降级，但行为正确性依赖 CRN 内部语义。
   升级 CRN 时重点回归：CRN 版本门日志、两个补偿 mixin 是否按预期禁用/启用、倒计时与 `train_separation` 行为。
3. **CRN 版本门是"版本号字符串"驱动的**：新式/旧式写法已由 `CrnVersion` 覆盖，但若 CRN 再换写法或回移 FIFO 修复，`hasSeparationFifo` 需要更新；
   解析失败会保留补偿（可能对已修复的版本多等一个间隔）。`CrnVersion.selfTest` 与单元测试只验证解析逻辑；CI 的 `compat` job 验证两种 CRN 版本下门控日志与注入能走通，
   但不验证实际 FIFO 发车时序。
4. **服务端注册表同步**：`departure_countdown` 是同步条目。忘记加启动开关的新注册表项会让旧/无模组客户端无法进服。
   `registerDepartureCountdown` / `registerDoorCloseCondition` 两端不一致会导致显示异常或时刻表读不出来；0.1.0 的能力握手只能提示，不能修复。
5. **自定义条件与旧版本**：带 `door_close_delay` 的时刻表不能被 0.0.11 及更早版本或关闭该条件的端读取/编辑。
6. **重名车站 / glob**：NATIVE 依赖站名在轨道网络上唯一；重名或含 `*` 时单站退化为 EXACT，多站直接拒绝；EXACT 行程不显示在 Create/CRN 时刻表界面。
7. **EXACT 导航的原子性**：`findPathTo` 失败不修改原时刻表；`startNavigation` 失败用 NBT 快照回滚。回滚依赖 `runtime.write/read` 覆盖全部相关状态，若 Create 改变运行时字段需复核。
8. **override 的线程上下文**：`SignalBoundaryMixin` 只对 `TICKING` 中的列车放行；若 Create 改变信号扫描的调用栈（不在 `Navigation#tick` 内），放行会失效或误判。
   `override` 无占用联锁是既定设计（[SECURITY.md](../SECURITY.md)）。
9. **一次性路线**：清理依赖 `completed` 标志与 `SnR` 行为；若 SnR 的 mixin 或 Create 对完成状态的处理变化，宽限/兜底逻辑需复核。`OneOffScheduleData` 中残留的 UUID 会在列车不存在时被自动清除。
10. **倒计时**：只对可预测条件精确；CRN 分离扣车、`ScheduledDelay`、`TimeOfDayCondition`、`TimedWaitCondition` 之外的当前条件会让显示为空。
    依赖 `conditionProgress`/`conditionContext` 的运行时布局；CRN 高级显示器类型/模式变更也可能使目标判定失效。仅 CRN 高级显示器（simple/rich text）生效。
11. **剪贴板确认**：只保护 0.1.0+ 客户端；旧客户端（≤0.0.12）不弹屏。`ClientClipboardConsent` 是客户端本地一次性 10 秒窗口；单人游戏不弹屏。
    服务端对剪贴板内容只做 JSON 结构与上限校验，不执行；`Allow` 之后写入/发送的是服务器请求的内容，请只对信任的服务器授权。
12. **地图 mod 内部**：Xaero 的 `GuiMap#render` 方法签名、`GuiGraphics.blit` 重载与 `cameraX/cameraZ/scale` 字段名；JourneyMap API v2 的 `UIState.blockSize`、`FullscreenRenderEvent` 等；
    Xaero 叠加层注入 `require = 0` 会静默降级（日志有 `[CTS] Xaero overlay failed` 或插件门控日志），需手工回归。`MapScreens` 的类名前缀匹配同样依赖两个 mod 的类名。
13. **CC 外设**：能力注册只在 `computercraft` 已加载时发生；`getTrains()` 在车站未成形时返回空列表（0.1.0 修正，不再退回全服；需要全服列表请显式传 `true`）；外设读取无权限校验，属公开信息面。
14. **审计不完整**：见 §8.3；实现新动作时请显式决定是否记录，并同步更新该表；文档不要宣称"全部操作已审计"。
15. **权限例外**：开门半径不做权限/审计、override 无联锁、只读命令对任意玩家开放——这些都是既定设计，见 [SECURITY.md](../SECURITY.md)；改代码前先对齐文档与维护者。
