# Historical validation through 0.1.2

[简体中文](testing.md) · [0.1.3 results](testing-013.en.md) · [Recovery](recovery.en.md) · [Reproduction](../BUILD.en.md)

## 0.1.2 release

Java 17, isolated data directories. Server JAR SHA-256 was `53e5aebe4be094bf240dcda04c7fb4fd5c39e1fe6821eba49c76b1d1380ebe57`. Faults, units and production setups used test-only plugin copies.

| Scope | Result |
| --- | --- |
| 65 stock builds, 140–160.8 | All 758 server and 440 client references resolved. Every headless server ran co-op, opening, merging and switching sectors. Three Android DEX bands validated |
| Recovery on 140 and 160.8 | Primary and worker exceptions and a 15-second stall triggered recovery. A damaged map was restored byte-for-byte from the same-generation replica. Interrupted installs replayed `.ready`. Siege retained both cores |
| Transactions on 140 and 160.8 | Saving a worker left the original map timestamp unchanged. Failed research refunded and retry did not double-charge. During a 3.2-second delay on Erekir, Serpulo research returned in under two seconds |
| PvP | Both modes started, saved, resumed and returned to co-op on 140, 146, 147, 157.4 and 160.8. Two 160.8 clients checked planet-map access, admin controls, rejection of unauthorized changes, readmission after failure and English settings |
| Freight on 160.8 | Three clients and sectors verified launch, water, missing pads, 100 copper per 1,500 water, rotation, permissions, unloading, in-flight item changes, combined loaded and unloaded sources and single-sector resumption |
| Mods | Java, JavaScript and JSON samples including a dependency passed on 140 and 160.8. Saturation Firepower 3.3.3.2 with 157.4 and 3.4.6.6 with 160.8 opened, saved, merged, generated siege maps and supported two-client travel, evacuation and rejoin. The 157.4 clients also ran MI2 and TimeControl. The Tiberia start was blocked until a fixture unlocked it |
| Known issue | Saturation Firepower 4.0.3 failed even on unmodified 160.8 with an `ObjectSet.addAll` mismatch. No mod campaign completion or universal compatibility rate was measured |

### Twelve-sector release check

On December 18, 2026 from 08:39:41 to 08:42:41 Beijing time, 12 desktop clients joined a single 160.8 JVM over loopback. Each sector had one player, 80 Flares, 1,200 loaded titanium conveyors, two advanced launch pads, one receiving pad and an output belt. Automatic victory and waves were disabled. Scripts fed production.

Seven samples over 180.012 seconds showed about 60.00 tick/s in the original sector and 59.95–59.97 in workers. During that interval 14,400 items launched and 126 batches began descent. Sampled server heap peaked at 379 MiB. Two public-list requests failed. Nobody disconnected locally before regrouping. All worlds reopened after a full restart with units and production intact. Touch checks used desktop SDL.

## Earlier 0.1.2-dev landing-pad build

All 65 builds passed co-op smoke tests and checks of 720 server and 422 helper references. Three clients and three sectors on 147, 157.4 and 160.8 ran four advanced launch pads per sector with scripted copper, oil and production reporting. The game handled charging, flight, averages and landing.

- Deliveries worked in every direction. Missing pads, no water, 1,499 water, multiple receivers, cooldown, full storage, unloading, combined sources, route shutdown, administrator rights and turn refresh were checked. The receiving core did not get a direct credit.
- A copper shipment already descending survived switching to lead, pausing, saving and restarting. Remaining water, progress, priority and item persisted. Unloaded and active sources combined correctly.
- Legacy 160.8 delivered 123 and 51 copper in opposite directions. A further 10,000 left 6,123 pending after capacity was reached. The queue survived restart.
- Android 12 in a separate MuMu emulator used F-Droid 160.8 at 1280 × 720. The 0.1.1 helper browsed the globe, spent five copper, joined Onset and synchronized with desktop. After authorization it paused, selected 1.75×, returned to 1× and regrouped. The development helper redirected exports from a receiving pad. Sources rose from zero to one at 800 per minute. Each of two pads received 100 copper and retained 1,500 water. Core stock remained 75. Physical devices were not covered.

