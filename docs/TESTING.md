# 测试与验证（Testing）

本文说明哪些内容由自动化验证、哪些只能手工验证，并记录已知的覆盖缺口；每次发布的手工验收使用 [release smoke-test issue 模板](../.github/ISSUE_TEMPLATE/release_smoke_test.md) 逐项记录。
相关：[CONTRIBUTING.md](../CONTRIBUTING.md)（构建与编码约定）、[docs/RELEASE.md](RELEASE.md)（发布流程）、[docs/ARCHITECTURE.md](ARCHITECTURE.md)（模块与 mixin 清单）。

## 1. 自动化验证（CI 与本地命令）

| 验证 | 命令 | 覆盖内容 | 判定 |
| --- | --- | --- | --- |
| 数据运行 + 自检 | `./gradlew runData --console=plain 2>&1 \| tee selftest.log` | `-Dcts.selftest=true`：`ScheduleSelfTest`（2 条目、循环时刻表、条件链 `ScheduledDelay → DoorCloseDelayCondition` 的 JSON ↔ Schedule 往返 + 校验器接受样例）+ `CrnVersion` 解析自检（6 个样例含新旧写法与 0.10.1 阈值）；`-Dcts.verifyMixin=true`：强制加载 `Train`、`Navigation`、`SignalBoundary`、`SignalEdgeGroup`、`ScheduleRuntime`、`SlidingDoorMovementBehaviour`，触发其上的 mixin 应用 | 日志至少一行 `[CTS selftest] ... PASS`；无 `[CTS selftest] ... FAIL` / `CRASHED`；无 `InjectionError` / `Mixin apply failed` |
| 单元测试 | `./gradlew test` | `src/test/java` 下的 JUnit 5 测试（ModDevGradle 的 `neoForge.unitTest` 环境，不启动客户端/服务器），当前 **5 个测试类、41 个用例**，针对纯逻辑：`NbtJsonTest`（14；带类型标记的 NBT ↔ JSON 无损往返与非法输入拒绝）、`ScheduleJsonValidatorTest`（15；结构/数量/字符串/已注册 id 等规则）、`CrnVersionTest`（7；版本号解析/阈值）、`ClientClipboardConsentTest`（4；一次性授权窗口）、`ModDependencyRangeTest`（1；JourneyMap 依赖范围接受带 MC 前缀的实际版本） | 全部通过；`build` 任务也会运行 `test` |
| 构建 | `./gradlew build` | 编译、处理资源（展开 `neoforge.mods.toml` 的 `${mod_version}` 等）、运行 `test`、打 jar | 成功；产物在 `build/libs/` |
| CRN 版本门矩阵 | `./gradlew runData -Pcrn_version=rlsRwxq3 --console=plain`；`./gradlew runData -Pcrn_version=yutkbx5l --console=plain` | 分别在 CRN 0.10.0-C6 与 0.10.1-beta 下执行 `runData`：自检 PASS、无注入错误，且日志出现 `[CTS] CRN version '...': station FIFO workaround enabled`（0.10.0）或 `disabled`（0.10.1） | PASS + 对应门控日志行；`compat` job 逐项断言 |
| CI | [.github/workflows/build.yml](../.github/workflows/build.yml) | **`test`** job：`./gradlew test`（单元测试）→ `runData` 自检（按上表判定）→ 上传 `selftest.log`（保留 14 天）；**`compat`** job（矩阵 `rlsRwxq3`→期望 `enabled`、`yutkbx5l`→期望 `disabled`）：`runData -Pcrn_version=...` + 自检判定 + 断言 CRN 门控日志 → 上传 `compat.log`（保留 14 天）；**`build`** job（`needs: [test, compat]`）：`./gradlew build`，把 7 位 commit 插到版本核心号之后重命名 jar（例：`create_trains_scheduling-0.0.10a+6328c2f-alpha-1.21.1Neo-C6.jar`），上传 `jar-<sha>` 制品（保留 30 天，排除 sources/javadoc） | 三个 job 均绿 |

补充说明：

- `runData` 的自检**不是**完整游戏测试：`ScheduleSelfTest` 用 2 个条目、循环时刻表与一条 `ScheduledDelay → DoorCloseDelayCondition` 条件链验证 JSON/NBT 编解码往返，
  并验证 `ScheduleJsonValidator` 接受该样例；它不覆盖所有条件/指令类型，也不覆盖校验器拒绝非法输入的路径（后者由 `ScheduleJsonValidatorTest` 覆盖到纯校验层）；
  `CrnVersion.selfTest` 只验证字符串解析与阈值判定，不验证实际注入或 FIFO 时序。
- `-Dcts.verifyMixin=true` 只强制加载 6 个服务端可加载的 Create 类（`Train`、`Navigation`、`SignalBoundary`、`SignalEdgeGroup`、`ScheduleRuntime`、`SlidingDoorMovementBehaviour`）。
  它**不会**触发客户端专用的 `StationScreen` / 访问器与 Xaero `GuiMap`；CRN 的 `TrainSeparationCondition` 只在补偿启用（CRN < 0.10.1）时被加载，CRN 0.10.1 下补偿禁用、不加载。
  这些未覆盖目标的注入正确性只能靠运行期首次加载时的 `require = 1`（`InjectionError`）与手工验证发现。
