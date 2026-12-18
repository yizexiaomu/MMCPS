# Mindustry 多线程战役与 PvP 服务器（MMCPS）

Mindustry Multithreaded Campaign & PvP Server

**本地开发版 0.1.3-dev** · [发展规划](ROADMAP.md) · [新功能和操作](docs/operations.md) · [开发版测试](docs/testing-013.md)

开发版增加空区休眠、常驻调度、历史回档、跨区发射、频道、玩家管理和自定义权限组。输入 `/campops` 或从星球地图的 **并行区块 → 服务器管理** 进入。普通玩家不需要安装助手也能使用原版菜单。

开发版服务端为 `MMCPS-Server-140-160.8.jar`。新客户端按游戏版本安装一份 `MMCPS-Client-*.jar` 或安卓 ZIP。升级先备份整个 `config`，再移出旧的 CoopCampaign 和 TechClick 文件。旧模组 ID 和存档位置保留。

## 已发布的稳定版

下方下载链接和基础说明对应 0.1.2。开发版的默认行为和配置见[开发版指南](docs/operations.md)。

**v0.1.2** 支持分区故障隔离与恢复、性能监控和内容模组加载。对战中也可以打开三维星球地图。[升级与恢复](docs/recovery.md) · [新版降落台](docs/landing-pads.md) · [远征军登陆作战](docs/expeditions.md)

**简体中文** · [English](README.en.md) · [塞普罗对战与平衡方案](docs/pvp.md)

在原版 Mindustry 专用服务器上一起打战役。玩家可以共享科技进度，也能分头行动，一个人留守零号地区，另一个人去埃里克尔开荒。管理员可以随时选择集合地点，带全员回到同一区块。

**[下载 v0.1.2](https://github.com/yizexiaomu/Mindustry-Coop-Campaign/releases/tag/v0.1.2) · [安装与指令](docs/guide.md) · [从源码构建](BUILD.md) · [测试范围](docs/testing.md)**

![星球地图与战役区块列表](docs/map.png)

## 安装

1. 服主准备与玩家版本一致的 [Mindustry 原版专用服务端](https://github.com/Anuken/Mindustry/releases) 和 Java 17。已有战役请先正常停服并备份整个 `config`。
2. 下载 [服务端插件（140 至 160.8）](https://github.com/yizexiaomu/Mindustry-Coop-Campaign/releases/download/v0.1.2/CoopCampaign-Parallel-140-160.8.jar)，放进服务端的 `config/mods/`。同一插件只保留一份。
3. 运行 `java -jar server-release.jar`，在服务端控制台输入 `campaign`，新建或继续战役。
4. 玩家通过“加入游戏”连接服务器。未安装助手也能使用聊天指令和原版菜单。

### 可选的客户端助手

按**游戏版本**选择一行。电脑导入 JAR，安卓从游戏的“模组 → 导入文件”导入 ZIP，无需解压。重启游戏后再进服。

| Mindustry 版本 | 电脑 | 安卓 |
| --- | --- | --- |
| 154 至 160.8，含 157.4 | [JAR](https://github.com/yizexiaomu/Mindustry-Coop-Campaign/releases/download/v0.1.2/TechClick-MobilePC-154-160.8.jar) | [ZIP](https://github.com/yizexiaomu/Mindustry-Coop-Campaign/releases/download/v0.1.2/TechClick-MobilePC-154-160.8.zip) |
| 147 至 153 | [JAR](https://github.com/yizexiaomu/Mindustry-Coop-Campaign/releases/download/v0.1.2/TechClick-MobilePC-147-153.jar) | [ZIP](https://github.com/yizexiaomu/Mindustry-Coop-Campaign/releases/download/v0.1.2/TechClick-MobilePC-147-153.zip) |
| 140 至 146 | [JAR](https://github.com/yizexiaomu/Mindustry-Coop-Campaign/releases/download/v0.1.2/TechClick-MobilePC-140-146.jar) | [ZIP](https://github.com/yizexiaomu/Mindustry-Coop-Campaign/releases/download/v0.1.2/TechClick-MobilePC-140-146.zip) |

电脑按 **N** 查看星球地图，按 **J** 打开科技树。安卓点左侧 **战役**。没有助手时，输入 `/planetmap`、`/tech` 或 `/multi`。

## v0.1.2 怎样开对战

**从合作战役进入**时，先关闭并行并集合，打开 **星球地图 → 并行区块 → PvP**。安卓也可以点 **战役 → PvP**。没装助手时输入 **`/war`**。点 **对战设置** 选好参数，再确认开局。控制台可以在未开地图时直接输入 `war start duel` 或 `war start siege`。

| 模式 | 开局与目标 |
| --- | --- |
| 双队开局 | 两队在同一区块远距离着陆，各有 29 × 29 格平整矿区，独立科研和发射。消灭对手在整个星球上的全部核心获胜 |
| 原版攻防 | 从零号地区开始，黄队远征，红队真人接管原版敌方建筑。黄队独占行星发射终端或红队摧毁所有黄方核心时结束 |

对战中按 **N** 或点 **PvP 下方的星球图标**。普通玩家能看战况、前往己方区块、选择发射目标。管理员可以直接点 **对战设置**，也可以从地图进入 **区块性能**。更新客户端助手至 0.1.2 才有新版三维对战地图。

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
- 所有区块共用一个 Java 进程和端口。额外开放的区块各有模拟线程，有人时完整运行，空区保持加载并暂停。上限默认 4 个，包含主区，可调到 2 至 12 个。
- 共享科研按所属星球扣料。全服调速支持暂停和 21 档倍率。未安装助手的玩家参与时建议保持 1 倍速。
- 地图的 **并行区块** 面板增加 **战役设置** 和 **运输路线**，也可用 `/campsettings`、`/camproute menu`。额外区块独立推进。新版物流按出口均值由本区接收台收货，旧式跨区直送在满仓时排队。存档、科研扣料和跨区迁移仍可能短暂停顿。
- 中文为默认说明语言。游戏内可用 `/lang en`、`/lang zh`、`/lang auto`，控制台可用 `camplang en` 切换主要反馈。游戏自带的内容描述跟随本地游戏语言。

## 许可与致谢

本项目使用 [GNU GPL v3](LICENSE)。[Mindustry](https://github.com/Anuken/Mindustry) 和 [Arc](https://github.com/Anuken/Arc) 由 Anuken 及贡献者开发。中文游戏资源取自 Mindustry，游戏截图展示实际联机界面。并行运行设计参考了 [MindustryY](https://github.com/UniverseEmbedded/MindustryY) 和 [ArcY](https://github.com/UniverseEmbedded/ArcY)，具体实现见[构建与测试](BUILD.md#实现参考)。
