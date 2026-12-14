# HANDOFF — 开发交接约定

本文件记录长期有效的协作/工程约定，不放进 README。修改项目行为时先看这里。
本机相关的实例路径、日志位置与本机配置见 `HANDOFF.local.md`（已 gitignore，不进仓库）。

公开的维护者文档（同知识已整理入库，优先阅读）：`CONTRIBUTING.md`、`docs/ARCHITECTURE.md`、
`docs/RELEASE.md`、`docs/TESTING.md`、`SECURITY.md`、`CHANGELOG.md`。

## 当前状态（2026-12-14）

- 最新发布：**0.1.0-beta**（首个 Beta / GitHub 预发布，tag `v0.1.0-beta-1.21.1Neo-C6`，PR #8 合并）；
  main 与 tag 两条 CI 均通过
- 上一版：0.0.12（tag `v0.0.12-alpha-1.21.1Neo-C6`，当时 `main` = `59a8b46`）
- 0.1.0-beta 内容（成熟度审查后的整改，见 `CHANGELOG.md`）：
  - 修复：精确调度失败先清时刻表（P1-2）、`/cts route` 多站途经点与地图不一致、一次性路线追踪重启丢失、
    CC `getTrains()` 未成形时退回全服（迁移：需要全服请用 `getTrains(true)`）、无权限玩家可探测列车 UUID
  - 安全/行为：剪贴板每次读写弹允许/拒绝确认（P1-1）、进服能力握手与配置不一致提示（P1-3）、
    只读命令限频、`/cts selftest` 仅 OP
  - 工程：JUnit 单测、CI 三作业（test / compat / build）、CRN 0.10.0/0.10.1 双版本矩阵、
    扩展 `runData` 自检与 `verifyMixin`、依赖范围收紧、公开文档与 issue/PR 模板
  - 明确**不修、只写进文档**（用户 2026-12-14 决定）：P0-1 车站开门半径不做权限检查；P1-6 越红灯无占用联锁
  - changelog 按用户要求**不含**「工程」小节（工程内容只在本文件/PR/`docs/`）
- 分支：1.21.1 侧的历史分支全部已并入 main，无未合并提交；`1.20.1Forge-C0.5` 是未完成的平行分叉（不合并 main）
- 真机待验证：`door_close_delay` 的图标渲染、关门时序（含 40 tick 发车宽限）、条件链倒计时显示；
  剪贴板确认屏、能力握手提示、限频/权限调整的实际游戏内表现（自动化只覆盖纯逻辑与服务端自检，见 `docs/TESTING.md`）
- 已知无害告警：JourneyMap 插件的 `@Deprecated` 注解导致启动时 1 条 WARN

## 版本规则

- **仅 bug 修复**：字母后缀递增（0.0.8a → 0.0.8b → …）
- **有新功能**：数字版本 +1，字母后缀重置（0.0.8a 之后的下个功能版是 0.0.9，不带字母）
- 首个 Beta 起使用 `-beta` 标记（`0.1.0-beta-1.21.1Neo-C6`）；正式版去掉预发布标记
- 旧的"字母=纯客户端改动、数字=需服务端升级"规则已废弃；release 说明里仍需注明是否建议两端一起升级
- 版本后缀固定为 `-<MC版本>Neo-<Create大版本>`，当前为 `-1.21.1Neo-C6`

## 部署约定

- **默认不自动部署到实机/服务器**。构建完成只报告产物路径
- 只有明确要求时才复制进实机实例（本机目标路径见 `HANDOFF.local.md`）
- 服务器与客户端尽量使用同一版本；仅客户端改动时服务端可以保持旧版

## 发布流程

详细清单见 `docs/RELEASE.md`。要点：

1. `./gradlew test`、`./gradlew runData`（selftest PASS）、`./gradlew build` 全部通过
2. 更新 `gradle.properties` 的 `mod_version`、README 的 Current version / jar 路径、COMPATIBILITY 矩阵与说明
3. 双语 changelog 写入 `CHANGELOG.md`（简体中文 + English 两段都要有）
4. 分支 + PR → 等 CI 三个作业（test / compat / build）全绿 → 合并
5. 打 tag `v<version>`；`gh release create <tag> --prerelease` 附 `build/libs/create_trains_scheduling-<version>.jar`
6. 等 main 与 tag 的 CI 都通过后再确认完成

