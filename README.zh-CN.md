# Oritech Addons One（Oritech：插件合一）

**🌐 语言：** [English](README.md) | [简体中文](README.zh-CN.md)

> 十三个机器插件、无线扩展插件、传输工具与过滤器，全部装进同一个 jar。

各版本的改动见 [CHANGELOG.zh-CN.md](CHANGELOG.zh-CN.md)。

[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)
[![Release](https://img.shields.io/badge/Release-1.3.0-blue.svg)](https://github.com/Xiao232ming/Oritech-Addons-One/releases/tag/v1.3.0)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1%20%7C%2026.1.2-brightgreen.svg)]()
[![Loader](https://img.shields.io/badge/Loader-NeoForge%20%7C%20Fabric-orange.svg)]()

## 📖 简介

**Oritech Addons One** 是 [Oritech](https://github.com/Rearth/Oritech) 的附属模组，新增三档扩展插件及其无线版本、存储与区块加载插件、可逐面配置的传输插件、销毁多余产物的插件，以及流体栏代理插件。

**1.3.0** 新增了**销毁插件**——销毁装不下的溢出产物，或按筛选列表销毁指定物品与流体；以及**流体栏代理插件**——把机器的某个流体罐映射到所处方块的每个面。

## 📦 新增内容

### 扩展插件

| 方块 | 作用 |
| --- | --- |
| **扩展插件Ⅰ / Ⅱ / Ⅲ型** | 在插槽中装入 Oritech 插件，并把全部效果转发给所连接的机器 |
| **无线扩展坞Ⅰ / Ⅱ / Ⅲ型** | 同样三档，但通过**目标标识器**绑定到机器，不必贴着机器 |

扩展插件Ⅱ型额外拥有**红石控制页**，并可为一台机器存放一个**销毁插件**。

### 存储、销毁与加载

| 方块 | 作用 |
| --- | --- |
| **仓库插件** | 为机器每个物品槽增加可配置的容量（默认 `+16`，范围 `1–64`） |
| **储罐插件** | 为机器每个流体罐增加可配置的容量（默认 `+8000 mB`，范围 `1000–32000 mB`） |
| **销毁插件** | 销毁机器的产物：装不下的溢出部分，或符合筛选的物品与流体 |
| **锚点插件** | 强制加载自身所在区块，或它所寄宿的扩展插件 / 扩展坞所在的区块 |

### 传输与代理

| 方块 | 作用 |
| --- | --- |
| **传输插件** | 放在机器或 Oritech 的机器扩展器上，在可旋转的三维预览上配置所服务方块的各个面；支持物品、流体与储能扩展器 |
| **扩展传输插件** | 放在 Oritech 的机器扩展器上，把六个面展开成方块网：每个面让扩展器背后的机器输入或输出，独立保存设置，并同时处理物品与流体 |
| **流体栏代理插件** | 显示所服务机器的流体罐，并把选中的那个罐映射到所处方块的每个面 |

## 🖥️ 界面与页面

所有页面都在右键打开的标签栏中，配色与 Oritech 自带界面保持一致。

- **插件页**——扩展插件中存放的插件，并带一台机器与插件模型的三维预览。无线扩展坞也可以列在这里（见 `showWirelessDocksInAddonPage`）。
- **无线页**——无线插件所绑定的机器，以及它当前所在的方块。
- **红石控制页**——五种红石模式、一个监控槽位与比较器输出。
- **物品栏代理页**——指定各个面作用在所服务机器的哪个物品栏上。
- **流体栏代理页**——机器的流体罐列表，选中其中一个即映射到每个面。
- **传输页 / 扩展传输页**——点击某个面设为输入、输出或双向；**自动化**开关让该面自行搬运物品与流体，**过滤**打开该面的过滤页。蓝色表示输入，橙色表示输出。鼠标悬停在面上会显示该面的朝向与所触碰的方块，预览中还会画出机器周围的方块，便于区分相邻的各个面。
- **销毁页**——两个模式按钮；筛选模式下显示 `4 × 3` 物品格、`2 × 2` 流体筛选罐，以及**白名单**、**NBT**、**组件**三个开关。三个开关都是 Oritech 自带的筛选开关，因此这里的匹配规则与 Oritech 物品筛选器完全相同。

### 销毁插件的工作方式

| 模式 | 行为 |
| --- | --- |
| **溢出销毁**（默认） | 机器装不下的那部分产物被销毁，已经存入的部分不受影响 |
| **筛选销毁** | 凡是符合筛选的物品与流体，在进入机器之前就被销毁 |

筛选只在**筛选销毁**模式下生效——**溢出销毁**时筛选区会蒙上一层灰色且不响应点击。**白名单**开启时只销毁列表中的条目；关闭时销毁列表之外的一切。因此空列表意味着：白名单开 = 什么都不销毁，白名单关 = 全部销毁，请在关闭白名单之前先配好列表。

## ⚙️ 配置

通用配置文件为 `config/oritechaddonsone-common.toml`。可在游戏内通过 NeoForge 配置界面修改，Fabric 侧则通过 **Mod Menu**。

| 配置项 | 默认值 | 范围 | 含义 |
| --- | --- | --- | --- |
| `type1Slots` | 5 | 1 – 72 | 扩展插件Ⅰ型可用的插件槽数 |
| `type2Slots` | 5 | 1 – 72 | 扩展插件Ⅱ型可用的插件槽数 |
| `type3SlotCapacity` | 1024 | ≥ 1 | 扩展插件Ⅲ型单个槽位能容纳的插件数量 |
| `warehouseAddonSlots` | 16 | 1 – 64 | 每个仓库插件为机器每个物品槽增加的格数 |
| `tankAddonCapacity` | 8000 | 1000 – 32000 | 每个储罐插件为机器每个流体罐增加的容量（mB） |
| `transferItemsPerTick` | 64 | 1 – 6400 | 每个已配置面每 tick 搬运的物品数 |
| `transferFluidPerTick` | 1000 | 1 – 1000000 | 每个已配置面每 tick 搬运的流体量（mB） |
| `showWirelessDocksInAddonPage` | true | – | 在插件页面及其三维预览中列出该机器的无线扩展坞并显示其模型 |
| `showCableConnectionOverlay` | true | – | 扩展插件连接线缆时的视觉效果 |

## 🎮 游戏版本与前置

| 发行版 | Minecraft | 加载器 | Oritech | JDK |
| --- | --- | --- | --- | --- |
| **26.1.2**（默认分支） | 26.1.2 | NeoForge 26.1.2.109+ | 2.0.0-exp11+ | 25 |
| **1.21.1 NeoForge** | 1.21.1 | NeoForge 21.1.200+ | 1.2.12+ | 21 |
| **1.21.1 Fabric** | 1.21.1 | Fabric Loader 0.15.11+ | 1.2.12+ | 21 |

### 必需

- [Oritech](https://github.com/Rearth/Oritech)，以及对应发行版的加载器。
- **26.1.2：** 客户端需要 Athena（Oritech 的前置）。
- **1.21.1（NeoForge 与 Fabric）：** Architectury API 13.0.2+、客户端 Athena 4.x、GeckoLib 4.x。
- **1.21.1 Fabric：** Fabric API、Forge Config API Port 21.1.x。

Oritech 的 Fabric 版本已内置 Team Reborn Energy，无需单独安装。

### 可选 / 联动

- [Oritech Things](https://github.com/Rearth/Oritech-Things) —— 它的分级插件可以放进扩展插件Ⅰ型与Ⅲ型。
- Fabric 侧的 **Mod Menu** —— 提供游戏内配置界面。

## 🚀 安装方法

1. 为你的 Minecraft 版本安装 **NeoForge** 或 **Fabric**。
2. 下载与发行版对应的 jar：
   - `oritechaddonsone-1.3.0+mc26.1.2.jar` —— Minecraft 26.1.2 / NeoForge；
   - `oritechaddonsone-neoforge-1.3.0+mc1.21.1.jar` —— Minecraft 1.21.1 / NeoForge；
   - `oritechaddonsone-fabric-1.3.0+mc1.21.1.jar` —— Minecraft 1.21.1 / Fabric。
3. 安装 **Oritech** 及上面列出的必需前置。
4. 把下载的 jar 放入 `mods` 文件夹并启动游戏。
5. Fabric 侧如需在游戏内修改配置，请安装 **Mod Menu**。

## 🛠️ 从源码构建

两个分支使用不同的工具链，JDK 必须与分支一致：

| 分支 | JDK | 命令 | 产物 |
| --- | --- | --- | --- |
| `26.1.2` | 25 | `./gradlew build` | `build/libs/oritechaddonsone-1.3.0+mc26.1.2.jar` |
| `1.21.1` | 21 | `./gradlew build` | `neoforge/build/libs/…-neoforge-1.3.0+mc1.21.1.jar` 与 `fabric/build/libs/…-fabric-1.3.0+mc1.21.1.jar` |

`1.21.1` 分支的 NeoForge 与 Fabric 两个发行版都由同一个 `common` 模块构建；首次构建需要联网拉取 Oritech 与映射，请至少在线跑一次。

## 🤝 贡献

欢迎任何人以任何形式贡献！

- 提交 **Issue** 反馈 Bug 或建议新功能。
- 提交 **Pull Request** 贡献代码或改进。

提交前请确保你的改动已经过充分测试。

## 📄 许可证

本项目采用 **MIT 许可证** — 详见 [LICENSE](LICENSE) 文件。

## 🙏 致谢

- **Rearth** — 创造了 [Oritech](https://github.com/Rearth/Oritech) 这个优秀的模组。
- **DeepSeek-V41-Flash** — 为项目开发提供代码帮助。

---

*用 ❤️ 为 Oritech 社区制作。*
