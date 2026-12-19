# Sector processes in 0.1.4-dev2

[简体中文](processes.md) · [Home](../README.en.md) · [Operations](operations.en.md) · [Recovery and mods](recovery.en.md) · [Test results](testing-014.en.md)

**Try this on a copy of the whole `config` directory first.** Parallel play still defaults to one JVM. If a mod sometimes stalls or a particular sector needs a separate heap or restart, move only that sector into its own JVM. Each extra process adds startup time, communication overhead and memory use.

## First run

1. Start the stock dedicated server with Java 17. Check for `MMCPS 0.1.4-dev2` in the log. The bundled launch scripts already run `campaign`.
2. On the planet map open **Sectors → Server management → Sector processes**. Server management is also available in PvP. Stock clients can open `/campops` or use the commands below.
3. On an idle server started manually, enter these console commands. Skip `campaign` if a campaign is running and skip `multi on` if parallel play is active. The example opens Erekir’s starting sector.

```text
campaign
campprocess mode process
multi on
multi open erekir
campprocess status
```

Look for `erekir 10` and a child PID. Players can use `/multi join erekir 10` or join on the map. The console command `multi off home` still regroups everyone and ends parallel co-op. **Changing a default leaves active worlds and connected players in place.**

## Controls

Omit the slash in the console. Replace `erekir 10` with an open sector from `/multi list` or `/war status`.

| In-game command | Effect |
| --- | --- |
| `/campprocess status` | Show defaults, allowed nodes, the current mode of each worker, process IDs and heap use |
| `/campprocess mode thread` | Use a separate simulation thread in the coordinator JVM for new and waking sectors. This is the initial setting |
| `/campprocess mode process` | Start one JVM per new or waking sector |
| `/campprocess heap 768` | Set the maximum Java heap for each new child JVM in MiB. Range 256–8192, default 768 |
| `/campprocess node local` | Place new processes on this machine. Substitute an SSH alias allowed at startup to use a remote node |
| `/campprocess restart erekir 10` | Save and restart one worker with its existing mode and node and the current heap setting |
| `/campprocess migrate erekir 10 process local` | Move the sector into its own local JVM. Omit `local` to use the default node |
| `/campprocess migrate erekir 10 thread` | Move it back to an independent simulation thread inside the coordinator JVM |

- Default mode, heap and node persist. A migration affects the current instance. After sleep, a new worker uses the defaults at wake time. Crash recovery reuses the failed worker’s launch policy.
- Console, owners and admins have the `process` capability by default. An owner can create a group with `/camprole define operator travel,chat,perf,process`. Assigning a new group replaces existing membership. Include other capabilities such as building if needed. The `perf` capability covers performance and recovery. The `sector` capability covers parallel mode. See [roles](operations.en.md#roles).
- `-Xmx` caps each child’s Java heap. Process memory also includes native allocations, thread stacks and code caches. The coordinator keeps its own JVM options. Allow space for two copies of a world during migration. Use `/campperf` for TPS, PID, node, heap and history. Sectors in the same JVM share its heap reading.

## Switching and recovery

The coordinator retains the original co-op world, PvP lobby and player connections. Changing home only affects the default destination. Open additional co-op sectors and PvP battles can move. Players use the same game port across all sectors, including transfers between two child JVMs.

During a handoff, the coordinator freezes the target, waits for outstanding work and saves it. A replacement loads the committed snapshot and prepares a world stream for every visitor. The coordinator then switches the connections and retires the old worker. If preparation fails, a healthy original worker remains available. Current visitors reload the map automatically. Saving, starting a worker and waiting on a remote host can briefly stall the coordinator. Try an empty sector with a small save first.

The coordinator checks identities, permissions and research. It owns launches, freight, PvP membership and save transactions. Workers use disposable copies. A process exit, simulation failure or 12 seconds without a heartbeat during normal operation triggers isolation. Co-op players return to the original world and can rejoin after recovery. PvP players pass through the lobby for readmission. A failure allows up to three attempts. After three successful automatic rebuilds within a minute, another failure requires manual intervention. Inspect the main log and retained `worker.log` under `config/campaign-workers`, fix the cause, then run `/campperf retry erekir 10`.

Recovery starts at the last committed state. Unsaved progress may be lost. A worker cannot take over a failed coordinator, ledger or disk. Restoring one map leaves completed transfers and research intact. Back up all of `config`, including hidden files and match directories.

## Optional SSH nodes

Local processes require no SSH setup. A host operator can manually select trusted nodes on a low-latency LAN. Each simulation update needs a round trip. Only SSH loopback has been tested. Automated placement across machines and failover remain on the [0.3.0 roadmap](../ROADMAP.en.md).

1. Install the OpenSSH client on the coordinator. Configure an alias such as `node-a`. Verify the host key and arrange non-interactive authentication ahead of time. The launcher enables `BatchMode=yes` and `StrictHostKeyChecking=yes`.
2. Use a dedicated remote account with a POSIX shell and Java 17. Put exact copies of the plugin and stock server in the login directory’s `mmcps/` folder as `worker.jar` and `server.jar` respectively. The command runs `cd mmcps` and uses the classpath `worker.jar:server.jar`. Keep non-interactive login output off stdout.
3. Declare the permitted aliases at coordinator startup, separated by commas. Omit `-Dmmcps.sshConfig=...` to use the system SSH configuration. With no aliases only `local` is available. Adjust the example to your environment.

```shell
java -Dmmcps.nodes=node-a,node-b -Dmmcps.sshConfig=/path/to/ssh_config -jar server-release.jar
```

4. Try `campprocess migrate erekir 10 process node-a` and verify the alias and PID with `campprocess status`. Save and move it back using `campprocess migrate erekir 10 process local`. Use `campprocess node node-a` to change the default for new child JVMs.
5. Recovery targets the failed worker’s node. Restore connectivity and check files and disk space before retrying. Remote temporary directories are disposable.

The coordinator checks the protocol and SHA-256 of both JARs. Maps and enabled content mods travel over standard input and output without a shared save directory. Individual files are limited to 512 MiB, with a 2 GiB combined mod limit. Workers receive maps, mod code, player connection identifiers and network data. Use only trusted nodes and mods. A separate JVM still has the file access of its operating-system account.
