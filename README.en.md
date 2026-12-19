# Mindustry Multithreaded Campaign & PvP Server (MMCPS)

[简体中文](README.md) · **English** · **[Download v0.1.4-dev3 prerelease](https://github.com/yizexiaomu/MMCPS/releases/tag/v0.1.4-dev3)** · **[Stable v0.1.3](https://github.com/yizexiaomu/MMCPS/releases/tag/v0.1.3)** · [Operations guide](docs/operations.en.md) · [Test coverage](docs/testing-014-dev3.en.md) · [Roadmap](ROADMAP.en.md)

[Getting started](docs/guide.en.md) · [Landing pads](docs/landing-pads.en.md) · [Campaign PvP](docs/pvp.en.md) · [Expeditions](docs/expeditions.en.md) · [Recovery and mods](docs/recovery.en.md) · [Build and test](BUILD.en.md) · [Earlier tests](docs/testing.en.md)

> **The downloads below are for the 0.1.4-dev3 prerelease.** It includes separate JVMs, joint assaults and the balance fixes from earlier builds. Stop the server and back up all of `config` before upgrading. If you downgrade, restore that backup. Older versions cannot safely load in-flight orders.

> **dev3 expedition settings** retain the dev2 balance fixes. Points per shipment, initial reinforcement cooldown, transit time and attack warnings all default to off. Admins can open **PvP → Match settings → Expedition settings → Next**. Use `/war flights` to check shipments and warnings. [Examples and returns](docs/expeditions.en.md) · [Test results](docs/testing-014-dev3.en.md)
>
> **Joint assaults in duel** combine troops from several loaded sectors. Under **PvP → Match settings → Expedition settings → Next → Duel assault batch limit**, select **Unlimited** or enter `/war exp attacksize unlimited`. The standard limit remains the default. See [deployment and reinforcements](docs/expeditions.en.md), [combat trials](docs/testing-014-dev2.en.md) and the [balance review and fixes](docs/balance-dev2.en.md).
>
> Open **Server management → Sector processes** or use `/campprocess mode process`. Threads remain the default. A policy change affects new and waking workers. Migrate or restart an active worker separately. See [process management](docs/processes.en.md) and [development results](docs/testing-014.en.md).

Play a shared campaign on a stock Mindustry dedicated server. Work on the same research tree, spread out across live sectors, or start a two-team Serpulo campaign. The client helper is optional. Players with an unmodified game can use chat commands and native menus.

**New in 0.1.3** · New duels have five-tile-wide routes from both starting bases to the center. Open `/campops` for sector sleep, pinned factories, adaptive scheduling, backups, profiling, mod diagnostics, chat, transfers, roles and launches from live sectors.

## Install

Remove the previous CoopCampaign and TechClick packages before upgrading. The internal mod IDs and save paths are unchanged.

1. Back up the entire `config` folder. Use Java 17 and a [stock dedicated server](https://github.com/Anuken/Mindustry/releases) matching your clients. Builds 140 through 160.8 share one [server plugin](https://github.com/yizexiaomu/MMCPS/releases/download/v0.1.4-dev3/MMCPS-Server-140-160.8.jar). Put it in `config/mods/` and remove older copies.
2. Run `java -jar server-release.jar`. Enter `campaign` at the console to start or resume. Grant an online player admin status with `admin add PlayerName` before splitting into sectors.
3. Join through **Play → Join Game**. For the map overlay and speed controls, install one matching helper below. Import a JAR on desktop or an unopened ZIP on Android, then restart the game.

| Game build | Desktop | Android |
| --- | --- | --- |
| 154–160.8 | [JAR](https://github.com/yizexiaomu/MMCPS/releases/download/v0.1.4-dev3/MMCPS-Client-154-160.8.jar) | [ZIP](https://github.com/yizexiaomu/MMCPS/releases/download/v0.1.4-dev3/MMCPS-Client-154-160.8.zip) |
| 147–153 | [JAR](https://github.com/yizexiaomu/MMCPS/releases/download/v0.1.4-dev3/MMCPS-Client-147-153.jar) | [ZIP](https://github.com/yizexiaomu/MMCPS/releases/download/v0.1.4-dev3/MMCPS-Client-147-153.zip) |
| 140–146 | [JAR](https://github.com/yizexiaomu/MMCPS/releases/download/v0.1.4-dev3/MMCPS-Client-140-146.jar) | [ZIP](https://github.com/yizexiaomu/MMCPS/releases/download/v0.1.4-dev3/MMCPS-Client-140-146.zip) |

Chinese is the default documentation and console language. English clients get English menus automatically. Use `/lang en`, `/lang zh` or `/lang auto` to change your preference. The host can use `camplang en` or `camplang zh` for console feedback. The base game's descriptions and some built-in help still use the game's language.

## Co-op controls

On desktop, press **N → Sectors** for the planet map and **J** for research. On Android, tap **Co-op**. Open **Settings** or type `/campsettings`. The server checks every action, including button presses. Omit the slash in the server console. Commands involving a particular player or team require an in-game player.

| Goal | In-game command | Access |
| --- | --- | --- |
| Map, research or sector menu | `/planetmap`, `/tech`, `/multi` | Players, subject to research policy |
| Research conveyor | `/research conveyor` | Authorized players |
| Set research policy | `/techperm all`, `/techperm view`, `/techperm admin`, `/techperm grant PlayerName` | Admin |
| Enable multi-sector play | `/multi on`, then `/multi open erekir 10` | Admin |
| Join an open sector | `/multi join erekir 10` or `/multi join home` | Players |
| Set home or adjust capacity | `/multi home erekir 10`, `/multi limit 4` | Admin |
| Pause a sector | `/multi pause erekir 10`, `/multi resume erekir 10` | Admin |
| Merge everyone at home | `/multi off home` | Admin |
| Change speed or pause | `/speed 2`, `/speed pause`, `/speed resume` | Admin by default, configurable with `/speedperm all` |
| Change difficulty or save | `/campdifficulty normal`, `/campsave` | Admin. Merge first for difficulty. Older builds use their defaults |
| View or set freight | `/camproute menu`, `/camproute status`, `/camproute frozenForest groundZero` | All can view. Admins set destination followed by source |

![Settings, freight and PvP on the sector panel](docs/controls-en.png)

Multi-sector play starts disabled. Home controls arrivals and reconnects. Changing home leaves current players where they are. Each extra sector runs on its own simulation thread, either in the original JVM or in a separate process. Players share one server port. Ordinary empty sectors pause and sleep after 300 seconds by default. Combat grace lasts 120 seconds. Pinned sectors can keep running. Saving, spending shared resources and travelling may still briefly block other activity. Start with two sectors at 1×. The default limit is four, including home, with a configurable range of two to twelve.

### Landing pads

On a modern planet, power and fuel an advanced launch pad at the origin. Run `/camproute groundZero frozenForest` to ship from Frozen Forest to Ground Zero. Select an item on a landing pad at the destination and connect water and an output belt. In 160.8, an empty, ready pad needs 1,500 water for a batch of 100. Arrival and cooldown each take about 2.5 seconds of game time. Same-item pads share one arrival timer and rotate priority.

The server combines rolling export rates from live and saved bases on the same planet. Live sectors exchange snapshots about every 12 frames, so the display can lag briefly. The game handles water use, landings, unloading and saves. No automatic deposit goes to the core. Paused sectors do not advance their buildings. To inspect the current sector, use `/camproute status` or open a landing pad with the new helper. Players without the helper can use `/camproute menu`.

Admins can choose **Redirect exports here** on a configured pad or use **Settings → Freight**. `/camproute select copper` opens confirmation. `/camproute gather copper` applies the change immediately. **Each matching base redirects all its exports**, including other items. Stop shipments with `/camproute off frozenForest`. Console commands omit the slash and target the server's original world.

Builds 140–146 and campaigns using legacy launch pads retain direct transfers and a saved overflow queue between live sectors. Unsettled direct transfers from older previews stay on hold under modern rules to prevent double delivery. These rules apply to cooperative play. PvP keeps its own expedition system.

Make backups before switching versions. Use `campsave` and `exit` before copying **all of config**, including settings, campaign files and match directories.

## Serpulo PvP

Open **Sectors → PvP** or type `/war`. Merge any active co-op sectors first. An idle server can start a match directly from the console. The co-op campaign and each match use separate saves. Players are assigned to the smaller team and retain their membership when reconnecting with the same identity.

- **Duel** starts two teams far apart in one randomly selected sector. Each gets a flat 29 × 29 starting area, equal local resource patches, 200 copper and 100 lead. The server favors open terrain and connects the two bases to the center with equal-length, five-tile-wide routes for ordinary conveyors. It clears rock and fills deep water where needed. Existing saves and siege maps are left intact. Enemy waves and AI bases are removed. Destroy every opposing core across the planet to win.
- **Siege** starts at Ground Zero. Yellow launches expeditions. Red controls existing enemy buildings and receives a core on maps without one. Yellow wins by holding Planetary Launch Terminal alone. Red wins by eliminating every yellow core.

| Match control | Command |
| --- | --- |
| Create a match | `/war start duel` or `/war start siege` |
| Starting tech for the next match | `/war tech starter` or `/war tech all`. Set siege defenders separately with `/war deftech starter` or `/war deftech all` |
| Maximum contested sectors | `/war fronts 2` (1–12). Dormant contested sectors still count |
| Additional copper and lead for the second team landing | `/war aid 0`, `250`, `500` or `1000` |
| Simultaneously loaded sectors | `/war limit 4` (2–12, shared with co-op) |
| Match pause | `/war pause on` and `/war pause off` |
| Save, stop, resume | `/war save`, `/war stop`, `/war resume`. Stopping disconnects everyone. Resume uses the latest match, preserves its saved pause state and requires the same game build |

Players can use `/war status`, `/war settings`, `/war stock`, `/war tree`, `/war cost conveyor` and `/war research conveyor`. Research uses local team inventory and is shared across that team's sectors. Main campaign destinations up to Planetary Launch Terminal cost resources based on difficulty. Adjacent sectors are also accessible. Expansion presets are excluded.

Use `/war targets` and `/war price shard` to plan a trip. Example commands are `/war launch groundZero shard copper=100 lead=50` and `/war join groundZero`. Core prices come from the game. A failed landing with no safe space is refunded. Launching leaves teammates in place. Recommended first trial settings are two fronts and 250 aid for duel, or one front with starter technology for both teams in siege. [Rules and balance options](docs/pvp.en.md).

## Scope and building

### PvP planet map and sector recovery

With the matching helper, press **N** or tap the globe below **PvP**. Pick a friendly sector to travel, or an eligible target to plan a launch. Admins can open **Match settings** and **Sector performance** from the map. Without the helper, use `/war`, `/planetmap` and `/campperf`.

The admin panel shows updates per second, mean and peak update time in milliseconds, units, buildings, input and output queues, heartbeat age and recovery count. Select a live sector on the map for periodic updates. Use `/campperf save erekir 10` or `/campperf retry erekir 10` for a single worker. Substitute the planet and sector ID from your own game. Omit the slash in the server console.

On a failed worker or 12 seconds without a heartbeat, co-op players return to the original server sector. They can rejoin after it recovers. PvP players return via the lobby. The server attempts recovery up to three times from committed data. Unsaved changes can be lost. A stuck primary thread, JVM failure, disk failure or unresolved shared transaction can still affect the entire game. Back up the whole `config` directory, including settings, hidden mirror files and PvP matches. Never mix individual maps from different saves. A regular full save can still wait for all healthy sectors.

### Content mods

Install compatible content mods and dependencies on both server and clients. Each worker loads a private copy of the host's enabled content through the game's Java, script and data loaders. Content indices and packet registrations must agree. Eligible mod planets appear in co-op. Their technology gates still apply. PvP targets remain on Serpulo. Technology trees that omit planet associations use a best-effort fallback.

Server management plugins stay with the coordinator. Global file access, native libraries, custom protocols, dedicated-server dependencies and unconventional technology trees may need additional work. The helper cannot make a mod load on an unsupported game build. A Java sample, a script mod, a JSON mod and two versions of Saturation Firepower were exercised. Other packs need their own validation. The original world and PvP lobby stay on the coordinator. Android packages include DEX. The earlier 0.1.2 development helper was tested on an Android 12 emulator. The PvP touch layout was exercised on desktop with touch input enabled.

Use JDK 17 and Python 3.10 or later. Run `python tests/download.py server 160.8`, `python tests/toolchain.py`, `python build.py` and `python tests/smoke.py 160.8`. Server-only builds can skip the toolchain step and use `python build.py server`. See [the build guide](BUILD.en.md) for further checks.

Released under [GPL v3](LICENSE). Game assets and names come from [Mindustry](https://github.com/Anuken/Mindustry) and [Arc](https://github.com/Anuken/Arc). [MindustryY](https://github.com/UniverseEmbedded/MindustryY) and [ArcY](https://github.com/UniverseEmbedded/ArcY) informed the in-process sector design.
