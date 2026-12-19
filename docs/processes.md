# 0.1.4-dev3 分区进程管理

[English](processes.en.md) · [首页](../README.md) · [服务器管理](operations.md) · [恢复和模组](recovery.md) · [验证记录](testing-014.md)

**先在完整的 `config` 副本上试用。** 同时开多个区块时，默认仍使用同一个 JVM。若某个区块的模组容易卡死，或希望单独限制它的 Java 堆、重启它的模拟，可以只把这个区块放进独立进程。额外 JVM 会增加启动时间、进程间通信和内存开销。

## 第一次使用

1. 先用 Java 17 启动原版专用服，确认日志显示 `MMCPS 0.1.4-dev3`。使用整合包启动脚本时已经自动执行 `campaign`。
2. 管理员在星球地图打开 **并行区块 → 服务器管理 → 分区进程管理**。PvP 中也可从服务器管理进入。未安装助手可用 `/campops`，或直接输入下表的指令。
3. 在手动启动的空服上，可以依次执行下面的控制台命令。用 `multi open erekir` 打开埃里克尔的起始区。若已有战役正在托管，跳过 `campaign`。若已开启并行，跳过 `multi on`。

```text
campaign
campprocess mode process
multi on
multi open erekir
campprocess status
```

在列表中找到 `erekir 10` 和子进程 PID。玩家输入 `/multi join erekir 10` 前往，或在地图上选择进入。`multi off home` 仍按原规则集合并关闭合作并行。**仅切换默认模式不会集合玩家，也不会搬动正在运行的地图。**

## 设置与操作

控制台去掉斜杠。下表以已开放的 `erekir 10` 为例，实际名称和编号可查 `/multi list` 或 `/war status`。

| 游戏指令 | 生效范围 |
| --- | --- |
| `/campprocess status` | 查看默认策略、允许的节点、当前分区模式，以及进程的 PID 和堆用量 |
| `/campprocess mode thread` | 新建或唤醒的分区使用同进程独立模拟线程，初始默认值 |
| `/campprocess mode process` | 新建或唤醒的分区各自启动一个 JVM |
| `/campprocess heap 768` | 每个新子 JVM 的最大 Java 堆，单位 MiB，范围 256 至 8192，默认 768 |
| `/campprocess node local` | 新子进程默认放在本机。可换成启动时允许的 SSH 别名 |
| `/campprocess restart erekir 10` | 保存并热重启该实例，沿用其模式和节点，采用当前堆配置 |
| `/campprocess migrate erekir 10 process local` | 立即切到本机独立 JVM。省略 `local` 时使用默认节点 |
| `/campprocess migrate erekir 10 thread` | 将该区切回主服进程中的独立线程 |

- 模式、堆和节点的默认值持久保存。迁移只改变当前实例，休眠释放后重新唤醒使用当时的默认值。故障重建则沿用出故障时的实例策略。
- 进程管理需要 `process` 权限。控制台、服主和管理员默认拥有。服主可以建立自定义组，例如 `/camprole define operator travel,chat,perf,process`。分配新组会替换玩家现有组，请按需保留建造等权限。`perf` 负责性能和恢复面板，`sector` 负责并行开关，详见[权限组](operations.md#权限组)。
- `-Xmx` 限制每个子 JVM 的堆。进程总占用还包括原生内存、线程栈、代码缓存等。主服使用自己的启动参数。热切换期间新旧实例暂时共存，请预留内存。`/campperf` 可看 TPS、PID、节点、堆和历史，线程模式下同 JVM 的区块共享堆读数。

## 切换与恢复

原始合作托管区、PvP 大厅和玩家连接留在主进程。更改主区只调整默认到达地点。可迁移的对象包括开放的额外合作区和 PvP 战场。每个活动区独立推进，玩家可跨线程和进程前往其他区块，只连接主服端口。

热切换会暂停目标区的模拟，等待操作完成并保存，然后从已提交存档启动替换实例。只有新实例准备好所有在线玩家的地图数据后，主服才切换连接并关闭旧实例。准备失败时保留健康的旧区。区内玩家会重新加载地图，无须手动重连。保存、初始化和等待远端节点时，主服也可能短暂停顿。建议先用空区和小型存档验证。

主服统一校验身份、权限和科技，管理跨区发射、货运、PvP 队伍及存档事务。进程只使用工作副本。子进程退出、模拟异常，或正常运行时心跳中断超过 12 秒会触发隔离。合作玩家回到原始托管区，恢复后自行重进。PvP 玩家经大厅尝试回到战场。每次故障最多重试 3 次，60 秒内已成功自动重建 3 次后再次故障需要手动重试。排除问题后使用 `/campperf retry erekir 10`。查看主服日志及 `config/campaign-workers` 下保留的 `worker.log`。

恢复以已提交的数据为准，未保存的进度可能丢失。独立 JVM 无法替主服接管网络、共享账本或磁盘。单区回档也不会撤销已经完成的跨区转账和科技。定期备份整个 `config`，包括隐藏文件和对战目录。

## 可选的远端节点

本机独立进程无需 SSH。远端接口供服主手动指定可信节点，适合低延迟局域网。模拟更新需要管道往返，延迟会影响运行速度。当前只验证了本机 SSH 回环，跨物理机自动调度和故障接管留在 [0.3.0 规划](../ROADMAP.md)。

1. 主服安装 OpenSSH 客户端。为可信主机配置别名，例如 `node-a`。预先核对主机密钥并配置非交互认证。启动时使用 `BatchMode=yes` 和 `StrictHostKeyChecking=yes`，不会交互式要求密码。
2. 远端使用具备 POSIX shell 和 Java 17 的专用账号。在登录目录的 `mmcps/` 放入与主服完全一致的插件 `worker.jar` 和游戏服务端 `server.jar`。这两个名字只用于远端。启动命令会先执行 `cd mmcps`，使用 `worker.jar:server.jar` 类路径。请保持非交互登录的标准输出干净。
3. 在主服声明允许的别名。多个别名用英文逗号分隔，省略 `-Dmmcps.sshConfig=...` 时使用系统 SSH 配置。未声明时仅允许 `local`。以下示例需按实际配置修改。

```shell
java -Dmmcps.nodes=node-a,node-b -Dmmcps.sshConfig=/path/to/ssh_config -jar server-release.jar
```

4. 先用 `campprocess migrate erekir 10 process node-a` 迁移一个测试区，确认 `campprocess status` 显示远端别名和 PID。保存后可用 `campprocess migrate erekir 10 process local` 迁回。设置 `campprocess node node-a` 才会改变后续新子进程的默认节点。
5. 节点不可达时自动重建仍会尝试原节点。先恢复连接、校验文件和磁盘空间，再手动重试。请勿把远端临时目录当成备份。

主服和远端核对协议与两个 JAR 的 SHA-256。地图和已启用内容模组通过标准输入输出传送，无须共享存档目录。单文件上限 512 MiB，模组合计上限 2 GiB。工作节点会接触地图、模组代码、玩家连接标识及网络数据，应仅使用受信任的节点和模组。进程隔离无法阻止同一系统账号下的模组读写其他文件。
