# 发布手册（Release Runbook）

本文是维护者发布新版本时的操作清单，覆盖版本号规则、发布前检查、版本号与文档同步位置、双语变更日志规则、分支 / PR / 标签 / Release 命令、
发布后验证，以及回滚与热修复。普通贡献者请先读 [CONTRIBUTING.md](../CONTRIBUTING.md)。

相关文档：[docs/TESTING.md](TESTING.md)（自动与手工验证）、[SECURITY.md](../SECURITY.md)（安全模型与对外口径）、
[COMPATIBILITY_ZH.md](../COMPATIBILITY_ZH.md) / [COMPATIBILITY.md](../COMPATIBILITY.md)、[README_ZH.md](../README_ZH.md) / [README.md](../README.md)、
[CHANGELOG.md](../CHANGELOG.md)。

## 1. 版本号规则（当前有效，自 2026-11 起）

版本号形如：

```text
<核心版本>-<阶段>-<MC 版本>Neo-<Create 大版本>
0.0.12-alpha-1.21.1Neo-C6
0.1.0-beta-1.21.1Neo-C6
```

- **尾字母只用于纯修复**：只修缺陷、不加新功能时，递增尾字母（`0.0.8a → 0.0.8b`）。
- **带新功能就升数字版本并重置尾字母**：`0.0.8a → 0.0.9`。
- 阶段从 `alpha` → `beta`（首个 beta 为 `0.1.0-beta`）；阶段变化本身也提升数字版本。
- 平台后缀固定为 `-<MC>Neo-<Create 大版本>`，当前是 `-1.21.1Neo-C6`。
- **下一个版本：`0.1.0-beta-1.21.1Neo-C6`**（首个 beta；由 `0.0.12-alpha` 过渡到 `0.1.0-beta`）。

本次 `0.1.0-beta` 属于"含新功能 + 阶段变化"，因此数字版本升至 `0.1.0`，阶段改为 `beta`。
`gradle.properties` 的 `mod_version`、`git tag` 的 `v<version>`、README 的"当前版本"、jar 文件名、Release 标题必须一致。

**两端是否都要升级（发布说明必须写清）**：`0.1.0-beta` 建议**客户端与服务端一起升级到同一版本**。原因至少包括：

- 多人游戏的剪贴板访问确认（Allow / Deny）是 **0.1.0 客户端**才有的保护；旧客户端（≤ 0.0.12）不会弹确认屏，直接读写剪贴板；
- 服务端的只读命令/状态查询限频、一次性路线追踪持久化等属于服务端行为，旧服务端没有；
- `registerDoorCloseCondition` / `registerDepartureCountdown` 两端必须一致；`0.1.0` 新增能力握手只做提示，不能修复不一致；
- 旧版服务端（≤ 0.0.12）没有 `server_capabilities` 握手，0.1.0 客户端登录后会提示"服务端可能较旧"。

后续发布时，在变更日志与 Release 说明开头明确写出：**"两端都应升级"还是"仅某一端需要升级/可混用"**，并同步到 [COMPATIBILITY_ZH.md](../COMPATIBILITY_ZH.md) / [COMPATIBILITY.md](../COMPATIBILITY.md) 的矩阵与建议。

## 2. 发布前检查（Pre-flight）

在开始改版本号之前，确认以下全部成立：

- [ ] 工作树干净、位于最新 `main`（或准备从 `main` 切发布分支）；没有把个人草稿/未跟踪的本地文件、`build/`、`run/` 等生成物暂存或提交（以 `.gitignore` 为准）。
- [ ] PR 上的 CI 全绿（三个 job）：
  - `test`：`./gradlew test` 单元测试 + `runData` 自检；`selftest.log` 里至少一行 `[CTS selftest] ... PASS`，没有 `FAIL` / `CRASHED`，没有 `InjectionError` / `Mixin apply failed`；
  - `compat`：CRN 0.10.0（`rlsRwxq3`，期望 `station FIFO workaround enabled`）与 CRN 0.10.1（`yutkbx5l`，期望 `disabled`）两个组合的 `runData` 自检均通过；
  - `build`（依赖 `test` 与 `compat`）：`./gradlew build` 并上传 jar 制品。
