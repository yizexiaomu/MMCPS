# MMCPS 0.1.3 validation record

[简体中文](testing-013.md) · [Operations](operations.en.md) · [Reproduction](../BUILD.en.md) · [Roadmap](../ROADMAP.en.md) · [Earlier tests](testing.en.md)

The release used Java 17. Server JAR SHA-256 was `6d76e6c9a0247c0d4c99600c0e2663989ee14971b9e7dfcb7a1a44316c148c0b`. Tests used fresh, isolated directories. Only temporary plugin copies contained fault and resource fixtures. The operations UI, PvP map, diagnostics and eight-build PvP matrix used the candidate before the inventory preview fix. The final build repeated terrain checks, 65-build co-op smoke tests, debit and refund tests, upgrade checks, recovery and two-client 160.8 PvP.

## Duel spawn access

On the same 40 sectors and seeds in 160.8, the development build had 17 unusable center tiles and 22 other maps where at least one team could not reach the exact center by dry land. All 40 passed on release. The exact-center test is stricter than testing for any way out.

An independent four-direction search started at the center and checked a full 5 × 5 area against each team's conveyor placement rules. It also checked core distances, starting resources and both 29 × 29 build zones. Every tenth natural map had a conveyor built in the corridor and was saved and reloaded.

| Game | Natural candidates passed | Artificial maps passed |
| --- | --- | --- |
| 140 | All 200 | 12 |
| 157.4 | 25 sampled | 12 |
| 160.8 | All 194 | 12 |

Stress cases covered solid walls, deep water, a central island, ring walls, minimum dimensions, odd sizes and rectangles. Natural maps used one seed per sector. Other seeds and mod terrain remain unverified.

## Regression results

| Scope | Result |
| --- | --- |
| Compatibility | All 65 stock servers from 140 to 160.8 started co-op, opened workers, gathered and changed worlds. All 776 server and 449 helper references resolved. All three DEX packages validated |
| Upgrade | A 0.1.2 save on 160.8 kept conveyors and 2,195 copper. The second sector reopened, backed up, slept, woke and merged |
| Scheduling | Original world pinning, 30 TPS idle worker, global pause, simulated overload, five-second sleep, combat grace boundaries and cooldown rejection passed. A 15 TPS pin survived restart |
| History | Scheduled and manual backups, confirmation, three-generation retention and invalid backup rejection passed. A worker reverted from 1,300 to 2,400 copper byte-for-byte. The original world reverted from 250 to 1,540. Four successive planned restores consumed no crash retries |
| Launch | Forced publication failure after a Frozen Forest debit left 2,400 copper in storage and preview and no new destination. Retry charged 1,000 for the core and 300 cargo, leaving 1,100. A repeat was free of further charges |
| Research | With the original inventory empty, aborted conveyor research refunded the worker to 2,400 and refreshed its preview. Successful retry left 2,395. A repeat charged nothing |
| Duel and siege | 140, 146, 147, 153, 154, 157.4, 160.5 and 160.8 covered start, pause, save, stop, resume and return to co-op. Two 160.8 clients checked the map, permissions, team chat and recovery |
| Two clients on 140 and 160.8 | Map controls, 3,600-second idle setting, graph, player wake, global and local chat, private messages by name and button, team chat, roster, visitor and custom groups, access denial, recall and movement |
| Diagnostics and recovery | 140 and 160.8 detected version changes and missing dependencies between starts. Primary and worker faults, heartbeat timeouts, mirror repair, pending replay, refunds and match recovery were exercised |

Earlier builds in this cycle also ran a three-client delay and legacy freight scenario on 160.8, Java, script and JSON samples on 140 and Saturation Firepower 3.4.6.6 with Tiberia on 160.8.

## Twelve-sector short run on 0.1.3-dev

On December 18, 2026, from 09:25:07 to 09:28:07 Beijing time, one 160.8 dedicated JVM ran the original sector and eleven simulation threads. Twelve desktop clients connected over loopback. Each sector had 80 Flares, 1,200 fed titanium conveyors, two launch pads, a landing pad and an output belt. Scripts supplied resources and disabled waves and automatic victory.

- Seven samples over 180.015 seconds each showed one player, at least 80 non-player units and 1,200 loaded belts in every sector. The original sector ran at about 60.00 TPS and workers at 59.94–59.97.
- The window recorded 14,400 items launched and 122 batches starting descent. Peak sampled server heap reached 401 MiB. One public-server browser request failed. Local players stayed connected until regrouping.
- Everyone regrouped, the server exited and all 12 worlds reopened with production lines and units. `soak_audit.py --minimum 180` checked samples against logs.

The run measured production load. It did not simulate twelve battles. Touch checks used desktop SDL. No new physical Android or emulator run was performed for the final 0.1.3 build. Sampling lacked independent profiler calibration. Multi-day public hosting, power loss, all mod combinations and unassisted campaign completion remain untested.
