# MMCPS 构建与测试

[English](BUILD.en.md)

## 0.1.4-dev3 远征设置与在途恢复

先构建双端并准备下文的游戏文件。[新设置](docs/expeditions.md)和[测试记录](docs/testing-014-dev3.md)列出了复测命令。`tests/upgrade_raid.py` 的参数是本地 dev2 修订版服务端插件路径。

## 0.1.4-dev2 双队联合强攻测试

[测试结果](docs/testing-014-dev2.md) · [联合强攻操作](docs/expeditions.md)

先构建双端并准备对应版本的服务端和桌面 JAR。对照试验的第二个参数可选，用来指定上一开发版服务端插件。逐场数据写入 `build/assault-combat.csv`。故障注入只在临时测试副本中启用。

```powershell
python tests/assault_trial.py 10 /path/to/0.1.4-dev/MMCPS-Server-140-160.8.jar
python tests/joint.py 140
python tests/joint.py 157.4
$env:MMCPS_TEST_PROCESS = '1'
python tests/joint_buttons.py 160.8
$env:MMCPS_TEST_ROLLBACK = '1'
python tests/joint.py 160.8
Remove-Item Env:MMCPS_TEST_ROLLBACK
python tests/expedition.py 160.8 duel
python tests/expedition.py 160.8 siege
Remove-Item Env:MMCPS_TEST_PROCESS
```

## 0.1.4-dev 多进程测试

[分区进程指南](docs/processes.md) · [实测范围](docs/testing-014.md)

先按下文配置 JDK 17、Python 和游戏文件并运行 `python build.py`。全版本测试需要 `python tests/download.py server all`，桌面场景还需要对应版本的桌面 JAR 和可运行 SDL/OpenGL 的环境。以下示例使用 PowerShell。在其他 shell 中可通过 `export MMCPS_TEST_PROCESS=1` 和 `unset MMCPS_TEST_PROCESS` 设置和取消进程测试模式。

```powershell
python tests/docs.py
python tests/processes.py 140 157.4 160.8
python tests/panel.py 160.8 process
python tests/operations.py process
python tests/upgrade.py /path/to/0.1.3/MMCPS-Server-140-160.8.jar
$env:MMCPS_TEST_PROCESS = '1'
python tests/smoke.py all
python tests/split.py 160.8 async
python tests/war.py 160.8 duel
python tests/war_atlas.py 160.8 siege
python tests/expedition.py 160.8 siege
python tests/mods.py 160.8
python tests/soak.py 180 12
python tests/soak_audit.py build/soak-MMDD-HHMMSS --minimum 180
Remove-Item Env:MMCPS_TEST_PROCESS
```

将 `build/soak-MMDD-HHMMSS` 换成 `soak.py` 输出的目录。此命令会同时启动 12 个桌面客户端、主服及 11 个工作进程，建议先跑小规模脚本。`processes.py` 依赖完整 JDK 的 `jcmd`，只对临时测试服的子进程注入故障。`tests/operations.py process` 使用临时插件副本。若需要复测 SSH，安装系统 OpenSSH 和 Python 包 `asyncssh`，运行 `python tests/node_loopback.py`。脚本使用回环地址、临时密钥和独立配置。

## 既有功能回归

在下文的构建环境运行 `python build.py`，输出为 `build/MMCPS-Server-140-160.8.jar` 和三档 `build/MMCPS-Client-*.jar`。安卓导入时把对应客户端 JAR 原样复制成 ZIP。项目内部 ID 继续使用 `coop-campaign-server` 和 `coop-tech-click`。

```shell
python tests/terrain.py 140 300
python tests/terrain.py 157.4 25
python tests/terrain.py 160.8 300
python tests/battle.py 140 146 147 153 154 157.4 160.5 160.8
python tests/operations.py
python tests/upgrade.py /path/to/CoopCampaign-Parallel-140-160.8.jar
python tests/diagnostics.py 140
python tests/diagnostics.py 160.8
python tests/panel.py 140 ops
python tests/panel.py 160.8 ops
python tests/war_atlas.py 160.8 duel
python tests/war_atlas.py 160.8 siege
```

`terrain.py` 的第二个参数是要检查的普通候选区块数，超过候选总数时会遍历全部。每次先生成 12 张极端地形图，再按固定种子生成双队首区。独立检查器从中心用四向搜索验证连续 5 × 5 的普通传送带可放置区域、双方起始矿量和距离，每十张测试一次已建传送带存档重载。`battle.py` 另测两种对战的暂停和读档。

`operations.py` 在 160.8 专用服的临时插件副本中模拟负载、触发备份计时、注入扣料之后的提交故障并损坏一份测试备份。`diagnostics.py` 在两次独立启动之间变更模组组合。`panel.py … ops` 使用两个真实 SDL 桌面客户端，其中一个启用触控布局。详见[0.1.3 测试记录](docs/testing-013.md)。

## 本地环境

