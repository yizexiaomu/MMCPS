# Serpulo campaign PvP

[简体中文](pvp.md) · [Home](../README.en.md) · [Co-op](guide.en.md) · [Expeditions](expeditions.en.md)

In 0.1.4-dev3, [joint assaults and frontline reinforcements](expeditions.en.md) let several bases attack one enemy sector in duel. Admins can keep, change or remove the standard batch limit.

## Start a match

1. Start a campaign on a stock dedicated server. If parallel co-op is running, gather everyone with `multi off home`. An idle server console can start a match directly.
2. Open **N → Sectors → PvP** on desktop, **Campaign → PvP** on Android or `/war` on any client. During a match press **N** or use the globe below PvP. Admins can open match settings from the map.
3. Review starting technology, front limit, attacker aid and loaded sectors. Choose duel or siege and confirm. Co-op progress has separate storage.
4. New players join the smaller online team, yellow first on a tie. Returning players keep their team. Research spends your team's local stock and shares the unlock across its bases. Try conveyors and mechanical drills first.
5. Select **Launch core**, a destination, core and cargo. After launch, use the friendly sector list to travel. Teammates stay put.

## Controls

Use slashes in chat and omit them in the console. Menu actions such as starting and stopping ask for confirmation. Complete commands take effect directly. The server rechecks identity, team, inventory, prerequisites and fronts. The console cannot spend on behalf of a player.

| Admin command | Behavior |
| --- | --- |
| `/war start duel` or `/war start siege` | Create a separate match and make it the latest one |
| `/war resume` | Restore the last saved worlds, teams and research on the same game build |
| `/war tech starter` or `/war tech all` | Next match. Both teams in duel, yellow in siege. Default starter |
| `/war deftech starter` or `/war deftech all` | Next siege, red only. Default starter |
| `/war fronts 2` | Apply immediately. Choose 1–12, at least the number of existing fronts |
| `/war aid 250` | Give equal copper and lead to a new arrival at an enemy base. Choose 0, 250, 500 or 1000. Default 0 |
| `/war limit 4` | Shared loaded-sector cap, 2–12, at least the number already loaded |
| `/war pause on`, `/war pause off` | Pause or resume the entire match. Without an argument the command toggles. Saves since 0.1.3 keep the pause state |
| `/war save`, `/war stop` | Stop saves and disconnects players. Resume with `war resume` or return to co-op with `campaign` |
| `/war settings`, `/war status` | Anyone may inspect settings and status. Operators can inspect a live world with `war inspect [id]` |

| Player action | Command |
| --- | --- |
| Browse, price or invest | `/war tree`, `/war available`, `/war cost conveyor`, `/war research conveyor`. The `/tech` and `/research conveyor` shortcuts also work |
| Inspect local team stock | `/war stock` |
| Choose target, check price and launch | `/war targets`, `/war price shard`, `/war launch groundZero shard copper=100 lead=50` |
| Travel to a friendly sector | `/war join groundZero` or use a sector number |
| Choose language | `/lang en`, `/lang zh`, `/lang auto` |

## Duel rules

The host selects a sufficiently large ordinary sector at random. Starting cores are at least 60 tiles and at least 48% of the shorter dimension apart. Natural open terrain is preferred. Each side gets a 29 × 29 buildable zone, 25 tiles each of copper, lead and coal, 40 sand tiles, 200 copper and 100 lead.

New duels have two equal-length planned routes to the center, each five tiles wide. Generation clears thick walls and fills water. If needed it connects the center to the largest dry region. Ordinary conveyors fit once researched. Natural shortcuts and other deposits can still differ. Loading an existing match leaves player defenses intact. Siege and later landings use separate rules.

Sectors are generated on demand. Buildings, units and wave spawns from the original maps are removed. AI factions and waves are disabled. Teams start with basic tech, Shard, copper and Ground Zero by default. Ordinary research keeps native prices, prerequisites and partial payments. Opposing inventories remain separate.

Launch from a friendly core to an adjacent eligible sector or a purchased mainline preset through Planetary Launch Terminal, including the required naval branch. Expansion presets are excluded even if adjacent. Travel directly to sectors you already hold.

Native schematics determine core cost and cargo capacity. In 160.8 Shard costs 1,000 copper and 800 lead. It carries up to 2,000 of each extra item. Choose `shard`, `foundation` or `nucleus` within your unlocks and the largest source core. Payment and cargo must both be available.

A direct landing needs space at least 52 tiles and 32% of the shorter side from hostile cores and at least 34 tiles from enemy buildings. Unsafe direct landings are rejected and refunded. [Advance parties](expeditions.en.md) can fight for a site. A contested sector consumes a front even with no players. Loss of a local core sends players to surviving friendly bases. A team loses if only its opponent has cores left. If the host confirms that both teams have lost all cores in the same adjudication, the duel ends in a draw. The host pauses and saves the outcome.

### Destination prices

Use the parent node and a resource purchase. Let D be map difficulty rounded and clamped to 1–10. Pay 100 + 50D copper and 50D lead. At D ≥ 4 add 25(D − 2) graphite. At D ≥ 7 add 30(D − 4) silicon. A purchased destination still requires a paid launch.

| D | Copper | Lead | Graphite | Silicon |
| --- | ---: | ---: | ---: | ---: |
| 2 | 200 | 100 | 0 | 0 |
| 5 | 350 | 250 | 75 | 0 |
| 8 | 500 | 400 | 150 | 120 |

## Siege rules

Begin at Ground Zero. Yellow opens new fronts. Human red players inherit the map’s original enemy buildings. A map without a defending core receives one for spawning. Automatic waves are disabled. Red can travel to existing friendly bases and reinforce them. If red has no core it can wait for yellow to open another battlefield.

Yellow wins by holding Planetary Launch Terminal alone. Red wins by destroying all yellow cores. Each match has its own maps and `match.properties` under `config/campaign-pvp/<match-id>/`. Co-op uses `config/campaign/`. Copy the entire `config` to preserve identities, settings and the latest-match pointer.

## Balance options

| Mode | Option | Availability |
| --- | --- | --- |
| Duel | Start with two fronts and 250 copper and lead for the later arrival. Every new landing still pays the core price | Configurable |
| Duel | A 90-second ceasefire within 35 tiles of the new core, restricting offensive construction and fire | Proposal. Needs safeguards against stalling and blocking |
| Duel | Require a defender online, give three minutes of warning and permit one reinforcement per 20 minutes | Proposal. Needs an offline timeout |
| Siege | Both teams start with basic tech and a single front. Allow a second front if the inherited fortifications dominate | Configurable |
| Siege | Red has full tech and yellow starter tech. Swap sides manually after 45 minutes. Compare mainline captures, then surviving cores | Tech settings exist. The host runs the clock, scoring and swaps |
| Siege | Give defenders supplies every five minutes and unlock units by progress. Give attackers a discounted reinforcement after a capture | Proposal requiring match data |

For the first three games, record time from contact to core loss, whether the later arrivals survive ten minutes and each side's successful launches. Test 500 aid before adding a protection period.
