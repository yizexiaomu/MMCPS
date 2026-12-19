# 0.1.4-dev2 duel balance review

[简体中文](balance-dev2.md) · [Per-trial CSV](balance-dev2.csv) · [PvP](pvp.en.md) · [Expedition controls](expeditions.en.md) · [Previous 90 trials](testing-014-dev2.en.md)

**Concentrated defenses stop many mid-tier frontal attacks. A well-supplied late-game force can still break through quickly.** Approach, simultaneous contact and counters all mattered. This revision retains stock damage, armor, production and the default shipment limits. It fixes adjudication, reinforcement, landing and settlement errors. The internal version remains 0.1.4-dev2.

## Combat results

The values below count **Nucleus cores destroyed within 1,800 simulation ticks** on the stock 160.8 headless engine. Each cell uses three seeds with both colors attacking. Scripts set up the battlefield and issue movement orders. The engine handles movement, targeting, fire and damage. Front means the turret-facing side. Split sends troops from four sides at once. Waves sends one quarter every 180 ticks from the front. Each cell uses its own series without pooling later repeats.

| Defense and attackers | Front | Side | Rear | Split | Waves |
| --- | ---: | ---: | ---: | ---: | ---: |
| 12 Cyclones and 12 Scatters facing forward, 24 Zeniths | 0/6 | 0/6 | 6/6 | 0/6 | 0/6 |
| Same line, 64 Zeniths | 6/6 | 6/6 | 6/6 | 6/6 | 0/6 |
| Same guns in a ring, 24 Zeniths | 0/6 | 0/6 | 0/6 | 0/6 | 0/6 |
| Same ring, 64 Zeniths | 6/6 | 6/6 | 6/6 | 6/6 | 2/6 |
| Ring plus 8 Antumbras at the front, 64 Zeniths | 0/6 | 6/6 | 6/6 | 0/6 | 0/6 |
| 24 Spectres fed thorium and cryofluid, 4 Eclipses | 0/6 | Untested | 6/6 | 6/6 | 0/6 |

- **Supply and walls.** With 24 Zeniths the frontal Cyclone and Scatter line yielded 0/6 core kills with ammo and 6/6 without. With 64 Zeniths arriving together, the supplied line fell 6/6 with just two or three attackers surviving each time. Adding 18 large thorium walls in front reduced that to 0/6. Destroying a core, holding a landing site and winning a match are separate outcomes.
- **Counters.** A single Eclipse broke the Cyclone and Scatter front 6/6 and the 24 Spectres 0/6. Four Reigns broke the Spectres 6/6 without coolant and 0/6 with it. Eight Eclipses broke the cooled line 6/6.
- **Same silicon input.** Stock `getTotalRequirements()` gives 185 silicon per Zenith and 2,035 per Eclipse. With 8,140 silicon, 44 Zeniths and four Eclipses achieved 18/60 and 48/60 frontal kills across ten defenses. Eclipses also require plastanium, phase fabric and surge alloy. This comparison holds silicon constant. Total materials, factory investment, power and production time differ.

## Symmetry and terrain

There were 636 main trials, 360 late-game trials and 240 silicon comparisons. Two of the first 618 paired outcomes differed by color, both involving 16 Fortresses against the ring. In another 64 pairs on that matchup, yellow broke the core 12/64 and red 16/64. Across **1,364 trials and 191 distinct combinations** yellow scored 387/682 and red 389/682. Some ground battles varied on repeat runs. No consistent color advantage appeared. The sample reflects chosen matchups and does not estimate human win rates or prove equal economies.

Each of the 194 eligible starting sectors in 160.8 was generated once, plus 12 synthetic terrains. All passed core spacing, initial copper, lead, coal and sand, buildability and five-tile paths to the center. Sample reloads preserved placed buildings. Outer resources, shortcuts and other seeds may differ.

## Reproduced issues and fixes

