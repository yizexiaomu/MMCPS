# MMCPS 0.1.3 使用指南

Mindustry 多线程战役与 PvP 服务器 · Mindustry Multithreaded Campaign & PvP Server

[发展规划](../ROADMAP.md) · [基础操作](guide.md) · [故障恢复](recovery.md) · [版本测试](testing-013.md) · [English](#english)

## 安装与升级

建议在副本上试用。旧服先集合、输入 `campsave` 和 `exit`。对战中先用 `war save`、`war stop`。备份整个 `config`，包括隐藏目录和 `settings.bin`。保留游戏版本、依赖和内容模组。

- 服主使用 Java 17 和对应版本的原版专用服。移出旧的 `CoopCampaign-Parallel-*.jar`，把一份 `MMCPS-Server-140-160.8.jar` 放到 `config/mods`。启动后输入 `campaign`。如使用另行打包的本地 160.8 整合包，解压以后可直接运行 `start-server.bat` 或 `sh start-server.sh`。
- 玩家先移出旧的 TechClick 助手。按游戏版本选择 `MMCPS-Client-140-146`、`MMCPS-Client-147-153` 或 `MMCPS-Client-154-160.8`。桌面导入 JAR，安卓直接导入同档 ZIP。新旧文件的内部 ID 相同，不能重复安装。
- 旧存档、命令、模组 ID 和网络协议前缀延续 0.1.2。项目改名不会自动移动或删除任何目录。[下载 0.1.3](https://github.com/yizexiaomu/Mindustry-Coop-Campaign/releases/tag/v0.1.3)。
- 在星球地图打开 **并行区块 → 服务器管理**。PvP 中打开 **PvP → 服务器管理**。未装助手可输入 `/campops` 使用原版按钮菜单。控制台输入指令时去掉开头的斜杠。

## 区块调度

先用 `/multi on` 开启并行。例子中的区块编号来自 160.8，以本服 `/multi list` 为准。

| 操作 | 游戏内指令 | 作用 |
| --- | --- | --- |
| 查询 | `/camplife list` | 常驻、休眠、目标频率与当前调度上限 |
| 休眠超时 | `/camplife idle 300` | 默认空闲 300 秒，支持 5 至 86400 秒，0 关闭自动休眠 |
| 战斗宽限 | `/camplife combat 120` | 默认 120 秒，支持 0 至 3600 秒。最后一位玩家离开仍处于波次或进攻的地图后继续推进，期间可能失守 |
| 常驻 | `/camplife pin erekir 10 30` | 无人时以 30 TPS 为目标，可设 1 至 60，省略为 60 |
| 取消常驻 | `/camplife unpin erekir 10` | 恢复普通空区规则 |
| 负载调度 | `/camplife adaptive on` | 默认开启。关闭用 `off` |
| 手动休眠 | `/camplife sleep erekir 10` | 保存后释放模拟线程和类加载器，腾出一个运行名额 |
| 唤醒 | `/camplife wake erekir 10` | 只加载，玩家留在原处 |
| 玩家返回 | `/multi join erekir 10` | 前往已开放的休眠区时自动载入。也可在管理界面选 **休眠区块** |

有人区以 60 TPS 为目标。自动调度每半秒检查模拟帧负载和 JVM 堆使用率。单区计算占比超过 82% 或已用堆高于上限的 86% 时，逐步降低无人常驻区的频率上限，压力解除后逐步回升。低频会降低无人区的实际生产速度。全服暂停和区块手动暂停优先。

原始托管区承担网络和协调任务，保留在内存中，常驻只能设 60 TPS。当前主区、有人区、常驻区、手动暂停区、故障区和战斗宽限期内的区块不会自动卸载。正常空区会暂停，超时后保存并卸载。休眠地图重新参与游戏自身的战役回合计算，产出受版本、星球规则、出口均值、攻击状态和战役是否在推进影响。全服没有活动区时不会凭空补算现实时间。

已休眠的开放列表在本次并行会话中有效。常驻设置跨重启保留，下次 `multi on` 时恢复仍有基地的常驻区，受同时运行上限约束。并行名额满时，唤醒会先尝试保存并卸载最久未使用的合格空区。没有空位时会拒绝此次请求，保留玩家当前位置。PvP 沿用其战局和远征调度，合作模式的常驻与回档不适用于 PvP。

## 备份和回档

**服务器管理 → 历史存档 → 选择备份区块**。默认每 15 分钟开始一轮，每区保留 8 个版本。每秒最多处理一个区块，避免同一帧集中写盘。调小保留数后，下次成功备份相应区块时清理较早版本。

| 游戏内指令 | 功能 |
| --- | --- |
| `/campbackup interval 30` | 备份间隔以分钟计，0 关闭，最大 1440 |
| `/campbackup keep 12` | 每区保留 2 至 100 个版本 |
| `/campbackup save serpulo 64` | 立即生成一个版本 |
| `/campbackup list serpulo 64` | 列出时间和版本号 |
| `/campbackup restore serpulo 64 版本号 confirm` | 验证并回退单个区块。用实际的 13 位版本号替换占位文字 |

回档前先撤出该区全部玩家，等待旧式在途物资结清。服务端会校验游戏版本、内容注册表、区块身份和 SHA-256，再保存回档前的版本。操作只回退该区地图与区块数据，**其他区块、共享科技及过去已完成的跨区交易保持现状**。因此回档有可能使以前运出的物资产生重复或损失。建议先暂停、核对库存并单独备份整个 `config`。原始托管区回档会短暂停顿。额外分区提交后会重建，看到恢复成功提示后再前往。主动回档不占额外分区的自动故障恢复次数。

历史位置为 `config/campaign/.history/地图文件名/版本号/`。历史版本、镜像和主存档在同一块磁盘上，仍需另外保留异地备份。

## 性能和模组

- `/campperf` → **历史曲线**，选择地图。服务器保存近期 120 个采样点，约每秒一次。新版助手点 **助手曲线** 查看图形快照。无助手可读文本趋势，或用 `/campperf history serpulo 170`。TPS 和平均耗时按区块统计，堆内存为整个 JVM 的已用值。
- `/campperf profile serpulo 170` 只采样所选区块的模拟线程，持续约 10 秒，结束后用 `/campperf result` 查看建筑更新类和模组包名的调用栈命中排序。一次只能采一个区。结果是热点线索，无法精确区分复用同一 Java 类的建筑、脚本、后台线程或原生库的 CPU 时间。暂停或负载过低时可能无命中。
- `/campmods` 检查游戏报告的内容错误、缺失依赖、重复编号与名称、启用状态、版本基线和运行中分区的注册表。确认新组合正常以后，服主可用 `/campmods accept` 更新本地版本基线。插件在游戏装载后运行，游戏自身启动前就崩溃的模组需要从原版日志排查。不能据此断言所有模组都兼容。

![助手性能曲线](mmcps-history.png)

## 跨区聊天与玩家管理

| 游戏内指令 | 功能 |
| --- | --- |
| `/campchat global`、`/campchat local`、`/campchat team` | 切换普通消息的默认频道。初始为本区，重连恢复默认。后面加正文只发一次 |
| `/campmsg 玩家名 内容` | 跨区私聊。也可以在在线玩家菜单点 **下一条消息私聊**，输入下一条普通消息。用 `/campchat local` 取消 |
| `/campwho` | 查看在线编号、名称、区块和权限组。普通玩家看不到 PvP 敌方位置 |
| `/campmove goto 玩家名` | 管理员前往该玩家所在区块 |
| `/campmove recall 玩家名` | 把该玩家带到自己所在区块。控制台召回至主区，PvP 使用初始战场 |
| `/campmove to 玩家名 erekir 10` | 指定传送目标。合作区须已开放，对战仍须满足该玩家队伍的进入条件 |

有空格或重名时可用 `/campwho` 显示的 `#编号` 替代名称。切区后编号可能变化。队伍消息只发给同一队，私聊仅发给收发双方。游戏命令日志或其他管理插件仍可能记录聊天指令，勿用于发送敏感信息。

## 权限组

控制台可执行 `camprole set 玩家名 owner` 指定插件服主。只在服务端控制台授予或撤销 owner。插件权限绑定玩家身份和该服务器的安装标识。授予插件组不会修改原版管理员标志。原版管理员仍有管理权，需要降级时先从控制台撤销其原版权限。

| 内置组 | 默认能力 |
| --- | --- |
| `owner` | 插件全部能力，管理自定义组、指定插件管理员、接受模组版本基线 |
| `admin` | 所有运行管理功能，可给普通成员分配建筑师、玩家、访客 |
| `builder` | 旅行、建造、聊天、运输改线和战斗，不消耗共享科研库存 |
| `player` | 旅行、建造、聊天、战斗和按全服科研策略投入资源 |
| `visitor` | 旅行、聊天和按策略查看。拦截原版建造、拆除、配置等受管操作。仍可移动和射击，不提供完全旁观隔离 |

`/camprole list` 查看各组和能力。`/camprole define operator travel,chat,perf` 建立或替换一组，`/camprole set 玩家名 operator` 分配。自定义组名以小写英文字母开头，最长 22 个字符，可包含数字、下划线和短横线。也可以在 **权限组管理** 中新建自动编号的组，逐项点选权限。`/camprole show operator` 查看能力。内置组固定。

| 能力 | 范围 |
| --- | --- |
| `travel`、`build`、`chat` | 自主切区、游戏原生受管操作、MMCPS 聊天 |
| `research`、`fight` | 科研投入、对战远征与增援 |
| `speed`、`sector`、`route` | 调速、并行与切区及发射、运输路线 |
| `save`、`perf`、`mods` | 存档和重试、性能信息、模组诊断 |
| `life`、`backup`、`restore` | 调度、历史备份、恢复。恢复需同时拥有 backup 和 restore |
| `move`、`war` | 玩家调度、对战设置 |

`techperm` 仍限制科研，`speedperm all` 会额外向访客以外的队员开放调速。命令只管理本插件和接入原版操作过滤器的动作。第三方管理插件需要单独配置。

## 从其他运行中的基地发射

开启并行后，在星球地图选择目的地，再点 **并行区块 → 选择发射基地**。也可用 **服务器管理 → 跨区发射**。按需选择核心和载荷，确认库存和费用后发射。玩家保持原位置，发射成功后可以自行前往新区块。

例子 `/camplaunch serpulo 64 219 core=shard copper=300`。参数依次为星球、来源区、目的区、可选核心和载荷。来源区必须已开放、安全并满足原版发射条件，目标须满足科技和邻接规则。固定载荷地图不要附加 cargo。系统在来源区核对即时库存，同时提交发射扣费与新地图。失败时撤销未提交扣料，已提交事务按恢复流程重放。

## English

Install one MMCPS server JAR in `config/mods`. Remove the previous CoopCampaign JAR first and keep a full backup. The old mod IDs and campaign paths are preserved. Choose the matching MMCPS client JAR on desktop or ZIP on Android. Open **Sectors → Server management** or type `/campops`. The console omits the leading slash.

Empty co-op workers sleep after 300 seconds. A sector recently left in combat has a 120-second grace period. Use `/camplife pin erekir 10 30` for a 30 TPS target without players, `/camplife unpin erekir 10` to release it, or `/multi join erekir 10` to wake and enter. Native offline production depends on campaign turns. The original host remains resident. PvP uses separate match rules.

Use `/campbackup list serpulo 64` for history. Empty the sector and settle pending freight before restoring. A rollback changes one map and its inventory only. Research and completed transfers remain in place. Default retention is eight generations per sector with a 15-minute interval. Keep external backups.

Use `/campperf` for history, heap and stack sampling, `/campmods` for diagnostics, `/campwho` for players, `/campchat team` for team chat, and `/campmsg Name message` for private chat. Console owners can assign roles with `camprole set Name owner`. Plugin roles do not grant stock admin rights. `/camplaunch serpulo 64 219 copper=300` launches directly from a live sector if all campaign requirements are met.
