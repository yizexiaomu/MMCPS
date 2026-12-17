# Serpulo expeditions · 0.1.2-dev

[简体中文](expeditions.md) · [Campaign guide](../README.en.md)

This development build replaces only the server plugin. Back up the entire config directory and keep a single copy in config/mods. Use a matching stock client or the optional 0.1.1 helper. An older server cannot safely resume a checkpoint with a pending expedition.

## How the modes differ

Both modes use the same landing checks, advance parties, prefab costs and reinforcements.

- **Duel** starts both teams far apart in the same sector without an AI faction. Both teams can launch into neutral territory, attack occupied sectors and retake lost bases. A second front can put an opponent’s launch base at risk. The last team with a core wins.
- **Siege** begins in Ground Zero. Yellow launches the campaign. Red inherits the original enemy structures and gets a core where the map lacks one. New sectors are defended from the first visit. Red can transfer reinforcements between open sectors with surviving red cores. It cannot open a new front or rebuild a lost base by launching into a yellow sector. Yellow must hold the Planetary Launch Terminal alone. Red wins by destroying every yellow core.

## Launch and control

Use **PvP → Launch core** or `/war`. Select a sector and core, scout, then select a direction, prefab, cargo and troops. Both the helper and unmodified clients use the same server-side checks. Run `/lang en` to force English.

| Action | Command |
| --- | --- |
| Available troops and cost | `/war army`, `/war price shard guard` |
| Scout up to three approaches | `/war scout frozenForest shard guard` |
| Land if safe, otherwise send the specified troops first | `/war launch frozenForest shard unit.flare=2 copper=100` |
| Assault a defended sector from the north | `/war invade frozenForest shard dir=north unit.flare=2 pilots=1 kit=guard copper=75` |
| Assault without an air factory | `/war invade frozenForest shard pilots=2` |
| Enter, monitor or reduce the prefab | `/war join frozenForest`, `/war raids`, `/war shrink` |
| Send a batch from another friendly base | `/war reinforce frozenForest unit.flare=1 copper=28` |

Select auto, north, east, south or west. Scans have a ten-second cooldown and do not reserve a spot. The server samples alternative sites and checks the footprint, enemy cores, weapon coverage and mobile threats. Aircraft can be shot down. A failed ordinary landing without troops returns the payment. No building is deleted to make room.

During an assault, join the target to pilot surviving troops before the core exists. Move within 22 tiles of a clear pad and keep the actual footprint clear. Hostile fire coverage, nearby defenders, buildings or moving away interrupt the hold. The server checks again before deploying the core. A scout aircraft costs an extra 100 copper and 50 lead. These temporary aircraft leave when the assault ends. Regular survivors stay after success. Units spent in a failed assault do not return. Unused core, prefab and cargo costs are returned if the source still has its core.

Choose basic, guard (two Duos and two Scatters) or outpost (guard plus solar panels, battery, mender and ground factory). Buildings cost the current version's materials, require research, and need power connections and ammunition. Custom schematic import, naval units, carriers with payloads, units carrying items, and units under player or logic control are excluded. Troops keep type, health, logic flag and ammo where supported. Orders and temporary effects reset. Reinforcements are manual, immediate shipments between friendly bases. There is no simulated transport craft in transit.

## Admin controls

Use **PvP → Match settings → Expedition settings** or `/war exp`. Omit the slash in the console. The first value in each row is the default.

| Command | Values |
| --- | --- |
| `/war exp mode` | auto, direct, assault |
| `/war exp troops`, `/war exp kits`, `/war exp supply` | on, off |
| `/war exp hold` | 20, 5, 10, 30, 45, 60 seconds |
| `/war exp interval` | 90, 30, 60, 120, 180, 300 seconds |
| `/war exp timeout` | 300, 60, 120, 180, 600, 900 seconds |
| `/war exp retry` | 180, 30, 60, 120, 300, 600 seconds |
| `/war exp size` | core (8, 16 or 24), 4, 8, 12, 16, 24, 32 |

For example, `/war exp hold 30` sets a 30-second uninterrupted hold. A pending assault consumes a front and pins its source and target in memory. An empty sector with an active assault continues to simulate until it resolves. An explicit match pause freezes the timers. Supply cooldowns are shared per team and destination. Use a test copy before running a long campaign.
