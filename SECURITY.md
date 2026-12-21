# Security Policy

Create: Trains Scheduling is a server-authoritative addon for Create's trains. This document describes which versions receive
security fixes, how to report a vulnerability privately, what protections the mod does and does not provide, and which risks are
**deliberately accepted** by design.

> 本文档为双语：English first, then [简体中文](#简体中文). Both parts describe the same policy. If they ever disagree, the
> English text is authoritative for wording and the source code is authoritative for behaviour.

## Supported versions

Security fixes are provided for the **latest released version only**. The current line is the `0.1.x` beta, starting with
`0.1.0-beta-1.21.1Neo-C6` and currently released as `0.1.0a-beta-1.21.1Neo-C6` (Minecraft 1.21.1 / NeoForge / Create 6).

Declared dependency ranges (`neoforge.mods.toml`): NeoForge `[21.1.219,21.2)`, Create `[6.0.10,6.1)`, Xaero's World Map `[1.45.0,1.46)`
and JourneyMap `[1.21.1-6.0.9,1.21.1-6.1)` (optional client integrations). Create Railways Navigator is declared as `[0.10.0-C6,)` with **no numeric upper
bound**: CRN's older `1.21.1-beta-0.10.0-C6` version string starts with the Minecraft version and sorts above any `0.10.x`/`0.11` under
Maven rules, so an upper bound such as `[0.10.0-C6,0.11)` would reject 0.10.0. Tested with CRN 0.10.0-C6 and 0.10.1-beta; re-test
before using newer CRN builds. The FIFO workaround is gated at runtime by `CrnVersion`.

| Version | Supported? | Notes |
| --- | --- | --- |
| Latest `0.1.x` beta (`0.1.0a-beta-1.21.1Neo-C6`; includes fixes after `0.1.0-beta-1.21.1Neo-C6`) | ✅ Yes | Fixes are released as a new version; the latest release only |
| `0.0.x` alpha releases (≤ `0.0.12-alpha-1.21.1Neo-C6`) | ❌ No | Please upgrade. Older clients (≤ 0.0.12) also do **not** show the clipboard confirmation prompt (see below) |
| `main` / unreleased builds | ⚠️ Best effort | Not a supported release; may be broken at any time |
| Third-party mods (Create, CRN, DragonLib, Xaero, JourneyMap, CC:Tweaked, Steam 'n' Rails) | — | Report issues in those projects to their own maintainers |

Beta software: back up your worlds and test on a staging server before using a new beta on a server you care about.

## Reporting a vulnerability

**Do not open a public issue, pull request, or discussion for a suspected vulnerability.** Public reports can expose users before a
fix is available.

- **Preferred:** open a private [GitHub Security Advisory](https://github.com/plants13/Create-Trains-Scheduling/security/advisories/new)
  for this repository.
- **Alternative:** contact the maintainer directly on GitHub (`@plants13`). If you cannot reach a private channel, open a minimal
  public issue that only asks for a private contact route — do not include details, reproduction steps, or a proof of concept.

Please include:

- the mod version (exact file name / `0.1.0a-beta-1.21.1Neo-C6` or similar) on **both** client and server, and whether they match;
- Minecraft, NeoForge, Create, CRN, DragonLib versions; map mods (Xaero / JourneyMap), CC:Tweaked, Steam 'n' Rails if installed;
- whether this is singleplayer, LAN, or a dedicated server; whether the reporter is OP, has granted permissions, or is an ordinary player;
- clear reproduction steps, the expected and actual behaviour, and the impact you believe it has;
- logs (`logs/latest.log`, `crash-reports/`), the relevant part of `<world>/create_trains_scheduling/audit.log` if applicable,
  and an optional proof of concept.

Redact personal data (IPs, tokens, private chat, world seeds, player names if sensitive) and never attach real world saves or
credentials. Do not test against servers or players you do not own or have permission to test on.

What to expect: this is a small, single-maintainer project without a paid security team or a guaranteed SLA. Reports are handled on
a best-effort basis; valid reports are fixed in the latest line and credited in the release notes if you wish. Please allow time
for a fix before public disclosure (coordinated disclosure). Issues in third-party mods should be reported to their maintainers.

**In scope examples:** bypassing a permission check, bypassing the 64-block / loaded-chunk checks or the radius clamp on the door
radius payloads, bypassing the clipboard confirmation flow in a 0.1.0+ client, executing code or commands through schedule JSON,
crashing or corrupting a server through crafted payloads, or a client bug that leaks clipboard contents without consent.
**Out of scope by design (not vulnerabilities):** the accepted risks listed [below](#accepted-risks--non-goals) — in particular,
the absence of a permission check on the station door radius and the absence of an occupancy interlock on override. The
*absence* of those checks is intentional; a *bypass of the checks that do exist* is still worth reporting.

## Security model

### Trust boundary and server authority

- The **server is authoritative** for dispatch, override, schedule and permission decisions. Clients send intents
  (`set_destination`, `set_route`, `grant_override`, `set_schedule_enabled`, `train_schedule_action`, …); the server re-checks
  permission, train/station existence, role requirements, configured limits, size limits and state before acting.
- Client-side caches (`PermissionCache`, `TrainStatusCache`, `CircuitInfoCache`) and the greying-out of menu items are **UI only**
  and are never trusted by the server. A modified client gains nothing beyond what the server would allow it to ask for.
- The server never trusts the client's view of state: status shown in the menu comes from the server (`train_status`, `circuit_info`).
- The mod never executes clipboard content as a command or code. Schedule JSON is parsed as data, validated, and written into a
  schedule item or a train runtime.

### Permissions

- OP (permission level 2) has all permissions (`dispatch`, `override`, `schedule`).
- Other players have **none** by default. An OP grants them with `/cts perm grant <player> <dispatch|override|schedule>` and
  removes them with `/cts perm revoke`; the whole `/cts perm` subtree is OP-only. `/cts perm list [player]` shows grants.
- Grants are stored per world in `SavedData` (`create_trains_scheduling_permissions`; NBT `Grants: [{Player: uuid, Mask: int}]`)
  and persist across restarts. Only non-OP grants are stored; OP status comes from the server's permission level at check time.
- The legacy common-config `forceReleasePlayers` list (player names or UUIDs, case-insensitive) counts as the `override`
  permission. OPs always pass.
- Permission changes are applied on the server; if the target player is online, a fresh permission mask is pushed to their client
  for menu greying. The server re-checks on every action regardless.

| Action | Required permission / rule |
| --- | --- |
| Set destination / plan and dispatch a route (map menu or `/cts route`) | `dispatch` |
| Grant "pass the next red signal" override (map menu, `/cts override`, `grant_override`) | `override` (or `forceReleasePlayers`) |
| `/cts override <train> [ticks]` (next-signal or timed) | `override` (or `forceReleasePlayers`) |
| Disable / resume / clear a schedule (`set_schedule_enabled`, `/cts clear`) | `schedule` |
| Export / import a train schedule via the map menu, `/cts writesch` | `schedule` |
| `/cts perm ...` | OP (permission level 2) |
| `/cts selftest` | OP (permission level 2); rate-limited |
| `/cts trains`, `/cts stations`, `/cts getcrn`, `/cts getsch` | Any player (intentional); each rate-limited to 1 request per second per source per command |
| `request_train_status` (menu status refresh) | Any player (intentional); rate-limited to one request per 200 ms per player |
| Station door radius query/set (`station_door_radius_query` / `station_door_radius_set`) | **No permission check** — see [Accepted risks](#accepted-risks--non-goals) |
| ComputerCraft `cts_station` peripheral | Read-only; no permission check; anyone with physical/computer access to the station can read it |

### Override is intentionally without an interlock

A player with `override` can force a train past a red signal, even when the next section is occupied. There is **no occupancy
check** and **no second confirmation** in `/cts override`, in the map-menu button, or in the `grant_override` payload. Two grant
modes exist: "next signal" (consumed when the train actually passes a signal boundary) and "timed" (`/cts override <train> <ticks>`,
1–72000 ticks, expires by itself). Overrides are in memory only and are cleared on server stop.

This is deliberate: the permission is the safeguard, and the operator is expected to know what they are doing. It is a known
operational risk, not a bug. See [Accepted risks](#accepted-risks--non-goals). A bypass of the permission check itself is a
vulnerability and should be reported privately.

### Station door radius is deliberately NOT permission-gated

The station GUI's door-radius control (clamped to 0–256; 0 means unlimited) is sent to the server as
`station_door_radius_query` / `station_door_radius_set` and persisted in the station block entity's persistent data
(`CtsDoorRadius`). The server accepts a change from **any player within 64 blocks of a loaded station block entity** in the same
dimension. There is **no permission check and no audit entry**, by design. The only server-side checks are:

- the position is in world bounds and in a loaded chunk (`isLoaded`; the server never force-loads a chunk);
- the player is within 64 blocks of the block centre;
- one action per player per 100 ms (silent throttle);
- the block entity at that position is a `StationBlockEntity`;
- the radius is clamped to 0–256.

Server owners are expected to protect stations with land-claim / protection mods. Do not claim that "all
dispatch operations are permission-checked": this is the documented exception. Bypassing the 64-block / loaded-chunk checks or
the radius clamp is still a vulnerability worth reporting; the absence of a permission check itself is an accepted design decision.

### Clipboard consent and schedule import/export (0.1.0+ clients)

Schedule JSON is exchanged through the system clipboard. A server can ask a client to **read** the clipboard (to import a schedule:
`/cts writesch`, or "Import schedule" from the map menu) or to **write** to it (to export: `/cts getcrn`, `/cts getsch`, or "Export
schedule" from the map menu). Since 0.1.0 the client shows a confirmation screen for these requests in multiplayer:

- **What the prompt is:** a `ConfirmScreen` titled "Clipboard access request" with **Allow / Deny**, explaining whether the server
  wants to read the clipboard (your clipboard contents will be sent to the server) or write to it (your clipboard will be replaced).
- **When it appears:** in multiplayer, for every server-initiated clipboard read or write, including requests triggered by typing
  `/cts getcrn`, `/cts getsch` or `/cts writesch` directly.
- **Exceptions (no prompt):**
  1. **Singleplayer** — the integrated server is trusted; no prompt.
  2. **Map-menu import/export** — clicking "Export schedule", "Import and run" or "Import and pause" in our map menu is treated as
     consent for the **immediately following** clipboard request: a one-shot grant with a ~10-second window
     (`ClientClipboardConsent`), consumed by the first clipboard access and cleared on logout. If the request does not arrive in
     time, or another request is the next one, the normal prompt applies.
- **Deny:** the client does nothing — it does not read or write the clipboard and does not send clipboard contents. The server's
  pending token simply expires (15 s TTL). The client shows "Clipboard read denied" / "Clipboard write denied". For a write the
  clipboard is left untouched.
- **Old clients (≤ 0.0.12) do not prompt.** They read/write the clipboard directly when the server asks. The server-side controls
  below still apply, but there is no user confirmation. Upgrade clients to 0.1.0+ for the prompt. A 0.1.0 client joining an older
  server is warned after 100 ticks without a capability handshake.
- **After "Allow":** the client performs what the server requested. On a read request the current clipboard text is sent to the
  server (only if ≤ 32767 characters). On a write request the client writes the text the server sent to the clipboard; the prompt
  describes it as exported schedule JSON, but the client does not semantically validate the write payload, so only click Allow on
  servers you trust. The clipboard is not a secure storage: do not keep passwords, tokens or other secrets on it while playing.
- A one-time chat warning is shown on the first few multiplayer joins (`clipboardAccessWarning`, default true; counter
  `clipboardAccessWarningsShown`, 0–3; client-side config).

**Server-side controls for anything read from the clipboard** (independent of the client prompt):

- The player must currently hold the `schedule` permission (checked when the request is made and again when content arrives).
- Requests are per-player, one pending token per feature, **one-time use**, with a **15-second TTL** and a **2-second per-player
  cooldown** (`ClipboardExchange`). A token mismatch or expiry is rejected; pending tokens and cooldowns are cleared on logout and
  server stop. For train-schedule import, the token is bound to the train ID and the pause flag chosen at request time.
- The write target must still be valid when content arrives: a `ScheduleItem` in the main hand (editor path) or an existing train
  (train path).
- JSON text is capped at **32767 characters**; the client refuses to send larger text and the server rejects it as well.
- The root must be a JSON object; `NbtJson` decoding rejects `TAG_End`, mixed-type lists, nesting beyond 24, keys longer than 128,
  arrays/lists longer than 4096, and unknown type tags; `ScheduleJsonValidator` then enforces the limits in the next section.
- The schedule must deserialize (`Schedule.fromTag`) and contain at least one entry.
- The text is treated strictly as data: never evaluated, never executed as a command, never used to choose arbitrary files or
  classes. Invalid input yields a localized error message and a debug-level log line (not the raw clipboard content).
- Export paths (`/cts getcrn`, `/cts getsch`, train export) also check channel availability and the 32767-character limit before
  sending `editor_json`.

**Capability handshake:** on login the server sends `server_capabilities` (protocol version, mod version, whether
`door_close_delay` and the countdown display source are registered when the client supports it). A new client compares these with
its own `registerDoorCloseCondition` / `registerDepartureCountdown` and warns on mismatch; if the server is old or does not send
the capability payload within 100 ticks, the client warns that the server may be older. If the server has the door-close condition
enabled and sees a client that only has the old `clipboard_request` channel and no capability channel (i.e. a modded client ≤ 0.0.12),
it sends a chat notice that the client looks old. These are informational warnings, not enforcement.

### Validation and size limits

| Control | Limit / rule |
| --- | --- |
| Clipboard JSON total length | 32767 characters (checked on the client before sending and again on the server) |
| Schedule entries | 1–64 |
| Condition columns per entry | ≤ 8 |
| Conditions per column | ≤ 16 |
| Instruction / condition IDs | must be registered in Create's `Schedule.INSTRUCTION_TYPES` / `Schedule.CONDITION_TYPES`; unknown IDs rejected |
| Strings inside schedule NBT | each ≤ 256 chars; `§` and control characters `< 0x20` rejected |
| NBT depth / node count | validator full scan: depth ≤ 16, nodes ≤ 20000; decoder: depth ≤ 24, keys ≤ 128, arrays/lists ≤ 4096, homogeneous list elements |
| Route length | payload codec ≤ 512 station IDs; `Config.maxRouteStations` 1–512 (default 64) enforced by command and payload handler |
| Override command duration | 1–72000 ticks for `/cts override <train> <ticks>` |
| Station door radius | clamped to 0–256; only loaded chunks within 64 blocks; 100 ms per-player throttle |
| Status requests | 1 per 200 ms per player |
| Read-only commands (`trains`, `stations`, `getcrn`, `getsch`, `selftest`) | 1 per second per source per command |
| Clipboard request cooldown / token | 2 s per player / 15 s one-time token, one pending per feature per player |
| Network channel checks | every server→client send checks `ChannelCheck.canSendTo`; every client→server send checks `ClientChannelCheck.canSendToServer` |
| Payload registration | all 16 payloads are registered `optional()` so peers without a channel are never sent it |

### Audit log

- Location: `<world>/create_trains_scheduling/audit.log` (under the world root; travels with world backups/deletions; not a
  `SavedData`). One JSON object per line, appended and synchronized:
  `{"time":"<Instant>","actor":"<player name or console>","actorId":"<uuid or empty>","action":"...","train":"<uuid or empty>","detail":"...","ok":true|false}`.
  Strings are escaped (quotes, backslashes, newlines, tabs, other control characters). Write failures only produce a warning in the
  server log and do not affect gameplay.
- **Coverage is partial.** Do not treat it as a complete record. As of 0.1.0:

| Recorded | Source |
| --- | --- |
| `set_destination` | map `set_destination` payload |
| `set_route` | map `set_route` payload |
| `override` (`next_signal`) | map `grant_override` payload; `/cts override <train>` |
| `override` (`timed_ticks=N`) | `/cts override <train> <ticks>` |
| `resume_schedule` / `disable_schedule` | `set_schedule_enabled` payload; `disable_schedule` also from `/cts clear <train>` |

| Not recorded | Reason |
| --- | --- |
| `/cts route` (single or multi-stop) | not instrumented |
| Permission grants/revokes (`/cts perm`) | not instrumented |
| Station door radius changes | deliberately not recorded |
| Train schedule export/import and clipboard reads/writes | not instrumented |
| `/cts getcrn`, `/cts getsch`, `/cts writesch`, `/cts trains`, `/cts stations`, `/cts selftest` | not instrumented |

- The audit log is not signed, not tamper-evident, not rotated, and is written on the server's local filesystem; an actor with
  access to the world directory or the server console can alter or delete it. Audit failure is fail-open by design.
- The mod does not log clipboard contents, tokens or other secrets; raw rejected JSON is not logged (only a debug message with the
  exception text and player name).

### Other protections

- **No new blocks or items.** The CC peripheral is attached to Create's existing station block entity; the display source is bound
  to Create's existing station block; the door radius lives in existing station block-entity persistent data.
- **Soft integrations** are defensive: Xaero mixin is applied only when `xaeroworldmap` is loaded and has a one-time failure latch;
  the JourneyMap plugin is only loaded by JourneyMap itself and has its own latch; CRN calls are wrapped where CRN is not stable.
- **CRN FIFO workarounds** (two mixins targeting Create/CRN scheduling code) are applied only when CRN < 0.10.1 or the version
  cannot be parsed; on CRN ≥ 0.10.1 they are disabled because CRN handles FIFO itself. This is a compatibility gate, not a
  security boundary.
- **One-off route tracking** is persisted per world (`create_trains_scheduling_oneoff`, `SavedData`) so auto schedules are still
  cleared after a restart; corrupt UUID entries are skipped on load.

## Accepted risks / non-goals

The following are **deliberate, documented decisions** for 0.1.0 and are not treated as vulnerabilities. Reports that merely
restate them will be closed as by-design; bypasses of the checks that *do* exist are still welcome via private advisory.

1. **Station door radius is not permission-gated and not audited.** Any player within 64 blocks of a loaded station block entity
   can change that station's automatic-door radius. Expected mitigation: land-claim / protection mods. Do not deploy beta on a
   public server without protection for station areas.
2. **Override has no occupancy interlock and no second confirmation.** A player with `override` (or listed in
   `forceReleasePlayers`) can force a train past a red signal even if the next section is occupied. Restrict `override` grants and
   treat them as operator-level trust.
3. **Read-only commands and status are open to any player** (rate-limited only). `/cts trains`, `/cts stations`, `/cts getcrn`,
   `/cts getsch` and train status/circuit info expose train names, station lists and CRN line/circuit data to all players. This is
   intentional for usability; do not enable on a server where that information is sensitive.
4. **The audit log is partial and not tamper-evident.** See the coverage table above; permission changes and `/cts route` are not
   recorded, and someone with filesystem/console access can edit the file. Use it as one signal among server logs.
5. **Clipboard consent is a client-side protection for 0.1.0+ clients only.** Old clients (≤ 0.0.12) do not prompt; singleplayer
   and the map-menu one-shot consent skip the prompt; after Allow the client writes/sends what the server requested. Users should
   only play with and grant clipboard access to servers they trust, and should not keep secrets on the clipboard.
6. **The ComputerCraft peripheral is readable by anyone with access to a computer attached to the station.** It is read-only (no
   dispatch, no schedule writes) but exposes train status and CRN circuit info. No permission check is performed; physical access
   to the station/computer is the trust boundary.
7. **Permission holders and OPs are trusted within their permissions.** There is no per-action approval, no four-eyes check and no
   limit on how often a permitted player may dispatch/override beyond the specific throttles listed. Revoke permissions you no
   longer want; review `/cts perm list` periodically.
8. **No anti-cheat, no client hardening beyond clipboard consent, no encryption.** The server is trusted with gameplay authority;
   a malicious server can ask the client to write clipboard text (prompted) and can send state that the client displays. Schedule
   JSON, audit entries and configs are not encrypted. Client-side UI, caches and local config are not security boundaries.
9. **Not every action is rate-limited.** Only the read-only commands, status requests, door-radius actions and clipboard requests
   have the throttles listed above. Dispatch/override/schedule actions rely on permission checks.
10. **Startup config agreement is only warned about, not enforced.** `registerDoorCloseCondition` and `registerDepartureCountdown`
    must match on both sides; mismatch can make schedules using `door_close_delay` unreadable or the countdown render incorrectly.
    The capability handshake warns; it cannot fix the mismatch.
11. **Third-party mods are outside this policy.** Create, CRN, DragonLib, Xaero, JourneyMap, CC:Tweaked and Steam 'n' Rails have
    their own security models and reporting processes.
12. **Beta software.** No guarantee of data integrity; back up worlds. In particular, schedules that use `door_close_delay` cannot
    be read by versions ≤ 0.0.11 or by a side that disabled the condition.

## Operator hardening advice

- **Protect stations with land-claim / protection mods.** Because the door radius has no permission check, this is the only way to
  stop nearby players from changing it. Also restrict physical access to station blocks and control rooms.
- **Grant `override` sparingly** (most dangerous: it bypasses signal safety with no interlock), `dispatch` with care, and
  `schedule` only to trusted builders. Prefer per-player grants via `/cts perm grant` over the legacy `forceReleasePlayers` list;
  keep both lists short. Review `/cts perm list` periodically and revoke promptly; note that permission changes are not audited.
- **Upgrade all clients to 0.1.0+** so multiplayer clipboard access shows Allow/Deny. Remember that ≤ 0.0.12 clients do not prompt,
  and that `/cts getcrn`, `/cts getsch`, `/cts writesch` always prompt on 0.1.0+ in multiplayer.
- **Treat clipboard as sensitive.** Do not keep passwords or tokens on the clipboard while playing; on a server you do not fully
  trust, click Deny unless you initiated the operation yourself.
- **Treat the audit log as partial evidence.** Copy `<world>/create_trains_scheduling/audit.log` off the server (log shipping or
  backups), protect the world directory from unauthorised edits, and correlate with server logs (`logs/latest.log`) and OS/console
  access controls. Do not rely on it for compliance; it is not complete, not signed and not rotated.
- **Run a staging server for betas.** Back up worlds before upgrading and before enabling new condition types. Test `runClient` /
  `runServer` smoke checks (see [docs/TESTING.md](docs/TESTING.md)) before exposing a new build.
- **Keep startup config consistent.** Ensure `registerDoorCloseCondition` and `registerDepartureCountdown` match on client and
  server; use the capability handshake warnings as a signal. If unmodded clients must join, set `registerDepartureCountdown=false`
  on the server (the countdown becomes unavailable for everyone) and be aware that schedules using `door_close_delay` are
  unreadable by clients/servers where `registerDoorCloseCondition` is disabled or by versions ≤ 0.0.11.
- **Use whitelisting and normal server access control.** The mod does not manage logins. Restrict `/cts selftest` automatically
  (OP-only). Keep Create/CRN/DragonLib and map mods updated from their official sources.
- **Only install jars from the official release page / CI artifacts attached to this repository.** Check the SHA-256 in the
  release notes; jar redistribution is allowed under MPL-2.0, so verify provenance.
- **Operational assumptions:** the server's filesystem and console are trusted; the world directory, configs and audit log are
  protected by OS permissions and backups, not by this mod.

---

# 简体中文

**Create: Trains Scheduling** 是 Create 列车系统的服务端权威附属模组。本文说明：哪些版本会获得安全修复、如何私密报告漏洞、
本模组提供与**不提供**哪些保护，以及哪些风险是**按设计明确接受**的。

> 本文档英文在前、中文在后，两部分描述同一政策。若文字有出入，以英文表述与源代码实际行为为准。

## 支持的版本

安全修复**只提供给最新的已发布版本**。当前版本线是 `0.1.x` beta，从 `0.1.0-beta-1.21.1Neo-C6` 开始，当前发布为 `0.1.0a-beta-1.21.1Neo-C6`
（Minecraft 1.21.1 / NeoForge / Create 6）。

声明的依赖范围（`neoforge.mods.toml`）：NeoForge `[21.1.219,21.2)`、Create `[6.0.10,6.1)`、Xaero 世界地图 `[1.45.0,1.46)`、JourneyMap `[1.21.1-6.0.9,1.21.1-6.1)`（后两者为可选客户端集成）。
Create Railways Navigator 声明为 `[0.10.0-C6,)`，**没有数字上界**：CRN 旧版版本号 `1.21.1-beta-0.10.0-C6` 以 Minecraft 版本号开头，
按 Maven 语义大于任何 `0.10.x` / `0.11`，写成 `[0.10.0-C6,0.11)` 这类上界会拒绝 0.10.0。已测试 0.10.0-C6 与 0.10.1-beta；
使用更新的 CRN 构建前请先复测。FIFO 补偿由 `CrnVersion` 在运行时门控。

| 版本 | 是否支持 | 说明 |
| --- | --- | --- |
| 最新 `0.1.x` beta（`0.1.0a-beta-1.21.1Neo-C6`；包含 `0.1.0-beta-1.21.1Neo-C6` 之后的修复） | ✅ 是 | 修复以新版本发布；只支持最新发布 |
| `0.0.x` alpha 版本（≤ `0.0.12-alpha-1.21.1Neo-C6`） | ❌ 否 | 请升级。旧客户端（≤ 0.0.12）也**不会**弹出剪贴板确认屏（见下文） |
| `main` / 未发布的构建 | ⚠️ 尽力而为 | 不是受支持的发布版本，随时可能不可用 |
| 第三方模组（Create、CRN、DragonLib、Xaero、JourneyMap、CC:Tweaked、Steam 'n' Rails） | — | 请向各自维护者报告 |

Beta 软件：请备份存档；在正式投入使用的服务器上安装新 beta 前先在测试服验证。

## 报告漏洞

**不要为疑似安全漏洞开公开 issue、PR 或 discussion。** 公开报告可能在修复发布前就暴露给攻击者。

- **首选：** 在本仓库的 GitHub 私密 [Security Advisory](https://github.com/plants13/Create-Trains-Scheduling/security/advisories/new) 中报告。
- **备选：** 通过 GitHub 直接联系维护者（`@plants13`）。如果无法建立私密渠道，可以只开一个**不含任何细节**的公开 issue 请求私密联系方式——
  不要写复现步骤、影响细节或 PoC。

请尽量提供：

- 本模组版本（准确文件名或 `0.1.0a-beta-1.21.1Neo-C6` 等），**客户端与服务端各自**的版本以及是否一致；
- Minecraft、NeoForge、Create、CRN、DragonLib 版本；若安装，地图模组（Xaero / JourneyMap）、CC:Tweaked、Steam 'n' Rails；
- 单人、局域网还是专用服务器；报告者是否为 OP、是否被授予权限，还是普通玩家；
- 清晰的复现步骤、预期与实际行为、你认为的影响；
- 日志（`logs/latest.log`、`crash-reports/`），相关时附 `<world>/create_trains_scheduling/audit.log` 片段，以及可选的 PoC。

请隐藏个人数据（IP、token、私聊、世界种子、敏感玩家名），不要附真实存档或凭据。不要在你没有所有权或书面许可的服务器/玩家身上测试。

处理方式：这是一个小型的单人维护项目，没有付费安全团队，也没有保证的响应时限（SLA）。报告按尽力而为处理；确认有效的报告会在最新版本线修复，
并可在发布说明中致谢（如你愿意）。公开披露前请给修复留出时间（协调披露）。第三方模组的漏洞请报告给对应维护者。

**范围内的例子：** 绕过权限校验；绕过开门半径 payload 的 64 格/已加载区块校验或半径钳制；在 0.1.0+ 客户端绕过剪贴板确认流程；
通过时刻表 JSON 执行代码或命令；用构造的 payload 使服务端崩溃或损坏数据；客户端未经同意泄露剪贴板内容的缺陷。
**按设计不属于漏洞（不在范围）：** 下文列出的[已接受风险](#已接受风险--非目标) —— 特别是"车站开门半径不做权限校验"与"override 无占用联锁"。
这些校验的**缺失本身**是刻意的；但**绕过确实存在的校验**仍然值得私密报告。

## 安全模型

### 信任边界与服务端权威

- 调度、越红灯、时刻表与权限判定由**服务端权威**决定。客户端只发送意图（`set_destination`、`set_route`、`grant_override`、
  `set_schedule_enabled`、`train_schedule_action` 等）；服务端在执行前重新检查权限、列车/车站是否存在、是否满足自动运行条件、
  配置上限、大小上限与状态。
- 客户端缓存（`PermissionCache`、`TrainStatusCache`、`CircuitInfoCache`）与菜单灰显**只用于界面**，服务端从不信任它们。
  修改过的客户端不会因此获得超出服务端许可范围的任何能力。
- 服务端不信任客户端看到的状态：菜单里显示的状态来自服务端（`train_status`、`circuit_info`）。
- 本模组从不把剪贴板内容当命令或代码执行。时刻表 JSON 只作为数据解析、校验，然后写入时刻表物品或列车运行时。

### 权限

- OP（权限等级 2）拥有全部权限（`dispatch`、`override`、`schedule`）。
- 其他玩家默认**没有任何权限**。由 OP 通过 `/cts perm grant <玩家> <dispatch|override|schedule>` 授予、`/cts perm revoke` 收回；
  整棵 `/cts perm` 命令树仅 OP 可用；`/cts perm list [玩家]` 查看已授予的权限。
- 授予记录按世界保存在 `SavedData`（`create_trains_scheduling_permissions`；NBT `Grants: [{Player: uuid, Mask: int}]`），重启后仍有效。
  只记录非 OP 的显式授予；OP 身份在每次检查时按服务端权限等级判定。
- 旧的公共配置 `forceReleasePlayers`（玩家名或 UUID，忽略大小写）等同于拥有 `override` 权限；OP 始终放行。
- 权限变更在服务端生效；若目标玩家在线，会把新的权限位推送到其客户端用于菜单灰显。无论客户端如何显示，服务端每次操作都会重新检查。

| 操作 | 所需权限 / 规则 |
| --- | --- |
| 设置目的地 / 规划并下发进路（地图菜单或 `/cts route`） | `dispatch` |
| 授予"通过下一个红灯"授权（地图菜单、`/cts override`、`grant_override`） | `override`（或 `forceReleasePlayers`） |
| `/cts override <train> [ticks]`（下一信号或限时） | `override`（或 `forceReleasePlayers`） |
| 停用 / 恢复 / 清除时刻表（`set_schedule_enabled`、`/cts clear`） | `schedule` |
| 通过地图菜单导出 / 导入列车时刻表、`/cts writesch` | `schedule` |
| `/cts perm ...` | OP（权限等级 2） |
| `/cts selftest` | OP（权限等级 2）；限频 |
| `/cts trains`、`/cts stations`、`/cts getcrn`、`/cts getsch` | 任意玩家（设计如此）；各限频为每个来源每条命令每秒 1 次 |
| `request_train_status`（菜单状态刷新） | 任意玩家（设计如此）；每玩家 200 ms 内至多 1 次 |
| 车站开门半径查询 / 设置（`station_door_radius_query` / `station_door_radius_set`） | **无权限校验** —— 见[已接受风险](#已接受风险--非目标) |
| ComputerCraft `cts_station` 外设 | 只读；无权限校验；任何能接触该车站/电脑的人都可以读取 |

### 越红灯授权刻意没有联锁

拥有 `override` 的玩家可以强制列车越过红灯，即使下一区段已被占用。`/cts override`、地图菜单按钮与 `grant_override` payload
都**没有占用检查**，也**没有二次确认**。授权有两种模式："下一信号"（列车实际通过信号边界后立即失效）与"限时"
（`/cts override <train> <ticks>`，1–72000 tick，到期自动失效）。授权只驻留内存，服务器停止时清空。

这是刻意的设计：权限本身就是防护，操作者应当知道自己在做什么。它是已记录的操作风险，不是缺陷。**绕过权限校验本身**仍然属于漏洞，请私密报告。

### 车站开门半径刻意不做权限校验

车站 GUI 中的开门半径控件（钳制在 0–256；0 表示不限制）通过 `station_door_radius_query` / `station_door_radius_set` 发往服务端，
并持久化在车站方块实体的 persistent data 中（`CtsDoorRadius`）。服务端接受**同一维度内、距已加载车站方块实体 64 格以内的任何玩家**的修改。
**没有权限检查，也没有审计记录**——这是既定设计。服务端仅做以下检查：

- 坐标在世界边界内且位于已加载区块（`isLoaded`；绝不强制加载区块）；
- 玩家距方块中心 ≤ 64 格；
- 每玩家每 100 ms 至多一次操作（静默节流）；
- 该位置的方块实体确实是 `StationBlockEntity`；
- 半径钳制在 0–256。

服务器所有者应使用领地/保护类模组保护车站。请**不要**声称"所有调度操作都经过权限校验"——开门半径是明确例外。
绕过 64 格/已加载区块检查或半径钳制仍属于应报告的漏洞；无权限检查本身是已接受的设计决定。

### 剪贴板确认与时刻表导入/导出（0.1.0+ 客户端）

时刻表 JSON 通过系统剪贴板交换。服务端可以请求客户端**读取**剪贴板（导入时刻表：`/cts writesch`、地图菜单"导入时刻表…"）或**写入**剪贴板
（导出：`/cts getcrn`、`/cts getsch`、地图菜单"导出时刻表"）。自 0.1.0 起，客户端在多人游戏中会对这些请求弹出确认屏：

- **提示是什么：** 标题为"Clipboard access request"的 `ConfirmScreen`，按钮 **Allow / Deny**，说明服务端是想读取剪贴板（你的剪贴板内容将被发送到服务端）
  还是写入剪贴板（你的剪贴板将被替换）。
- **何时出现：** 多人游戏中，每次服务端发起的剪贴板读取或写入都会弹出——包括直接输入 `/cts getcrn`、`/cts getsch`、`/cts writesch` 触发的请求。
- **例外（不弹屏）：**
  1. **单人游戏** —— 本地集成服务器视为可信，不弹屏；
  2. **地图菜单导入/导出** —— 在本模组地图菜单里点击"导出时刻表"、"导入并继续运行"或"导入并暂停"，即视为对**紧随其后的那一次**剪贴板访问的授权：
     一次性、约 10 秒窗口（`ClientClipboardConsent`），被第一次剪贴板访问消费，登出时清空。若请求未在窗口内到达，或先到达的是别的请求，则照常弹确认屏。
- **拒绝（Deny）：** 客户端什么都不做——不读也不写剪贴板，不发送剪贴板内容；服务端的 pending token 自然过期（15 秒 TTL）。
  客户端提示"Clipboard read denied" / "Clipboard write denied"；写请求被拒时剪贴板保持不变。
- **旧客户端（≤ 0.0.12）不弹确认屏。** 它们收到服务端请求会直接读写剪贴板。下文的服务端控制仍然生效，但**没有用户确认**。
  请把客户端升级到 0.1.0+ 以获得确认屏。0.1.0 客户端连接旧服务端时，若 100 tick 内未收到能力握手会收到提示。
- **点击 Allow 之后：** 客户端执行服务端请求的操作。读请求：当前剪贴板文本被发送到服务端（仅当长度 ≤ 32767 字符）。
  写请求：客户端把服务端下发的文本写入剪贴板；提示文案把它描述为导出的时刻表 JSON，但客户端不会对写入内容做语义校验，
  因此只对你信任的服务器点击 Allow。剪贴板不是安全存储：游戏时不要把密码、token 等敏感内容留在剪贴板上。
- 前几次加入多人游戏时会有一条聊天提示（`clipboardAccessWarning`，默认 `true`；计数器 `clipboardAccessWarningsShown`，0–3；客户端配置）。

**服务端对剪贴板读入内容的所有控制**（与客户端是否弹屏无关）：

- 玩家必须**当前**仍拥有 `schedule` 权限（发起请求时检查一次，内容回传时再检查一次）。
- 请求按玩家、按功能各自只有一个 pending token：**一次性使用**、**15 秒 TTL**、**每玩家 2 秒冷却**（`ClipboardExchange`）。
  token 不匹配或过期即被拒绝；登出与服务器停止时清空 pending 与冷却记录。列车时刻表导入的 token 还绑定了列车 ID 与请求时选择的暂停标志。
- 内容到达时写入目标必须仍然有效：主手仍是 `ScheduleItem`（手持编辑器路径），或列车仍然存在（列车路径）。
- JSON 文本上限 **32767 字符**；客户端对超长文本直接拒绝发送，服务端也会再次拒绝。
- 根必须是 JSON 对象；`NbtJson` 解码拒绝 `TAG_End`、混合类型列表、深度超过 24、键长超过 128、数组/列表超过 4096、未知类型标记；
  随后 `ScheduleJsonValidator` 执行下一节的限制。
- 时刻表必须能被 `Schedule.fromTag` 反序列化且至少包含一个条目。
- 文本严格作为数据处理：从不求值、从不作为命令执行、从不用于选择任意文件或类。无效输入只返回本地化错误与一条 debug 日志（不记录剪贴板原文）。
- 导出路径（`/cts getcrn`、`/cts getsch`、列车导出）同样先检查通道与 32767 字符上限，再发送 `editor_json`。

**能力握手：** 登录时，若客户端支持，服务端发送 `server_capabilities`（协议版本、模组版本、是否注册了 `door_close_delay` 与倒计时显示源）。
新客户端会与自身的 `registerDoorCloseCondition` / `registerDepartureCountdown` 对比并在不一致时提示；若服务端是旧版或 100 tick 内未发来能力包，
客户端会提示服务端可能较旧。若服务端启用了关门条件，而对方只有旧的剪贴板通道（即 ≤ 0.0.12 的本模组客户端），服务端会发送一条"客户端看起来较旧"的聊天提示。
这些只是信息提示，不是强制措施。

### 校验与上限

| 控制项 | 上限 / 规则 |
| --- | --- |
| 剪贴板 JSON 总长 | 32767 字符（客户端发送前检查一次，服务端再检查一次） |
| 时刻表条目数 | 1–64 |
| 每条目条件"列"数 | ≤ 8 |
| 每列条件数 | ≤ 16 |
| 指令 / 条件 ID | 必须已注册在 Create 的 `Schedule.INSTRUCTION_TYPES` / `Schedule.CONDITION_TYPES`；未知 ID 拒绝 |
| 时刻表 NBT 内字符串 | 每个 ≤ 256 字符；拒绝 `§` 与 `< 0x20` 控制字符 |
| NBT 深度 / 节点数 | 校验器全量扫描：深度 ≤ 16、节点 ≤ 20000；解码器：深度 ≤ 24、键 ≤ 128、数组/列表 ≤ 4096、列表元素同类型 |
| 路线长度 | payload 编解码 ≤ 512 个车站 UUID；`Config.maxRouteStations` 1–512（默认 64）由命令与 payload 处理处校验 |
| 越红灯命令时长 | `/cts override <train> <ticks>` 为 1–72000 tick |
| 车站开门半径 | 钳制 0–256；仅已加载区块且 64 格内；每玩家 100 ms 节流 |
| 状态查询 | 每玩家 200 ms 1 次 |
| 只读命令（`trains`、`stations`、`getcrn`、`getsch`、`selftest`） | 每来源每命令每秒 1 次 |
| 剪贴板请求冷却 / token | 每玩家 2 秒 / 15 秒一次性 token，每功能每玩家一个 pending |
| 网络通道检查 | 服务端 → 客户端每次发送前 `ChannelCheck.canSendTo`；客户端 → 服务端每次发送前 `ClientChannelCheck.canSendToServer` |
| payload 注册 | 全部 16 个 payload 均以 `optional()` 注册，没有对应通道的对端不会被发送 |

### 审计日志

- 位置：`<world>/create_trains_scheduling/audit.log`（世界根目录下；随存档备份/删除；**不是** `SavedData`）。每行一个 JSON 对象，同步追加：
  `{"time":"<Instant>","actor":"<玩家名或 console>","actorId":"<uuid 或空>","action":"...","train":"<uuid 或空>","detail":"...","ok":true|false}`。
  字符串会转义（引号、反斜杠、换行、制表符、其它控制字符）。写入失败只在服务器日志打警告，不影响游戏逻辑。
- **覆盖是部分的**，不要把它当作完整记录。截至 0.1.0：

| 已记录 | 来源 |
| --- | --- |
| `set_destination` | 地图 `set_destination` payload |
| `set_route` | 地图 `set_route` payload |
| `override`（`next_signal`） | 地图 `grant_override` payload；`/cts override <train>` |
| `override`（`timed_ticks=N`） | `/cts override <train> <ticks>` |
| `resume_schedule` / `disable_schedule` | `set_schedule_enabled` payload；`disable_schedule` 另来自 `/cts clear <train>` |

| 未记录 | 原因 |
| --- | --- |
| `/cts route`（单站或多站） | 未接入审计 |
| 权限授予/收回（`/cts perm`） | 未接入审计 |
| 车站开门半径修改 | 按设计不记录 |
| 列车时刻表导出/导入与剪贴板读写 | 未接入审计 |
| `/cts getcrn`、`/cts getsch`、`/cts writesch`、`/cts trains`、`/cts stations`、`/cts selftest` | 未接入审计 |

- 审计日志不签名、无防篡改、不轮转，写在服务端本地文件系统上；能接触世界目录或服务器控制台的人可以修改或删除它。审计失败按 fail-open 处理。
- 模组不会把剪贴板内容、token 等机密写入日志；被拒绝的原始 JSON 也不记录（仅 debug 日志里的异常文本与玩家名）。

### 其它保护

- **不新增方块与物品。** CC 外设挂在 Create 既有车站方块实体上；显示源绑定在 Create 既有车站方块上；开门半径存在既有车站方块实体的 persistent data 中。
- **软集成采取防御式实现：** Xaero mixin 仅在 `xaeroworldmap` 已加载时应用并有一次性失败闩锁；JourneyMap 插件只由 JourneyMap 自身加载并有闩锁；
  对不稳定的 CRN 调用做了 `try/catch` 降级。
- **CRN FIFO 补偿**（两个针对 Create/CRN 调度代码的 mixin）只在 CRN < 0.10.1 或版本号无法解析时应用；CRN ≥ 0.10.1 自行处理 FIFO，因此停用。
  这是兼容性门控，不是安全边界。
- **一次性路线追踪**按世界持久化（`create_trains_scheduling_oneoff`，`SavedData`），重启后仍能清理已完成的自动时刻表；损坏的 UUID 条目在加载时跳过。

## 已接受风险 / 非目标

以下各项是 0.1.0 **刻意且已文档化**的决定，不视为漏洞。仅仅复述这些行为的报告会按"设计如此"关闭；但绕过其中确实存在的检查仍然欢迎私密报告。

1. **车站开门半径不做权限校验、不写审计。** 距已加载车站方块实体 64 格内的任何玩家都可以修改该站的自动门半径。预期缓解方式：领地/保护类模组。
   不要在未保护车站区域的公开服务器上部署 beta。
2. **越红灯授权没有占用联锁、没有二次确认。** 拥有 `override`（或在 `forceReleasePlayers` 中）的玩家可以强制列车越过红灯，即使下一区段已被占用。
   请限制 `override` 的授予，把它当作管理员级信任。
3. **只读命令与状态对任意玩家开放**（仅限频）。`/cts trains`、`/cts stations`、`/cts getcrn`、`/cts getsch` 以及列车状态/交路信息会向所有玩家暴露
   列车名、车站列表与 CRN 线路/交路数据。这是为了可用性刻意为之；若这些信息敏感，请勿在该服务器启用。
4. **审计日志不完整且不防篡改。** 见上表；权限变更与 `/cts route` 不记录，能接触文件系统/控制台的人可以修改文件。请把它当作多个信号之一，结合服务器日志使用。
5. **剪贴板确认只是 0.1.0+ 客户端的客户端侧保护。** 旧客户端（≤ 0.0.12）不弹屏；单人游戏与地图菜单的一次性授权会跳过确认屏；
   点击 Allow 后客户端会按服务端请求写入/发送内容。用户应只与自己信任的服务器游玩并授权剪贴板，不要把机密留在剪贴板上。
6. **ComputerCraft 外设对任何能接触该车站所连电脑的人可读。** 它只读（不能调度、不能写时刻表），但会暴露列车状态与 CRN 交路数据。
   没有权限校验；对车站/电脑的物理接触就是信任边界。
7. **权限持有者与 OP 在其权限范围内受信任。** 没有逐操作审批、没有双人复核，除上文列出的具体节流外，也没有对已授权玩家调度/越红灯频率的限制。
   不再需要的权限请及时收回；定期查看 `/cts perm list`。
8. **没有反作弊、没有剪贴板确认之外的客户端加固、没有加密。** 服务端在游戏逻辑上受信任；恶意服务端可以请求客户端写剪贴板（会弹确认屏）并发送供客户端显示的状态。
   时刻表 JSON、审计记录与配置均不加密。客户端 UI、缓存与本地配置不是安全边界。
9. **并非所有操作都有限频。** 只有上文列出的只读命令、状态查询、开门半径与剪贴板请求有节流；调度/越红灯/时刻表操作依赖权限校验。
10. **启动配置一致性只提示、不强制。** `registerDoorCloseCondition` 与 `registerDepartureCountdown` 两端必须一致；不一致会导致使用 `door_close_delay`
    的时刻表无法读取或倒计时显示异常。能力握手只会提示，不能修复不一致。
11. **第三方模组不在本政策范围内。** Create、CRN、DragonLib、Xaero、JourneyMap、CC:Tweaked、Steam 'n' Rails 有各自的安全模型与报告流程。
12. **Beta 软件。** 不保证数据完整性；请备份存档。特别是使用 `door_close_delay` 的时刻表无法被 ≤ 0.0.11 的版本或关闭该条件的一端读取。

## 运维加固建议

- **用领地/保护类模组保护车站。** 开门半径没有权限校验，这是阻止附近玩家修改它的唯一方式；同时限制对车站方块与控制室区域的物理接触。
- **谨慎授予 `override`**（最危险：绕过信号安全且无联锁）、审慎授予 `dispatch`，只把 `schedule` 给受信任的建筑者。优先用 `/cts perm grant` 逐人授权，
  而非旧的 `forceReleasePlayers` 列表；两张名单都尽量短。定期查看 `/cts perm list` 并及时收回；注意权限变更不在审计范围内。
- **把所有客户端升级到 0.1.0+**，以便多人游戏剪贴板访问显示 Allow/Deny。记住 ≤ 0.0.12 客户端不会弹屏，而 0.1.0+ 客户端在多人游戏中输入
  `/cts getcrn`、`/cts getsch`、`/cts writesch` 时总会弹确认屏。
- **把剪贴板当作敏感数据。** 游戏时不要把密码或 token 留在剪贴板；在不是完全信任的服务器上，除非是你自己主动发起的操作，否则点击 Deny。
- **把审计日志当作部分证据。** 把 `<world>/create_trains_scheduling/audit.log` 复制到服务器之外（日志采集或备份），保护世界目录不被未授权修改，
  并与服务器日志（`logs/latest.log`）及系统/控制台访问控制结合分析。不要依赖它做合规；它不完整、不签名、不轮转。
- **Beta 阶段使用测试服。** 升级前、启用新条件类型前备份存档；在公开新构建前按 [docs/TESTING.md](docs/TESTING.md) 做 `runClient` / `runServer` 冒烟验证。
- **保持启动配置一致。** 确保客户端与服务端的 `registerDoorCloseCondition`、`registerDepartureCountdown` 相同；把能力握手的警告当作信号。
  若必须允许未安装模组的客户端进服，在服务端设 `registerDepartureCountdown=false`（所有人的倒计时不可用），并注意使用 `door_close_delay` 的时刻表在
  关闭 `registerDoorCloseCondition` 的端或 ≤ 0.0.11 版本上无法读取。
- **使用白名单与常规的服务器访问控制。** 模组不管理登录。`/cts selftest` 已自动限制为 OP；请从官方来源保持 Create/CRN/DragonLib 与地图模组更新。
- **只从官方 Release 页面 / 本仓库 CI 产物安装 jar。** 核对发布说明里的 SHA-256；MPL-2.0 允许再分发，因此请确认来源可信。
- **运维假设：** 服务器的文件系统与控制台受信任；世界目录、配置与审计日志由操作系统权限与备份保护，而不是由本模组保护。