- [ ] 本地（或 CI 的 `test` / `compat` / `build` 任务）已通过：
  - `./gradlew build`
  - `./gradlew test`（JUnit 5 单元测试全部通过；当前 4 个测试类共 40 个用例，纯逻辑如 `NbtJson`、`ScheduleJsonValidator`、`CrnVersion`、`ClientClipboardConsent`）
  - `./gradlew runData --console=plain 2>&1 | tee selftest.log`（检查 PASS 与无注入错误）
  - `./gradlew runData -Pcrn_version=yutkbx5l --console=plain`（CRN 0.10.1；确认版本门日志为 `disabled` 且自检 PASS）；默认 `rlsRwxq3`（0.10.0）应为 `enabled`
- [ ] 已按 [docs/TESTING.md](TESTING.md) 的手工冒烟清单完成游戏内验证（地图叠加层、GUI、门、倒计时、剪贴板确认、多人权限、CC、JourneyMap 等自动化覆盖不到的部分），并记录验证环境（单人/多人、Xaero/JourneyMap、SnR、CRN 版本）。
- [ ] 语言文件：`en_us.json` 与 `zh_cn.json` 键集合完全一致、数量一致（可脚本比对），没有遗漏的硬编码玩家可见文本。
- [ ] 文档与实现一致：
  - README / README_ZH 的功能、命令、权限、配置表与当前代码一致（0.1.0 有配置项增删、命令权限与限频、剪贴板确认、能力握手等变化，逐项核对）；
  - 安全表述不超出实现：不得声称"所有调度操作都经过权限检查"（车站开门半径是明确例外）、不得声称"所有操作都有审计"、不得声称"所有 mixin 都已验证"；
  - [docs/ARCHITECTURE.md](ARCHITECTURE.md) 的 mixin 清单、payload 清单、SavedData 名称、审计覆盖表与代码一致；
  - [SECURITY.md](../SECURITY.md) 的已接受风险、支持版本、剪贴板说明、审计覆盖与实现一致。
- [ ] `COMPATIBILITY*.md` 已按本次变化更新（协议组、功能码、矩阵、启动配置说明、两端升级建议）。
- [ ] 变更日志已按 §4 的规则写好（中文 + English，只写用户可见变化）。
- [ ] 没有未处理的公开安全 issue；若有私密报告，确认是否需要在本次发布中修复并致谢。

## 3. 版本号与文档同步位置

| 位置 | 要改什么 | 备注 |
| --- | --- | --- |
| `gradle.properties` | `mod_version=0.1.0-beta-1.21.1Neo-C6` | **唯一版本来源**。`build.gradle` 的 `version = mod_version`；`neoforge.mods.toml` 的 `${mod_version}` 由 `ProcessResources` 自动展开，不需要手改 |
| `README.md`、`README_ZH.md` | 顶部"Current version / 当前版本"行；构建章节的 jar 输出路径；功能/命令/配置/权限/安全说明中与本次相关的内容 | 两份同步；jar 路径示例：`build/libs/create_trains_scheduling-0.1.0-beta-1.21.1Neo-C6.jar` |
| `COMPATIBILITY.md`、`COMPATIBILITY_ZH.md` | 协议组（若新增/变更了通道或同步注册表/条件类型）、功能码、矩阵、两端的升级建议、启动配置说明 | 涉及兼容性时必改；只改客户端显示或纯服务端修复时可只补说明 |
| `CHANGELOG.md` | 新增本次版本小节（中文 + English），规则见 §4 | 只写用户可见变化；不要写工单/PR 编号或状态文字 |
| `SECURITY.md` | 支持版本表；安全模型/已接受风险/审计覆盖/剪贴板行为有变化时同步 | 中英双语两部分都要改 |
| `docs/ARCHITECTURE.md` | 模块、payload、mixin、SavedData、配置、审计覆盖有变化时同步 | 开发向 |
| `docs/TESTING.md` | 自动化/手工验证范围或已知缺口有变化时同步 | 开发向 |
| `docs/RELEASE.md` | 发布流程、版本规则变化时同步 | 维护者向 |
| `NOTICE` | 新增/移除第三方组件或改变使用方式时 | 许可证与来源声明 |
| `schedule-editor.html` | 仅当 JSON 格式/目录格式变化时检查其 `SCHEDULE_FORMAT` / `CATALOG_FORMAT` 与版本 | 格式变更必须同步编辑器与文档 |
| `build.gradle` / `mods.toml` | 仅当依赖版本、加载器范围变化时；`mod_version` 不在此处 | `pom`/元数据跟随 `gradle.properties` |

