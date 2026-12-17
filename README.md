# Mindustry 联机战役

在原版 Mindustry 专用服务器上一起打战役。玩家可以共享科技进度，也能分头行动，一个人留守零号地区，另一个人去埃里克尔开荒。管理员可以随时选择集合地点，带全员回到同一区块。

**[下载 v0.1.0](https://github.com/yizexiaomu/Mindustry-Coop-Campaign/releases/tag/v0.1.0) · [安装与指令](docs/guide.md) · [从源码构建](BUILD.md) · [测试范围](docs/testing.md)**

![星球地图与战役区块列表](docs/map.png)

## 安装

1. 服主准备与玩家版本一致的 [Mindustry 原版专用服务端](https://github.com/Anuken/Mindustry/releases) 和 Java 17。已有战役请先正常停服并备份整个 `config`。
2. 下载 [服务端插件（140 至 160.8）](https://github.com/yizexiaomu/Mindustry-Coop-Campaign/releases/download/v0.1.0/CoopCampaign-Parallel-140-160.8.jar)，放进服务端的 `config/mods/`。同一插件只保留一份。
3. 运行 `java -jar server-release.jar`，在服务端控制台输入 `campaign`，新建或继续战役。
4. 玩家通过“加入游戏”连接服务器。未安装助手也能使用聊天指令和原版菜单。

### 可选的客户端助手

按**游戏版本**选择一行。电脑导入 JAR，安卓从游戏的“模组 → 导入文件”导入 ZIP，无需解压。重启游戏后再进服。

| Mindustry 版本 | 电脑 | 安卓 |
| --- | --- | --- |
| 154 至 160.8，含 157.4 | [JAR](https://github.com/yizexiaomu/Mindustry-Coop-Campaign/releases/download/v0.1.0/TechClick-MobilePC-154-160.8.jar) | [ZIP](https://github.com/yizexiaomu/Mindustry-Coop-Campaign/releases/download/v0.1.0/TechClick-MobilePC-154-160.8.zip) |
| 147 至 153 | [JAR](https://github.com/yizexiaomu/Mindustry-Coop-Campaign/releases/download/v0.1.0/TechClick-MobilePC-147-153.jar) | [ZIP](https://github.com/yizexiaomu/Mindustry-Coop-Campaign/releases/download/v0.1.0/TechClick-MobilePC-147-153.zip) |
| 140 至 146 | [JAR](https://github.com/yizexiaomu/Mindustry-Coop-Campaign/releases/download/v0.1.0/TechClick-MobilePC-140-146.jar) | [ZIP](https://github.com/yizexiaomu/Mindustry-Coop-Campaign/releases/download/v0.1.0/TechClick-MobilePC-140-146.zip) |

电脑按 **N** 查看星球地图，按 **J** 打开科技树。安卓点左侧 **战役**。没有助手时，输入 `/planetmap`、`/tech` 或 `/multi`。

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

- 支持原版专用服的塞普罗、埃里克尔战役。客户端本地主持和第三方内容模组的多区运行暂不支持。
- 所有区块共用一个 Java 进程和端口。额外开放的区块各有模拟线程，有人时完整运行，空区保持加载并暂停。上限默认 4 个，包含主区，可调到 2 至 12 个。
- 共享科研按所属星球扣料。全服调速支持暂停和 21 档倍率。未安装助手的玩家参与时建议保持 1 倍速。
- 跨区物流尚不完整。迁移或维护前请集合，执行 `campsave`，正常退出并备份整个 `config`。

## 许可与致谢

本项目使用 [GNU GPL v3](LICENSE)。[Mindustry](https://github.com/Anuken/Mindustry) 和 [Arc](https://github.com/Anuken/Arc) 由 Anuken 及贡献者开发。中文游戏资源取自 Mindustry，游戏截图展示实际联机界面。并行运行设计参考了 [MindustryY](https://github.com/UniverseEmbedded/MindustryY) 和 [ArcY](https://github.com/UniverseEmbedded/ArcY)，具体实现见[构建与测试](BUILD.md#实现参考)。
