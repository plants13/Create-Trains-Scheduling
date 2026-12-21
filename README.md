# Create: Trains Scheduling

[![License: MPL-2.0](https://img.shields.io/badge/License-MPL--2.0-brightgreen.svg)](LICENSE)

A NeoForge 1.21.1 addon for [Create](https://github.com/Creators-of-Create/Create) that adds train
dispatch tools, integrated into [Xaero's World Map](https://www.curseforge.com/minecraft/mc-mods/xaeros-world-map)
and [JourneyMap](https://www.curseforge.com/minecraft/mc-mods/journeymap).

Current version: **0.1.0a-beta-1.21.1Neo-C6** (Minecraft 1.21.1 / NeoForge / Create 6). Maintenance fix for the first beta.

[简体中文](README_ZH.md)

## Quick start

1. Install this mod on **both** the client and the server, together with Create, Create Railways Navigator
   and DragonLib (see [Requirements](#requirements)).
2. On the client, install Xaero's World Map **or** JourneyMap.
3. Open the fullscreen map, hover a train (all its carriages highlight), left-click it and choose
   **Set destination…**.

Dispatch actions are validated by the server and checked against [permissions](#permissions), with one
deliberate exception: the **station door-radius setting is not permission-checked** — see
[Intentional exceptions and safety notes](#intentional-exceptions-and-safety-notes) and [SECURITY.md](SECURITY.md).

## Features

- **Map overlay** (Xaero's World Map and JourneyMap) — station markers and per-carriage train highlight;
  the overlay follows Create's own train map overlay toggle
- **Click a train on the map** to open the dispatch menu:
  - **Set destination** — pick a station on the map; the destination is dispatched by station UUID,
    so duplicate station names can never send the train to the wrong station
  - **Plan route** — click several stations in order and confirm; intermediate stations are *passed
    through without stopping* when Steam 'n' Rails is installed (falls back to normal stops otherwise).
    `/cts route` behaves the same way for multi-stop routes
  - **Allow passing next red signal** — event-based: the grant expires right after the train actually
    passes a signal. This is deliberately **without an occupancy interlock** — see the safety notes below
  - **Show status** — server-authoritative state (can run automatically / has schedule / paused /
    override state) plus CRN circuit data (line / terminus / category)
  - **Disable schedule** — manually placed schedules are only *interrupted* (paused and kept);
    auto schedules created by this mod are cleared
  - **Resume schedule** — continues an interrupted schedule
- **Departure countdown display source** — a display link source for station blocks: on a CRN Advanced Display
  (simple/rich text mode) it shows red countdown digits while a train waits, then a green line for 10 seconds
  after departure
- **Door Close Delay departure condition** — a custom wait condition, `create_trains_scheduling:door_close_delay`
  ("Door Close Delay"): the train closes its doors, waits the configured time, then departs. Its settings and
  defaults match Create's built-in Scheduled Delay (default 5 seconds), and it is shown with a train-door icon
  in the schedule. Put it in the last condition group of an entry. It only keeps *automatic* station
  doors closed while waiting; manual door control and elevators are unaffected. It can be disabled in the
  startup config; both sides must agree on that setting (see [Configuration](#configuration))
- **Train schedule import/export (GUI)** — on the map dispatch menu, export a train's live schedule (with
  runtime state) to the clipboard, or import one back and choose *import and continue* or *import and pause*;
  replacing an existing schedule always asks for confirmation. In multiplayer, clipboard access goes through
  the confirmation screen described under [Schedule editor](#schedule-editor-clipboard-workflow)
- **Schedule editor** — copy schedules and the editor catalog to/from the clipboard (`/cts getcrn`,
  `/cts getsch`, `/cts writesch`) and edit them in a bundled single-file browser editor. In multiplayer, every
  server-requested clipboard read or write is confirmed by the player (Allow / Deny) — see below
- **Station door radius** — set a radius in the station GUI (0-256, 0 = unlimited); carriages farther than that
  from the station block keep their doors closed automatically (manual opening still works). **Not
  permission-checked:** any player within 64 blocks of the station block entity can change it — see the
  safety notes below
- **Separation departure queue** — trains held by CRN train separation at same-named stations depart
  first-come-first-served at the configured interval
- **Permission system** — normal players can't dispatch by default; OPs grant per-feature permissions.
  Read-only commands are open to any player (rate-limited), and the station door radius is not permission-gated
- **Commands** — `/cts trains`, `/cts stations`, `/cts route`, `/cts override`, `/cts clear`, `/cts perm`,
  `/cts getcrn`, `/cts getsch`, `/cts writesch`, `/cts selftest`
- **ComputerCraft bridge** (optional) — a read-only `cts_station` peripheral on Create station blocks, exposing dispatch state and CRN circuit data to Lua (station/schedule data comes from Create's own `Create_Station` peripheral)
- **Languages** — English and 简体中文

## Requirements

| Component | Version |
| --- | --- |
| Minecraft | 1.21.1 |
| NeoForge | `[21.1.219,21.2)` — tested with 21.1.219 and 21.1.267 |
| Create | `[6.0.10,6.1)` — 6.0.10+ |
| Create Railways Navigator (CRN) | `[0.10.0-C6,)` — **hard dependency**; tested with 0.10.0-C6 and 0.10.1-beta. No numeric upper bound: CRN's old `1.21.1-beta-0.10.0-C6` version string sorts above `0.10.x` under Maven rules, so an upper bound would reject 0.10.0 — re-test before using newer CRN builds |
| DragonLib | 3.0.28+ (dependency of CRN; tested with 3.0.28 and 3.1.0-beta.2) |
| Xaero's World Map (optional, client) | `[1.45.0,1.46)` — 1.45.x |
| JourneyMap (optional, client) | `[1.21.1-6.0.9,1.21.1-6.1)` — 6.0.x |
| Steam 'n' Rails | optional, needed for pass-through waypoints (runtime detection only; not declared in `mods.toml`) |
| ComputerCraft / CC:Tweaked | optional, enables the `cts_station` peripheral |
| Java | 21 |

The exact ranges are declared in [`neoforge.mods.toml`](src/main/resources/META-INF/neoforge.mods.toml).
They cover the combinations that have been tested; Create, CRN and the map mods are version-sensitive, so
re-test before widening them.

### Version mixing (client and server on different versions)

Version mixing is supported from 0.0.3 onward, but features may be missing — see
[COMPATIBILITY.md](COMPATIBILITY.md) for the current matrix and upgrade advice. For 0.1.0 in particular:

- **0.0.8+ servers require 0.0.8+ clients** (with the mod installed): 0.0.8 registers an entry in one of
  Create's synced registries, so older clients (or clients without the mod) are rejected during registry sync.
  From 0.0.10 a server can lift that requirement with `registerDepartureCountdown = false` (the departure
  countdown then stops working for everyone).
- **0.1.0 adds a `server_capabilities` handshake** (server → client only; no new client-to-server payloads).
  A 0.1.0 server warns older clients in chat when `registerDoorCloseCondition` is enabled, and a 0.1.0 client
  warns if no capability information arrives within 100 ticks (the server is older than 0.1.0 or does not have
  the mod). A **0.1.0 client can still play on an older server**, and a 0.1.0 server accepts older clients
  subject to registry sync; the clipboard confirmation screen is local to 0.1.0+ clients.
- **Clipboard confirmation is 0.1.0+ only.** Clients 0.0.12 and older have no Allow/Deny screen and still
  read/write the clipboard automatically when the server asks. The server-side controls (permission, cooldown,
  token, size and structure limits) still apply.
- **`door_close_delay` needs a compatible side.** The condition was added in 0.0.12. Schedules that use it
  cannot be read by 0.0.11 or earlier, nor by any side with `registerDoorCloseCondition = false`; mixed
  versions may also display or edit those schedules incorrectly. Run the same version and the same startup
  settings on both sides.

## Installation

**Client** (needed for the map UI): Create, Create Railways Navigator, DragonLib, NeoForge, this mod,
and either Xaero's World Map or JourneyMap.

**Server**: Create, Create Railways Navigator, DragonLib, NeoForge, and this mod.
The map mods are client-side and do not need to be installed on the server.

Both sides should run the **same** version of this mod with the same startup config. **Since 0.0.8 the client
must have the mod installed as well, and it must be version 0.0.8 or newer**: 0.0.8 registers an entry in one
of Create's synced registries, so older clients (or clients without the mod) are rejected during registry sync.
Up to 0.0.7 a server-only installation was enough for commands and the ComputerCraft bridge. From 0.0.10 the
server can opt out of that registry entry with `registerDepartureCountdown = false`, allowing clients without
the mod to join at the cost of the departure countdown.

## Usage

### Map workflow

1. Open the fullscreen map (Xaero's World Map or JourneyMap).
2. Left-click a train (hover first — all its carriages get a yellow highlight).
3. Use the menu:
   - **Set destination…** → all stations get a yellow frame; click one to send the train there
   - **Plan route…** → click stations in order, confirm; intermediate stations are pass-through waypoints when
     Steam 'n' Rails is installed
   - **Allow passing next red signal** → grants a one-shot override (no occupancy check; use deliberately)
   - **Show status** → expands server-authoritative train state
   - **Disable / resume schedule** → pauses and keeps manually placed schedules; clears auto schedules
   - **Export schedule** / **Import schedule…** → clipboard workflow described below

`Esc` or right-click closes the menu / cancels station picking.

### Commands

| Command | Description | Access |
| --- | --- | --- |
| `/cts trains` | List trains with dispatch state | Any player (read-only; 1 s cooldown per source per command) |
| `/cts stations` | List station names | Any player (read-only; 1 s cooldown per source per command) |
| `/cts route <train> <station1,station2,...>` | Dispatch a one-off route. With Steam 'n' Rails installed, intermediate stations of a multi-stop route are passed through without stopping | `dispatch` |
| `/cts override <train> [ticks]` | Allow passing a red signal (no ticks = next signal; ticks = timed, 1–72000). No occupancy interlock — see the safety notes | `override` (or listed in `forceReleasePlayers`) |
| `/cts clear <train>` | Disable the train's schedule (manual schedules are kept) | `schedule` |
| `/cts perm grant <player> <dispatch\|override\|schedule>` | Grant a permission | OP only |
| `/cts perm revoke <player> <permission>` | Revoke a permission | OP only |
| `/cts perm list [player]` | List granted permissions | OP only |
| `/cts getcrn` | Copy the schedule-editor catalog (CRN lines / categories / stations) to the clipboard | Any player (read-only; 1 s cooldown; multiplayer shows a clipboard confirmation) |
| `/cts getsch` | Copy the held schedule item's JSON to the clipboard | Any player (read-only; 1 s cooldown; multiplayer shows a clipboard confirmation) |
| `/cts writesch` | Read schedule JSON from the clipboard into the held schedule item | `schedule`; multiplayer shows a clipboard confirmation |
| `/cts selftest` | Development self-test (writes diagnostics to the log) | OP only |

The read-only commands `/cts trains`, `/cts stations`, `/cts getcrn` and `/cts getsch` are usable by **any
player** by design, but are rate-limited to one request per second per command source; `/cts selftest` is
**OP only**; `/cts perm` (grant / revoke / list) is OP-only as well. `/cts route`, `/cts override` and
`/cts clear` still require their permission from the table above.

Examples (train names or UUIDs, stations separated by commas):

```text
/cts trains
/cts route "Orient Express" "Central,Harbour,Airport"
/cts override "Orient Express"       # next signal only
/cts override "Orient Express" 200   # timed (200 ticks = 10 seconds)
/cts perm grant Steve dispatch
```

### Schedule editor (clipboard workflow)

The external schedule editor works through the clipboard, without any new items or GUIs:

1. `/cts getcrn` — copies a JSON catalog of CRN lines / categories and all station names to the clipboard
   (use it as the dropdown data source in the HTML editor)
2. `/cts getsch` — copies the held schedule item as JSON to the clipboard
3. Edit the JSON with the bundled [`schedule-editor.html`](schedule-editor.html) (or by hand) and put it
   back on the clipboard
4. `/cts writesch` — reads the clipboard and writes it into the held schedule item

Both the client and the server need version 0.0.6 or newer so the clipboard channel exists; mixing
versions is covered in [COMPATIBILITY.md](COMPATIBILITY.md) and under [Requirements](#requirements).

The same JSON also works for **live trains**: the map dispatch menu has **Export schedule** and
**Import schedule...** entries. Exports include the current run step (Progress); imports require the
schedule permission and let you choose whether the train continues immediately or stays paused.
Train imports replace the schedule only after a confirmation.

**Security:** clipboard content is treated purely as untrusted JSON data — it is never executed as a
command or code. Since 0.1.0 the client protects the clipboard in multiplayer:

- In multiplayer, whenever the server asks the client to **read** the clipboard (import: `/cts writesch`,
  or **Import schedule…** in the map menu) or to **write** to it (export: `/cts getcrn`, `/cts getsch`, or
  **Export schedule**), the client shows an **Allow / Deny** confirmation screen. The clipboard is only read or
  written if the player allows it.
- There is no prompt in **singleplayer** (the integrated server is trusted), or for the **one request
  immediately following** an import/export click in our own map menu: that click is treated as consent for
  that request (one-shot, ~10-second window).
- **Deny** does nothing: no clipboard content is sent or written, and the server's pending token simply
  expires.
- **Clients 0.0.12 and older have no confirmation screen** and still read/write the clipboard automatically
  when the server asks; the server-side controls below still apply. Upgrade both sides to 0.1.0+ to get the
  prompt. On export, the client does not semantically validate the JSON it is asked to write, so only click
  Allow on servers you trust; do not keep secrets on the clipboard while playing.
- On the server side, before writing, the mod enforces the `schedule` permission, a 2-second per-player
  cooldown, a 15-second one-time token, the 32,767-character JSON size limit, entry/condition count limits,
  NBT depth/size limits, registered instruction/condition ids only, and string sanitization (no `§` or
  control characters).

### Permissions

Normal players have **no** dispatch permissions by default. OPs always have all of them. OPs can grant
the following per player (stored in the world save, survives restarts):

- `dispatch` — set destinations / dispatch routes
- `override` — allow passing red signals
- `schedule` — disable / resume / clear schedules, write schedule JSON from the clipboard, and import/export
  live train schedules

The legacy `forceReleasePlayers` config entry still counts as `override`.

#### Intentional exceptions and safety notes

These are deliberate design decisions, not oversights — see [SECURITY.md](SECURITY.md) for the full model.

- **Station door radius is NOT permission-checked and NOT audited.** The station GUI's radius control
  (0–256, 0 = unlimited) can be changed by **any player within 64 blocks of a loaded station block entity**.
  The server only checks that the position is loaded and within 64 blocks, that the block entity is a station,
  and clamps the radius to 0–256; the value is persisted on the station block entity. Server owners should
  protect stations with land-claim / protection mods.
- **Override has no occupancy interlock.** A player with the `override` permission (or listed in
  `forceReleasePlayers`) can force a train past a red signal even when the next section is occupied, and
  there is no second confirmation in `/cts override` or in the map menu button. This is intentional: the
  permission is the safeguard and the operator is expected to know what they are doing. Grant `override`
  only to trusted operators.
- **Read-only commands are open to any player** (`/cts trains`, `/cts stations`, `/cts getcrn`,
  `/cts getsch`), rate-limited to one request per second per command source; `/cts selftest` is OP-only.
- **The audit log is partial.** Some actions (network-layer dispatch, override, disable/resume schedule) are
  written to `<world>/create_trains_scheduling/audit.log` as JSON lines with the fields `time`, `actor`,
  `actorId`, `action`, `train`, `detail`, `ok`. Coverage is incomplete: for example `/cts route`, permission
  changes and door-radius changes are **not** audited. Do not treat the audit log as a complete record or as
  tamper-evident.

### Configuration

The common config file is `config/create_trains_scheduling-common.toml`:

| Option | Default | Description |
| --- | --- | --- |
| `debugLogging` | `false` | Log extra information about train schedule handling |
| `forceReleasePlayers` | `[]` | Players (name or UUID) allowed to force-release trains through red signals, even without OP. OPs always can. Also counts as the `override` permission |
| `maxRouteStations` | `64` | Maximum number of stations in a single route (command or map dispatch), 1–512 |

The client config file `config/create_trains_scheduling-client.toml` has `clipboardAccessWarning` (default
`true`): the first 3 multiplayer joins show a chat warning that the schedule import/export feature lets the
server request clipboard access. `clipboardAccessWarningsShown` (0–3) is the internal counter; set it to 3 to
stop showing the warning. Since 0.1.0 this chat warning is only a heads-up: in multiplayer every
server-initiated clipboard access still shows the Allow / Deny confirmation screen (except singleplayer and
the map-menu import/export click).

The startup config file `config/create_trains_scheduling-startup.toml` has two options. Both are read at
startup and require a restart, and **both sides must agree on them**:

| Option | Default | Description |
| --- | --- | --- |
| `registerDepartureCountdown` | `true` | Register the synced `create:display_source` entry for the station departure countdown. Set it to `false` on the server to skip that registry entry, which allows clients without this mod to join (the station departure countdown and its display links become unavailable). Available since 0.0.10; 0.0.8 – 0.0.9b always register the entry |
| `registerDoorCloseCondition` | `true` | Register the `create_trains_scheduling:door_close_delay` schedule condition in Create's static `Schedule.CONDITION_TYPES` table. Schedules store the condition by id, so client and server must agree: with this option disabled (or on a side that does not know the condition, i.e. 0.0.11 or earlier) schedules containing `door_close_delay` can no longer be read. Available since 0.0.12 |

### ComputerCraft bridge

With CC:Tweaked installed, every Create station block exposes a read-only peripheral of type
`cts_station` (no new blocks or items — it is attached to Create's own station block entity).

This peripheral only adds **dispatch-specific state that Create does not expose**. Station names, train
presence, schedules and the `train_imminent` / `train_arrival` / `train_departure` events are already
provided by Create itself — use Create's `Create_Station` peripheral for those.

```lua
local station = peripheral.find("cts_station")

station.getTrains()                 -- trains on this station's track network (dispatch state)
station.getTrains(true)             -- all track networks
station.getTrain("车名或UUID")       -- single train: paused / completed / autoSchedule / overrides / speed
station.getCircuit("车名或UUID")     -- CRN circuit: line / terminus / category
station.getVersion()
```

`getTrains()` returns an empty list while the station block is not bound to a valid track network yet (for
example right after placement or while its target track is unloaded); it no longer falls back to every
train. Call `getTrains(true)` if you need the list of all trains across networks.

The peripheral is **read-only** on purpose: dispatching still goes through the map UI / commands with
permission checks (the station door radius is the documented exception above).

## Tools

- [`schedule-editor.html`](schedule-editor.html) — standalone single-file browser editor for schedule JSON
  (bilingual Chinese/English); works with `/cts getcrn`, `/cts getsch` and `/cts writesch`. No server access,
  no pasted content is executed.
- [`COMPATIBILITY.md`](COMPATIBILITY.md) / [`COMPATIBILITY_ZH.md`](COMPATIBILITY_ZH.md) — client × server
  version compatibility matrix.
- [`CONTRIBUTING.md`](CONTRIBUTING.md) — how to build, test and contribute, plus coding conventions.
- [`SECURITY.md`](SECURITY.md) — security model, reporting a vulnerability, and accepted risks (English + 简体中文).
- [`CHANGELOG.md`](CHANGELOG.md) — user-visible changes per release (bilingual).
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — module map, data flows, mixin and payload inventory.
- [`docs/RELEASE.md`](docs/RELEASE.md) — release checklist and runbook (maintainers).
- [`docs/TESTING.md`](docs/TESTING.md) — what is covered automatically, what needs manual verification, and known gaps.

## Terminology

CRN's `createrailwaysnavigator:travel_section` instruction is officially localized as
**New Schedule Section** (official Chinese: 新建时刻表区段), and CRN's settings screen for it is
**Section Settings** (区段设置). The English word used by CRN is **Section**.

This project calls the same concept a **circuit** (交路) — see the `getCircuit` peripheral method and
the "CRN circuit" field in the train status menu. Both names refer to the same thing: this project's own
documentation uses "circuit", while UI labels taken from CRN keep CRN's official wording
("New Schedule Section" / 新建时刻表区段).

## Building

```bash
./gradlew build
```

The jar is written to `build/libs/create_trains_scheduling-0.1.0a-beta-1.21.1Neo-C6.jar`.

The verification stack:

- `./gradlew test` — JUnit 5 unit tests in ModDevGradle's unit-test (minecraft-junit) environment; no client
  or server is started. Currently **41 pure-logic tests**: `NbtJson` (14), `ScheduleJsonValidator` (15),
  `CrnVersion` (7), `ClientClipboardConsent` (4) and `ModDependencyRange` (1).
- `./gradlew runData` — data run with `-Dcts.selftest=true -Dcts.verifyMixin=true`: a JSON ↔ Schedule
  round-trip over 2 entries including the condition chain `create:delay → door_close_delay`, the validator
  accepting that sample, and CRN version parsing; a PASS line is logged as `[CTS selftest] ... PASS`. The
  mixin check force-loads 6 server-loadable target classes (`Train`, `Navigation`, `SignalBoundary`,
  `SignalEdgeGroup`, `ScheduleRuntime`, `SlidingDoorMovementBehaviour`) so injection failures surface as
  `InjectionError`. `./gradlew test` and `./gradlew runData` are best run before `./gradlew build` if you
  want the individual logs.
- `./gradlew build` — compiles, runs the unit tests and builds the jar.

CI ([`.github/workflows/build.yml`](.github/workflows/build.yml)) has three jobs:

- `test` — `./gradlew test` plus `runData` self-tests (fails on `FAIL` / `CRASHED` / `InjectionError`);
- `compat` — `runData` against CRN 0.10.0-C6 (expects the station FIFO workaround to be **enabled**) and
  CRN 0.10.1-beta (expects it to be **disabled**; the 0.10.1 Modrinth version id is `yutkbx5l`, 0.10.0 is
  `rlsRwxq3`);
- `build` — needs `test` and `compat`, builds the jar, renames it with the 7-character commit suffix
  (`<mod_id>-<core>+<sha><rest>.jar`) and uploads the artifact.

**What the automation does not cover:** client-side GUI and map overlays (Xaero / JourneyMap), the actual
in-game behaviour of station door radius and door-close timing, the departure countdown rendering, CC Lua
calls, and multiplayer permission / clipboard flows. These are verified manually (see the scope in
[docs/TESTING.md](docs/TESTING.md) and the [release smoke-test template](.github/ISSUE_TEMPLATE/release_smoke_test.md));
automated checks cover only pure logic and server-side self-tests.

## Known limitations (beta 0.1.0)

- **Deliberate exceptions / accepted risks** (see [SECURITY.md](SECURITY.md)):
  - Station door radius is not permission-checked or audited — any player within 64 blocks of a loaded
    station block entity can change it; protect stations with land-claim / protection mods.
  - Override (`/cts override`, the map-menu button and the `grant_override` payload) has no occupancy
    interlock and no second confirmation; a holder of `override` can send a train into an occupied section.
  - Clipboard confirmation exists only on 0.1.0+ clients; 0.0.12 and older clients still read/write the
    clipboard automatically when the server asks (server-side checks still apply).
- **`door_close_delay` is not readable everywhere.** Schedules using the condition cannot be read by
  0.0.11 or earlier, or by a side where `registerDoorCloseCondition = false`; mixed versions can display or
  edit them incorrectly. Run the same version and startup config on both sides.
- **Automated verification is limited.** Unit tests cover pure logic and `runData` covers JSON round-trip,
  validator acceptance, CRN version parsing and 6 server-loadable mixin targets; in-game behaviour still
  depends on manual acceptance (see [docs/TESTING.md](docs/TESTING.md)).
- When a station name is duplicated on a train's track network, a single destination falls back to
  exact navigation (Create/CRN schedule displays will not show that trip), while multi-stop routes
  refuse to dispatch until the affected station is renamed.
- Pass-through waypoints require Steam 'n' Rails; without it intermediate stations are normal stops
  (both in `/cts route` and in the map's plan route).
- Beta software: back up your worlds.

## Troubleshooting

- **No dispatch menu or station markers on the map** — install Xaero's World Map or JourneyMap on the
  client, and make sure Create's own train map overlay is enabled (this mod follows Create's toggle).
- **Menu opens but actions are denied** — normal players have no permissions by default. An OP must run
  `/cts perm grant <player> dispatch` (and/or `override`, `schedule`).
- **`/cts getcrn`, `/cts getsch` or `/cts writesch` does nothing / reports a missing client channel** —
  the client must run 0.0.6+ with this mod installed; see [COMPATIBILITY.md](COMPATIBILITY.md).
- **The clipboard confirmation screen was denied, or nothing happened after allowing it** — denying leaves
  the clipboard untouched and sends nothing; the server's pending token expires after 15 seconds, so run the
  command again and choose Allow. In multiplayer `/cts writesch` asks to *read* the clipboard, while
  `/cts getcrn` and `/cts getsch` ask to *write* to it. Import/export from our map menu skips the prompt for
  that one request; clients 0.0.12 and older never show it.
- **Chat warning about Door Close Delay** — one of the following appears when the two sides disagree:
  - *"'Door Close Delay' condition setting differs: client …, server …"* — `registerDoorCloseCondition`
    differs between client and server. Set the same value in `create_trains_scheduling-startup.toml` on both
    sides and restart.
  - *"Your client is older than 0.1.0 (it did not provide the capability handshake)…"* — the client is 0.0.12
    or older; it has no clipboard prompt, and a 0.0.11-or-older client cannot read schedules using
    `door_close_delay`. Update the client to the server's version (0.1.0a-beta).
  - *"No capability information received from the server"* — the server is older than 0.1.0 or does not have
    the mod. Schedules using `door_close_delay` may not display correctly; update both sides to 0.1.0a-beta.

  In all cases, keep both sides on the same version with the same `registerDoorCloseCondition` (and
  `registerDepartureCountdown`) values; schedules using `door_close_delay` may be unreadable otherwise.
- **A train was sent into an occupied section after an override** — override is intentionally without an
  occupancy interlock and has no second confirmation. Grant `override` only to trusted operators and use it
  deliberately; see [SECURITY.md](SECURITY.md).
- **A train goes to the wrong station / a route is refused** — stations with the same name on one track
  network are ambiguous; rename one station or use multi-stop routes.
- **Intermediate stations stop the train** — pass-through waypoints need Steam 'n' Rails.
- **A read-only command says it is on cooldown** — `/cts trains`, `/cts stations`, `/cts getcrn` and
  `/cts getsch` are limited to one request per second per command source; wait a moment and retry.
- **A station's door radius changed unexpectedly** — the door radius is not permission-checked; any player
  within 64 blocks of the station block entity can change it. Use a land-claim / protection mod.

## Credits

- [Create](https://github.com/Creators-of-Create/Create) — train, schedule and railway systems
- [Create Railways Navigator](https://github.com/MrJulsen/Create-Railways-Navigator) — line/category data
  and circuit information (hard dependency)
- [DragonLib](https://github.com/MrJulsen/DragonLib) — CRN dependency
- [Steam 'n' Rails](https://github.com/Layers-of-Railways/Railway) — pass-through waypoints
- [Xaero's World Map](https://www.curseforge.com/minecraft/mc-mods/xaeros-world-map) and
  [JourneyMap](https://www.curseforge.com/minecraft/mc-mods/journeymap) — map integration
- [CC:Tweaked](https://github.com/cc-tweaked/CC-Tweaked) — ComputerCraft bridge

## Reporting issues

Please use the issue forms in [`.github/ISSUE_TEMPLATE`](.github/ISSUE_TEMPLATE) (bug report or feature
request) and include:

- this mod's version, plus the Minecraft / NeoForge / Create / Create Railways Navigator / DragonLib versions
- client and server mod versions, if they differ
- singleplayer or multiplayer, and which map mod is installed
- other installed mods, and whether the problem still happens with only the required dependencies
- steps to reproduce and the expected result
- `logs/latest.log` and any crash report from `crash-reports/`

**Security vulnerabilities:** do **not** open a public issue — report them privately as described in
[SECURITY.md](SECURITY.md) (GitHub Security Advisory or the maintainer). The accepted risks listed there
(door radius not permission-gated, override without an occupancy interlock) are intentional and not
vulnerabilities.

## License

This project is licensed under the **Mozilla Public License 2.0** — see [LICENSE](LICENSE).

Third-party components and their licenses are listed in [NOTICE](NOTICE).

### About redistributing the jar

MPL-2.0 already permits anyone to distribute this project's source code or compiled artifacts,
including bundling them into modpacks or mirroring them elsewhere, without asking for permission.
Please keep the link to this repository (i.e. how to obtain the source) and the third-party
notices in [NOTICE](NOTICE).

`LICENSE` and `NOTICE` are also shipped inside the jar under `META-INF/`.