## 依赖与内容约束

- **不新增物品/方块**：保证服务器/客户端任意组合都能宽松兼容
  - CC 桥通过 capability 挂到 Create 既有车站方块实体
  - 进路/状态/一次性路线追踪等数据用 `SavedData` 或网络包，不占用注册表
- 网络包全部注册为 **optional**，发送前用 `NetworkRegistry.hasChannel` / `ChannelCheck` 检查；
  新增 S→C payload 时不要改变已有 payload 的编解码（旧客户端会解不动）
- 软依赖用 `ModList.isLoaded(...)` 运行时检测；**不在 `mods.toml` 声明会触发版本检查的可选依赖**
  （曾有 SnR `[1,)` 版本误报的教训）
- CRN 是硬依赖；Xaero / JourneyMap / CC:Tweaked / SnR 都是软依赖
- 依赖范围只声明**实际测试过**的区间，并收紧到下一个 minor（NeoForge `[21.1.219,21.2)`、Create `[6.0.10,6.1)`、
  Xaero `[1.45.0,1.46)`、JourneyMap `[6.0.9,6.1)`）；CRN 因 0.10.1 换过版本号方案（旧写法以 MC 版本开头，
  Maven 语义下大于任何 0.10.x/0.11）**无法写数字上界**，保持 `[0.10.0-C6,)`，行为门控交给 `CrnVersion`。
  改范围请同步 `neoforge.mods.toml`、CI 的 `compat` 矩阵与 `COMPATIBILITY*.md`

## 代码约定

- `import de.mrjulsen.crn.*` 只允许出现在 `compat/crn`，以及直接以 CRN 类为注入目标的 mixin；CC 相关只在 `compat/cc` 引用 CC API
- Xaero 用字符串 mixin target + `@Shadow`，不编译期依赖 Xaero 类；JourneyMap 用官方 API
- 承载功能的 mixin 一律 `require = 1`（宁可启动报错也不要静默失效）；Xaero 这类纯软集成才用 `require = 0` + 闩锁降级
- 临时诊断 mixin 已删除（原 `-Dcts.debugSeparation=true` / `TrainSeparationHoldDebugMixin`）；需要排查时另开分支
- 日志统一前缀 `[CTS]`；大型日志/崩溃报告分析交给子代理，避免上下文膨胀
- 所有玩家可见文本走 `lang/en_us.json` + `lang/zh_cn.json`，键值保持同步
- 测试分层：
  - **纯逻辑**（不依赖游戏状态）→ `src/test/java` 的 JUnit 5 测试，`./gradlew test`
    （ModDevGradle `unitTest { enable(); testedMod = mods.getByName(...) }` 会把本 mod 与依赖加载进测试 JVM）
  - **依赖 Create 登记表/数据生成环境** → `ScheduleSelfTest`（`runData` 里跑，日志 `[CTS selftest] ... PASS/FAIL`）
  - **mixin 注入点** → `-Dcts.verifyMixin=true` 强制加载 6 个服务端可验证目标类（客户端 `StationScreen` 与 Xaero `GuiMap` 不在其中）
- 安全边界：服务端权威；权限见 `PermissionManager`；剪贴板回传受客户端确认屏约束（`ClientClipboardConsent`）；
  审计日志 `AuditLog` 覆盖不完整（`/cts route`、权限变更、开门半径不入审计）——不要对外宣称"全量审计"

## 许可

- 项目 MPL-2.0；第三方组件登记在 `NOTICE`（DragonLib 为 GPLv3，仅运行时依赖、不打包）
- 不打包、不复制 LGPL/闭源组件代码
- SnR 仅通过公开指令 id 做运行时互操作；CC 只用公开 API

## 关键文件

| 文件 | 用途 |
| --- | --- |
| `README.md` / `README_ZH.md` | 对外功能、安装、配置与已知限制 |
| `CHANGELOG.md` | 入库的双语变更日志（发布事实来源） |
| `CONTRIBUTING.md` | 贡献指南、构建与验证、编码约定 |
| `SECURITY.md` | 安全模型、已接受风险与非目标、私密报告方式 |
| `docs/ARCHITECTURE.md` | 架构、数据流、mixin 清单、payload 表、持久化 |
| `docs/TESTING.md` | 自动化验证范围与手工冒烟清单、已知覆盖缺口 |
| `docs/RELEASE.md` | 发布手册 |
| `TODO.md` | 公开的后续计划/待办 |
| `docs/PORTING.md` | 1.20.1 / 旧版 CRN/SnR 移植计划 |
| `NOTICE` | 第三方组件许可声明 |
| `HANDOFF.local.md` | 本机实例路径、日志、本机配置（gitignore） |

