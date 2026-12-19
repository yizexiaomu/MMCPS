# Serpulo expeditions · 0.1.4-dev3

[简体中文](expeditions.md) · [Campaign guide](guide.en.md) · [Serpulo PvP](pvp.en.md)

Back up the entire config directory before upgrading. Use the 0.1.4-dev3 helper for the PvP globe or use the built-in menus and commands. An older server cannot safely resume a checkpoint with a pending expedition.

## Optional dev3 rules

Duel and siege share these options. Co-op remains unchanged. All four default to off. As an admin, open **Match settings → Expedition settings → Next** from the PvP globe or use `/war` on a stock client. Omit the slash in the server console. Use `/war exp` to inspect the persistent server settings. Changes apply to new orders.

| Menu | Example | Disable | Behavior |
| --- | --- | --- | --- |
| Points per shipment | `/war exp points 128` | `/war exp points off` | Any positive 32-bit integer. Count all sources and temporary aircraft together on launches, relief and defensive supply |
| Initial reinforcement cooldown | `/war exp firstcd on` | `/war exp firstcd off` | Start the team and target cooldown when the advance party arrives. The interval defaults to 90 seconds. Use `/war exp interval 60` for 60 seconds |
| Transit time | `/war exp travel 30` | `/war exp travel off` | 1 to 3,600 seconds for core launches, assaults, reinforcements and cargo. Travel time is fixed regardless of distance |
| Attack warning | `/war exp warning 10` | `/war exp warning off` | 1 to 3,600 seconds. Defenders see the target and time left for hostile landings and advance-party reinforcements. Sources, unit types and quantities stay private |

**Points and unit counts apply separately.** A T1 to T5 unit costs 1, 2, 4, 12 or 32 points, respectively. Temporary aircraft cost one. Eligible unknown types count as 32. Use `/war points` for the table or `/war points eclipse` to check a unit. The picker and confirmation page show the total. The server resolves `all` against actual stock. To cap duel assaults by points alone, use `/war exp attacksize unlimited` and `/war exp points 128`. Sixteen Zeniths and two Eclipses spend exactly 128 points. Ordinary landings, friendly resupply and siege retain their standard count and capacity rules. Pre-landing relief keeps the initial assault's batch and point budget.

**Timing.** With a 30-second trip and a 10-second warning, defenders receive the alert 20 seconds after dispatch. If warnings are enabled alone or exceed the trip duration, a hostile shipment waits at least the warning period. Friendly supplies and neutral launches do not trigger enemy alerts. The initial cooldown, assault deadline and control clock start after arrival. Match pause and server downtime freeze transit. Resume continues the saved countdown.

**Tracking.** Use **Shipments and warnings** under `/war`, select a sector on the globe or enter `/war flights`. Friendly reports show origin, target, ETA, regular troop count and points. Defenders get only the warning during its window. The console shows both sides. A team can have one shipment in transit per destination. Its opponent may send supplies independently. A new hostile landing reserves one front at dispatch. Follow-up relief needs no extra slot. Involved worlds stay loaded during transit.

**Accounting.** The server checks landing space, stock and limits before removing troops and collecting the core, prefab, cargo and pilot costs. Delivery checks ownership, space, storage and the identity of any ongoing raid again. If a shipment can no longer arrive, fees return to the launching base and troops to their respective sources. A fallen base cannot receive returns. Combat casualties after arrival follow the ordinary rules. Transit models time without manual interception. Back up the whole `config` directory and avoid downgrading with pending shipments.

## Joint assaults in duel

**Admins** open **PvP → Match settings → Expedition settings → Next → Duel assault batch limit**. Pick **Unlimited**, a preset or **Custom count**. The default inherits the standard batch limit. **Joint assault** starts enabled. Omit the slash in the console.