改完后建议全局搜索旧版本号，确认没有遗漏（示例）：

```bash
git grep -n "0\.0\.12" -- ':!build' ':!CHANGELOG.md' ':!docs/RELEASE.md'
```

> 历史版本号出现在 `COMPATIBILITY*.md` 的旧版本说明、`CHANGELOG.md` 与 `NOTICE` 中属于正常，不要全局替换历史记录。

## 4. 变更日志规则与模板

**规则**

- 双语：**简体中文 + English**，两部分内容对应；放在 `CHANGELOG.md` 的同一版本标题下（或中英文各一节，保持一一对应）。
- 只写**用户可见**的变化，分三类：
  - **Added / 新增**：新功能、新命令、新配置、新兼容、新文档入口；
  - **Changed / 变更**：行为、默认值、文案、兼容性/升级要求的变化；
  - **Removed / 移除**：被移除的功能、配置或兼容性。
- 不写：状态描述（如"评审中""待验证"）、工单/PR 编号、内部类名或实现细节、开发计划、未发布内容、致谢以外的过程说明。
- 空类别不写；每条一句话说清"用户看到的变化"；涉及升级要求的写在版本小节开头（如"客户端与服务端都应升级到本版本"）。
- 版本标题包含完整版本号与日期，例如 `## 0.1.0-beta-1.21.1Neo-C6 — 2026-12-XX`。日期以实际发布日为准。
- 发布后不再修改已发布版本的旧条目（除非更正事实错误并在说明中注明）。

**模板（中文）**

```markdown
## 0.1.0-beta-1.21.1Neo-C6 — YYYY-MM-DD

> 首次 beta。**客户端与服务端都应升级到本版本**（旧客户端 ≤ 0.0.12 不会弹出剪贴板确认；两端启动配置需一致）。

### 新增
- ……

### 变更
- ……

### 移除
- ……
```

**Template (English)**

```markdown
## 0.1.0-beta-1.21.1Neo-C6 — YYYY-MM-DD

> First beta. **Both the client and the server should upgrade to this version** (older clients ≤ 0.0.12 do not show the clipboard confirmation prompt; startup config must match on both sides).

### Added
- ...

### Changed
- ...

### Removed
- ...
```

Release 说明（GitHub Release notes）可以使用同一份双语变更日志，再补充：安装要求（MC 1.21.1、NeoForge `[21.1.219,21.2)`（已测试 21.1.219 与 21.1.267）、Create `[6.0.10,6.1)`、CRN `[0.10.0-C6,)`（无数字上界，已测试 0.10.0-C6 与 0.10.1-beta）、DragonLib 3.0.28+；精确范围以 `neoforge.mods.toml` 为准）、两端升级要求、jar 的 SHA-256、已知限制链接。
不要暴露本地路径、个人草稿或内部过程材料。

## 5. 分支、PR、标签与 Release

以下命令以 `0.1.0-beta-1.21.1Neo-C6` 为例（`VERSION`、`TAG` 变量便于复用）。执行前确认当前目录为仓库根、远端名为 `origin`。

```bash
# 0) 变量
VERSION="0.1.0-beta-1.21.1Neo-C6"
TAG="v${VERSION}"
BRANCH="release-0.1.0-beta"

# 1) 从最新 main 切发布分支
git switch main
git pull --ff-only origin main
git switch -c "${BRANCH}"

# 2) 按 §3 修改 gradle.properties、README*、COMPATIBILITY*、CHANGELOG.md 等
#    本地复核：
./gradlew build
./gradlew runData --console=plain 2>&1 | tee selftest.log
./gradlew test
git status
git diff

# 3) 提交并推送发布分支
git add gradle.properties README.md README_ZH.md COMPATIBILITY.md COMPATIBILITY_ZH.md CHANGELOG.md \
        SECURITY.md docs/ CONTRIBUTING.md .github/
git commit -m "release: ${VERSION}"
git push -u origin "${BRANCH}"

# 4) 创建 PR（仓库历史使用 PR 合并发布提交）
gh pr create --base main --head "${BRANCH}" \
  --title "release: ${VERSION}" \
  --body "Release ${VERSION}. Bump version and docs; see CHANGELOG.md. CI: runData selftests + build."
```

