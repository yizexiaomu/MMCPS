# MMCPS roadmap

[简体中文](ROADMAP.md) · [Home](README.en.md) · [Operations](docs/operations.en.md)

| Version | Focus | Scope | Priority | Status |
| --- | --- | --- | --- | --- |
| 0.1.2 | Sector reliability | Fault isolation, automatic reconstruction, transactional saves, content mod loading, performance panel and PvP planet map | Highest | Released |
| 0.1.3 | Long-running servers | Sleep and wake, pinning, adaptive scheduling, map history and rollback, profiling, mod diagnostics, chat, player management, roles, launches from live sectors and routes out of duel spawns | Highest | Released |
| 0.1.4 | Optional processes | Keep single-sector and threaded play. Add separate JVMs, supervision and recovery, transfers across processes, a common ledger and permissions, heap limits, hot restart and a remote worker interface | Highest | [0.1.4-dev3 prerelease](https://github.com/yizexiaomu/MMCPS/releases/tag/v0.1.4-dev3) |
| TBD | [Cross-sector synchronization](#cross-sector-synchronization) | Asynchronous disk writes, separate transaction queues, incremental saves, message priorities and latency monitoring | High | Planned |
| 0.1.5 | Teamwork | Show players, attacks, stock, production, freight and power on the strategic map. Add search and markers. Optional logistics rules cover requests, reserves, multiple destinations, priorities, alerts and history. Assign capture, production, transport and defense tasks | High | Planned |
| 0.2.0 | Planetary warfare | Multiple factions, separate economies and technology, capital relocation, diplomacy and trade, intelligence, fog of war, expedition fleets, supply and blockades, multiple fronts, postwar control, offline protection and mobilization periods | Highest | Planned |
| 0.2.1 | Web administration | Resource monitoring, maps and sectors, players, mods, allowlists, bans, logs, scheduled backups and a console. Local access by default, authentication for remote access | High | Planned |
| 0.3.0 | Multi-host deployment | Automate placement, load-based migration and failover across physical servers | Medium | Planned |

## Cross-sector synchronization

**Keep messages moving during joint deployments and saves.** In short local dev3 tests with 12 sectors, median probe latency at idle was about 8–9 ms. When 11 bases sent a total of 1,100 Flares to one battlefield, probe latency peaked at about 3,201 ms in the threaded run and 751 ms in the separate-JVM run. The sample is too small to rank the modes reliably.

| Planned work | Implementation and checks |
| --- | --- |
| Latency monitoring | Show mean, P95, P99 and peak latency by sector and execution mode in `/campperf` and the admin panel. Track queue time, sector processing and save commits separately |
| Asynchronous disk writes | Capture consistent snapshots on each sector’s simulation thread. Write, verify and back them up in the background. Keep the coordinator available for unrelated messages and confirm transactions only after a durable commit |
| Separate transaction queues | Run transactions in parallel when their sectors and ledger entries are disjoint. Serialize operations on the same inventory or order to prevent duplicate charges and deliveries |
| Incremental saves | Keep periodic full snapshots and record changes to sectors and ledger entries between snapshots. Verify that replay after restart produces the same state as a full save |
| Message priorities | Prioritize combat events, player actions and attack warnings. Coalesce outdated statistics while preserving event order for each shipment. Keep freight and regular messages moving during sustained combat |

### Latency targets and verification

These are planned targets. Time each probe from the source sector through the coordinator until the destination finishes handling it. Report full transaction duration separately. Exclude client network round trips and configured transit time.

| Scenario | Cross-sector message latency target |
| --- | --- |
| Routine operation | P95 at or below 20 ms |
| Joint deployments of 1,000 or more units | P95 at or below 200 ms |
| Stress tests without faults, including deployments overlapping saves | Aim for peaks below 500 ms and investigate each breach |

Repeat on the same host with threads, separate JVMs and a mix of both. Cover sustained production in 12 sectors, 11 bases attacking one target, simultaneous reinforcements on both sides and consecutive saves. Separately inject disk write failures, crash workers and restart the server. Check inventories, units and in-flight orders for losses or duplicate settlement. Report recovery times separately.

## 0.1.4 development checks

**dev2** adds [joint assaults for duel](docs/expeditions.en.md), custom or unlimited batches, simultaneous deployments from multiple bases and reinforcements before landing. See [combat and multiplayer tests](docs/testing-014-dev2.en.md).

**dev3** incorporates the [balance fixes](docs/balance-dev2.en.md). Hosts can enable points, initial cooldowns, transit time and warnings independently. The coordinator saves shipments in flight, checks delivery conditions and handles returns. See [tests](docs/testing-014-dev3.en.md).

[Process guide](docs/processes.en.md) · [Results and limits](docs/testing-014.en.md)

| Feature | Local verification |
| --- | --- |
| Modes | Keep single-sector play and default threads. Mix threads and separate JVMs for extra co-op worlds and PvP battles |
| Supervision | Stop real child processes, evacuate players, rebuild with the original policy and rejoin |
| Migration and restart | Transfer players and move live sectors. Preserve the old world if the candidate fails to start |
| Consistency | Keep permissions, research, freight and saves on the coordinator. Verify refunds and retry after a failed commit |
| Memory and monitoring | Configure a heap limit for each child JVM. Inspect the node, PID, heap use, TPS and stack samples |
| Remote interface | Manually select trusted SSH nodes. Tested on loopback only, without a second physical machine |

## 0.1.3 acceptance criteria

| Feature | Expected behavior |
| --- | --- |
| Sleep | Save an idle sector successfully before releasing its worker. Recreate it on demand |
| Pinning and combat | Choose a rate for an unattended factory and a separate grace period for an active battle |
| Scheduling | Prioritize occupied sectors and throttle or restore idle workers as load changes. Global pause takes precedence |
| History | Keep manual and scheduled generations. Confirm a restore before rolling back one co-op map |
| Performance | Show recent trends, heap use and sampled building and mod stacks. Explain what the numbers measure |
| Mod diagnostics | Report missing dependencies, content errors, version changes and registry mismatches |
| Chat | Support global, local, team and private messages with recipient and team checks |
| Player management | List players across sectors, show locations where allowed, move or recall players and manage roles |
| Roles | Enforce owner, admin, builder, player, visitor and custom capabilities on the server |
| Launches | Debit the active source for the core and cargo and publish the destination only after commit. Reject duplicate charges on retry |

Priorities and sequencing can change as testing and server feedback come in.
