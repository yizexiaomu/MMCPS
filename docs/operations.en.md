# MMCPS server operations

[Joint assaults](expeditions.en.md) · [dev2 combat and multiplayer results](testing-014-dev2.en.md)

[简体中文](operations.md) · [Getting started](guide.en.md) · [Roadmap](../ROADMAP.en.md) · [Recovery](recovery.en.md) · [Process management](processes.en.md) · [0.1.4-dev results](testing-014.en.md) · [0.1.3 results](testing-013.en.md)

## Installation and upgrades

Gather the team, run `campsave` and `exit`, or `war save` and `war stop` for PvP, then shut down. Back up the entire `config` directory, including hidden directories and `settings.bin`. Keep the game version and content dependencies unchanged for the first test.

Choose the [0.1.4-dev3 prerelease](https://github.com/yizexiaomu/MMCPS/releases/tag/v0.1.4-dev3) or [stable 0.1.3](https://github.com/yizexiaomu/MMCPS/releases/tag/v0.1.3). Use Java 17, an original dedicated server and one `MMCPS-Server-140-160.8.jar` in `config/mods`. Remove the older CoopCampaign plugin. The local 160.8 bundle includes `start-server.bat` and `start-server.sh`. Enter `campaign` in the console. Remove older TechClick helpers and use one [matching client archive](guide.en.md#optional-helper) per device. The original mod IDs, command names, protocol prefixes and save paths survive the rename.

Open **Sectors → Server management** on the planet map, **PvP → Server management** in a match or `/campops` on any client. Omit the slash in the console. Examples use build 160.8. Check your IDs with `/multi list`.

## Scheduling

Enable `/multi on` first. These lifecycle controls apply to co-op. Matches have separate residency and expedition rules.

| Command | Effect |
| --- | --- |
| `/camplife list` | Display the policy, resident sectors and target rates |
| `/camplife idle 300` | Sleep after 300 empty seconds by default. Use 5–86400 seconds or 0 to disable automatic sleep |
| `/camplife combat 120` | Let a recently vacated sector with waves or attacks keep fighting for 0–3600 seconds. It can be lost |
| `/camplife pin erekir 10 30` | Target 30 TPS when vacant. Choose 1–60, default 60 |
| `/camplife unpin erekir 10` | Restore ordinary empty-sector behavior |
| `/camplife adaptive on` | Enable automatic throttling, the default. Use `off` to disable |
| `/camplife sleep erekir 10` | Save and release an eligible empty worker, freeing a slot |
| `/camplife wake erekir 10` | Load a sleeping sector without transferring anyone |
| `/multi join erekir 10` | Wake an open sector if necessary and enter it. The management menu also lists sleeping sectors |

Occupied worlds target 60 TPS. Every half-second, adaptive scheduling checks frame load and heap use. Above 82% frame utilization or 86% of the heap limit it gradually reduces the ceiling for empty pinned workers. It raises the ceiling as pressure falls. This slows actual production in those sectors. Global and manual sector pauses take priority.

The original host handles networking and coordination, stays resident and can only be pinned at 60 TPS. Home, occupied, pinned, manually paused, failed and combat-grace sectors never sleep automatically. Ordinary empty worlds pause before sleeping. Sleeping worlds return to campaign turns. Production depends on build, planet rules, export averages, attacks and active campaign time. Real-world downtime alone creates no production.

Open sleeping sectors belong to this parallel session. Pins persist across restarts. The next `multi on` tries to restore pinned bases within the sector limit. If full, waking a worker first tries to save and release the least recently used eligible empty world. If no slot is available the player stays put.

## Backups and rollback

Choose **Server management → Save history**. A round begins every 15 minutes by default, processing at most one map per second. Each sector keeps eight generations. Reduced retention applies after the next successful backup for that sector.

| Command | Effect |
| --- | --- |
| `/campbackup interval 30` | Set minutes between rounds, 0–1440. Zero disables scheduled backups |
| `/campbackup keep 12` | Keep 2–100 generations per sector |
| `/campbackup save serpulo 64` | Create a generation immediately |
| `/campbackup list serpulo 64` | Show timestamps and IDs |
| `/campbackup restore serpulo 64 ID confirm` | Replace ID with the listed 13-digit generation to confirm a single-sector restore |

Empty the sector and settle legacy freight first. The host verifies game build, registry, sector identity and SHA-256, then saves the current state. **Only the selected map and sector data roll back.** Research, other sectors and completed transfers remain current. Restoring can duplicate or lose previously exported material. Pause, check inventories and keep a separate full backup.

Restoring the original world can briefly pause the server. A worker is rebuilt after commit. Wait for recovery before joining. Planned restores do not count against crash retries. History lives in `config/campaign/.history/<map>/<generation>/`. A same-disk history and mirror cannot cover disk loss.

## Performance and mods

- `/campperf history serpulo 170` displays a text trend. The history menu keeps about 120 one-second samples and the helper can plot them. TPS and time per update are per sector. Heap figures cover the JVM that runs it.
- `/campperf profile serpulo 170` samples one simulation thread for roughly ten seconds. Read `/campperf result` for building and mod stack hits. Only one profile runs at a time. Shared Java classes, scripts, native code and background work limit attribution. Paused or idle worlds may yield no hits.
- `/campmods` reports missing dependencies, content errors, duplicate names or IDs, load state, version changes and worker registries. Only the owner should accept a verified baseline with `/campmods accept`. Inspect the native startup log if the game fails before plugins load.

![Performance chart](mmcps-history.png)

## Chat and player management

| Command | Effect |
| --- | --- |
| `/campchat global`, `local` or `team` | Set the default channel until reconnect. Add a message for a single send. Local is the initial channel |
| `/campmsg Name message` | Send a cross-sector private message. The player menu can direct your next ordinary message to one player. Cancel with `/campchat local` |
| `/campwho` | List online IDs, names, locations and groups. Ordinary PvP players cannot see enemy locations |
| `/campmove goto Name` | Travel to that player |
| `/campmove recall Name` | Bring that player to you. The console uses home or the initial PvP battlefield |
| `/campmove to Name erekir 10` | Move a player to an open destination. Team admission rules still apply |

Use `#ID` from `/campwho` for ambiguous names or spaces. IDs can change after a transfer. Team and private messages have restricted recipients. Console and moderation logs may record commands.

## Roles

Only the console grants or removes owner with `camprole set Name owner` or another group name. The plugin binds the role to the player identity and server-specific installation ID. Vanilla administration is separate and must be revoked separately.

| Role | Default capabilities |
| --- | --- |
| `owner` | All capabilities, custom groups, plugin admin assignments and mod baseline acceptance |
| `admin` | Operational controls and assignment of builder, player or visitor to ordinary members |
| `builder` | Travel, building, chat, freight routing and combat, without shared research spending |
| `player` | Travel, building, chat, combat and research under the server policy |
| `visitor` | Travel, chat and permitted inspection. Filtered building, breaking and configuration actions are blocked. Movement and firing remain possible |

Use `/camprole list` and `/camprole show operator` to inspect groups. An owner can run `/camprole define operator travel,chat,perf`, then `/camprole set Name operator`. Names start with a lowercase letter and contain up to 22 lowercase letters, digits, underscores or hyphens. Built-ins are fixed. The menu can also create numbered groups and toggle permissions.

| Capability | Scope |
| --- | --- |
| `travel`, `build`, `chat` | Self-transfer, filtered native actions and MMCPS chat |
| `research`, `fight` | Research investments and PvP expeditions or reinforcements |
| `speed`, `sector`, `route` | Time controls, world selection and launches, export routing |
| `save`, `perf`, `mods` | Saves and retries, performance data and diagnostics |
| `process` | Manage JVMs, restart and migrate sectors. Owners and admins by default |
| `life`, `backup`, `restore` | Scheduling and history. A restore needs both backup and restore |
| `move`, `war` | Player transfers and match administration |

`techperm` still constrains research. `speedperm all` also allows non-visitor teammates to control speed. Third-party administration plugins have their own configuration.

## Launch from a live base

Select the destination on the map, then choose a source in the sectors panel, or open **Server management → Cross-sector launch**. Review core, cargo, inventory and costs. Players stay where they are and can travel after the destination opens.

For example, `/camplaunch serpulo 64 219 core=shard copper=300` takes a planet, source, destination and optional core and cargo. The source must be an open safe base. The target must meet native tech and adjacency requirements. Omit cargo for fixed loadouts. The host verifies live inventory and commits the debit with the new map. An unpublished debit is refunded. Committed transactions are recovered by replay.