## 测试环境（版本基线）

### 1.21.1 / NeoForge / Create 6（实机）

- NeoForge 21.1.267（2026-11-21 从 21.1.248 升级）；启动 JVM 为 Java 24
- Create 6.0.10、CRN 0.10.1-beta、DragonLib 3.1.0-beta.2、SnR（`railways` 0.3.0-beta.2）
- Xaero 小地图 26.4.2 / 世界地图 1.45.0、JourneyMap 6.0.9、CC:T 1.120.2
- 实例路径与日志见 `HANDOFF.local.md`

### 构建/dev 依赖（gradle.properties）

- `neo_version=21.1.219`（`neo_version_range=[21.1.219,21.2)`；实机 21.1.267 在范围内）
- `crn_version=rlsRwxq3`（CRN 0.10.0-C6）；CI `compat` 作业另跑 `-Pcrn_version=yutkbx5l`（CRN 0.10.1-beta）
- `dragonlib_version=1.21.1-beta-3.0.28`

### 1.20.1 / Forge / Create 0.5（分支 `1.20.1Forge-C0.5`）

- Forge 1.20.1-47.4.6；Create 1.20.1-0.5.1.j；CRN 0.8.4（**无 RailwayBackendApi**）；SnR 1.6.7（有 waypoint 指令）
- 该整合包**没有** Xaero / JourneyMap / CC:T；地图与 CC 功能需临时加装才能测
- 实例路径与日志见 `HANDOFF.local.md`

### 通用

- 构建产物：`build\libs\create_trains_scheduling-<version>.jar`
- 默认不自动部署，明确要求才复制进实例

---

# 移植交接：1.20.1 / Forge / Create 0.5（分支 `1.20.1Forge-C0.5`）

> 主线开发在 `main`（1.21.1）；移植工作开新会话直接 `git checkout 1.20.1Forge-C0.5`。

## 分支用途

- 永久平行分叉，**不合并 main**（PR #1 已关闭，仅用于消掉 GitHub 的 Compare 提示）
- 目标：MC 1.20.1 + Forge + Create 0.5.1 的铁路服务器测试实例
- 本分支**已砍掉 CRN 交路显示**，因此**不需要 CRN / DragonLib 依赖**

## 实测环境（测试实例真实版本）

| 组件 | 版本 |
| --- | --- |
| Forge | 1.20.1-47.4.6 |
| Create | 1.20.1-0.5.1.j（Modrinth 版本 id `6R069CcK`） |
| SnR | 1.6.7+forge-mc1.20.1（含 `WaypointDestinationInstruction`） |
| CRN | 0.8.4（**无 `RailwayBackendApi`**，故砍交路显示） |
| Xaero / JourneyMap | **未安装**（地图 UI 需临时加装才能测） |
| CC:Tweaked | **未安装** |

## 构建方式（已验证）

- ForgeGradle `6.0.54` + Gradle 8.14.2 + Java 17 toolchain + official mappings
- 依赖：`net.minecraftforge:forge:1.20.1-47.4.6`、`fg.deobf("maven.modrinth:create:6R069CcK")`
- Flywheel 0.6.11-13 / Registrate 由 Create jar 的 jarjar 提供，无需单独声明
- MixinGradle `0.7.+`（`settings.gradle` 需 spongepowered maven 仓库），mixin 0.8.5 processor
- 构建：`.\gradlew.bat build`；开发服务器：`.\gradlew.bat runServer`（`run/eula.txt` 已就绪）

## 关键坑（务必保留）

1. **Create 0.5.1 发布 jar 带 SRG refmap**，官方映射 dev 运行时必须加：
   ```groovy
   property 'mixin.env.remapRefMap', 'true'
   property 'mixin.env.refMapRemappingFile', "${projectDir}/build/createSrgToMcp/output.srg"
   ```
   否则 Create 自己的 mixin 崩（InvalidAccessorException `f_143509_`）