- CRN 的两个 FIFO 补偿 mixin 只在 CRN < 0.10.1（或版本号无法解析）时应用。CI 的 `compat` job 会在 CRN 0.10.0-C6 与 0.10.1-beta 下各跑一次 `runData`，
  并断言版本门日志（0.10.0 → `enabled`，0.10.1 → `disabled`）与自检 PASS；这验证了"门控与注入在两种 CRN 下都能走通"，但**不验证**多车同站时的实际 FIFO 发车行为/时序
  （那需要运行中的世界与多辆列车，仍属手工验证）。
  依赖版本由 `gradle.properties` 的 `crn_version`（Modrinth 版本 ID）决定，可用 `-Pcrn_version=...` 覆盖（例如 `rlsRwxq3` = 0.10.0-C6、`yutkbx5l` = 0.10.1-beta）。
- 单元测试与游戏类（NBT、Create 条件类型等）有编译期依赖，但不需要启动客户端/服务端；不要在其中做世界/网络/注册表操作。
- 声明范围（`neoforge.mods.toml`）：NeoForge `[21.1.219,21.2)`（已测试 21.1.219 与 21.1.267）、Create `[6.0.10,6.1)`、Xaero 世界地图 `[1.45.0,1.46)`、JourneyMap `[1.21.1-6.0.9,1.21.1-6.1)`。
  CRN 为 `[0.10.0-C6,)`，**不写数字上界**：旧版 `1.21.1-beta-0.10.0-C6` 以 MC 版本号开头，Maven 语义下比任何 `0.10.x` / `0.11` 都大，写 `[0.10.0-C6,0.11)` 会直接拒绝 0.10.0。
  已测试 CRN 0.10.0-C6 与 0.10.1-beta、DragonLib 3.0.28 与 3.1.0-beta.2；超出范围请先复测。行为门控由 `CrnVersion` 负责。

## 2. 只能手工验证的内容

以下内容没有自动化覆盖（或只有极小部分被自检触及），发布前必须在游戏内验证：

| 领域 | 需要手工确认的内容 |
| --- | --- |
| 关门条件 / 门控 | `door_close_delay` 条件的关门 → 等待 → 发车时序；条件图标（列车门物品）与摘要/等待文案；条件完成后约 40 tick 宽限内车门不重新弹开；`registerDoorCloseCondition=false` 时条件不注册、带该条件的时刻表读不出来；旧版本/两端不一致时的提示 |
| 发车倒计时显示源 | CRN 高级显示器（`simple_text` / `rich_text`）上的红色秒数递减、最后 1 秒切绿色 `━━━`、发车后绿线约 10 秒；条件链（如"等待 10s → 关门 3s"）交界处不闪绿；物品/流体/玩家/红石等不可预测条件不显示数字；非 CRN 高级显示器目标为空；`registerDepartureCountdown=false` 的行为与无模组客户端进服 |
| Xaero 世界地图叠加层 | 车站标记与列车逐车厢高亮、点击列车打开菜单、选站/进路规划/搜索框输入与撤销、确认下发、ESC 关闭菜单不关地图、跟随 Create train map overlay 开关；未安装 Xaero 时无 `NoClassDefFoundError` |
| JourneyMap 叠加层 | 全屏 JourneyMap 上的车站/列车叠加、点击与 ESC、与 Xaero 相同的菜单操作；未安装 JourneyMap 时正常加载 |
| 地图菜单与状态 | 权限灰显、状态面板（服务端权威）刷新、override 显示、CRN 交路字段、导出/导入入口、复制 UUID |
| 调度与清理 | 唯一站名 → 原生一次性时刻表；重名/`*` 单站 → 精确导航（EXACT）及失败回滚；多站进路与途经不停车（装/不装 SnR）；自动/手动时刻表的停用、恢复、清除差异；一次性路线完成后清空；**重启服务器后**已完成的一次性路线仍会被清理（`OneOffScheduleData`） |
| 越红灯授权 | 下一信号授权：实际通过信号后失效；限时授权：到期失效；地图按钮与 `/cts override` 两种入口；无占用联锁时的行为符合文档（有意为之）；权限/`forceReleasePlayers` 判定 |
| 权限（多人） | 非 OP 默认无权限且被服务端拒绝；`/cts perm grant/revoke/list`（含离线玩家名解析）与在线玩家菜单即时更新；旧 `forceReleasePlayers` 等价 `override`；`/cts selftest` 非 OP 不可用；只读命令限频提示 |
| 剪贴板确认 | 多人游戏中 `/cts writesch`（读）、`/cts getcrn` / `/cts getsch`（写）弹 Allow/Deny；点 Deny 后无内容发送/写入且服务端 token 过期；Allow 后成功；单人游戏不弹屏；地图菜单导出/导入点击后不弹屏（一次性约 10 秒授权）；等超过 10 秒再触发的边界；≤0.0.12 旧客户端不弹屏；0.1.0 客户端 + 旧服务端的"服务端可能较旧"提示；旧客户端登录 0.1.0 服务端的提示 |
| 时刻表编辑与校验 | `schedule-editor.html` 目录/时刻表导入导出闭环；`door_close_delay` 的下拉项、中文/英文名称及友好的 Value / TimeUnit 编辑；超长 JSON、未知指令/条件 id、超条目/条件数、`§`/控制字符、非法 NBT 结构被拒绝；2 秒冷却与 15 秒 token 过期提示；导出后剪贴板内容与导入一致；列车导出/导入（继续运行 / 暂停）与 `Progress` 处理 |
| 车站开门半径 | 车站 GUI 控件显示与 `∞`（0）；设置后重新打开 GUI、重进游戏仍保留；0–256 钳制；超半径自动门不打开、手动开关门与电梯不受影响；64 格外/未加载区块/非车站方块的请求被忽略；100 ms 节流（无权限提示，符合设计） |
| ComputerCraft 外设 | 安装 CC:T 后 `peripheral.find("cts_station")`：`getTrains()`（本站轨道网络；车站未成形时为空）、`getTrains(true)`、`getTrain`（车名/UUID/重名返回 nil）、`getCircuit`、`getVersion` 及字段 |
| 审计日志 | 各已覆盖动作写入 `<world>/create_trains_scheduling/audit.log`、JSON 可解析、`ok`/`detail` 正确；未覆盖动作（`/cts route`、权限变更、开门半径、导入导出等）确实**不**写入（当前已知缺口，不是回归） |
| 能力握手 | 两端启动配置不一致时聊天栏提示；`server_capabilities` 正常到达；旧服务端/未装模组服务端下的超时提示 |
| CRN 版本门 | 日志 `[CTS] CRN version '...': station FIFO workaround enabled\|disabled` 与 CRN 版本一致；CRN 0.10.0 下多车同站按 FIFO 发车；CRN ≥ 0.10.1 下补偿停用（不额外多等）；无法解析版本时保留补偿 |
| 兼容性矩阵 | [COMPATIBILITY_ZH.md](../COMPATIBILITY_ZH.md) 中声明的每个相邻组合（同版本、旧客户端 + 新服务端、新客户端 + 旧服务端）加入游戏并抽查功能可用性 |