等待 CI 三个 job（`test`、`compat`、`build`；`build` 依赖前两者）全部通过；在 PR 里确认 `selftest.log` 只有 PASS、无 `InjectionError` / `Mixin apply failed`，
`compat` 两个矩阵（CRN 0.10.0 / 0.10.1）均成功且门控日志符合预期，并下载/核对构建产物。**CI 未全绿不合并。**

```bash
# 5) 合并 PR（保留发布提交历史；与仓库既有做法一致使用 merge）
gh pr merge --merge --delete-branch
#（或在 GitHub 页面点击 Merge pull request；合并后本地同步）
git switch main
git pull --ff-only origin main

# 6) 在合并后的 main 提交上打标签并推送
git tag "${TAG}"
git push origin "${TAG}"
```

> 发布提交应在 `main` 上；标签指向已通过 CI 的同一个提交。**已推送的标签不要移动/强推**（见 §7）。

```bash
# 7) 准备构建产物（二选一）
#    a) 本地从 tag 对应提交构建（得到不带 commit 后缀的 jar）
git checkout "${TAG}"
./gradlew build
ls -l "build/libs/create_trains_scheduling-${VERSION}.jar"
sha256sum "build/libs/create_trains_scheduling-${VERSION}.jar"   # Windows: Get-FileHash -Algorithm SHA256 <jar>

#    b) 或从该提交的 CI build 任务下载 artifact（jar-<sha>）；CI 产物名会把 7 位 commit 插到版本核心号之后，例如：
#       create_trains_scheduling-0.0.10a+6328c2f-alpha-1.21.1Neo-C6.jar
#       发布时建议改回可辨识的正式名字，或与说明中列出的文件名保持一致。

# 8) 创建预发布 Release 并上传 jar（--prerelease；--notes-file 放双语说明）
gh release create "${TAG}" \
  --prerelease \
  --title "${VERSION}" \
  --notes-file release-notes.md \
  "build/libs/create_trains_scheduling-${VERSION}.jar"
```

- 标题与标签：`gh release create v0.1.0-beta-1.21.1Neo-C6 --prerelease`（标签已推送时直接引用该 tag）。
- Release 说明需包含：版本亮点/变更（双语）、**两端升级要求**、依赖版本、SHA-256、已知问题或已知限制链接
  （[README_ZH.md](../README_ZH.md) 的"已知限制"、[SECURITY.md](../SECURITY.md) 的已接受风险、[docs/TESTING.md](TESTING.md) 的已知验证缺口）。
- 发布资产只附用户可用的 mod jar；不要附带 `-sources` / `-javadoc`（CI 上传时已排除），不要附带个人草稿或构建目录压缩包。
- 上传后检查 Release 页面：已标记为 **Pre-release**、不是 Draft、资产名正确、大小合理、说明渲染正常。

## 6. 发布后验证（Post-release）

- [ ] **CI 在 `main` 上为绿**：合并提交的 push 运行中 `test`、`compat`（两个 CRN 矩阵）、`build` 均成功。
- [ ] **CI 在该标签上为绿**：标签 push 触发的运行（`push` 事件）三个 job 均成功；若无运行，确认 workflow 的 `on` 触发与标签推送状态。
- [ ] Release 页面：`--prerelease` 生效；标题、标签、资产名、SHA-256 与本地/CI 产物一致；说明为中英双语且两端升级要求清晰。
- [ ] 从 Release 页面下载 jar 做一次干净环境安装验证（客户端 + 服务端）：
  - 启动无崩溃、无 mixin 注入错误；日志出现预期启动日志（`[CTS] server started; CRN ...`、CRN 版本门日志）；
  - 模组列表 / `cts_station.getVersion()` 显示 `0.1.0-beta-1.21.1Neo-C6`；
  - 按 [docs/TESTING.md](TESTING.md) 做一次最小冒烟（菜单、权限、剪贴板确认、门、倒计时、CC）。
- [ ] 修改 README 的"当前版本"已在发布提交中；标签与 `gradle.properties` 一致。
- [ ] 如有公告渠道（Modrinth/CurseForge/Discord 等，若使用），同步版本号、升级要求与已知问题。
- [ ] 记录发布结果（可选：在 Release 或维护者记录中写下发布日期、commit、CI 运行链接、SHA-256）。

常用检查命令：

