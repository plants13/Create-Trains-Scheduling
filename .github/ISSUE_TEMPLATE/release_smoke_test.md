---
name: "发布前手工验收 / Release smoke test"
about: "在每个 beta / 正式版发布前记录游戏内手工验证结果（清单来自 docs/TESTING.md）"
title: "<version> 发布前手工验收"
---

> 每次发布（至少每个 beta / 正式版）在**干净环境**（新建世界、仅必需依赖；另测一套带 Xaero + JourneyMap + CC:T + SnR 的环境）执行下面清单并记录结果。
> `[ ]` 内可写实际结果或版本。验证范围与自动化覆盖见 [docs/TESTING.md](https://github.com/plants13/Create-Trains-Scheduling/blob/main/docs/TESTING.md)。

**准备**

- [ ] 客户端与服务端安装同一发布候选 jar；NeoForge `[21.1.219,21.2)`（至少覆盖 21.1.219 与 21.1.267）、Create 6.0.10–6.0.x、CRN 0.10.0-C6 或更新（已测试 0.10.0-C6 与 0.10.1-beta，两种都测）、DragonLib 3.0.28+、Xaero 1.45.x / JourneyMap 6.0.x（若安装）、Java 21。
- [ ] 记录环境：单人 / 专用服务器；Xaero / JourneyMap 版本；CC:T、SnR 是否安装；CRN 实际版本；`registerDoorCloseCondition` / `registerDepartureCountdown` 两端设置。
- [ ] 备份测试世界。

**启动与日志**

- [ ] 客户端、服务端启动无崩溃；日志无 `InjectionError` / `Mixin apply failed`；出现 `[CTS] ...` 启动日志、CRN 版本门日志、SnR 检测日志。
- [ ] 未安装 Xaero / JourneyMap / CC:T / SnR 时启动与进入世界不报 `NoClassDefFoundError`。
- [ ] 模组列表 / `cts_station.getVersion()` 显示版本与发布版本一致。

**权限与多人**

- [ ] 非 OP 玩家进服：菜单项按权限灰显；直接操作被服务端拒绝；`/cts selftest` 被拒；只读命令可用且连续快速执行出现限频提示。
- [ ] OP 执行 `/cts perm grant <player> dispatch`（及 `override`、`schedule`）→ 目标玩家菜单即时可用；`/cts perm revoke` 后恢复灰显/被拒；`/cts perm list` 正确；重启后授予仍有效。
- [ ] `forceReleasePlayers` 中的非 OP 玩家可执行 override（等价 `override`）。
- [ ] 两端启动配置不一致时（改一端重启）出现握手提示；旧客户端（若可取得 ≤0.0.12）登录时出现旧客户端提示；0.1.0 客户端连旧服务端时出现"服务端可能较旧"提示。

**调度 / override / 时刻表**

- [ ] 车站名唯一时"设置目的地"走原生一次性路线；完成后（无 SnR 与有 SnR 各测一次）自动时刻表被清空；**完成后重启服务器再观察一次**，仍会清理。
- [ ] 同名车站或含 `*` 的单站目的地走精确导航；不可达目的地失败且不清空原时刻表；多站进路（含途经不停车：有/无 SnR）正确；重名多站被拒绝。
- [ ] 停用 / 恢复 / 清除：手动时刻表只暂停并保留，可恢复；自动时刻表被清除。
- [ ] 地图菜单"允许越过前方红灯"与 `/cts override <train>`、`/cts override <train> <ticks>`：授权生效与失效符合预期；`/cts trains` 显示授权模式；日志/审计记录。
- [ ] 状态面板显示服务端权威状态与 CRN 交路字段；每 20 tick 刷新正常。

**关门条件 / 门半径 / 倒计时**

- [ ] 带 `door_close_delay` 的时刻表：车门关闭 → 等待 → 发车；条件图标/摘要/等待文案正确（中英文各看一次）；离站宽限内车门不弹开；手动开关门与电梯不受影响。
- [ ] 关闭 `registerDoorCloseCondition`（两端）重启后：条件未注册、带该条件的时刻表读不出且有明确提示/行为符合文档；重新开启后恢复。
- [ ] 车站 GUI 设置开门半径 0 / 非 0：0 不限制，非 0 时超半径自动门不打开、手动门与电梯正常；重开 GUI 与重进后仍保留；超过 64 格或未加载位置的请求无效。
- [ ] CRN 高级显示器（simple/rich text）倒计时：红色秒数逐秒递减、最后 1 秒绿线、离站后绿线约 10 秒；"等待 + 关门"条件链不闪绿；物品/流体/玩家/红石条件不显示数字；非 CRN 高级显示器目标为空。
- [ ] `registerDepartureCountdown=false`（服务端）：未安装本模组的客户端可进服；倒计时不可用；其他功能正常。

**Xaero / JourneyMap**

- [ ] Xaero：车站标记、车厢高亮、点击列车菜单、设置目的地（点地图选站）、规划进路（依次点站、搜索、撤销、确认、取消）、ESC 关闭菜单而不关地图；关闭 Create train map overlay 时叠加层隐藏、菜单收起。
- [ ] JourneyMap：全屏地图上的叠加层与同样的菜单/选站/进路/ESC 操作正常；切换界面/窗口大小后位置仍正确。

**剪贴板 / 编辑器 / 列车时刻表**

- [ ] 多人：`/cts writesch` 弹"读"确认；`/cts getcrn`、`/cts getsch` 弹"写"确认；Allow 后成功、Deny 后无效果且约 15 秒后待处理失效。
- [ ] 单人：以上命令不弹屏、直接成功。
- [ ] 地图菜单导出（点击后不弹屏，剪贴板被写入）；导入：点"导入并继续运行"/"导入并暂停"（不弹屏）→ 覆盖并生效；验证 `Progress` 与暂停状态。
- [ ] 拒绝/非法输入：超 32767 字符、非 JSON、未知指令/条件 id、超条目/条件/字符串/NBT 限制、含 `§` 或控制字符 → 被拒绝且有可读提示；无命令/代码执行；2 秒冷却与 15 秒过期提示。
- [ ] `schedule-editor.html`：导入目录与时刻表、编辑（确认 `door_close_delay` 可选且可按秒/分钟编辑）、导出 JSON、再 `/cts writesch` 写回成功。

**CC / 审计 / 收尾**

- [ ] CC:T：`cts_station` 各方法与字段；未成形车站 `getTrains()` 返回空；`getTrains(true)` 返回全服；只读（无写方法）。
- [ ] 审计日志：已覆盖动作（`set_destination`、`set_route`、`override`、`resume_schedule`/`disable_schedule`）写入且格式正确；已知未覆盖项确实不写入。
- [ ] 结束时检查服务端日志无异常刷屏、无未处理异常；必要时保存 `latest.log`、`selftest.log` 与审计日志片段作为发布记录。