在源码包根目录使用 64 位 JDK 17 和 Python 3.10 或以上版本。将 JAVA_HOME 指向完整 JDK 并把 bin 放到 PATH 前面。下载脚本需要 curl。Windows 实测 JDK 17.0.3。

```text
python tests/download.py server 160.8
python tests/toolchain.py
python build.py
python tests/dex.py
python tests/smoke.py 160.8
```

仅编译服务端可跳过 R8，使用 `python build.py server`。客户端构建用 `python build.py client`，先由 javac 生成 Java 8 类，再用 Google R8 8.5.35 的 D8 编译 Android DEX，min-api 为 21。该值是字节码目标，实际系统要求仍取决于所安装的游戏。输出在 build 目录。

R8 可从 [Google Maven](https://dl.google.com/dl/android/maven2/com/android/tools/r8/8.5.35/r8-8.5.35.jar) 下载并另存为 r8.jar。SHA-256 为 `4733945987ee0a840fafc34080b135259e01678412e07212b23f706334290294`。原版 JAR 的下载地址和校验值见 servers.json 与 desktops.json。离线时可将相同文件放到 jars/160.8.jar 和 desktops/160.8.jar。

## 0.1.2 远征测试

先准备同版本的原版桌面和服务端 JAR、构建后的服务端插件、对应版本段助手。以下脚本使用两个独立客户端目录。隔离副本中的 Fixture 补给库存、生成指定生命值的测试单位、模拟封锁和撤退，必要时移动一架先遣飞机至开阔地验证占领。正式构建不会编入 Fixture。

```text
python tests/expedition.py 160.8 duel
python tests/expedition.py 160.8 siege
python tests/expedition.py 157.4 duel
python tests/expedition.py 140 siege
python tests/withdraw.py 160.8
```

## 可选验证

```text
python tests/download.py server all
python tests/abi.py
python tests/serverabi.py
python tests/loader.py
python tests/smoke.py all
python tests/download.py desktop 140 147 157.4 160.5 160.8
python tests/panel.py 140 desktop
python tests/panel.py 147 desktop
python tests/panel.py 160.5 desktop
python tests/panel.py 160.8 desktop
python tests/panel.py 157.4 touch
python tests/panel.py 160.8 touch
python tests/panel.py 140 bare
python tests/panel.py 160.8 bare
python tests/panel.py 160.8 mixed
python tests/play.py 160.8 full
python tests/split.py 160.8
python tests/split.py 160.8 triple
python tests/split.py 160.8 async
python tests/battle.py 140 147 157.4 160.5 160.8
python tests/war.py 160.8 duel
python tests/war.py 160.8 siege
python tests/panel.py 160.8 settings
python tests/cycles.py 160.8 5
python tests/cycles.py 140 4
```

这些联机脚本在独立临时目录创建服务器和客户端。桌面测试需要可用的 SDL/OpenGL。triple 与 cycles 还需要 JDK 自带的 jcmd。panel 的 desktop 测试桌面助手，touch 在 SDL 中模拟触控布局，bare 使用两个未装助手的客户端，mixed 测试装助手和未装助手的玩家同服。测试结果输出到 build 目录。测试通过控制台在临时战役中补充资源并触发占领，避免在正在使用的服务器上运行这些测试动作。

手动复测安卓时可运行 `python tests/androidhost.py`。脚本启动临时战役服和桌面玩家，输出随机端口，约 24 分钟后自动退出。v0.1.0 的 F-Droid 测试使用 `python tests/androidhost.py --fdroid`，该选项仅在临时服开启允许自定义客户端。可复制助手 JAR 并将副本后缀改为 ZIP，在独立安卓环境用同版游戏导入，重启后以 Mobile 为名连接测试服。在 build/android-run/commands.txt 末尾每行追加一个控制台命令，前缀 `PC ` 发给桌面测试客户端，单独一行 `exit` 结束。用 `admin add Mobile` 授权，在手机地图里调整上限、开启并行、开放始发地区、更换主区、前往并集合，用 `multi list` 和 `PC stats` 检查两端人数和区块。

## v0.1.1 验证方法

构建时会将 locale/en.tsv 的英文界面词条和原版内容名打包为共享字典，两端使用同一份字节码源。无须在服务器上安装语言包。原版中文和英文内容名称取自 Mindustry 资源。生成的 Java 文件仅存在于临时构建目录。

battle 测试原版无头服上的新建、保存、重载和返回合作。war 和 async 仅在隔离测试目录内向插件副本加入 tests/Fixture.java。该文件用于放入测试材料、触发真实发射载荷、延迟指定执行器和移除指定阵营的核心。构建入口只编译 src 或 client 及 shared，发布包不含该测试入口。

## 实现参考

研究了 [MindustryY 的区块运行环境](https://github.com/UniverseEmbedded/MindustryY/blob/e564f37ae4bb854d3d037a25029e28387c61cd71/core/src/mindustry/campaign/shared/runtime/InProcessSectorRuntime.java)、[调度器](https://github.com/UniverseEmbedded/MindustryY/blob/e564f37ae4bb854d3d037a25029e28387c61cd71/core/src/mindustry/campaign/shared/runtime/InProcessSectorScheduler.java) 和 [ArcY 的时间实现](https://github.com/UniverseEmbedded/ArcY/blob/7f745d067cfc2cede0305e4d8c1a25482bcab29b/arc-core/src/arc/util/Time.java)。这些项目在引擎内隔离运行上下文。这里用插件创建各区独立的类加载器和单线程执行器，在原版服务端上实现同进程并行。插件不打包修改过的引擎类。

入口包括 CampaignPlugin、Parallel、Room、Lane、SectorNet 和客户端 TechClick。地图按钮在 AtlasScreen 和 ParallelPanel，服务器在 CampaignAtlas 检查地图会话、设置版本、管理权限与目标，CampaignMenus 提供原版菜单。三条操作路径共用 Parallel 的区块管理逻辑。服务端统一负责连接、权限、科研和落盘。区块之间使用内存队列传递命令、库存请求和序列化网络包。完整源码以包内 LICENSE 为准。原版程序可从 [Mindustry v160.8](https://github.com/Anuken/Mindustry/releases/tag/v160.8) 获取，源码见 [Mindustry v160.8 源码](https://github.com/Anuken/Mindustry/tree/v160.8)。

## 0.1.2 降落台、战役和满载复测

准备匹配版本的原版桌面、无头服务端 JAR，运行 `python build.py`。请用本地隔离环境。下列程序会自动开设临时服、创建独立玩家目录并使用真实 SDL/OpenGL。压测需要较多内存和图形资源，建议单独运行。

```shell
python tests/pads.py 147
python tests/pads.py 157.4
python tests/pads.py 160.8
python tests/split.py 160.8 async
python tests/journey.py serpulo
python tests/journey.py erekir
python tests/androidhost.py --fdroid --pads
python tests/soak.py 3600 12
```

- `pads.py` 在临时服加入 Scenario，摆放并供给原版建筑，采集物资、耗水、冷却、优先级和存档。保留物流测试日志及截图在 `build/pads-版本/`。旧式回归单独走 `split.py 160.8 async`。
- `journey.py` 为带补给和战斗辅助的通关回归。输出 `build/journey-星球/时间戳/`，请勿将其中的测试插件或存档用于正常游戏。用 `python tests/reload_journey.py 该次目录` 在隔离副本替换成交付插件，逐一验证已通关的地图文件。
- `androidhost.py --fdroid --pads` 为 Android 160.8 准备临时地图。手机进入后在命令文件追加 `admin add 玩家名`、`PC /multi join serpulo 64`。等冰冻森林的发射台统计出口，再用安卓点零号地区接收台改线，追加 `scenario peek 170` 核对两台库存。脚本的 `--fdroid` 仅为临时服放行 F-Droid 构建。
- `soak.py` 参数为实时时长秒数和区块数。在临时服提高同 IP 测试身份上限，关闭自动胜负和波次，预置地图、补料并开放所有测试区。每区 24 条各 50 格的钛传送带、80 架星辉、2 个高级发射台、1 个接收台及卸货带。各区首尾相接运输。所有客户端完成分区并通过状态检查后开始计时，约每 30 秒采样，每 5 分钟另做一次显式保存，最后集合并重启重开各区。使用 `python tests/soak_audit.py build/soak-时间戳` 对完整一小时、12 区的采样、连接、集合和恢复作独立复核。样本中的每区一行依次为区块编号、tick、人数、钛传送带总数、有货带数、非玩家单位数、运行标志、累计发货件数和累计开始降落批数。

## 0.1.2 分区与模组回归

```shell
python tests/recovery.py 140
python tests/recovery.py 160.8
python tests/mods.py 160.8
python tests/war_atlas.py 160.8 duel
python tests/war_atlas.py 160.8 siege
python tests/soak.py 180 12
```

`recovery.py` 在临时服注入主区更新异常、分区故障和长时间阻塞，损坏测试存档，模拟待提交事务和扣款失败。`mods.py` 默认生成 Java、脚本与数据模组样例，也可在版本参数后传入本地模组路径。两个真实客户端的内容模组复测用 `python tests/split.py 160.8 modded`，先设置 `COOP_TEST_CONTENT` 为内容模组路径。可用 `COOP_TEST_CLIENT_MODS` 指定其他客户端工具，路径按操作系统的 PATH 分隔符连接。第三方模组不随仓库分发。`war_atlas.py` 在独立的桌面客户端和触控布局中检验对战地图和恢复。`soak.py 180 12` 用于短时调度回归，用 `python tests/soak_audit.py build/soak-时间戳 --minimum 180` 复核。长测仍应使用 3600 秒或更长时间。
