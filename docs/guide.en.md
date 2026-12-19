# Getting started with MMCPS

[简体中文](guide.md) · [Home](../README.en.md) · [Operations](operations.en.md) · [Serpulo PvP](pvp.en.md)

The plugin runs on a stock Mindustry dedicated server, builds 140 through 160.8. Match the game build on every client. Multi-sector play is experimental and starts disabled. Try it on a full copy of `config` first.

## Start a server

1. Install 64-bit Java 17 and get the matching `server-release.jar` from [Mindustry releases](https://github.com/Anuken/Mindustry/releases). Run `java -jar server-release.jar` once and type `exit`.
2. When upgrading, gather players, save and stop the old server. Back up all of `config`. Remove older CoopCampaign server plugins and put one `MMCPS-Server-140-160.8.jar` in `config/mods`. Keep the original server JAR. The older patched server is a separate installation.
3. Start the dedicated server and type `campaign` to create or resume a campaign. The default port is 6567. To change it, enter `config port 25565` and restart. Allow both TCP and UDP on that port. All sectors share the public endpoint.
4. Open **Join Game**. Use the host’s LAN address from another device on the network, or `127.0.0.1:6567` from the host itself.
5. For vanilla administration, check `players` while the player is in the original world. Use `admin add Name` or the player's UUID for a visitor in a worker. Revoke with `admin remove Name`. Vanilla admins also receive wider server powers. Ordinary players can travel and research without this grant. For narrower grants, see [roles](operations.en.md#roles).

## Optional helper

| Game build | Android import | Desktop import |
| --- | --- | --- |
| 140 through 146 | `MMCPS-Client-140-146.zip` | `MMCPS-Client-140-146.jar` |
| 147 through 153 | `MMCPS-Client-147-153.zip` | `MMCPS-Client-147-153.jar` |
| 154 through 160.8, including 157.4 | `MMCPS-Client-154-160.8.zip` | `MMCPS-Client-154-160.8.jar` |

The ZIP and JAR in each row contain identical Java classes and Android DEX. Install one file per client and remove older TechClick helpers. Restart the game after importing.

- On desktop, import the JAR in game or put it in the client mods folder while the game is closed. On Windows this is usually `%APPDATA%\Mindustry\mods`. Press **N** for the planet map, **J** for research and use the speed controls at lower left.
- On Android, choose **Mods → Import Mod → Import File** and select the unopened ZIP. Tap **Campaign → Planet map**. Drag to rotate and pinch or use the zoom buttons. Select a planet and sector, then open its details.
- With a stock client, use `/multi`, `/planetmap` and `/tech`. Keep the speed at 1× for mixed groups.
- A matching game version with a `typeMismatch` log may indicate different distribution channels. Use the same channel if possible. For trusted custom builds only, `config allowCustomClients true` broadens admission to other custom clients as well. Restore `false` afterward. This cannot reconcile different protocols or mod sets.

## Split up and regroup

On desktop choose **N → Sectors**. On Android choose **Campaign → Planet map → Sectors**. Without a helper, `/multi` opens the stock menu. In the server console omit the leading slash. For a fresh Serpulo session run these commands in order.

```text
campaign
multi on
multi open erekir 10
multi list
```

The current sector becomes home. Opening a sector leaves everyone where they are. Select a target in the list or map, review its launch requirements and confirm. A player can then travel alone. Administrators can change home without moving anyone already connected.

| Goal | In-game command |
| --- | --- |
| Menu, enable, list players and ticks by sector | `/multi`, `/multi on`, `/multi list` |
| Open Onset or Frozen Forest | `/multi open erekir 10`, `/multi open serpulo frozenForest` |
| Check or change home | `/multi home`, `/multi home erekir 10` |
| Read or set the active limit | `/multi limit`, `/multi limit 5` |
| Go to an open sector or return home | `/multi join erekir 10`, `/joinsector erekir 10`, `/multi join home` |
| Gather everyone at the selected destination | `/multi off home`, `/multi off erekir 10`, `/multi off serpulo frozenForest` |

An omitted sector after a planet selects its starting sector. IDs can differ by build, especially around 150. Names and the map help avoid mismatches. To enter a new sector, meet the native research, capture and material requirements. When changing home, choose a healthy open sector. New arrivals may briefly see the original world before being redirected.

The default limit is four, adjustable from two to twelve, including home and loaded empty sectors. It cannot drop below the current count. To cap the administrator’s range at three, insert `-Dcoop.maxSectors=3` before `-jar`. The setting persists across restarts. Reopen a stale confirmation menu after permissions or settings change.

`/multi off` alone does nothing. The full command acts immediately, while the menu asks for confirmation. It saves the worlds and brings everyone to the chosen sector. If a world has fallen or cannot be saved, resolve the problem before retrying.

## Permissions and campaign settings

By default everyone can inspect the map. In single-sector play only administrators can move the group. With parallel play enabled, players travel independently among open sectors. Custom grants can change these defaults. Open **Campaign settings** or type `/campsettings`.

| Task | Commands and behavior |
| --- | --- |
| Research | `/tech` and `/research conveyor`. Confirm the investment in the menu. Each planet uses its own eligible inventories and tree |
| Research policy | `/techperm all`, `view` or `admin`. Override for one player using `/techperm grant Name`, `revoke Name` or `reset Name`. Changing the policy keeps individual overrides |
| Speed | `/speedperm admin` or `/speedperm all`. `/speed` reports helper synchronization. Use `/speed pause`, `/speed resume` or `/speed 2`. There are 21 rates from 1/16× to 16×. Higher rates require more CPU |
| Pause one live sector | `/multi pause serpulo 170` and `/multi resume serpulo 170`. Its usual idle and combat policy applies on resume |
| Difficulty | `/campdifficulty normal` after regrouping. Where supported, choose casual, easy, normal, hard or eradication |
| Save | `/campsave` for co-op, `/war save` for PvP |
| Freight | `/camproute menu`, `/camproute status`, `/camproute frozenForest groundZero` or `/camproute off groundZero`. Destination comes first. The source defaults to your sector |
| Redirect by item | `/camproute select copper` asks first. `/camproute gather copper` redirects every export from the matching bases immediately |
| Language | `/lang en`, `/lang zh` or `/lang auto` per player. Auto follows English clients and otherwise uses Chinese. Console operators use `camplang en` or `camplang zh` |
| PvP | `/war` and `/war settings`. See [rules and commands](pvp.en.md) |

## Live sectors and saves

The original server thread handles admission and coordination. By default each extra sector has a private class loader, thread, world and clock in that JVM. In 0.1.4-dev3 you can [move selected sectors into separate JVMs](processes.en.md). Changing home only changes arrivals. Inventory transactions, transfers, generation and saves may briefly wait for workers. Start at 1× with two sectors.

Occupied worlds simulate fully. Unpinned empty worlds normally pause and sleep after 300 seconds, with a 120-second grace period for combat. Sleeping and unopened sectors follow the game's campaign turn rules. Live sectors are excluded from offline accounting. After a server restart, co-op starts in one sector. Regroup and save at the desired starting point before shutdown.

With active players, automatic saves run roughly every minute. Wait for `campsave` to succeed, type `exit` and let the process stop before copying the whole `config` directory. Maps live under `config/campaign`. Settings, research, grants and sector metadata are needed alongside the maps. Test game upgrades on a copy.

The helper adds no multi-sector hosting to a player-hosted client. Dedicated co-op supports identifiable mod planets with matching content and dependencies. Some third-party management plugins see only local players. Check `/multi list` for global counts. See [landing pads](landing-pads.en.md), [operations](operations.en.md) and [recovery](recovery.en.md).