### Assisted campaign paths

On 160.8 one desktop client and an original dedicated server completed 29 Serpulo presets with 28 launches through Planetary Launch Terminal in about 186 seconds, and 17 Erekir presets with 16 launches through Origin in about 76 seconds. Crossroads was expanded and supplied for the final fixed loadout. All 46 maps reopened with the delivery JAR, correct preset, capture flag and friendly cores after removing the fixture.

The runs supplied resources, simulated liquid production, used 8× speed, accelerated waves, reinforcements, combat buffs and area damage, and placed extra cores where needed. They used native prerequisites, research costs, launch checks and victory events. No direct capture flag was written. Times do not estimate ordinary play. Random sectors and unassisted completion were outside scope.

### One-hour production load

An initial run with other tests active failed after a local client timed out at about 28 minutes. Its sector paused while the other eleven continued. The cause was undetermined. The isolated rerun used 12 stock desktop clients with 1,600 MiB maximum heap and three reported processors each. The temporary server allowed 16 identities per IP. Each worker had the production setup described above with circular freight, no automatic victory, waves or map boundary restrictions.

On December 17, 2026 from 21:11:03 to 22:11:03 Beijing time, 120 samples over 3,600.011 seconds showed one player, at least 80 non-player units and 1,200 loaded belts throughout each world. The original world averaged 60.00 tick/s and workers 57.37–57.43. The window recorded 276,600 items launched and 2,743 descents started. Those counters differ because of smoothing, queues, arrivals and unloading.

Eleven explicit saves took a median 0.224 seconds and a maximum 0.839 seconds. All players regrouped and the twelve worlds reopened after restart. Server heap peaked at 412 MiB. The 78 Windows working-set readings after minute two ranged from 917.4 to 945.9 MiB, excluding clients. These are observations for one JVM, without concurrent battles or WAN latency.

## Earlier expedition build

The 65 server builds resolved 718 references. Both PvP modes started and reloaded on 140, 147, 157.4, 160.5 and 160.8. Co-op opening and regrouping ran on 140, 157.4 and 160.8.

Two peers, one with the 0.1.1 helper and one stock, exercised both modes on 160.8, duel on 157.4 and siege on 140. They tested hold duration, denied changes, unit debits, coreless control, pause, resume, reconnect, outpost deployment, resupply and duplicate rejection. Siege blocked red from opening a new front.

On 160.8 a blockade of 589 belts stopped a direct launch without changing stock or belts. A separate 592-belt case allowed a forced assault. A withdrawal started with 3,200 copper, 3,100 lead, 3,000 silicon and four Flares. Two temporary pilots, one Flare and an outpost were dispatched. After shrinking once, a repeated shrink was rejected. Defeat left 3,000 of each resource and three Flares. Reload preserved the result and retry cooldown. Fixtures created troops and obstacles and could position an aircraft on clear terrain for a ten-second hold.

## 0.1.1 prerelease

All 65 servers passed reference and co-op startup checks. Three helper bands met loader thresholds and contained a single verified DEX. Duel and siege ran on 140, 147, 157.4, 160.5 and 160.8. Two-client checks covered both modes on 160.8, siege on 157.4 and duel on 140, including independent tech, pause, travel, reconnect and victory after removing the final cores.

With three 160.8 clients at Ground Zero, Onset and Frozen Forest, a fixture delayed the last worker by about 2.1 seconds. Over a 1.05-second sample their ticks advanced by 64, 61 and 0. The worker resumed afterward. Legacy copper and queue counts matched the later check. Bilingual settings and stock-player restrictions worked. After six open/close cycles and forced collection, jcmd found 20 threads and no additional URL loaders.

These historical checks used scripted materials, payloads and team elimination. They did not establish long-term balance, a full unassisted campaign, physical Android operation, public-network resilience or power-loss safety. Report game and plugin builds with reproduction steps, and remove addresses, player IDs and private paths from logs.
