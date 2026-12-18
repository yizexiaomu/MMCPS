# MMCPS 0.1.4-dev local validation

[简体中文](testing-014.md) · [Process management](processes.en.md) · [Reproduction](../BUILD.en.md) · [Roadmap](../ROADMAP.en.md) · [0.1.3 results](testing-013.en.md)

Tests ran on Windows with JDK 17.0.3 on December 18, 2026. They used temporary server directories and isolated desktop profiles. Server plugin SHA-256 was `8ca92f186779334035cffcdc5badd441b5b800f7c5940ca74afef3a95795c4a7`.

## Compatibility and failure tests

| Area | Coverage and observations |
| --- | --- |
| Server builds | All 65 listed builds from 140 through 160.8 passed process startup, PID checks, opening, regrouping, reopening and world changes. The default threaded path was sampled on 140, 157.4 and 160.8 |
| Interfaces and Android | Checks covered 776 server references and 449 client references. All three DEX packages passed inspection. This build has no Android hardware test |
| Process failure | On 140, 157.4 and 160.8 a real child JVM was terminated in co-op, duel and siege, nine exits in total. Automatic recovery replaced the PID and preserved the launch policy, committed match state and pause |
| Connected players | One desktop client with the helper and one stock client on each of those three builds exercised Chinese and English menus, permissions, chat, research, live handoff, evacuation and rejoining |
| Travel and freight | Three 160.8 desktop clients moved directly between two child JVMs. Checks covered an artificially slow worker, legacy shipments of 123 and 51 in opposite directions and a full-storage balance of 6,123 after restart |
| Saves and ledger | Upgrading 0.1.3 retained research, 2,195 copper and a second world. On 160.8 the tests covered pinning, sleep, throttling, profiling, four consecutive restores and a corrupt backup. Forced commit failures followed by refunds and retries changed copper from 2,400 to 2,395 for research and from 2,400 to 1,100 for a launch including 300 cargo |
| PvP | Both duel and siege passed the 160.8 desktop match, planet map, expedition landing and reinforcement scenarios. Three builds also ran the threaded battle tests |
| Content mods | 160.8 tests included Java, script and JSON samples and Saturation Firepower 3.4.6.6. Checks covered loading, the Tiberia gate, opening, saves, regrouping and battle generation. Third-party mods are excluded from the bundle |
| SSH | System OpenSSH, temporary keys and a loopback service exercised migration, simulation, saving and return. A mismatched remote JAR was rejected while the original sector stayed available. No second physical machine participated |

Fault injection used disposable test copies. The delivered plugin contains no test commands. The 65-build startup matrix does not establish a full campaign playthrough for every version.

## Twelve-sector production run

Mindustry 160.8 ran one original world and eleven separate child JVMs. Twelve desktop clients joined over loopback. The run lasted 180.005 seconds from 15:57:06 to 16:00:06 UTC+8 with seven sample sets. Each world had one player, at least 1,200 loaded titanium belts, 80 or more non-player units, two advanced launch pads, a landing pad and an output belt. A script supplied items for a shipping loop with automatic waves and victory checks disabled.

| Metric | Result |
| --- | --- |
| Original sector mean simulation rate | 59.999 ticks/s |
| Range of individual worker mean rates | 59.927–59.938 ticks/s |
| Items launched during the interval | 14,400 |
| Landings started | 124 batches, counted independently of outgoing items |
| Coordinator and child heaps combined | Approximately 475 MiB peak sampled usage. The coordinator alone peaked at 48 MiB |
| Regroup and restart | No local disconnections. All players regrouped and the twelve worlds reopened with production lines and units intact |

Five public server browser requests failed without affecting local sessions. Heap samples exclude clients, native memory and thread stacks. They cannot establish a minimum machine size. The three-minute workload did not cover twelve simultaneous battles, sustained WAN operation, cross-machine latency or coordinator failover.
