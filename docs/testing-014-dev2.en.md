# 0.1.4-dev2 duel assault tests

[简体中文](testing-014-dev2.md) · [Controls](expeditions.en.md) · [Individual results](assault-combat.csv) · [Reproduction](../BUILD.en.md) · [Earlier development tests](testing-014.en.md)

## Which defenses stopped the old force sizes?

The stock 160.8 headless server ran the previous 0.1.4-dev plugin. A fixture built a fixed arena in Ground Zero and advanced real game logic. The light line used a Shard and 12 Scatters. The heavy line used a Nucleus and added 12 Cyclones in front. The fixture continuously supplied metaglass to Scatters and surge alloy to Cyclones. Aircraft approached from one direction in formation with a direct order to the core. Each trial lasted up to 1,200 simulation ticks. Each combination ran with ten random seeds.

| Defense | Attacking force | Cores destroyed |
| --- | --- | --- |
| Light | 8 T1 Flares | 0 / 10 |
| Light | 8 T3 Zeniths | 10 / 10 |
| Heavy | Separate groups of 8, 24, 32 and 48 T3 Zeniths | 0 / 10 each |
| Heavy | 64 T3 Zeniths | 8 / 10 |
| Heavy | 96 T3 Zeniths | 10 / 10 |
| Heavy | 8 T5 Eclipses | 10 / 10 |

This defense could stop the previous maximum of 32 Zeniths. Eight Eclipses consistently broke through. Concentrating troops from multiple bases gives teams with extensive mid-tier production another way to attack. The update keeps stock damage, health, range and armor. The default batch policy still follows the core tier. Admins may choose unlimited or a positive integer.

For the controlled comparison the fixture placed units directly on the field and raised the arena’s unit capacity to observe hypothetical forces above the previous transport limit. Success means destroying the target core. Results cannot establish human win rates, successful landings or equal-cost balance. The scenarios excluded manual control, flanking, repair, interception and mixed ground forces. In the CSV, `core=false` means the core fell and `guns` counts surviving turrets.

## Multiplayer and recovery

Tests used the development build, isolated saves and two real desktop clients. Fixtures supplied research, items and units. The production plugin handled selection, payment, transfer and saving. One client used the optional helper.

- **140, 157.4 and 160.8** deployed 64 Zeniths and two Eclipses from three sectors to one enemy target. Two bases added four Flares and two Eclipses before the core landed. Checks included default limit 8, custom 65, unlimited, denial for non-admins, disabled joint deployment, duplicate aliases, shortages and cooldown. Paused hot restart, match resume and restart after landing preserved 72 aircraft and the normal production cap. The first two builds used threads, 160.8 used separate JVMs.
- **Stock 160.8 client** used the menus as a regular player to launch 68 aircraft from two sectors across tiers T1–T5, including 64 Eclipses. The English frontline panel was verified. Another 1,025 Flares came in one batch ordered from the front. A hot restart preserved 1,093 aircraft, a total of 1,116,045 health and all 1,093 logic flags. This was a short transfer and persistence check. Sustained combat TPS at that scale remains untested.
- **Injected failure** after the second source removed its units triggered recovery of all three sources and the target from the pre-debit checkpoint. Army counts, inventory and the empty destination were verified before retrying successfully. The update also preserves a newly chosen landing site across restart when the hold timer still reads zero.
- **Regression scope** included 160.8 duel and siege expeditions. All 65 game builds passed checks of 775 server and 449 client references. Three Android DEX packages passed structural checks. Android hardware, the public internet and separate physical hosts were outside this run.