## 3. 当前已知缺口（如实记录）

- **没有自动化 GameTest / 集成测试**：未编写运行中世界的 GameTest（`runGameTestServer` 尚未用于本模组的功能测试）；没有自动化的客户端/服务端联调测试。
- **JourneyMap 没有任何自动化覆盖**；Xaero 叠加层、地图菜单、车站 GUI 注入、剪贴板确认屏（`ConfirmScreen`）也没有自动化 UI 测试。
- **CRN 分离补偿**（两个 mixin 与 `StationDepartureQueue`）的实际行为没有自动化覆盖：CI 的 `compat` job 只验证两种 CRN 版本下 `runData` 自检通过且门控日志（`enabled` / `disabled`）正确，
  不模拟多车同站发车；实际 FIFO 时序、与 CRN ≥ 0.10.1 的切换、SnR 宽限清理只能手工验证。
- **CC 外设**没有自动化测试；只做过手工 Lua 调用验证。
- **`runData` 的自检范围有限**：`ScheduleSelfTest` 覆盖 2 条目 / 循环 / `ScheduledDelay → DoorCloseDelayCondition` 条件链的往返与校验器接受样例，但不覆盖所有条件与指令类型，也不覆盖未知 id 等拒绝路径（后者由单元测试 `ScheduleJsonValidatorTest` 覆盖到纯校验层）；自检不启动游戏世界，不验证实际调度/发车行为。
- **mixin 注入点验证不完整**：`-Dcts.verifyMixin=true` 只强制加载 6 个服务端可加载的 Create 类；客户端专用的 `StationScreen` / 访问器、Xaero `GuiMap` 无法在 data run 中验证，CRN 目标只在 CRN 0.10.0 的 compat 运行中随补偿启用而被加载；实际游戏内行为仍依赖手工冒烟。
- **无跨版本/多客户端自动化矩阵**：兼容性矩阵的组合依赖手工抽查。
- **审计覆盖不完整**（见 [docs/ARCHITECTURE.md](ARCHITECTURE.md) §8.3 与 [SECURITY.md](../SECURITY.md)）：`/cts route`、权限变更、开门半径、导入导出等未记录；这是已知缺口，不是测试失败项。
- **无性能/压力测试**：大量列车/车站、持续高频请求下的表现未做自动化基准测试（仅实现了针对只读命令、状态查询、开门半径与剪贴板请求的限频）。
- **无自动化存档迁移测试**：`SavedData`（权限、一次性路线）与 `CtsDoorRadius` 的加载容忍损坏条目，但没有针对旧存档/损坏 NBT 的自动化回归。

新增自动化时优先补：`ScheduleJsonValidator` 的全规则单测、`StationDepartureQueue` / `DoorCloseGate` 等纯逻辑的抽离单测、条件链倒计时计算的纯逻辑单测；需要游戏运行的集成验证再考虑 GameTest。新增测试后请同步更新本节与本文件 §1。
