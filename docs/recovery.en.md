# Sector performance, recovery and mods

[简体中文](recovery.md) · [Home](../README.en.md) · [Installation](guide.en.md) · [Test results](testing-013.en.md)

In 0.1.4-dev [separate JVMs](processes.en.md) can coexist with threaded sectors on one game port. Recovery reuses the failed instance’s mode, node and heap limit. Restore connectivity to a failed remote node before retrying. See [development results](testing-014.en.md).

## Before an upgrade

Regroup and run `campsave`, then `exit` after success. For PvP use `war save` and `war stop` before shutdown. Back up the complete `config` directory. Keep the original game build and dependencies while replacing the plugin. Install only one matching helper per client. Try two sectors on a copy first. Never swap mod files while running.

## Map controls

Open **N → Sectors → Sector performance** in co-op. In PvP press **N** or use the globe beneath **PvP**. On narrow displays the gear opens settings and the PvP menu offers performance. Ordinary players can inspect the map, travel to friendly sectors and plan eligible launches. Admins still have to meet team, research, ownership and front requirements.

Selecting a live sector refreshes its details periodically for administrators. Refresh the performance list for a new snapshot. Use the save and recovery menu for one worker. Stock clients can use `/war`, `/multi` or `/planetmap`.

| Command | Action |
| --- | --- |
| `/campperf` or `/campperf list` | Panel or text snapshot |
| `/campperf save erekir 10` | Save an additional sector. Pending legacy freight can require other maps and the ledger |
| `/campperf retry erekir 10` | Retry an isolated worker without resetting healthy maps |
| `/campsave` or `/war save` | Full co-op or PvP checkpoint |

Use the sector IDs from `multi list` or `war status`. Omit slashes in the console. Performance and save operations require the corresponding permissions.

Samples update about once a second. TPS counts updates per second and reads zero while paused. Speed multipliers can run multiple simulation steps in an update. The two times are average and peak milliseconds per frame. The original sector measures game logic and extra sectors include local network work. U counts units, B counts buildings on active teams, Q counts queued inputs and outputs. Heartbeat age is in milliseconds. R counts recoveries in the current session. The panel omits player identifiers and IPs.

## When a sector fails

1. A worker exception, a missed heartbeat for 12 seconds outside intentional waits or a transaction timeout can trigger isolation. The host discards further output from that worker. Co-op players return to the original world and can rejoin later. PvP players pass through the lobby and the server attempts readmission for their existing team.
2. Recovery loads committed maps into a new workspace. Each failure allows up to three attempts. After three successful automatic rebuilds in a 60-second window, another failure requires manual retry. Planned history restores do not use that allowance. Check logs, available disk space and retained `config/campaign-workers` directories before retrying.
3. The original sector can reload after a caught update exception. This can briefly pause everyone. A blocked coordinator, host JVM exit, exhausted memory, damaged shared ledger or storage failure may require restarting the server. If a transaction cannot be resolved, hosting can stop or PvP can pause. Changes since the last commit may be lost.

## Saves and transactions

With active players a full save runs roughly every minute. Co-op staggers extra snapshots for active modern-freight sectors starting about 30 seconds after their last snapshot. Research, launches and reinforcement have their own transaction boundaries.

Research selects potential contributors from inventory snapshots on the relevant planet, then checks actual stock at debit time. A changed preview can lag by around 12 simulation frames. A PvP transfer commits source, destination and order together. A full save waits for healthy workers at a safe point and prepares their maps concurrently.

Co-op lives in `config/campaign` and matches in `config/campaign-pvp`. A pending `.ready` transaction is replayed on restart. `.mirror` keeps a same-generation copy with a SHA-256 digest. A corrupt map is preserved as `.damaged-*` when replaced from a matching replica. Avoid replacing individual maps by hand.

Include hidden directories, `settings.bin`, mods and maps in off-machine backups. Mirrors use more space on the same disk. A stuck in-process mod thread may continue to consume CPU or memory after isolation.

## Third-party mods

Workers copy enabled content and dependencies into private directories, then run native Java, script and data loaders. Versions, content IDs, planet sector counts and packet registrations must agree. Keep client-only UI tools off the headless server. Each worker adds startup, memory and disk overhead.

- Co-op discovers accessible mod planets with a generator, grid, valid start and recognizable name. Use `campaign internal-name` or `multi open internal-name`. The declared tree takes priority. With missing associations MMCPS attempts to infer roots from mod ownership and starting prerequisites. Multiple unassigned trees can require author intervention.
- Match required client and server content. Administration plugins stay on the coordinator. Player lists and moderation tools may see only local players. Hard-coded files, native libraries, separate ports, custom protocols, background threads and ServerControl dependencies can conflict. Test custom victory, launch and cross-planet research rules separately.
- Earlier checks covered Saturation Firepower 3.4.6.6 with 160.8 and 3.3.3.2 with 157.4. Version 4.0.3 failed on stock 160.8 without MMCPS because of an `ObjectSet.addAll` mismatch. Verify new combinations on an empty stock server first.
