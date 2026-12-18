# MMCPS roadmap

[简体中文](ROADMAP.md) · [Home](README.en.md) · [Operations](docs/operations.en.md)

| Version | Focus | Scope | Priority | Status |
| --- | --- | --- | --- | --- |
| 0.1.2 | Sector reliability | Fault isolation, automatic reconstruction, transactional saves, content mod loading, performance panel and PvP planet map | Highest | Released |
| 0.1.3 | Long-running servers | Sleep and wake, pinning, adaptive scheduling, map history and rollback, profiling, mod diagnostics, chat, player management, roles, launches from live sectors and routes out of duel spawns | Highest | Released |
| 0.1.4 | Optional processes | Keep single-sector and threaded play. Add separate JVMs, supervision and recovery, transfers across processes, a common ledger and permissions, heap limits, hot restart and a remote worker interface | Highest | Planned |
| 0.1.5 | Teamwork | Show players, attacks, stock, production, freight and power on the strategic map. Add search and markers. Optional logistics rules cover requests, reserves, multiple destinations, priorities, alerts and history. Assign capture, production, transport and defense tasks | High | Planned |
| 0.2.0 | Planetary warfare | Multiple factions, separate economies and technology, capital relocation, diplomacy and trade, intelligence, fog of war, expedition fleets, supply and blockades, multiple fronts, postwar control, offline protection and mobilization periods | Highest | Planned |
| 0.2.1 | Web administration | Resource monitoring, maps and sectors, players, mods, allowlists, bans, logs, scheduled backups and a console. Local access by default, authentication for remote access | High | Planned |
| 0.3.0 | Multi-host deployment | Place sectors on several physical servers, migrate across hosts and recover from host failures | Medium | Planned |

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
