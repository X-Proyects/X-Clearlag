# X-Clearlag - Changelogs

## SpigotMC (BBCode)

```bbcode
[CENTER][B][SIZE=6][COLOR=#00BFFF]X-Clearlag v1.9 - CHANGELOG[/COLOR][/SIZE][/B][/CENTER]

[SIZE=4][B][COLOR=#2ecc71]✨ New Features[/COLOR][/B][/SIZE]
[LIST]
[*]✨ [B]Cross-Version Support (1.8.8 – 26.4)[/B] — Full compatibility across Spigot, Paper, and Folia on Java 8 through Java 25+, including automatic [ICODE]EntityType[/ICODE] alias resolution between legacy and 1.20.5–26.4 names (e.g. [ICODE]DROPPED_ITEM[/ICODE] ↔ [ICODE]ITEM[/ICODE], [ICODE]THROWN_EXP_BOTTLE[/ICODE] ↔ [ICODE]EXPERIENCE_BOTTLE[/ICODE], [ICODE]SNOWMAN[/ICODE] ↔ [ICODE]SNOW_GOLEM[/ICODE], [ICODE]SPLASH_POTION[/ICODE]/[ICODE]LINGERING_POTION[/ICODE] ↔ [ICODE]POTION[/ICODE]).
[*]✨ [B]X-API v1.7 Integration & Hot-Loading[/B] — Migrated configuration, localization, BossBar/ActionBar, cooldowns, title/sound dispatching, metrics, command tab filtering, and update checking to X-API v1.7 with automatic JAR download/extraction and instant in-memory loading.
[*]✨ [B]Dry-Run Preview Mode ([ICODE]/xcl preview [task][/ICODE])[/B] — Added a non-destructive preview command (permission [ICODE]xclearlag.admin.preview[/ICODE]) that scans entities without removing anything and lists total counts plus a top breakdown by type.
[*]✨ [B]Per-Chunk Soft Spawn Limiter[/B] — Added optional [ICODE]spawn-limiter[/ICODE] settings in [ICODE]config.yml[/ICODE] to cap total living mobs and same-type entities per chunk via [ICODE]CreatureSpawnEvent[/ICODE] while respecting ignored spawn reasons, protected types, and disabled worlds.
[*]✨ [B]Smart-Clear & Item Metadata Protections[/B] — Implemented chunk density thresholds ([ICODE]smart-clear[/ICODE]) along with [ICODE]protect-enchanted-items[/ICODE] (including enchanted books) and [ICODE]protect-lore-items[/ICODE].
[*]✨ [B]Reorganized [ICODE]config.yml[/ICODE] ([ICODE]code: 4[/ICODE]) & Full Sub-Permissions[/B] — Grouped settings into 8 clear numbered sections, aligned all task options consistently, added [ICODE]tps-check.consecutive-checks-before-trigger[/ICODE], and added granular [ICODE]xclearlag.admin.*[/ICODE] permission children in [ICODE]plugin.yml[/ICODE].
[/LIST]

[SIZE=4][B][COLOR=#e74c3c]⚙️ Bug Fixes[/COLOR][/B][/SIZE]
[LIST]
[*]⚙️ [B]Full Folia Region Thread Safety (1.20 – 26.4)[/B] — Scanned chunks on [ICODE]RegionScheduler[/ICODE] per chunk, snapshotted player positions on [ICODE]EntityScheduler[/ICODE], and dispatched [ICODE]/xcl inspect[/ICODE], [ICODE]/xcl clearchunk[/ICODE], [ICODE]/xcl tpchunk[/ICODE], and BossBar updates on their owning region/entity threads.
[*]⚙️ [B]Scanner Overflow & Optimization Wiring[/B] — Fixed integer overflow ([ICODE]Integer.MAX_VALUE * 100[/ICODE]) in [ICODE]EntityScanner[/ICODE], connected [ICODE]optimizations.chunks-per-tick[/ICODE] and [ICODE]optimizations.batch-size[/ICODE], grouped proximity snapshots per world, and made [ICODE]worlds.blacklist[/ICODE] case-insensitive.
[*]⚙️ [B]Manual Clear, TPS & Countdown Coherence[/B] — Enforced [ICODE]allow-specific[/ICODE], [ICODE]ignore-min-players[/ICODE], [ICODE]instant[/ICODE], and [ICODE]broadcast[/ICODE] options; fixed [ICODE]tps-check.interval[/ICODE] period and consecutive counter reset; and paired [ICODE][TITLE][/ICODE] + [ICODE][SUBTITLE][/ICODE] tags so subtitles no longer wipe titles.
[*]⚙️ [B]Safe Shutdown, Sound & Metrics Fixes[/B] — Prevented [ICODE]/stop[/ICODE] errors if X-API disables before X-Clearlag, avoided [ICODE]IncompatibleClassChangeError[/ICODE] on 1.21.3+ sounds via X-API [ICODE]SoundUtil[/ICODE], protected [ICODE]/xcl clearchunk[/ICODE] entities, guarded [ICODE]/xcl update[/ICODE] NPE, fixed [ICODE]Metrics#getAverageRemoved()[/ICODE] past 50 runs, and synced [ICODE]updates.notify-on-join[/ICODE] on [ICODE]/xcl reload[/ICODE].
[/LIST]
```