| In-game command | Effect |
| --- | --- |
| `/war exp attacksize unlimited` | Remove the plugin’s batch and per-type admission limits for duel assaults. All eligible T1–T5 units count equally |
| `/war exp attacksize 96` | Limit the entire shipment to 96, including all sources and temporary aircraft. Other positive integers work too |
| `/war exp attacksize inherit` | Follow `/war exp size`. Default core limits are 8, 16 and 24 |
| `/war exp joint on` or `off` | Toggle joint deployment and pre-landing reinforcements independently of the single-source assault limit |

**Players** open **PvP → Launch core** from a friendly base. Select an enemy sector and core, then choose **Server default → Assault → Joint assault**. Pick the source, unit type and quantity. **Send all available** selects that type at the chosen source. Use **Choose another sector** to add more bases. Review the list and confirm once to deploy all selected units together.

This example sends 24 Zeniths from the current sector, 16 from Frozen Forest and every available Eclipse from Biomass Synthesis Facility. Use three distinct bases and an enemy-held target. Replace the IDs or internal names as needed.

```text
/war army frozenForest
/war army biomassFacility
/war invade groundZero shard unit.zenith=24 from.frozenForest.zenith=16 from.biomassFacility.eclipse=all
```

**Before the core lands**, open **Reinforce** at a friendly base and choose the active front, or use **Frontline reinforcements** on the battlefield. Try `/war reinforce groundZero from.frozenForest.flare=all from.biomassFacility.eclipse=2`. Add `dir=west` for a western approach. Send existing units only, without cargo or temporary aircraft. Shipments share the team and target cooldown, initially 90 seconds. They retain the original batch policy, deadline, hold progress and front slot, without another core charge. Enable troop transport, reinforcements and joint assaults.

- The initiating base must qualify for the launch and pay for one core, cargo and prefab. Supporting bases need a live sector and a friendly core. Visit a sleeping sector to wake it. The player needs `fight`. Inspect a friendly force with `/war army sector`. When sending from the battlefield, `unit.type` draws from the original launch base and `from.sector.type` selects a different source.
- The server checks actual units, health, ammunition, research and control state. A shortage, a duplicate selection of one type at one source or insufficient legal arrival space rejects the whole shipment. On success all sources and the target commit together. Lost units stay lost.
- Unlimited deployment still requires available troops and legal arrival tiles. Survivors can stay above the normal production cap. Factories keep their usual restrictions. Larger forces increase simulation, network and save costs. Try a finite limit first.
- The count setting applies to explicit assaults against enemy-held sectors in duel, including a server policy requiring assault. Automatic landings, normal friendly resupply and siege retain their standard limits. Troops arrive in one batch after any configured delay.

If the original launch base falls, use **Joint assault** or `from.sector.type` to select another loaded friendly base from the front. `unit.type` never silently draws from another base. No reinforcement or downsizing is allowed after a wipeout, timeout or pending settlement. By default the first assault leaves the timer unused. Enable **Initial reinforcement cooldown** to prevent an immediate second batch. The batch limit does not cap total troops on the battlefield.

[See the 90 controlled trials and multiplayer checks](testing-014-dev2.en.md) · [Balance review](balance-dev2.en.md)

## How the modes differ

Both modes share landing checks, advance parties and prefab costs. Duel also allows joint assaults and reinforcements before a core lands.

- **Duel** starts both teams far apart in the same sector without an AI faction. Both teams can launch into neutral territory, attack occupied sectors and retake lost bases. A second front can put an opponent’s launch base at risk. The last team with a core wins. If both teams lose all cores in the same adjudication, the match ends in a draw.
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

Choose basic, guard (two Duos and two Scatters) or outpost (guard plus solar panels, battery, mender and ground factory). Buildings cost the current version's materials, require research, and need power connections and ammunition. Custom schematic import, naval units, carriers with payloads, units carrying items, and units under player or logic control are excluded. Troops keep type, health, logic flag and ammo where supported. Orders and temporary effects reset. Reinforcements arrive as one manual shipment. Duel also allows troop shipments to an active friendly assault. There is no simulated transport craft in transit.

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
