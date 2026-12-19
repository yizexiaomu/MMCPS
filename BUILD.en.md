# Building and testing MMCPS

[简体中文](BUILD.md) · [Home](README.en.md) · [Test results](docs/testing-013.en.md) · [Historical results](docs/testing.en.md)

## Environment

Use a 64-bit JDK 17 and Python 3.10 or newer in the repository root. Set `JAVA_HOME` to the full JDK and put its `bin` first on PATH. Download helpers use curl. The Windows environment used JDK 17.0.3. For an offline build, place the matching files in `jars/160.8.jar`, `desktops/160.8.jar` and `r8.jar`. See [server hashes](servers.json) and [desktop hashes](desktops.json).

```shell
python tests/download.py server 160.8
python tests/toolchain.py
python build.py
python tests/dex.py
python tests/smoke.py 160.8
```

`python build.py server` needs no R8. `python build.py client` builds Java 8 classes and uses D8 from [R8 8.5.35](https://dl.google.com/dl/android/maven2/com/android/tools/r8/8.5.35/r8-8.5.35.jar), SHA-256 `4733945987ee0a840fafc34080b135259e01678412e07212b23f706334290294`. DEX targets API 21. The game can have higher OS requirements. The build embeds `locale/en.tsv` in both artifacts and uses original game resources for content names. The generated dictionary is temporary.

Find `MMCPS-Server-140-160.8.jar` and three `MMCPS-Client-*.jar` bands in `build/`. Copy a matching helper unchanged with a ZIP extension for Android. Internal IDs remain `coop-campaign-server` and `coop-tech-click`.

## 0.1.4-dev3 settings and in-flight recovery

Build both artifacts and prepare the game files first. See the [new controls](docs/expeditions.en.md) and [test commands](docs/testing-014-dev3.en.md). Pass the local dev2 balance revision server plugin path to `tests/upgrade_raid.py`.

## 0.1.4-dev2 joint assault tests

[Test results](docs/testing-014-dev2.en.md) · [Joint assault guide](docs/expeditions.en.md)

Build both artifacts and prepare the matching server and desktop JARs. Pass the previous server plugin as the optional second argument to reproduce the combat comparison. The test writes individual results to `build/assault-combat.csv`. Failure injection uses only test copies.

```powershell
python tests/assault_trial.py 10 /path/to/0.1.4-dev/MMCPS-Server-140-160.8.jar
python tests/joint.py 140
python tests/joint.py 157.4
$env:MMCPS_TEST_PROCESS = '1'
python tests/joint_buttons.py 160.8
$env:MMCPS_TEST_ROLLBACK = '1'
python tests/joint.py 160.8
Remove-Item Env:MMCPS_TEST_ROLLBACK
python tests/expedition.py 160.8 duel
python tests/expedition.py 160.8 siege
Remove-Item Env:MMCPS_TEST_PROCESS
```

## 0.1.4-dev process tests

[Process guide](docs/processes.en.md) · [Test scope](docs/testing-014.en.md)

Build the plugin and helper first. The full matrix requires `python tests/download.py server all`. Desktop scenarios need the matching desktop JARs and a working SDL/OpenGL environment. These examples use PowerShell. In a POSIX shell use `export MMCPS_TEST_PROCESS=1` and `unset MMCPS_TEST_PROCESS`.

```powershell
python tests/docs.py
python tests/processes.py 140 157.4 160.8
python tests/panel.py 160.8 process
python tests/operations.py process
python tests/upgrade.py /path/to/0.1.3/MMCPS-Server-140-160.8.jar
$env:MMCPS_TEST_PROCESS = '1'
python tests/smoke.py all
python tests/split.py 160.8 async
python tests/war.py 160.8 duel
python tests/war_atlas.py 160.8 siege
python tests/expedition.py 160.8 siege
python tests/mods.py 160.8
python tests/soak.py 180 12
python tests/soak_audit.py build/soak-MMDD-HHMMSS --minimum 180
Remove-Item Env:MMCPS_TEST_PROCESS
```

Replace `build/soak-MMDD-HHMMSS` with the directory printed by `soak.py`. This scenario starts twelve desktop clients, one coordinator and eleven child JVMs at once. Try smaller scenarios first. The failure test uses `jcmd` from a full JDK and terminates only children of its own temporary server. The operations test modifies a disposable copy of the plugin. For the optional SSH check, install OpenSSH and the Python package `asyncssh`, then run `python tests/node_loopback.py`. It uses loopback, temporary keys and an isolated configuration.

## Compatibility and multiplayer

```shell
python tests/download.py server all
python tests/download.py desktop 140 147 157.4 160.5 160.8
python tests/abi.py
python tests/serverabi.py
python tests/loader.py
python tests/smoke.py all
python tests/play.py 160.8 full
python tests/panel.py 160.8 desktop
python tests/panel.py 157.4 touch
python tests/panel.py 140 bare
python tests/panel.py 160.8 mixed
python tests/panel.py 160.8 settings
python tests/split.py 160.8
python tests/split.py 160.8 triple
python tests/split.py 160.8 async
python tests/cycles.py 160.8 5
python tests/cycles.py 140 4
```

Tests use disposable servers and client profiles. Desktop tests need SDL/OpenGL. Install the corresponding desktop and server JAR for each build you select. `triple` and `cycles` also require JDK `jcmd`. Panel modes cover desktop, SDL touch emulation, stock clients, mixed clients and settings. Repeat desktop checks for 140, 147, 160.5 or 160.8 as needed. Logs and screenshots go to `build/`. Fixtures can supply resources and trigger captures. Keep test commands and archives away from live servers.

## 0.1.3 operations and terrain

```shell
python tests/terrain.py 140 300
python tests/terrain.py 157.4 25
python tests/terrain.py 160.8 300
python tests/battle.py 140 146 147 153 154 157.4 160.5 160.8
python tests/operations.py
python tests/upgrade.py /path/to/older-server-plugin.jar
python tests/diagnostics.py 140
python tests/diagnostics.py 160.8
python tests/panel.py 140 ops
python tests/panel.py 160.8 ops
python tests/war_atlas.py 160.8 duel
python tests/war_atlas.py 160.8 siege
```

The terrain count caps the natural candidates after 12 artificial maps. A separate four-direction search tests a 5 × 5 placement footprint from the center, ore, distances and persistence of a placed belt every tenth map. `battle.py` checks both match modes and pause persistence. `operations.py` injects load, forces backup scheduling, blocks publication after debit and corrupts a test backup. Diagnostics vary the mod set between starts. The operations panel tests two SDL clients, one with the touch layout.

## PvP, expeditions and recovery

```shell
python tests/war.py 160.8 duel
python tests/war.py 160.8 siege
python tests/expedition.py 160.8 duel
python tests/expedition.py 160.8 siege
python tests/expedition.py 157.4 duel
python tests/expedition.py 140 siege
python tests/withdraw.py 160.8
python tests/recovery.py 140
python tests/recovery.py 160.8
python tests/mods.py 160.8
```

Test-only copies add `Fixture.java` or `Scenario.java` to create stock, units, blockades, shipment payloads, controlled delays or core losses. A pilot can be moved into open terrain to test capture. Recovery tests inject exceptions, blocked updates, damaged maps, pending commits and payment failures. The distributed build only compiles `src` or `client` plus `shared`.

`mods.py` generates Java, script and JSON content samples or accepts local mod paths after the version. For two clients, set `COOP_TEST_CONTENT` to the content archive and run `python tests/split.py 160.8 modded`. Optional `COOP_TEST_CLIENT_MODS` uses the operating system's PATH separator. Third-party archives are not distributed.

## Logistics, campaign paths and load tests

```shell
python tests/pads.py 147
python tests/pads.py 157.4
python tests/pads.py 160.8
python tests/journey.py serpulo
python tests/journey.py erekir
python tests/reload_journey.py /path/to/run
python tests/soak.py 180 12
python tests/soak_audit.py build/soak-TIMESTAMP --minimum 180
python tests/soak.py 3600 12
python tests/soak_audit.py build/soak-TIMESTAMP
```

`pads.py` supplies native buildings and checks imports, water, rotation, cooldown and persistence. See `build/pads-VERSION/`. Legacy routing uses the async split test. Journeys use scripted resources and combat assistance. See `build/journey-PLANET/TIMESTAMP/`. The reload test replaces the fixture with the delivery JAR in an isolated copy before checking every captured map.

The load test takes seconds and sector count. It raises the identity limit on the temporary server, disables automatic victory and waves, seeds 24 lines of 50 belts, 80 Flares, two advanced launch pads, one landing pad and an output belt per sector, and connects routes in a ring. Timing starts after all clients arrive. It samples roughly every 30 seconds, saves explicitly every five minutes, gathers, restarts and reopens each world. Rows contain sector, tick, players, belts, loaded belts, non-player units, active flag, items launched and descents started. The audit checks samples, connections, regrouping and recovery against the original log.

## Android

`python tests/androidhost.py` runs a temporary campaign and desktop peer for about 24 minutes and prints the port. The optional `--fdroid` flag allows custom builds on that test server. Import the matching ZIP, restart and join as Mobile. Append one command per line to `build/android-run/commands.txt`. Use `admin add Mobile`, prefix desktop actions with `PC ` and stop with `exit`. Change limits, open Onset, move, change home and regroup. Compare `multi list` with `PC stats`.

For pads use `python tests/androidhost.py --fdroid --pads`. Move the desktop peer with `PC /multi join serpulo 64`, wait for exports and redirect producers from the Android pad at Ground Zero. Use `scenario peek 170` to check both inventories.

## Implementation references

The in-process design draws on [MindustryY's sector runtime](https://github.com/UniverseEmbedded/MindustryY/blob/e564f37ae4bb854d3d037a25029e28387c61cd71/core/src/mindustry/campaign/shared/runtime/InProcessSectorRuntime.java), its [scheduler](https://github.com/UniverseEmbedded/MindustryY/blob/e564f37ae4bb854d3d037a25029e28387c61cd71/core/src/mindustry/campaign/shared/runtime/InProcessSectorScheduler.java) and [ArcY time handling](https://github.com/UniverseEmbedded/ArcY/blob/7f745d067cfc2cede0305e4d8c1a25482bcab29b/arc-core/src/arc/util/Time.java). MMCPS uses independent loaders and serial executors on a stock server. It bundles no patched engine classes.

Start with CampaignPlugin, Parallel, Room, Lane, SectorNet and TechClick. AtlasScreen and ParallelPanel provide map controls. CampaignAtlas checks sessions, revisions, permissions and targets. CampaignMenus provides native dialogs. The host coordinates connections, permissions, research and durable writes. See the [license](LICENSE), [original build](https://github.com/Anuken/Mindustry/releases/tag/v160.8) and [engine source](https://github.com/Anuken/Mindustry/tree/v160.8).