---

## Modrinth (Markdown)

```markdown
## 🚀 X-Clearlag v1.9 - Changelog

### ✨ New Features
- **Cross-Version Support (1.8.8 – 26.4)**: Full compatibility across Spigot, Paper, and Folia on Java 8 through Java 25+, including automatic `EntityType` alias resolution between legacy and 1.20.5–26.4 names (e.g. `DROPPED_ITEM` ↔ `ITEM`, `THROWN_EXP_BOTTLE` ↔ `EXPERIENCE_BOTTLE`, `SNOWMAN` ↔ `SNOW_GOLEM`, `SPLASH_POTION`/`LINGERING_POTION` ↔ `POTION`).
- **X-API v1.7 Integration & Hot-Loading**: Migrated configuration, localization, BossBar/ActionBar, cooldowns, title/sound dispatching, metrics, command tab filtering, and update checking to X-API v1.7 with automatic JAR download/extraction and instant in-memory loading.
- **Dry-Run Preview Mode (`/xcl preview [task]`)**: Added a non-destructive preview command (permission `xclearlag.admin.preview`) that scans entities without removing anything and lists total counts plus a top breakdown by type.
- **Per-Chunk Soft Spawn Limiter**: Added optional `spawn-limiter` settings in `config.yml` to cap total living mobs and same-type entities per chunk via `CreatureSpawnEvent` while respecting ignored spawn reasons, protected types, and disabled worlds.
- **Smart-Clear & Item Metadata Protections**: Implemented chunk density thresholds (`smart-clear`) along with `protect-enchanted-items` (including enchanted books) and `protect-lore-items`.
- **Reorganized `config.yml` (`code: 4`) & Full Sub-Permissions**: Grouped settings into 8 clear numbered sections, aligned all task options consistently, added `tps-check.consecutive-checks-before-trigger`, and added granular `xclearlag.admin.*` permission children in `plugin.yml`.

### ⚙️ Bug Fixes
- **Full Folia Region Thread Safety (1.20 – 26.4)**: Scanned chunks on `RegionScheduler` per chunk, snapshotted player positions on `EntityScheduler`, and dispatched `/xcl inspect`, `/xcl clearchunk`, `/xcl tpchunk`, and BossBar updates on their owning region/entity threads.
- **Scanner Overflow & Optimization Wiring**: Fixed integer overflow (`Integer.MAX_VALUE * 100`) in `EntityScanner`, connected `optimizations.chunks-per-tick` and `optimizations.batch-size`, grouped proximity snapshots per world, and made `worlds.blacklist` case-insensitive.
- **Manual Clear, TPS & Countdown Coherence**: Enforced `allow-specific`, `ignore-min-players`, `instant`, and `broadcast` options; fixed `tps-check.interval` period and consecutive counter reset; and paired `[TITLE]` + `[SUBTITLE]` tags so subtitles no longer wipe titles.
- **Safe Shutdown, Sound & Metrics Fixes**: Prevented `/stop` errors if X-API disables before X-Clearlag, avoided `IncompatibleClassChangeError` on 1.21.3+ sounds via X-API `SoundUtil`, protected `/xcl clearchunk` entities, guarded `/xcl update` NPE, fixed `Metrics#getAverageRemoved()` past 50 runs, and synced `updates.notify-on-join` on `/xcl reload`.
```
