# 0.1.4-dev3 shipment and combat rule tests

[简体中文](testing-014-dev3.md) · [Rules and commands](expeditions.en.md) · [Build](../BUILD.en.md) · [dev2 balance review](balance-dev2.en.md)

This build includes the dev2 balance fixes. All four new settings default to off. Tests used isolated profiles and saves with stock servers and real desktop clients. Temporary fixtures set up troops, stock, obstacles and failures. The production plugin handled payment, delivery, alerts and persistence.

| Area | Checks and results |
| --- | --- |
| Points and permissions | Builds 140, 157.4 and 160.8 checked T1–T5 costs, permissions and malformed values. Four Zeniths and one Eclipse from two bases cost 48 points. A budget of 47 rejected the shipment, 48 admitted it and another pilot exceeded it. Rejected orders left stock and troops intact |
| Transit, alerts and cooldown | With a ten-second trip and four-second warning, the enemy could not see shipment details before the warning. Only target and ETA appeared during the window. Pausing, restarting a sector and resuming a save preserved the countdown. Arrival blocked immediate relief and a second reload retained the cooldown. Build 157.4 used separate JVMs, 140 and 160.8 used threads |
| UI and languages | A 160.8 admin used the globe and number pad for 32 points, initial cooldown, ten-second transit and 15-second warnings. The English menu showed all four settings. With travel disabled, a stock defender still received a 15-second warning and could not change settings |
| Neutral territory and returns | A defender built over all available direct landing sites during the warning period. Units and payment returned. A neutral launch took time without reserving a front. Checks included a lost destination, air and ground returns to separate sources, pilot costs, pause and reload on threaded 160.8 and separate JVMs in 157.4 |
| Opposing shipments | On 160.8 the attacker and defender sent simultaneous relief and supplies to the same target, then paused, saved and resumed. Wiping out the original party returned its relief. The defender received a Flare and 32 copper. One front remained reserved during the raid. Siege tests covered yellow attacks, red warnings and defensive supply |
| Transaction failure | On 160.8 the test injected an exception after 1,025 units spawned but before delivery was committed. It checked fees, units, flags and persisted state after recovery and restart. A separate interrupted joint launch restored the three sources and destination to their pre-debit state |
| Upgrade and regression | Stock 160.8 resumed a co-op campaign and an unfinished four-Zenith raid from the dev2 balance build. Research, inventory, progress, flags and refunds were checked. Builds 140, 157.4 and 160.8 covered match outcomes, reloads and landing boundaries. API reference checks passed on 65 builds for both artifacts and all three DEX files passed structural checks |

The tests cover functionality and accounting. Physical Android devices, public network latency, third-party unit combinations, disk corruption during power loss and sustained thousand-unit combat were outside this run. The earlier combat comparison used dev2. Competitive point costs still need live player feedback.

## Reproduction

Prepare JDK 17, Python, stock servers and the matching desktop clients per the build guide. Run these commands from the repository root. The upgrade test needs the older server plugin on disk. Failure injection runs only in temporary test copies.

```powershell
python build.py
python tests/dev3_buttons.py
python tests/transit.py 140
python tests/transit.py 160.8
python tests/flight_returns.py 160.8
python tests/flight_recovery.py
python tests/dev3_relief.py
python tests/dev3_siege.py
python tests/upgrade_raid.py ../outputs/MMCPS-0.1.4-dev2-balance/MMCPS-Server-140-160.8.jar
$env:MMCPS_TEST_PROCESS = '1'
python tests/transit.py 157.4
python tests/flight_returns.py 157.4
python tests/dev3_relief.py
Remove-Item Env:MMCPS_TEST_PROCESS
python tests/abi.py
python tests/serverabi.py
python tests/dex.py
python tests/docs.py
```