```bash
gh run list --limit 10                       # 查看 main / tag 的运行状态
gh release view "${TAG}"                     # 查看发布状态、资产、是否为 prerelease
gh release view "${TAG}" --json isPrerelease,isDraft,assets,url
sha256sum "build/libs/create_trains_scheduling-${VERSION}.jar"
```

## 7. 回滚与热修复

**原则**：优先发布新的修复版本，不重写已发布的历史；已推送的标签与已发布的资产不做静默替换。

### 7.1 发布资产/说明有误（代码无问题）

- 仅说明错误：在 GitHub 编辑 Release 说明（或 `gh release edit "${TAG}" --notes-file release-notes.md`）；不要改标签指向。
- 仅资产上传错：重新上传正确文件并覆盖同名资产（`gh release upload "${TAG}" <file> --clobber`），在 Release 说明注明更正；核对 SHA-256。
- 版本号写错但尚未广泛传播：不要移动标签。按 §1 递增为新的版本号重新发布，并在旧 Release 上标注"已由 xxx 取代"。

### 7.2 发布后发现严重缺陷

1. **立即在 GitHub 上更新/置顶该 Release 说明**：写明已知问题、影响范围、临时规避方法与建议回退的版本；必要时取消发布/删除该 Release 页面（保留标签与 git 历史），避免继续被下载。
2. **在 `main` 上准备修复**：直接修复并 PR，或先 revert 问题提交（`git revert <sha>`，或在 GitHub 上对合并 PR 使用 Revert），确保 `main` CI 恢复绿色。
3. **发布修复版本**：
   - 纯缺陷修复：按版本号规则递增尾字母（若当前版本含尾字母；`0.1.0-beta` 无尾字母时由维护者确定下一可用标识并保持 `gradle.properties`、README、COMPATIBILITY、CHANGELOG、标签一致）；
   - 若同时包含新功能：递增数字版本并重置尾字母。
   - 重复 §5 流程：发布分支 → PR → CI → 合并 → 新标签（旧标签保留不动）→ `gh release create --prerelease`；在说明中写清"修复了哪个版本的问题"与升级要求。
4. **通知用户**：说明回退步骤（重新安装上一稳定版本 / 恢复存档备份）与修复版本。

### 7.3 数据/存档风险

- 0.1.0 起新增了一次性路线持久化（SavedData `create_trains_scheduling_oneoff`）与客户端剪贴板确认；它们不改变既有 Create 时刻表/车站数据的磁盘格式（`door_close_delay` 有条件地新增类型 id，但不会重写旧时刻表）。
- 若需要回退版本：建议先备份世界；使用带 `door_close_delay` 条件的时刻表在旧版本（≤ 0.0.11）或关闭该条件的端无法读取。回退时移除相关条件或保持足够新的版本。
- 回滚代码不等于回滚世界数据；发布说明中提醒用户在 beta 阶段备份存档，并在严重问题时给出具体的恢复建议。

## 8. 发布检查表（可复制）

```text
[ ] PR CI：test（单元测试 + runData selftest PASS、无 FAIL/InjectionError）+ compat（CRN 0.10.0 enabled / 0.10.1 disabled）+ build 全绿
[ ] 本地：./gradlew build / test / runData 通过；CRN 0.10.1 下 runData 门控日志为 disabled
[ ] 手工冒烟（docs/TESTING.md）：地图（Xaero + JourneyMap）、菜单、权限、override、门半径/关门条件/倒计时、剪贴板确认、CC、重启后一次性路线
[ ] gradle.properties mod_version = 0.1.0-beta-1.21.1Neo-C6
[ ] README.md / README_ZH.md 版本、jar 路径、功能/命令/配置/安全表述已核对
[ ] COMPATIBILITY.md / COMPATIBILITY_ZH.md 已更新，并写明两端是否都要升级
[ ] CHANGELOG.md 双语条目（仅 Added/Changed/Removed 用户可见变化）
[ ] SECURITY.md / docs/ARCHITECTURE.md / docs/TESTING.md 与实际实现一致
[ ] 无个人草稿、构建产物或内部过程材料被提交
[ ] PR 合并后 tag v0.1.0-beta-1.21.1Neo-C6 指向合并提交并推送
[ ] gh release create --prerelease 上传 jar、双语说明、SHA-256、升级要求
[ ] 发布后：main 与 tag CI 均为绿；Release 非 Draft/Pre-release 标记正确；干净环境安装验证通过
```
