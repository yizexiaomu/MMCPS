# Landing pads and inter-sector freight

[简体中文](landing-pads.md) · [Campaign guide](guide.en.md) · [Recovery](recovery.en.md)

Co-op follows the native campaign rules on each planet. Before upgrading, gather everyone, run `campsave` and `exit` and back up the complete `config` directory. Settings and saves carry over.

## Send copper from Frozen Forest to Ground Zero

1. Build an Advanced Launch Pad in Frozen Forest. Supply power, oil and copper. Build 160.8 loads 100 items and charges for 30 seconds.
2. Open **Campaign settings → Freight**. Select Frozen Forest as the source and Ground Zero as the destination. The command reverses that order, `/camproute groundZero frozenForest`.
3. At Ground Zero build a Landing Pad, select copper, supply water and connect conveyors to unload into storage or the core. Without a receiving pad, the core receives nothing automatically under the modern rules.
4. Wait for a pod to launch and delivery statistics to build up. `/camproute status` shows contributing bases and imports per minute at your sector. With the helper you can inspect the pad directly.

| Action | Command |
| --- | --- |
| Inspect routes and imports | `/camproute menu` or `/camproute status` |
| Collect exports from copper producers here | `/camproute select copper` to review first, `/camproute gather copper` to redirect immediately |
| Stop exports from Frozen Forest | `/camproute off frozenForest` |

Each base has one export destination. **Gathering producers by item redirects all their other exports too.** Choose the item on each receiving pad in the native picker. Administrators and players with route access can change base destinations. Ordinary players with build access can inspect and configure their team's pads. Console commands omit the slash and use the original host sector as the current location.

## How deliveries work

- Exports from existing bases on the same planet contribute to a combined rate. Active workers publish roughly every 12 simulation frames. The host also refreshes on rerouting. Native buildings handle arrival, priority, water, cooldowns, unloading and saved progress.
- In 160.8 each batch of 100 items consumes 1,500 water. Arrival and cooldown each take about 2.5 game seconds. Insufficient water, remaining items or cooldown delay a delivery. Pads requesting the same item share the arrival timer and rotate by game priority.
- The game uses smoothed export rates influenced by production and core withdrawals. It does not track individual pods end to end. Paused sectors stop updating buildings. Unloaded sources can contribute saved statistics. In-flight cargo keeps its original item and progress.
- Builds 140–146 and campaigns with legacy launch pads use direct deliveries. Surplus waits for space at the original destination. Old pending queues are retained when using modern rules, without adding those items to the core again. Avoid toggling rules to clear a queue.
- Routes stay on one planet in co-op. PvP uses [expedition and reinforcement rules](expeditions.en.md).

## Troubleshooting

For zero imports, verify a real launch, matching planet, existing base, power and oil. If the rate is positive but nothing arrives, inspect the item, water, cooldown, remaining items and pause state. Stock clients can use the native picker and chat commands.
