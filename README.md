# Mindustry 多线程战役与 PvP 服务器（MMCPS）

Mindustry Multithreaded Campaign & PvP Server

**[下载预发布版 v0.1.4-dev3](https://github.com/yizexiaomu/MMCPS/releases/tag/v0.1.4-dev3)** · **[稳定版 v0.1.3](https://github.com/yizexiaomu/MMCPS/releases/tag/v0.1.3)** · **简体中文** · [English](README.en.md) · [安装与指令](docs/guide.md) · [服务器管理](docs/operations.md) · [测试记录](docs/testing-014-dev3.md) · [发展规划](ROADMAP.md)

> **下方下载均为 0.1.4-dev3 预发布版**，包含首个开发版以来的多进程、联合强攻和攻防修复。升级前请停服并备份完整的 `config`。有在途订单时请勿直接降级，回退时请恢复升级前的备份。

> **dev3 远征设置** 继承 dev2 攻防修复。新增每批兵力点数、首波增援冷却、跨区运输时间和进攻预警。四项默认关闭。管理员在 **PvP → 对战设置 → 远征设置 → 下一页** 修改，队员用 `/war flights` 查看运输和预警。[操作示例及退运规则](docs/expeditions.md) · [测试记录](docs/testing-014-dev3.md)
>
> **双队联合强攻** 可从多个已加载基地一次调兵。打开 **PvP → 对战设置 → 远征设置 → 下一页 → 双队强攻每批上限**，选择 **不限数量**，或输入 `/war exp attacksize unlimited`。默认沿用原上限。参见[部署与增援](docs/expeditions.md)、[防线对照测试](docs/testing-014-dev2.md)和[攻防平衡复测与修复记录](docs/balance-dev2.md)。
>
> 在 **服务器管理 → 分区进程管理** 选择运行方式，或输入 `/campprocess mode process`。默认保留多线程，切换默认值只影响新建和唤醒的分区。已开放的额外区块可单独热重启或迁移。详见[多进程指南](docs/processes.md)和[开发版实测](docs/testing-014.md)。

在原版 Mindustry 专用服上共享战役、研究科技，或在塞普罗开一场双队 PvP。开启并行后，玩家可以同时在不同区块发展。所有玩家共用一个游戏端口，额外区块可在主进程内多线程运行，也可各用一个独立 JVM。管理员能选择集合地点，把全员带回同一区块。

**0.1.3 的双队开局** 优先选择天然空地，两边都有连续五格宽的干地通向地图中心。厚墙会打通，深水会补成陆地，研究普通传送带后就能铺过去。只在新建双队首区时处理地形，已有存档不会重新挖路。

**服务器管理** 新增空区休眠、常驻限速、历史回档、性能曲线、模组诊断、跨区发射、聊天、玩家调度与权限组。打开 **并行区块 → 服务器管理** 或输入 `/campops`。不装客户端助手也能用原版菜单。

[星球对战](docs/pvp.md) · [远征军登陆](docs/expeditions.md) · [故障恢复和模组](docs/recovery.md) · [新版降落台](docs/landing-pads.md) · [从源码构建](BUILD.md)

![星球地图与战役区块列表](docs/map.png)

## 安装

升级时先保存、停服并备份完整的 `config`。移出旧的 CoopCampaign 和 TechClick 文件，同一端只保留一份。MMCPS 保留原模组 ID 和存档位置。

1. 服主准备与玩家版本一致的 [Mindustry 原版专用服务端](https://github.com/Anuken/Mindustry/releases) 和 Java 17。
2. 下载 [服务端插件（140 至 160.8）](https://github.com/yizexiaomu/MMCPS/releases/download/v0.1.4-dev3/MMCPS-Server-140-160.8.jar)，放进服务端的 `config/mods/`。同一插件只保留一份。
3. 运行 `java -jar server-release.jar`，在服务端控制台输入 `campaign`，新建或继续战役。
4. 玩家通过“加入游戏”连接服务器。未安装助手也能使用聊天指令和原版菜单。

### 可选的客户端助手

按**游戏版本**选择一行。电脑导入 JAR，安卓从游戏的“模组 → 导入文件”导入 ZIP，无需解压。重启游戏后再进服。

| Mindustry 版本 | 电脑 | 安卓 |
| --- | --- | --- |
| 154 至 160.8，含 157.4 | [JAR](https://github.com/yizexiaomu/MMCPS/releases/download/v0.1.4-dev3/MMCPS-Client-154-160.8.jar) | [ZIP](https://github.com/yizexiaomu/MMCPS/releases/download/v0.1.4-dev3/MMCPS-Client-154-160.8.zip) |
| 147 至 153 | [JAR](https://github.com/yizexiaomu/MMCPS/releases/download/v0.1.4-dev3/MMCPS-Client-147-153.jar) | [ZIP](https://github.com/yizexiaomu/MMCPS/releases/download/v0.1.4-dev3/MMCPS-Client-147-153.zip) |
| 140 至 146 | [JAR](https://github.com/yizexiaomu/MMCPS/releases/download/v0.1.4-dev3/MMCPS-Client-140-146.jar) | [ZIP](https://github.com/yizexiaomu/MMCPS/releases/download/v0.1.4-dev3/MMCPS-Client-140-146.zip) |

电脑按 **N** 查看星球地图，按 **J** 打开科技树。安卓点左侧 **战役**。没有助手时，输入 `/planetmap`、`/tech` 或 `/multi`。

## 怎样开对战

**从合作战役进入**时，先关闭并行并集合，打开 **星球地图 → 并行区块 → PvP**。安卓也可以点 **战役 → PvP**。没装助手时输入 **`/war`**。点 **对战设置** 选好参数，再确认开局。控制台可以在未开地图时直接输入 `war start duel` 或 `war start siege`。

| 模式 | 开局与目标 |
| --- | --- |
| 双队开局 | 两队在同一区块远距离着陆，各有 29 × 29 格可建矿区和通向中央的等长通道，独立科研和发射。消灭对手在整个星球上的全部核心获胜 |
| 原版攻防 | 从零号地区开始，黄队远征，红队真人接管原版敌方建筑。黄队独占行星发射终端或红队摧毁所有黄方核心时结束 |

对战中按 **N** 或点 **PvP 下方的星球图标**。普通玩家能看战况、前往己方区块、选择发射目标。管理员可以直接点 **对战设置**，也可以从地图进入 **区块性能**。试用开发版时建议两端版本一致。

![对战中的三维星球地图与区块性能](docs/pvp-map.png)

局内点 **PvP** 或输入 `/war`。初始科技、攻防红方科技、同时交火数、进攻补给、区块上限、暂停、保存都有对应按钮和指令。默认双方使用起始科技，最多两个交火区，进攻补给为零。[阅读完整规则、指令和六种平衡方案](docs/pvp.md)。

对战与合作分开存档。**`war stop` 会保存并断开玩家**，之后可用 `war resume` 恢复最近一局。首次试玩前请备份整个 `config`。

## 怎样分头行动

**并行模式默认关闭，仍在实验阶段。** 建议先用存档副本，以两个区块、1 倍速试运行。

管理员打开电脑地图左上角的 **并行区块**，或在安卓点 **战役 → 星球地图 → 并行**。开启后，选取符合发射条件的区块，确认开放。玩家点 **前往** 只会移动自己。

| 电脑管理面板 | 安卓分区实测 |
| --- | --- |
| ![开放区块与上限设置](docs/sectors.png) | ![两个区块各有一名玩家](docs/android.png) |

| 目的 | 游戏内指令 | 权限 |
| --- | --- | --- |
| 打开菜单、查看区块 | `/multi`、`/multi list` | 全员 |
| 开启并行、开放始发地区 | `/multi on`、`/multi open erekir 10` | 管理员 |
| 自己前往始发地区或返回主区 | `/multi join erekir 10`、`/multi join home` | 全员 |
| 把已开放的始发地区设为主区 | `/multi home erekir 10` | 管理员 |
| 设置可同时加载的区块数量 | `/multi limit 4` | 管理员 |
| 关闭并行并集合到主区 | `/multi off home` | 管理员 |

控制台使用管理指令时去掉斜杠。更换主区只改变新加入、重连和返回主区的目的地。需要把所有人带走时，选择 **关闭并行并集合**。

## 运行范围

- 适用于原版无头专用服。支持塞普罗、埃里克尔，并自动发现带生成器、区块网格和有效起点的可访问模组星球。PvP 仍限塞普罗。玩家本地主持不提供多区托管。
- 启用内容模组时，请确保服务端和玩家安装对应版本及依赖。分区会按原版流程装载 Java、脚本和数据内容，核对内容与网络包编号。模组自身须兼容对应的原版无头服。[兼容性说明和实测组合](docs/recovery.md#第三方模组)。
- 管理员可在地图查看区块负载。输入 `/campperf` 打开面板，`/campperf save erekir 10` 单独保存，`/campperf retry erekir 10` 重试恢复。请把示例编号换成当前版本的区块编号。
- 原始托管区留在主进程。额外开放的区块各有模拟线程，有人时完整运行，普通空区暂停，默认空闲 300 秒后保存并休眠。战斗宽限默认 120 秒，可单独设置常驻和限速。上限默认 4 个，包含主区，可调到 2 至 12 个。
- 共享科研按所属星球扣料。全服调速支持暂停和 21 档倍率。未安装助手的玩家参与时建议保持 1 倍速。
- 地图的 **并行区块** 面板增加 **战役设置** 和 **运输路线**，也可用 `/campsettings`、`/camproute menu`。额外区块独立推进。新版物流按出口均值由本区接收台收货，旧式跨区直送在满仓时排队。存档、科研扣料和跨区迁移仍可能短暂停顿。
- 中文为默认说明语言。游戏内可用 `/lang en`、`/lang zh`、`/lang auto`，控制台可用 `camplang en` 切换主要反馈。游戏自带的内容描述跟随本地游戏语言。

## 许可与致谢

本项目使用 [GNU GPL v3](LICENSE)。[Mindustry](https://github.com/Anuken/Mindustry) 和 [Arc](https://github.com/Anuken/Arc) 由 Anuken 及贡献者开发。中文游戏资源取自 Mindustry，游戏截图展示实际联机界面。并行运行设计参考了 [MindustryY](https://github.com/UniverseEmbedded/MindustryY) 和 [ArcY](https://github.com/UniverseEmbedded/ArcY)，具体实现见[构建与测试](BUILD.md#实现参考)。