| Scenario | Revised behavior |
| --- | --- |
| Both teams lost every core in the same adjudication and red always won | Synchronize sector ownership only for a potential match end. A mutual wipe is a draw in duel. Wait for failed sectors to recover. Recheck an undecided save on resume and preserve previously settled results |
| A commander on the front could not call a surviving base after losing the launch base | Explicit sources remain available if loaded and friendly. `unit.type` still refers to the original base. A fallen launch base cannot receive refunds |
| Random selection missed the sole valid pad in 28/32 attempts | Direct landing and scouting check unsampled options on missing bearings. All 32 attempts succeeded on each of 140, 157.4 and 160.8 without reducing core spacing or clearing structures or water |
| Segment and Parallax could incorrectly deny a ground site | Segment intercepts projectiles. Parallax follows its target flags. Building footprints, enemy proximity and ground guns that can be reloaded still count |
| A wiped party could be revived briefly, and downsizing could clear a timeout | Block both commands after wipeout, timeout or a pending decision. Persist the signal and recheck the site and surviving troops before deployment |

Siege retains its own conditions. Yellow wins by holding Planetary Launch Terminal alone. Red wins when yellow loses its final core. Clearing red from the starting sector alone does not win the match. All three builds passed both single-team wins, mutual losses in each mode, terminal capture and reload. The terminal test switched ownership directly and did not play through the entire campaign.

## Additional checks and host guidance

- **Relief.** Two desktop clients opened opposing fronts. The tests checked front limits, independent team cooldowns, switching sources, loss of origin, pause, resume, wipeout and relocation. Both threaded and separate JVM modes passed on 160.8. An injected 157.4 failure during troop removal restored all three sources and the destination to the pre-debit checkpoint. Retrying succeeded.
- **Boundaries.** Checks covered malformed quantities, duplicate sources, locked units, freight, ships, core units, loaned aircraft, insufficient reserves, exact storage capacity, overflow, all-water terrain, four air approaches, blocked ground entry, mixed forces, last-moment construction, moving away and renewed fire coverage. A stock client used the menu to send T1 through T5 units and then called 1,025 more. Hot restart retained all 1,093 units and flags.
- **Batch limit.** With a Shard and the default limit, eight attackers could immediately receive eight more units. The next shipment was subject to the 90-second cooldown. Both shipments consume real units. Disable joint assault in expedition settings or use `/war exp joint off` to prevent immediate relief. This also disables all pre-landing reinforcement. Try a finite limit before `/war exp attacksize unlimited`. An equal headcount does not imply equal strength across tiers.
- **Scope.** Both API reference checks passed for 65 builds. All three DEX files passed structural checks. Physical Android devices, public network latency, third-party units, every terrain seed, full repair automation and sustained thousand-unit combat were outside these tests. The three-second arena waves test contact timing only.

## Reproducing the runs

Prepare JDK 17 and local dependencies per [Build](../BUILD.en.md). Run the commands below from the repository root. Test instances use disposable profiles. `balance_report.py` writes the combined CSV under `build`. The series are combat, late, budget and rematch. `fallen=1` means the core fell. `sent` counts actual arrivals. `alive`, `guns`, `walls` and `patrol` are survivors at the end. `hpPct` is remaining core health as a percentage, `nearest` is closest distance in tiles and `ammo` counts items supplied.

```text
python build.py
python tests/balance.py 3
python tests/balance.py 3 late
python tests/balance.py 3 budget
python tests/balance.py 64 rematch
python tests/balance_report.py
python tests/terrain.py 160.8 999
python tests/landing.py 140 157.4 160.8
python tests/outcomes.py 140 157.4 160.8
python tests/crossfire.py 160.8
python tests/war_edges.py
python tests/withdraw.py 160.8
python tests/joint_buttons.py 160.8
```

Set `MMCPS_TEST_PROCESS=1` for process-mode `crossfire.py` or `joint.py`. In threaded mode, `MMCPS_TEST_ROLLBACK=1` injects a failure in `joint.py`. These hooks exist only in the temporary test plugin.