2. **1.20.1 没有 `SavedData.Factory`**：用
   `server.overworld().getDataStorage().computeIfAbsent(PermissionSavedData::load, PermissionSavedData::create, NAME)`
3. **`Pair` 在 `com.simibubi.create.foundation.utility`**（1.21 是 `net.createmod.catnip.data`）
4. **Create 0.5 时刻表 API**：`Schedule`/`ScheduleEntry` 只有无参构造（字段公开）；
   `ScheduleInstruction.fromTag(CompoundTag)` / `setData(CompoundTag)` 不带 registries
5. **Forge 事件类名**：`TickEvent.ServerTickEvent`（不是 `TickEvent.ServerTick`）；`PlayerEvent.PlayerLoggedInEvent`
6. `ResourceLocation(String,String)` 在 1.20.1 有 deprecation 警告但可用
7. dev 日志出现 `refmap could not be read` 警告可忽略（我们的 mixin 全部 remap=false，目标 Create 类）

## 进度

- ✅ P1 骨架（commit `9d1fc20`）：Forge 构建、mods.toml、空壳可启动
- ✅ P2 服务端核心（commit `2f51ba4`）：SignalOverrideManager + 4 个 mixin、
  DispatchService/RouteBuilder（单站/多站、重名回退、手动时刻表打断）、权限 SavedData + `/cts` 命令、
  SnR 检测；dev server 启动通过：`[CTS] server started (1.20.1 Forge / Create 0.5.1); railways=true`
- ⏳ P2 待验证：真机上跑 `/cts route`、越红灯、时刻表打断；mixin 是否实际生效
  （`defaultRequire=0`，必要时临时改 1 验证）
- ⏳ P3 网络层：Forge `SimpleChannel` + `IMessage` 重写全部 payload；
  1.20.1 没有 payload 协商，需用 `channel.isRemotePresent(connection)` 判断对方是否装了本 mod，
  发送前检查，保证"客户端未装也能进服"
- ⏳ P4 客户端地图：Xaero 1.36 的 `GuiMap` mixin（`cameraX/cameraZ/scale` 字段待核实，目标整合包未装地图 mod）；
  JourneyMap 5.9.18 是 **API v1**（`journeymap.client.api.*`），需要独立实现
- ⏳ P5 CC 桥：1.20.1 的 CC:T（1.105/1.109）用旧 `IPeripheralProvider` / `ComputerCraftAPI.registerPeripheralProvider`，
  与 1.21 的 `PeripheralCapability` 不同；目标整合包未装 CC
- ⏳ 命令行/权限细节：本分支暂无 `selftest`，权限同步依赖 P3 网络

## 移植时的约定（与本仓库 HANDOFF 通用）

- 默认**不自动部署**到任何实例；只构建并报告产物路径
- 版本命名沿用 main 的现行规则（见上）；release 说明注明是否建议两端一起升级
- 不新增物品/方块；网络包 optional/可缺省；软依赖用 `ModList.isLoaded` 运行时检测
- 玩家可见文本走 `lang/en_us.json` + `zh_cn.json`，键值同步
- 大日志/崩溃分析交子代理

- 移植分支同步：CC 桥去重方案（cts_station 只保留 getTrains/getTrain/getCircuit/getVersion；站名/停靠/时刻表/到站事件交给 Create 的 Create_Station）

## Changelog 写法（2026-11-01 定稿）

- 只写"改了什么"：Removed / Added / Changed / Fixed 等分节
- **不写**现状描述（"现在支持…/保留了什么…"）、不写文档/仓库/内部工程改动、不写备注
- 中英双语对照，结构一致；写入仓库根目录的 `CHANGELOG.md`
- 破坏性 API 变更可保留"迁移提示"（旧 → 新 对应关系）
- 模板：
  ```
  ### 简体中文
  **改动**
  - ...
  **迁移提示**（可选）
  ### English
  **Changes**
  - ...
  **Migration notes** (optional)
  ```

- **不移植项**：`F7 车站开门半径`（长列车超出站台的车门不自动打开）只做 1.21.1；
  1.20.1 / Create 0.5 不做——Create 0.5 的动态结构碰撞判定效率低下，多数玩家会关闭自动开门，收益低。
