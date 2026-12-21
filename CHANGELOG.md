# Changelog

Release notes for Create: Trains Scheduling (Minecraft 1.21.1 / NeoForge). Entries are bilingual:
简体中文 first, then English. Older releases than those listed here are documented on the
[GitHub Releases](https://github.com/plants13/Create-Trains-Scheduling/releases) page.

## v0.1.0a-beta-1.21.1Neo-C6 (2026-12-21)

> 0.1.0-beta 的修复版本；建议客户端与服务端一起升级到同一版本。
> Maintenance fix for 0.1.0-beta; updating both client and server to the same version is recommended.

### 简体中文

**修复**

- 修复安装 JourneyMap 6.0.9 时模组无法启动的问题：JourneyMap 的版本号带 Minecraft 前缀（`1.21.1-6.0.9`），此前声明的 `[6.0.9,6.1)` 被 NeoForge 判定为不匹配；现在改为 `[1.21.1-6.0.9,1.21.1-6.1)`

**新增**

- 独立 HTML 时刻表编辑器（`schedule-editor.html`）支持“关门延迟”（`create_trains_scheduling:door_close_delay`）条件：可从条件列表添加，使用值 + 单位（tick / 秒 / 分钟）编辑，并提供中英文名称

### English

**Fixed**

- Fixed a startup failure when JourneyMap 6.0.9 is installed: JourneyMap reports its mod version with the Minecraft prefix (`1.21.1-6.0.9`), so the previous `[6.0.9,6.1)` range was rejected by NeoForge; the range is now `[1.21.1-6.0.9,1.21.1-6.1)`

**Added**

- The standalone schedule editor (`schedule-editor.html`) now supports the "Door Close Delay" condition (`create_trains_scheduling:door_close_delay`): it can be added from the condition list, edited as value + unit (ticks / seconds / minutes), and has English and Chinese names

## v0.1.0-beta-1.21.1Neo-C6 (2026-12-14)

> 首个 Beta；建议客户端与服务端一起升级到同一版本。
> First beta; updating both client and server to the same version is recommended.

### 简体中文

**修复**

- 按重名车站做精确调度时，若目的地不可达，不再先清空列车原有的（可能是手动放置的）时刻表
- `/cts route` 下发的多站进路在安装 Steam 'n' Rails 时，中间站也改为通过不停车，与地图“规划进路”一致
- 服务器重启后，已完成的一次性路线时刻表仍会被清理，不再一直停留在“已完成并暂停”状态
- ComputerCraft 外设 `getTrains()` 在车站尚未成形时返回空列表，不再退回全服列车
- 无权限玩家请求列车时刻表操作时，不再能借返回消息探测某列车 UUID 是否存在

**变更**

- 剪贴板安全：多人游戏下，服务端每次请求读取或写入剪贴板时，客户端都会弹出“允许 / 拒绝”确认屏，只有玩家允许才会真正读写；单人游戏，以及在调度菜单里主动点击导入/导出后紧接着的请求不弹。0.0.12 及更早的客户端没有确认屏
- 进服能力握手：服务端会告知客户端是否启用了“关门延迟”条件与发车倒计时数据源；两端配置不一致、或一端版本较旧时，会在聊天栏给出明确提示
- 只读命令（`/cts trains`、`/cts stations`、`/cts getcrn`、`/cts getsch`）仍对所有玩家开放，但增加了 1 秒限频；`/cts selftest` 改为仅 OP 可用
- 收紧依赖版本范围：NeoForge `[21.1.219,21.2)`、Create `[6.0.10,6.1)`、Xaero's World Map `[1.45.0,1.46)`、JourneyMap `[6.0.9,6.1)`；CRN 保持 `0.10.0-C6+`（已测试 `0.10.0-C6` 与 `0.10.1-beta`）

**移除**

- 移除从未生效的配置项 `forceReleaseDurationTicks`：`/cts override` 不带时长时一直为“下一信号”事件制；需要时间制请显式传 ticks

**迁移提示**

- ComputerCraft：`cts_station.getTrains()` 在车站尚未绑定有效轨道时不再返回全服列车；需要全服列表的 Lua 脚本请改为显式调用 `getTrains(true)`

### English

**Fixed**

- Exact dispatch for a duplicated station name no longer clears the train's existing (possibly manually placed) schedule first when the destination is unreachable
- Multi-stop routes dispatched with `/cts route` now use pass-through waypoints on intermediate stations when Steam 'n' Rails is installed, matching the map route planner
- Completed one-off route schedules are still cleaned up after a server restart instead of staying on the train in the "completed and paused" state
- The ComputerCraft peripheral's `getTrains()` returns an empty list while the station is not formed, instead of falling back to every train on the server
- Players without permission can no longer probe whether a train UUID exists through the reply to a train-schedule action request

**Changed**

- Clipboard safety: in multiplayer the client now shows an Allow / Deny prompt every time the server asks to read or write the clipboard, and only reads or writes it if the player allows it. No prompt appears in singleplayer, or for the request that immediately follows clicking Import / Export in the dispatch menu. Clients on 0.0.12 or older have no prompt
- Login capability handshake: the server tells the client whether the "Door Close Delay" condition and the departure countdown display source are enabled. A mismatch between both sides' settings, an old client or an old server now produces a clear chat notice
- Read-only commands (`/cts trains`, `/cts stations`, `/cts getcrn`, `/cts getsch`) remain available to all players but are rate-limited to one call per second; `/cts selftest` is now OP-only
- Dependency ranges tightened: NeoForge `[21.1.219,21.2)`, Create `[6.0.10,6.1)`, Xaero's World Map `[1.45.0,1.46)`, JourneyMap `[6.0.9,6.1)`; CRN stays at `0.10.0-C6+` (tested with `0.10.0-C6` and `0.10.1-beta`)

**Removed**

- Removed the never-effective `forceReleaseDurationTicks` option: `/cts override` without a duration has always been the "next signal" event-based grant; pass ticks explicitly if you want a timed grant

**Migration notes**

- ComputerCraft: `cts_station.getTrains()` no longer falls back to every train while the station is not bound to a track network; Lua scripts that relied on that fallback should call `getTrains(true)` explicitly

## v0.0.12-alpha-1.21.1Neo-C6 (2026-12-03)

> 版本类型：数字版本（新功能；建议两端一起升级）

### 简体中文

**新增**

- 新增“关门延迟”发车条件：先关闭车门，再等待设定时间后发车；配置界面与 Create 自带的调度延迟一致，默认 5 秒，在时刻表里显示为列车门图标
- 新增启动配置 `registerDoorCloseCondition`，可关闭该条件的注册

**修复**

- 发车倒计时在多段条件之间（例如“等待 10s”接“关门 3s”）会先显示绿色横线再跳回数字；现在会把同一条条件链上后续的时长一并计入，连续倒数到发车
- 发车倒计时只在条目条件全部满足后才显示绿色横线

**变更**

- CRN 0.10.1 起由其自身按 FIFO 放行同站等待分隔的列车，本模组不再叠加车站排队补偿；CRN 低于 0.10.1 时仍然启用
- 发车倒计时在条目有多个条件行时，取最先完成的一行（与 Create 自身的判定一致）

### English

**Added**

- New "door close delay" departure condition: close the doors, wait the configured time, then depart; the settings UI matches Create's own scheduled delay, defaults to 5 seconds, and the condition shows the train door icon in the schedule
- New startup option `registerDoorCloseCondition` to disable registration of that condition

**Fixed**

- The departure countdown used to show the green line and then jump back to a number between consecutive conditions (e.g. "wait 10s" then "close doors 3s"); the rest of the condition chain is now included, so it counts down continuously
- The departure countdown only shows the green line once every condition of the entry is satisfied

**Changed**

- From CRN 0.10.1 the FIFO release of separated trains is handled by CRN itself, so this mod no longer layers its own station queue on top; CRN versions below 0.10.1 still get it
- With multiple condition rows the departure countdown now uses the row that finishes first, matching Create's own evaluation

## v0.0.11-alpha-1.21.1Neo-C6

> 版本类型：数字版本（新功能，需服务端同步升级）

### 简体中文

**新增**

- 进路规划时可以输入站名搜索车站，结果按站点 UUID 加入进路，同名车站不会走错
- 新增调度操作审计日志，写入存档目录 `create_trains_scheduling/audit.log`，记录设目的地、进路、越红灯、禁用/恢复时刻表
- 调度菜单新增"复制列车 UUID"，所有玩家可用，点击直接写入剪贴板
- CI 新增测试作业：先运行时间自检（JSON 往返与 mixin 注入点），通过后才打包

**修复**

- 进路站数超过上限时在网络层直接拒绝，上限由 `maxRouteStations` 控制（默认 64）
- CC 外设 `getVersion()` 返回模组版本号，而不是模组 ID

**变更**

- `/cts override`、`/cts route`、`/cts clear` 的列车参数改为 UUID 优先、车名精确匹配；车名重名时拒绝执行并提示改用 UUID，不再做子串模糊匹配
- CC 外设 `getTrain` / `getCircuit` 同样拒绝重名车名，返回 `nil`

**迁移提示**

- 之前依赖子串匹配列车名的命令需要改为完整车名或 UUID

### English

**Added**

- Route planning now has a station name search; results are added by station UUID, so duplicate station names cannot send a train to the wrong stop
- New dispatch audit log at `create_trains_scheduling/audit.log` in the world folder, recording destination, route, red-signal override, and schedule disable/resume actions
- The dispatch menu has "Copy train UUID", available to all players; it writes straight to the clipboard
- CI gained a test job that runs the runtime self-tests (JSON round-trip and mixin injection points) before packaging

**Fixed**

- Routes longer than the limit are rejected at the network layer; the limit is set by `maxRouteStations` (default 64)
- The CC peripheral's `getVersion()` returns the mod version instead of the mod ID

**Changed**

- `/cts override`, `/cts route`, `/cts clear` accept a train UUID or an exact train name; duplicate names are refused and the user is asked to use the UUID, with no more substring matching
- CC `getTrain` / `getCircuit` likewise refuse duplicate names and return `nil`

**Migration notes**

- Commands that relied on partial train names must use the full name or the UUID

## v0.0.10a-alpha-1.21.1Neo-C6

> 版本类型：字母版本（维护/修复）

### 简体中文

**修复**

- 功能 mixin 的注入点缺失时不再静默失效：核心注入改为 `require = 1`，Create 更新导致注入点变化时会在启动阶段直接报错
- 临时诊断用的扣车日志 mixin 默认不再加载（需要 `-Dcts.debugSeparation=true` 才启用）
- 修复服务器停止 / 客户端断线后部分状态残留：统一清理服务端缓存，客户端缓存（列车状态、CRN 交路、权限）此前从未清理
- 统一两条剪贴板导入管线（列车时刻表 / 手持时刻表编辑器）的 token、TTL 与冷却逻辑，避免两处安全校验漂移

**内部**

- CRN 分隔列车逻辑集中到 `compat/crn`，三个 mixin 不再各自复制查找/记录代码
- 配置读取的兜底模板统一为 `ConfigAccess`
- 无用户可见的功能变化；建议客户端与服务端一起更新

### English

**Fixed**

- Functional mixin injection points no longer fail silently: core injections now use `require = 1`, so a Create update that changes a target fails at startup instead of disabling the feature
- The temporary separation-hold diagnostic mixin is no longer applied by default (`-Dcts.debugSeparation=true` enables it)
- Fixed leftover state after server stop / client disconnect: server caches are cleared centrally, and the client caches (train status, CRN circuit info, permissions) are now actually cleared
- Unified the token/TTL/cooldown logic of both clipboard import pipelines (train schedule and held-schedule editor) so the security checks cannot drift apart

**Internal**

- CRN separation logic consolidated in `compat/crn`; the three mixins no longer duplicate the lookup/record code
- Config fallback template unified as `ConfigAccess`
- No user-visible behaviour change; updating both client and server is recommended

## v0.0.10-alpha-1.21.1Neo-C6

> 版本类型：数字版本（新功能）

### 简体中文

**新增**

- 新增启动配置 `config/create_trains_scheduling-startup.toml`，`registerDepartureCountdown = false` 可跳过车站发车倒计时数据源的注册
- 关闭后未安装本模组的客户端也可以加入服务器，代价是倒计时及其显示链接不可用

**说明**

- 修改后需重启服务器；默认 `true` 与 0.0.9b 行为一致
- 关闭前建议移除已有的倒计时显示链接

### English

**Added**

- New startup config `config/create_trains_scheduling-startup.toml`; `registerDepartureCountdown = false` skips registering the station departure-countdown display source
- With it disabled, clients without this mod can join the server; the countdown and its display links become unavailable

**Notes**

- Restart is required after changing it; default `true` matches 0.0.9b behavior
- Remove existing countdown display links before disabling

## v0.0.9b-alpha-1.21.1Neo-C6

> 版本类型：字母版本（bug 修复）

### 简体中文

**修复**

- 修复 CRN 分隔列车在部分配置下仍会同时发车的问题：恢复 0.9 的发车记录时序

### English

**Fixed**

- Fixed separation trains still departing together in some configurations by restoring the 0.9 departure-log ordering
