# 0.1.4-dev3 运输与攻防规则测试

[English](testing-014-dev3.en.md) · [规则与指令](expeditions.md) · [构建说明](../BUILD.md) · [dev2 攻防修复与对照数据](balance-dev2.md)

本版从 dev2 攻防修订版继续开发。四项新设置默认关闭。以下测试在临时配置和隔离存档中使用原版服务端、真实桌面客户端和临时测试插件。脚本可预置部队、库存、建筑及故障，计费、到达、预警和存档走正式插件逻辑。

| 项目 | 检查与结果 |
| --- | --- |
| 点数与权限 | 140、157.4、160.8 实测 T1 至 T5 单价、无权限修改、无效值拒绝。两地的 4 架苍穹与 1 架日蚀共 48 点，预算 47 时拒绝，48 时成功，额外加一架临时先遣机会超限。拒绝后核对库存和部队 |
| 运输、预警与首波冷却 | 10 秒运输配 4 秒预警，窗口前对方查不到运输详情。守方只得到区块和剩余时间。暂停、区块热重启、存档重开后倒计时一致。抵达后立即补兵被拒，第二次重开后冷却依然有效。157.4 使用独立 JVM，140 和 160.8 使用线程模式 |
| 菜单和中英文 | 160.8 管理员通过星球地图设置 32 点、自定义数字、首波冷却、10 秒运输和 15 秒预警，切到英文核对菜单。关闭运输后单独启用预警，未装助手的普通守方收到 15 秒提示，不能修改设置 |
| 无人区、退运和费用 | 只开预警后，守方在直降前用建筑封锁落点，发起方的费用和单位返回。无人区发射有运输时间但不占交火名额。另测目标失守、双来源陆空部队退回、先遣机费用、暂停和重开。160.8 线程、157.4 独立进程均已验证 |
| 双向运输 | 160.8 双队在同一目标同时派出先遣增援和守方补给，暂停保存再恢复。原先遣队全灭后增援退回，守方收到 1 架星辉和 32 铜，未重复占用交火名额。原版攻防中另测黄方进攻、红方接收预警及跨区补给 |
| 事务故障 | 160.8 在目标已生成 1,025 个单位、到达尚未提交时注入异常。恢复后核对来源扣费、目标数量、标记和重开状态。另在联合出兵中途注入扣兵失败，三个出发区和目标区均恢复到提交前 |
| 升级和回归 | 160.8 从 dev2 修订版升级合作战役及有 4 架苍穹的未完成先遣订单，核对研究、库存、进度、标记和失败退料。140、157.4、160.8 复测胜负、重开与落点边界。65 个游戏版本的双端 API 引用检查通过，三档客户端 DEX 结构检查通过 |

这轮验证功能与账目。未覆盖安卓真机、公网延迟、第三方单位组合、断电损坏磁盘或千机长时间持续交战。上版战斗对照数据属于 dev2，不能作为点数权重已经达到真人竞技平衡的依据。

## 复测

按构建说明准备 JDK 17、Python、原版服务端和对应桌面客户端。下列指令在仓库根目录运行。升级测试需要提供旧版服务端插件的本地路径。故障注入只在临时副本启用。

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
