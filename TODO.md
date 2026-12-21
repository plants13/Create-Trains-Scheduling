# TODO / Roadmap

> 公开的后续计划与已知缺口。历史设计笔记已整理进 `docs/ARCHITECTURE.md` 与 `CHANGELOG.md`；
> 本文件只记录**还没做完**的事。完成一项就删掉或移到 CHANGELOG。

状态基线：**0.1.0a-beta**（2026-12-21，0.1.0-beta 的修复版本）。

## 近期（Beta 期间）

- [ ] **真机验收 0.1.0**（清单见 `.github/ISSUE_TEMPLATE/release_smoke_test.md`，验证范围见 `docs/TESTING.md`）：
  - `door_close_delay` 的图标渲染、关门时序、40 tick 发车宽限、与条件链倒计时的配合
  - 多人游戏剪贴板确认屏（允许 / 拒绝 / 超时）；单人游戏与菜单导入导出的“无弹窗”路径
  - 能力握手提示：配置不一致、旧客户端（≤0.0.12）、旧服务端（≤0.0.12）
  - 只读命令 1 秒限频、`/cts selftest` 仅 OP、`/cts route` 多站途经点
  - 服务器重启后一次性路线的清理（SavedData 持久化）
- [ ] 把手工冒烟清单里的关键项尽量自动化（见下）
- [ ] 固定 `CHANGELOG.md` 的发布事实来源流程：每次发版由它生成 Release notes

## 测试缺口（审查 P1-4 的后续）

- [ ] **GameTest / 集成测试**：服务端权限拒绝、无效 token/重放、不可达目的地保留旧时刻表、
      越红灯授权消费、一次性路线完成清理（现在只有纯逻辑 JUnit + runData 自检）
- [ ] 客户端侧自动化：Xaero / JourneyMap 叠加层、确认屏、剪贴板读写路径（目前只能手工）
- [ ] JourneyMap 集成没有自动化证据；CC Lua 外设没有实测脚本（`tools/cc-list-peripherals.lua` 是手工辅助）
- [ ] `runData` 自检再扩展：更多条件类型（时间/物品/流体）、多条件行（OR）语义、JSON 拒绝样例在 data run 下的覆盖
- [ ] 覆盖 CRN 0.10.1+ 的实机行为（无 workaround 时的排队顺序）——dev 只能验证门控日志，行为需要实机

## 兼容性 / 依赖

- [ ] CI 增加 NeoForge 21.1.267（实机版本）组合；目前 dev/CI 仍 pin 21.1.219，实机为 21.1.267
- [ ] `CrnVersion` 已为 ≥0.10.1 停用 FIFO 补偿；后续 CRN 大版本（0.11+）需复测后再决定是否放宽
- [ ] Xaero `GuiMapMixin` 仍用字符串 target + `@Shadow`：字段失效时可能整类注入失败；
      考虑版本探测/软降级（目前依赖 mods.toml 的 `[1.45.0,1.46)` 范围 + `require=1` 快速暴露）
- [ ] 1.20.1 Forge 移植分支未完成（见该分支的 `docs/PORTING.md`；网络层 P3 尚未开始）

## 发布 / 运营

- [ ] Modrinth / CurseForge 发布（需要元数据、图标）
- [ ] 可选：tag → 构建 → GitHub Release 的 CI 自动化（目前按 `docs/RELEASE.md` 手工 `gh release create`）
- [ ] 找第二位维护者做一次独立发布/回滚演练（bus factor）

## 明确不做 / 已接受（2026-12-14 决定，详见 `SECURITY.md`）

- **P0-1 车站开门半径不做权限检查**：由领地/保护类模组兜底，文档写明例外；不加入权限体系
- **P1-6 越红灯不做占用联锁**：`override` 权限 + 操作者责任；不加入二次确认/联锁，审计覆盖保持现状

## 暂缓的长期想法（v2 再议）

- 大调度器（预留/冲突/排班/Web 调度台）
- 站名维度的进路自动生成
- 更细的审计查询/轮转（目前 `audit.log` 是追加写、无轮转）
