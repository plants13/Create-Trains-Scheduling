## Summary

<!-- What does this PR change and why? Link related issues (e.g. "Closes #123"). Keep it focused on one topic. -->

## Type of change

- [ ] Bug fix (no new feature)
- [ ] New feature
- [ ] Documentation / templates / CI only
- [ ] Refactor / internal cleanup (no intended behaviour change)
- [ ] Release PR (version bump + docs + changelog; see `docs/RELEASE.md`)

## Checklist

- [ ] `./gradlew build` passes locally (or in CI).
- [ ] `./gradlew runData --console=plain 2>&1 | tee selftest.log` passes: at least one `[CTS selftest] ... PASS`, no `FAIL` / `CRASHED`, no `InjectionError` / `Mixin apply failed`.
- [ ] `./gradlew test` passes, and new pure logic has unit tests under `src/test` (e.g. `NbtJson`, `ScheduleJsonValidator`, `CrnVersion`, `ClientClipboardConsent`).
- [ ] Player-visible text is in **both** `en_us.json` and `zh_cn.json` with matching keys and the same placeholders; no hard-coded user-facing strings were added to Java.
- [ ] A changelog entry is prepared for user-visible changes (only Added / Changed / Removed, bilingual 简体中文 + English; no status prose or internal notes). Maintainers merge it into `CHANGELOG.md` — see `docs/RELEASE.md`.
- [ ] No new blocks, items, entities or block entities were added.
- [ ] CI is green (the `test`, `compat` and `build` jobs must all pass before merge; `build` needs both `test` and `compat`).
- [ ] Docs updated where relevant: `docs/ARCHITECTURE.md` (mixins / payloads / data flow / audit coverage), `docs/TESTING.md` (manual checks / gaps), `COMPATIBILITY*.md` (protocol, registry or startup-config changes), `SECURITY.md` (security-relevant behaviour), `README*.md` (features / commands / config / permissions).
- [ ] Manual in-game checks were done for anything CI cannot cover (GUI, map overlays, doors, countdown, clipboard prompt, CC peripheral, CRN separation workaround, ...) and are described below.
- [ ] I did not commit local notes, `build/` or `run/` output, secrets, or personal paths.

## Testing performed

<!-- Commands run and results. For in-game checks list: singleplayer/multiplayer, map mod (Xaero/JourneyMap), CC:Tweaked / Steam 'n' Rails installed, CRN version, and what you verified. Paste the relevant selftest PASS lines if useful. -->

- Environment:
- Automated:
- Manual / in-game:

## Compatibility, permissions and security notes

<!--
- Wire protocol / registry / startup-config changes? -> update COMPATIBILITY*.md and say whether both sides must upgrade.
- New or changed server-side action? Which permission gates it, and is it audited? (Remember: station door radius is deliberately NOT permission-gated; override is deliberately without an occupancy interlock. Do not silently change these — discuss first.)
- New mixin? Target, injection point, require value, gate in CtsMixinPlugin; note which targets CI's -Dcts.verifyMixin does not load.
- Clipboard / schedule JSON changes? Confirmation flow and validation limits must still hold.
- New config keys or removed dead config keys? Update README config tables and release notes.
-->

## Screenshots / recordings

<!-- For UI, map overlay, door or countdown changes, if applicable. -->

## Related issues

<!-- Closes #... / Relates to #... -->
