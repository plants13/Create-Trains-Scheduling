# Create: Trains Scheduling

[![License: MPL-2.0](https://img.shields.io/badge/License-MPL--2.0-brightgreen.svg)](LICENSE)

一个 NeoForge 1.21.1 的 [Create](https://github.com/Creators-of-Create/Create) 附属模组，提供列车调度工具，
并集成到 [Xaero 的世界地图](https://www.curseforge.com/minecraft/mc-mods/xaeros-world-map) 与
[JourneyMap](https://www.curseforge.com/minecraft/mc-mods/journeymap) 中。

当前版本：**0.1.0a-beta-1.21.1Neo-C6**（Minecraft 1.21.1 / NeoForge / Create 6）。0.1.0-beta 的修复版本。

[English](README.md)

## 快速开始

1. 在**客户端与服务端**都安装本模组，以及 Create、Create Railways Navigator、DragonLib
   （见[环境要求](#环境要求)）。
2. 在客户端安装 Xaero 的世界地图**或** JourneyMap。
3. 打开全屏地图，悬停列车（所有车厢会高亮），左键点击并选择**设置目的地…**。

调度操作由服务端校验并检查[权限](#权限)，但有一个明确例外：**车站开门半径不做权限检查**——见
[有意例外与安全提示](#有意例外与安全提示)与 [SECURITY.md](SECURITY.md)。

## 功能

- **地图叠加层**（Xaero 的世界地图与 JourneyMap）—— 车站标记，以及按车厢高亮列车；
  叠加层跟随 Create 自带的列车地图叠加开关
- **在地图上点击列车**打开调度菜单：
  - **设置目的地** —— 在地图上选择车站；目的地按车站 UUID 下发，
    因此重名车站绝不会把列车送到错误的车站
  - **规划进路** —— 依次点击多个车站并确认；安装 Steam 'n' Rails 时中间站为*通过不停车*
    （未安装时回退为正常停靠）。`/cts route` 的多站进路行为相同
  - **允许越过前方红灯** —— 事件驱动：列车真正通过信号机后授权立即失效。该操作刻意**没有占用联锁**——
    见下方安全提示
  - **显示状态** —— 服务端权威状态（能否自动运行 / 是否有时刻表 / 是否暂停 /
    越红灯状态）以及 CRN 交路数据（线路 / 终点 / 种类）
  - **停用时刻表** —— 手动放置的时刻表只做*中断*（暂停并保留）；
    本模组创建的自动时刻表会被清除
  - **恢复时刻表** —— 继续被中断的时刻表
- **发车倒计时显示源** —— 车站方块上的显示链接数据源：目标为 CRN 高级显示器（simple/rich text 模式）时，
  列车等待期间显示红色倒计时数字，发车后显示绿色横线 10 秒
- **关门延迟发车条件** —— 自定义等待条件 `create_trains_scheduling:door_close_delay`（"Door Close Delay" / 关门延迟）：
  列车先保持车门关闭，等待设定时间后再发车。配置界面与默认值同 Create 自带的调度延迟（默认 5 秒），
  在时刻表里以列车门图标显示；建议放在条目的最后一组条件里。它只影响车站的*自动*车门开闭，玩家手动开关门与电梯不受影响。
  可在启动配置中关闭；两端必须对该设置保持一致（见[配置](#配置)）
- **列车时刻表导入/导出（GUI）** —— 在地图调度菜单里把列车当前时刻表（含运行状态）导出到剪贴板，
  或导入回去；可选择*导入并继续运行*或*导入并暂停*，覆盖现有时刻表前必定二次确认。多人游戏下剪贴板访问会经过
  [时刻表编辑器](#时刻表编辑器剪贴板工作流)所述的确认屏
- **时刻表编辑器** —— 通过剪贴板导入/导出时刻表与编辑器目录（`/cts getcrn`、
  `/cts getsch`、`/cts writesch`），并附带单文件浏览器编辑器。多人游戏下，每次服务端请求读取或写入剪贴板都需要
  玩家确认（允许 / 拒绝）——见下文
- **车站开门半径** —— 在车站 GUI 中设置半径（0-256，0 = 不限制）；离车站方块超过半径的车厢门不再自动打开（手动开关门仍可用）。
  **不做权限检查**：任何在车站方块实体 64 格内的玩家都能修改——见下方安全提示
- **分隔列车发车队列** —— 同名车站上被 CRN 分隔列车扣住的列车按先到先发顺序、以配置的间隔依次发车
- **权限系统** —— 普通玩家默认无调度权限；OP 可按功能授予权限。只读命令对任意玩家开放（有限频），
  车站开门半径不做权限门控
- **命令** —— `/cts trains`、`/cts stations`、`/cts route`、`/cts override`、`/cts clear`、`/cts perm`、
  `/cts getcrn`、`/cts getsch`、`/cts writesch`、`/cts selftest`
- **ComputerCraft 桥接**（可选）—— 在 Create 车站方块上提供只读的 `cts_station` 外设，
  把调度状态和 CRN 交路数据暴露给 Lua（车站/时刻表数据来自 Create 自带的 `Create_Station` 外设）
- **语言** —— 英文与简体中文

## 环境要求

| 组件 | 版本 |
| --- | --- |
| Minecraft | 1.21.1 |
| NeoForge | `[21.1.219,21.2)` —— 已测试 21.1.219 与 21.1.267 |
| Create | `[6.0.10,6.1)` —— 6.0.10+ |
| Create Railways Navigator（CRN） | `[0.10.0-C6,)` —— **硬依赖**；已测试 0.10.0-C6 与 0.10.1-beta。不写数字上界：CRN 旧版 `1.21.1-beta-0.10.0-C6` 以 MC 版本号开头，按 Maven 语义排在 `0.10.x` 之上，写上界会拒绝 0.10.0；使用更新的 CRN 构建前请先复测 |
| DragonLib | 3.0.28+（CRN 的依赖；已测试 3.0.28 与 3.1.0-beta.2） |
| Xaero 的世界地图（可选，客户端） | `[1.45.0,1.46)` —— 1.45.x |
| JourneyMap（可选，客户端） | `[1.21.1-6.0.9,1.21.1-6.1)` —— 6.0.x |
| Steam 'n' Rails | 可选，通过不停车的途经点需要（仅运行时检测，不在 `mods.toml` 中声明） |
| ComputerCraft / CC:Tweaked | 可选，启用 `cts_station` 外设 |
| Java | 21 |

精确范围以 [`neoforge.mods.toml`](src/main/resources/META-INF/neoforge.mods.toml) 为准。声明的范围对应实际测试过的组合；
Create、CRN 与地图模组的内部实现对版本敏感，放宽范围前请先复测。

### 版本混用（客户端与服务端版本不同）

版本混用仅在 0.0.3 及以后受支持，且可能缺失功能 —— 见 [COMPATIBILITY_ZH.md](COMPATIBILITY_ZH.md) 了解当前矩阵与升级建议。
对 0.1.0 来说尤其需要知道：

- **0.0.8+ 服务端要求客户端至少 0.0.8**（且安装了本模组）：0.0.8 往 Create 的同步注册表里新增了条目，
  更旧的客户端（或未安装模组的客户端）会在注册表同步阶段被拒绝。从 0.0.10 起服务端可以用
  `registerDepartureCountdown = false` 跳过该条目（代价是所有人的发车倒计时不可用）。
- **0.1.0 新增 `server_capabilities` 能力握手**（仅服务端 → 客户端；没有新增客户端 → 服务端的 payload）。
  服务端启用 `registerDoorCloseCondition` 时会向旧客户端发送聊天提示；0.1.0 客户端若 100 tick 内未收到能力信息，
  会提示服务端较旧或未安装本模组。**0.1.0 客户端仍可连接旧服务端**，0.1.0 服务端也接受旧客户端（受注册表同步约束）；
  剪贴板确认屏是 0.1.0+ 客户端自身的行为。
- **剪贴板确认仅 0.1.0+ 客户端提供。** 0.0.12 及更早的客户端没有允许/拒绝确认屏，服务端请求时仍会自动读写剪贴板；
  服务端侧的限制（权限、冷却、token、大小与结构校验）仍然生效。
- **`door_close_delay` 需要兼容的一端。** 该条件自 0.0.12 起提供。含该条件的时刻表无法被 0.0.11 及更早版本读取，
  也无法被 `registerDoorCloseCondition = false` 的一端读取；版本混用还可能导致显示或编辑异常。
  请两端运行同一版本并使用相同的启动配置。

## 安装

**客户端**（地图 UI 需要）：Create、Create Railways Navigator、DragonLib、NeoForge、本模组，
以及 Xaero 的世界地图或 JourneyMap 二选一。

**服务端**：Create、Create Railways Navigator、DragonLib、NeoForge、本模组。
地图模组属于客户端模组，服务端无需安装。

两端应运行**同一版本**的本模组，并使用相同的启动配置。**从 0.0.8 起客户端也必须安装本模组，且版本不能低于 0.0.8**：
0.0.8 往 Create 的同步注册表里新增了条目，更旧的客户端（或未安装模组的客户端）会在注册表同步阶段被拒绝。
0.0.7 及以前，只装服务端即可使用命令与 ComputerCraft 桥接。从 0.0.10 起服务端可以用 `registerDepartureCountdown = false`
跳过该注册表条目，让未安装模组的客户端也能进服，代价是发车倒计时不可用。

## 使用

### 地图操作流程

1. 打开全屏地图（Xaero 的世界地图或 JourneyMap）。
2. 左键点击列车（先悬停 —— 所有车厢会黄色高亮）。
3. 使用菜单：
   - **设置目的地…** → 所有车站显示黄色边框；点击一个车站把列车派往该站
   - **规划进路…** → 依次点击车站并确认；安装 Steam 'n' Rails 时中间站为通过不停车的途经点
   - **允许越过前方红灯** → 授予一次性越红灯许可（不检查占用；请谨慎使用）
   - **显示状态** → 展开服务端权威的列车状态
   - **停用 / 恢复时刻表** → 暂停并保留手动时刻表；清除自动时刻表
   - **导出时刻表** / **导入时刻表…** → 见下方剪贴板工作流

按 `Esc` 或右键关闭菜单 / 取消选站。

### 命令

| 命令 | 说明 | 权限 / 限制 |
| --- | --- | --- |
| `/cts trains` | 列出列车及调度状态 | 任意玩家（只读；同一来源对同一命令 1 秒限频） |
| `/cts stations` | 列出车站名 | 任意玩家（只读；同一来源对同一命令 1 秒限频） |
| `/cts route <train> <station1,station2,...>` | 下发一次性进路；安装 Steam 'n' Rails 时多站进路的中间站通过不停车 | `dispatch` |
| `/cts override <train> [ticks]` | 允许越过红灯（不带 ticks = 下一个信号机；带 ticks = 限时，1–72000）。没有占用联锁——见安全提示 | `override`（或在 `forceReleasePlayers` 中） |
| `/cts clear <train>` | 停用列车时刻表（手动时刻表会保留） | `schedule` |
| `/cts perm grant <player> <dispatch\|override\|schedule>` | 授予权限 | 仅 OP |
| `/cts perm revoke <player> <permission>` | 收回权限 | 仅 OP |
| `/cts perm list [player]` | 列出已授予的权限 | 仅 OP |
| `/cts getcrn` | 把时刻表编辑器目录（CRN 线路 / 种类 / 车站）复制到剪贴板 | 任意玩家（只读；1 秒限频；多人游戏会弹剪贴板确认） |
| `/cts getsch` | 把手持时刻表物品的 JSON 复制到剪贴板 | 任意玩家（只读；1 秒限频；多人游戏会弹剪贴板确认） |
| `/cts writesch` | 从剪贴板读取时刻表 JSON 并写入手持物品 | `schedule`；多人游戏会弹剪贴板确认 |
| `/cts selftest` | 开发自检（向日志输出诊断信息） | 仅 OP |

只读命令 `/cts trains`、`/cts stations`、`/cts getcrn`、`/cts getsch` 按设计**任何玩家**都可以使用，
但每个命令来源每秒限一次；`/cts selftest` **仅 OP** 可用；`/cts perm`（grant / revoke / list）整棵子树同样仅 OP。
`/cts route`、`/cts override`、`/cts clear` 仍需上表所列的对应权限。

示例（列车名或 UUID，车站用逗号分隔）：

```text
/cts trains
/cts route "东方快车" "中央,港口,机场"
/cts override "东方快车"       # 仅下一个信号机
/cts override "东方快车" 200   # 限时（200 tick = 10 秒）
/cts perm grant Steve dispatch
```

### 时刻表编辑器（剪贴板工作流）

外部时刻表编辑器通过剪贴板工作，不新增物品或 GUI：

1. `/cts getcrn` —— 把 CRN 线路 / 种类与全部车站名的 JSON 目录复制到剪贴板
   （作为 HTML 编辑器的下拉数据源）
2. `/cts getsch` —— 把手持时刻表物品复制为 JSON 到剪贴板
3. 用附带的 [`schedule-editor.html`](schedule-editor.html)（或手动）编辑 JSON，再放回剪贴板
4. `/cts writesch` —— 读取剪贴板并写入手持时刻表物品

客户端与服务端都需要 0.0.6 或更新版本，剪贴板通道才存在；版本混用的说明见
[COMPATIBILITY_ZH.md](COMPATIBILITY_ZH.md) 与[环境要求](#环境要求)。

同一份 JSON 也适用于**运行中的列车**：地图调度菜单里有**导出时刻表**与**导入时刻表…**两项。
导出内容包含当前运行步骤（`Progress`）；导入需要 `schedule` 权限，并可选择导入后立即继续运行或保持暂停。
导入会覆盖现有时刻表，但会先弹出确认。

**安全：** 剪贴板内容始终按不可信 JSON 数据处理 —— 绝不会被当作命令或代码执行。自 0.1.0 起，客户端在多人游戏中保护剪贴板：

- 多人游戏中，只要服务端请求客户端**读取**剪贴板（导入：`/cts writesch`，或地图菜单的**导入时刻表…**）或**写入**剪贴板
  （导出：`/cts getcrn`、`/cts getsch`，或**导出时刻表**），客户端就会弹出**允许 / 拒绝**确认屏。
  只有玩家允许，才会真正读写剪贴板。
- **单人游戏**（集成服务器受信任）不会弹屏；在**本模组地图菜单**里点击导入/导出后**紧接着的一次**请求也不会弹屏：
  该次点击视为对这次请求的授权（一次性，约 10 秒窗口）。
- 选择**拒绝**则什么都不发生：不会发送或写入剪贴板内容，服务端的待处理 token 过期作废。
- **0.0.12 及更早的客户端没有确认屏**，服务端请求时仍会自动读写剪贴板；下面的服务端限制仍然生效。
  两端都升级到 0.1.0+ 才能获得确认屏。导出时客户端不会对要求写入的 JSON 做语义校验，因此只在你信任的服务器上点击允许；
  游玩时不要把密码、token 等敏感内容留在剪贴板里。
- 服务端侧在写入前仍会强制校验：`schedule` 权限、每玩家 2 秒冷却、15 秒一次性 token（只有显式执行 `/cts writesch` 后
  才能回传剪贴板内容）、32,767 字符的 JSON 大小上限（受数据包上限约束）、条目/条件数量上限、NBT 深度/节点上限、
  只接受已注册的指令/条件 id，以及字符串清洗（禁止 `§` 与控制字符）。

### 权限

普通玩家默认**没有任何**调度权限。OP 始终拥有全部权限。OP 可按玩家授予以下权限
（保存在世界存档中，重启后仍然有效）：

- `dispatch` —— 设置目的地 / 下发进路
- `override` —— 允许越过红灯
- `schedule` —— 停用 / 恢复 / 清除时刻表、把剪贴板 JSON 写入手持时刻表、导入/导出运行中列车的时刻表

旧的 `forceReleasePlayers` 配置项仍然等同于 `override`。

#### 有意例外与安全提示

以下都是既定的设计决定，不是疏漏——完整安全模型见 [SECURITY.md](SECURITY.md)。

- **车站开门半径不做权限检查，也不写审计。** 车站 GUI 中的半径控件（0–256，0 = 不限制）**任何在已加载车站方块实体 64 格内的玩家**都能修改。
  服务端只校验位置在已加载区块内、距方块中心 64 格内、方块实体确实是车站，并把半径钳制在 0–256；数值持久化在车站方块实体上。
  服务器所有者应使用领地/保护类模组保护车站。
- **越红灯授权没有占用联锁。** 持有 `override` 权限（或在 `forceReleasePlayers` 中）的玩家可以把列车强行送过红灯，
  即使下一区间已被占用；`/cts override` 与地图菜单按钮都没有二次确认。这是有意的：权限是保护手段，操作者应对自己的行为负责。
  只把 `override` 授予可信的操作员。
- **只读命令对任意玩家开放**（`/cts trains`、`/cts stations`、`/cts getcrn`、`/cts getsch`），每个命令来源每秒限一次；
  `/cts selftest` 仅 OP 可用。
- **审计日志覆盖不完整。** 部分操作（网络层调度、越红灯、停用/恢复时刻表）会以 JSON 行写入
  `<world>/create_trains_scheduling/audit.log`，字段为 `time`、`actor`、`actorId`、`action`、`train`、`detail`、`ok`。
  覆盖是部分的：例如 `/cts route`、权限变更、开门半径都**不会**写入审计。不要把审计日志当作完整记录或防篡改证据。

### 配置

公共配置文件为 `config/create_trains_scheduling-common.toml`：

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `debugLogging` | `false` | 输出更多时刻表处理相关的日志 |
| `forceReleasePlayers` | `[]` | 允许强制放行红灯的玩家（名称或 UUID），无需 OP；OP 始终允许。也等同于 `override` 权限 |
| `maxRouteStations` | `64` | 单次进路的最大车站数（命令或地图调度），1–512 |

客户端配置文件 `config/create_trains_scheduling-client.toml` 中有 `clipboardAccessWarning`（默认 `true`）：
前 3 次加入多人游戏时会提示"时刻表导入/导出功能会让服务器请求访问剪贴板"。`clipboardAccessWarningsShown`（0–3）
是内部计数器，设为 3 可停止提示。自 0.1.0 起，这条聊天提示只是提醒：多人游戏中每次服务端发起的剪贴板访问仍会弹出允许/拒绝确认屏
（单人游戏与地图菜单里主动点击导入/导出除外）。

启动配置文件 `config/create_trains_scheduling-startup.toml` 中有两个选项。两者都只在启动时读取，修改后需要重启，
并且**两端必须保持一致**：

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `registerDepartureCountdown` | `true` | 注册同步的 `create:display_source` 条目（车站发车倒计时）。在服务端设为 `false` 可跳过该同步注册表条目，从而允许未安装本模组的客户端加入（车站发车倒计时及其显示链接将不可用）。该选项从 0.0.10 起可用；0.0.8 – 0.0.9b 始终会注册该条目 |
| `registerDoorCloseCondition` | `true` | 把 `create_trains_scheduling:door_close_delay` 发车条件注册进 Create 的静态 `Schedule.CONDITION_TYPES` 表。时刻表按 id 保存条件，所以两端必须一致：关闭该选项（或使用不认识该条件的一端，即 0.0.11 及更早版本）后，带 `door_close_delay` 的时刻表将无法读取。该选项从 0.0.12 起可用 |

### ComputerCraft 桥接

安装 CC:Tweaked 后，每个 Create 车站方块会暴露一个只读外设，类型为 `cts_station`
（不新增方块或物品 —— 它挂接到 Create 自己的车站方块实体上）。

这个外设只补充 **Create 没有暴露的调度专属状态**。车站名、列车是否在场、时刻表以及
`train_imminent` / `train_arrival` / `train_departure` 事件都由 Create 本身提供 ——
这些请使用 Create 的 `Create_Station` 外设。

```lua
local station = peripheral.find("cts_station")

station.getTrains()                 -- 本站轨道网络上的列车（调度状态）
station.getTrains(true)             -- 全部轨道网络
station.getTrain("车名或UUID")       -- 单车：暂停 / 完成 / 自动时刻表 / 越红灯 / 速度
station.getCircuit("车名或UUID")     -- CRN 交路：线路 / 终点 / 种类
station.getVersion()
```

车站方块尚未绑定到有效轨道（`GlobalStation` 为空，例如刚放下、目标轨道尚未加载或重建中）时，
`getTrains()` 返回空列表，不再退回全服列车；需要全服列表请显式调用 `getTrains(true)`。

该外设刻意设计为**只读**：调度仍然必须通过地图 UI / 命令，并经过权限检查（车站开门半径是上文所述的明确例外）。

## 工具

- [`schedule-editor.html`](schedule-editor.html) —— 独立的单文件时刻表 JSON 浏览器编辑器（中英双语）；
  配合 `/cts getcrn`、`/cts getsch`、`/cts writesch` 使用。不访问服务器，不会执行任何粘贴内容。
- [`COMPATIBILITY_ZH.md`](COMPATIBILITY_ZH.md) / [`COMPATIBILITY.md`](COMPATIBILITY.md) —— 客户端 × 服务端版本兼容性矩阵。
- [`CONTRIBUTING.md`](CONTRIBUTING.md) —— 如何构建、测试与贡献，以及编码约定。
- [`SECURITY.md`](SECURITY.md) —— 安全模型、漏洞报告方式与已接受风险（英文 + 简体中文）。
- [`CHANGELOG.md`](CHANGELOG.md) —— 各版本的用户可见变更（中英双语）。
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) —— 模块地图、数据流、mixin 与 payload 清单。
- [`docs/RELEASE.md`](docs/RELEASE.md) —— 发布检查清单与操作手册（维护者）。
- [`docs/TESTING.md`](docs/TESTING.md) —— 自动化覆盖范围、需要手工验证的内容与已知缺口。

## 术语说明

CRN 的 `createrailwaysnavigator:travel_section` 指令官方中文译名为**新建时刻表区段**，其英文为
**New Schedule Section**；CRN 中对应的设置界面叫**区段设置**（**Section Settings**）。
也就是说，**中文"区段"对应的英文本地化用词是 Section**。

本项目内部把同一概念称为**交路**（英文代码中叫 circuit，例如 CC 外设的 `getCircuit` 方法、
列车状态菜单里的"CRN 交路"字段）。两者指的是同一件事：本项目自己的文档使用"交路"，
而从 CRN 本地化照搬的界面标签保留官方说法（"新建时刻表区段" / "New Schedule Section"）。

## 构建

```bash
./gradlew build
```

jar 输出到 `build/libs/create_trains_scheduling-0.1.0a-beta-1.21.1Neo-C6.jar`。

验证栈：

- `./gradlew test` —— JUnit 5 单元测试，运行在 ModDevGradle 的单元测试（minecraft-junit）环境中，不启动客户端或服务端。
  当前 **41 个纯逻辑测试**：`NbtJson`（14）、`ScheduleJsonValidator`（15）、`CrnVersion`（7）、`ClientClipboardConsent`（4）、`ModDependencyRange`（1）。
- `./gradlew runData` —— 数据运行，带 `-Dcts.selftest=true -Dcts.verifyMixin=true`：验证 2 个条目（含条件链
  `create:delay → door_close_delay`）的 JSON ↔ Schedule 往返、校验器接受该样例、CRN 版本解析；日志出现
  `[CTS selftest] ... PASS`。mixin 校验会强制加载 6 个服务端可加载的目标类（`Train`、`Navigation`、`SignalBoundary`、
  `SignalEdgeGroup`、`ScheduleRuntime`、`SlidingDoorMovementBehaviour`），让注入失败以 `InjectionError` 暴露。
  需要分别查看日志时，可先跑 `./gradlew test` 与 `./gradlew runData`，再跑 `./gradlew build`。
- `./gradlew build` —— 编译、运行单元测试并打 jar。

CI（[`.github/workflows/build.yml`](.github/workflows/build.yml)）包含三个 job：

- `test` —— `./gradlew test` 加 `runData` 自检（出现 `FAIL` / `CRASHED` / `InjectionError` 即失败）；
- `compat` —— 分别用 CRN 0.10.0-C6（期望车站 FIFO 补偿处于 **enabled**）与 CRN 0.10.1-beta（期望 **disabled**；
  0.10.1 的 Modrinth 版本 ID 是 `yutkbx5l`，0.10.0 是 `rlsRwxq3`）各跑一次 `runData`；
- `build` —— 依赖 `test` 与 `compat`，构建 jar、在文件名中插入 7 位 commit 后缀（`<mod_id>-<core>+<sha><rest>.jar`）并上传制品。

**自动化不覆盖：** 客户端 GUI 与地图叠加层（Xaero / JourneyMap）、车站开门半径与关门时序的实际游戏内行为、
发车倒计时的渲染、CC Lua 调用、多人权限与剪贴板流程。这些依赖手工验证（范围见 [docs/TESTING.md](docs/TESTING.md)；
发布前用 [release smoke-test 模板](.github/ISSUE_TEMPLATE/release_smoke_test.md) 记录结果）；自动化只覆盖纯逻辑与服务端自检。

## 已知限制（beta 0.1.0）

- **既定的例外 / 已接受风险**（见 [SECURITY.md](SECURITY.md)）：
  - 车站开门半径不做权限检查、不写审计——任何在已加载车站方块实体 64 格内的玩家都能修改；请用领地/保护类模组保护车站。
  - 越红灯授权（`/cts override`、地图菜单按钮与 `grant_override` payload）没有占用联锁，也没有二次确认；
    持有 `override` 的玩家可以把列车送进被占用的区间。
  - 剪贴板确认屏只在 0.1.0+ 客户端存在；0.0.12 及更早的客户端在服务端请求时仍会自动读写剪贴板（服务端校验仍然生效）。
- **`door_close_delay` 并非在所有端都可读。** 含该条件的时刻表无法被 0.0.11 及更早版本、或 `registerDoorCloseCondition = false`
  的一端读取；版本混用还可能导致显示或编辑异常。请两端运行同一版本并使用相同的启动配置。
- **自动化验证有限。** 单元测试覆盖纯逻辑；`runData` 覆盖 JSON 往返、校验器接受样例、CRN 版本解析与 6 个服务端可加载的 mixin 目标；
  游戏内行为仍依赖手工验收（见 [docs/TESTING.md](docs/TESTING.md)）。
- 当某列车轨道网络上存在重名车站时，单目的地会回退为精确导航（Create/CRN 的时刻表显示不会展示该趟行程），
  而多站进路会拒绝下发，直到受影响的车站改名。
- 通过不停车（途经点）需要 Steam 'n' Rails；没有它时中间站为正常停靠（`/cts route` 与地图"规划进路"均如此）。
- Beta 软件：请备份存档。

## 常见问题

- **地图上没有调度菜单或车站标记** —— 请在客户端安装 Xaero 的世界地图或 JourneyMap，
  并确认 Create 自带的列车地图叠加层已开启（本模组跟随 Create 的开关）。
- **菜单能打开但操作被拒绝** —— 普通玩家默认没有权限；需要 OP 执行
  `/cts perm grant <玩家> dispatch`（和/或 `override`、`schedule`）。
- **`/cts getcrn`、`/cts getsch` 或 `/cts writesch` 没反应 / 提示缺少客户端通道** ——
  客户端需要 0.0.6+ 并安装本模组；见 [COMPATIBILITY_ZH.md](COMPATIBILITY_ZH.md)。
- **剪贴板确认屏被拒绝，或允许后没有反应** —— 拒绝后剪贴板保持原样、不会发送任何内容；服务端的待处理 token 约 15 秒后过期，
  重新执行命令并点击允许即可。多人游戏中 `/cts writesch` 请求*读取*剪贴板，`/cts getcrn` 与 `/cts getsch` 请求*写入*剪贴板。
  从本模组地图菜单发起的导入/导出会跳过那一次请求的确认屏；0.0.12 及更早的客户端不会弹屏。
- **聊天栏出现「关门延迟」相关提示** —— 两端设置或版本不一致时会出现以下提示：
  - *"「关门延迟」条件配置不一致：客户端 …，服务端 …"* —— 客户端与服务端的 `registerDoorCloseCondition`
    不一致。请在两端 `create_trains_scheduling-startup.toml` 中设为相同值并重启。
  - *"检测到你的客户端早于 0.1.0（未提供能力握手）…"* —— 客户端是 0.0.12 或更早版本；它没有剪贴板确认屏，
    且 0.0.11 或更早的客户端读不了含 `door_close_delay` 的时刻表。请把客户端升级到与服务端相同的版本（0.1.0a-beta）。
  - *"未收到服务端能力信息：服务端可能未安装本模组，或是 0.0.12 及更早的版本…"* —— 服务端早于 0.1.0 或未安装本模组。
    含 `door_close_delay` 的时刻表可能无法正确显示；请把两端都升级到 0.1.0a-beta。

  无论哪种情况，请让两端保持同一版本、相同的 `registerDoorCloseCondition`（以及 `registerDepartureCountdown`）设置；
  否则含 `door_close_delay` 的时刻表可能无法读取。
- **越红灯后列车被送进了被占用的区间** —— 越红灯授权刻意没有占用联锁，也没有二次确认。只把 `override` 授予可信的操作员，
  并谨慎使用；见 [SECURITY.md](SECURITY.md)。
- **列车被送到错误车站 / 进路被拒绝** —— 同一轨道网络上的重名车站存在歧义；
  请给其中一个车站改名，或使用多站进路。
- **中间站会停车** —— 通过不停车需要 Steam 'n' Rails。
- **只读命令提示冷却中** —— `/cts trains`、`/cts stations`、`/cts getcrn`、`/cts getsch` 每个命令来源每秒限一次；
  稍等片刻再试。
- **车站的开门半径被意外修改** —— 开门半径不做权限检查；任何在车站方块实体 64 格内的玩家都能修改。请使用领地/保护类模组。

## 致谢

- [Create](https://github.com/Creators-of-Create/Create) —— 列车、时刻表与铁路系统
- [Create Railways Navigator](https://github.com/MrJulsen/Create-Railways-Navigator) ——
  线路/种类数据与交路信息（硬依赖）
- [DragonLib](https://github.com/MrJulsen/DragonLib) —— CRN 的依赖
- [Steam 'n' Rails](https://github.com/Layers-of-Railways/Railway) —— 通过不停车（途经点）
- [Xaero 的世界地图](https://www.curseforge.com/minecraft/mc-mods/xaeros-world-map) 与
  [JourneyMap](https://www.curseforge.com/minecraft/mc-mods/journeymap) —— 地图集成
- [CC:Tweaked](https://github.com/cc-tweaked/CC-Tweaked) —— ComputerCraft 桥接

## 报告问题

请使用 [`.github/ISSUE_TEMPLATE`](.github/ISSUE_TEMPLATE) 中的 issue 表单（bug 报告或功能请求），并提供：

- 本模组版本，以及 Minecraft / NeoForge / Create / Create Railways Navigator / DragonLib 版本
- 客户端与服务端的模组版本（如果不同）
- 单人还是多人，以及安装的地图模组
- 其他已安装的模组，以及仅保留必需依赖时问题是否仍然出现
- 复现步骤与预期结果
- `logs/latest.log` 以及 `crash-reports/` 中的崩溃报告

**安全漏洞：** 请**不要**开公开 issue —— 按 [SECURITY.md](SECURITY.md) 的说明私密报告（GitHub Security Advisory 或直接联系维护者）。
该文件中列出的已接受风险（开门半径不做权限门控、越红灯无占用联锁）是有意为之，不属于漏洞。

## 许可证

本项目使用 **Mozilla Public License 2.0** 许可证 —— 见 [LICENSE](LICENSE)。

第三方组件及其许可证见 [NOTICE](NOTICE)。

### 关于 jar 分发

MPL-2.0 已允许任何人分发本项目的源码或编译产物，包括打包进整合包、镜像站转载，无需另行申请；
但请保留本仓库链接（即源码获取方式）以及 [NOTICE](NOTICE) 中的第三方声明。

`LICENSE` 与 `NOTICE` 也随 jar 一起放在 `META-INF/` 目录中发布。
