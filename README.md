# Oritech Addons One

**🌐 Language:** [English](README.md) | [简体中文](README.zh-CN.md)

> Thirteen machine addons, wireless extensions, transfer tools and filters for Oritech — in one jar.

See [CHANGELOG.md](CHANGELOG.md) for what changed in each release.

[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)
[![Release](https://img.shields.io/badge/Release-1.3.0-blue.svg)](https://github.com/Xiao232ming/Oritech-Addons-One/releases/tag/v1.3.0)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1%20%7C%2026.1.2-brightgreen.svg)]()
[![Loader](https://img.shields.io/badge/Loader-NeoForge%20%7C%20Fabric-orange.svg)]()

## 📖 About

**Oritech Addons One** is an addon for [Oritech](https://github.com/Rearth/Oritech). It adds extension addons in three tiers with wireless versions, storage and chunk-loading addons, transfer addons that configure every face of a machine, an addon that voids unwanted output, and a fluid proxy.

**1.3.0** adds the **Destroy Addon**, which voids overflow output or a configured list of items and fluids, and the **Fluid Proxy Addon**, which puts one tank of a machine on every face of the block it stands on.

## 📦 What it adds

### Extension addons

| Block | What it does |
| --- | --- |
| **Extension Addon I / II / III** | Hold Oritech's addons in their slots and forward every effect to the connected machine |
| **Wireless Extension Addon I / II / III** | The same three tiers, bound to a machine with the **Target Designator** instead of being attached to it |

Extension Addon II additionally owns a **redstone control page** and can hold a **Destroy Addon** for the machine it serves.

### Storage, voiding and loading

| Block | What it does |
| --- | --- |
| **Warehouse Addon** | Adds configurable item capacity to every machine slot (default `+16`, range `1–64`) |
| **Tank Addon** | Adds configurable fluid capacity to every machine tank (default `+8000 mB`, range `1000–32000 mB`) |
| **Destroy Addon** | Voids what the machine produces: either the output that does not fit, or the items and fluids that match a filter |
| **Chunk Anchor Addon** | Force-loads its own chunk, or the chunk of the addon or dock it is hosted by |

### Transfer and proxy

| Block | What it does |
| --- | --- |
| **Transfer Addon** | Sits on a machine or on Oritech's machine extender and configures the faces of the block it serves on a rotatable 3D preview; handles items and fluids and works with energy-storage extenders |
| **Extension Transfer Addon** | Sits on Oritech's machine extender and unfolds its six faces into a cube net: every face feeds or empties the machine behind the extender, keeps its own setting, and handles items and fluids |
| **Fluid Proxy Addon** | Shows the fluid tanks of the machine it serves and puts the chosen tank on every face of the block it stands on |

## 🖥️ Screens and pages

All pages live in the tabs of the block you right-click, and every page follows the colour language of Oritech's own screens.

- **Plugin page** — the addons stored in an extension addon, with a 3D model of the machine and the addons on it. Wireless docks can be listed here too (see `showWirelessDocksInAddonPage`).
- **Wireless page** — the machine a wireless addon is bound to, and the target it is currently on.
- **Redstone control page** — five redstone modes, a monitored slot and comparator output.
- **Item proxy page** — which inventory of the served machine the faces work on.
- **Fluid proxy page** — the machine's tanks, one of which is proxied onto every face.
- **Transfer page / Extension transfer page** — click a face to set it to input, output or both; **Automation** lets the face move items and fluids by itself and **Filter** opens that face's filter page. Blue marks input, orange marks output. Hovering a face names its direction and the block it touches, and the preview draws the blocks around the machine so neighbouring sides stay apart.
- **Destroy page** — two mode plates and, in filter mode, a `4 × 3` item grid, a `2 × 2` block of fluid filters and the three switches **白名单**, **NBT** and **组件**. The switches are Oritech's own filter switches, so a filter here matches by exactly the same rules as an Oritech item filter.

### How the Destroy Addon voids

| Mode | Behaviour |
| --- | --- |
| **Overflow void** (default) | The output that does not fit into the machine stays destroyed; the stored part is untouched |
| **Filter void** | Every produced item and fluid that matches the filter is destroyed before it enters the machine |

The filter only applies in **Filter void** mode — in **Overflow void** the grids are greyed out and do not react to clicks. With **white list** on, only the listed entries are destroyed; with it off, everything except the listed entries is. An empty list therefore means *destroy nothing* with the white list on and *destroy everything* with it off, so configure the list before turning the white list off.

## ⚙️ Configuration

The common config is `config/oritechaddonsone-common.toml`. Edit it in game through the NeoForge config screen, or through **Mod Menu** on Fabric.

| Option | Default | Range | Meaning |
| --- | --- | --- | --- |
| `type1Slots` | 5 | 1 – 72 | Usable addon slots of Extension Addon I |
| `type2Slots` | 5 | 1 – 72 | Usable addon slots of Extension Addon II |
| `type3SlotCapacity` | 1024 | ≥ 1 | How many addons one slot of Extension Addon III holds |
| `warehouseAddonSlots` | 16 | 1 – 64 | Item slots one warehouse addon adds to every machine slot |
| `tankAddonCapacity` | 8000 | 1000 – 32000 | mB one tank addon adds to every machine tank |
| `transferItemsPerTick` | 64 | 1 – 6400 | Items one configured face moves per tick |
| `transferFluidPerTick` | 1000 | 1 – 1000000 | mB of fluid one configured face moves per tick |
| `showWirelessDocksInAddonPage` | true | – | List the machine's wireless addons and show their models in the machine addon page and its 3D preview |
| `showCableConnectionOverlay` | true | – | Draw the energised acceptor plugin on an extension addon while a cable is connected |

## 🎮 Game versions & dependencies

| Distribution | Minecraft | Loader | Oritech | JDK |
| --- | --- | --- | --- | --- |
| **26.1.2** (default) | 26.1.2 | NeoForge 26.1.2.109+ | 2.0.0-exp11+ | 25 |
| **1.21.1 NeoForge** | 1.21.1 | NeoForge 21.1.200+ | 1.2.12+ | 21 |
| **1.21.1 Fabric** | 1.21.1 | Fabric Loader 0.15.11+ | 1.2.12+ | 21 |

### Required

- [Oritech](https://github.com/Rearth/Oritech) and the loader for your distribution.
- **26.1.2:** Athena on the client (required by Oritech).
- **1.21.1 (NeoForge and Fabric):** Architectury API 13.0.2+, Athena 4.x on the client and GeckoLib 4.x.
- **1.21.1 Fabric:** Fabric API and Forge Config API Port 21.1.x.

Oritech's Fabric build bundles Team Reborn Energy, so it does not need to be installed separately.

### Optional / Integrations

- [Oritech Things](https://github.com/Rearth/Oritech-Things) — its tiered addons fit into Extension Addon I and III.
- **Mod Menu** on Fabric — adds the in-game configuration screen.

## 🚀 Installation

1. Install **NeoForge** or **Fabric** for your Minecraft version.
2. Download the jar that matches your distribution:
   - `oritechaddonsone-1.3.0+mc26.1.2.jar` — Minecraft 26.1.2 / NeoForge;
   - `oritechaddonsone-neoforge-1.3.0+mc1.21.1.jar` — Minecraft 1.21.1 / NeoForge;
   - `oritechaddonsone-fabric-1.3.0+mc1.21.1.jar` — Minecraft 1.21.1 / Fabric.
3. Install **Oritech** and the required dependencies listed above.
4. Place the downloaded jars in your `mods` folder and launch the game.
5. On Fabric, install **Mod Menu** if you want to edit the config in game.

## 🛠️ Building from source

The two branches build on different toolchains, so the JDK has to match the branch:

| Branch | JDK | Command | Output |
| --- | --- | --- | --- |
| `26.1.2` | 25 | `./gradlew build` | `build/libs/oritechaddonsone-1.3.0+mc26.1.2.jar` |
| `1.21.1` | 21 | `./gradlew build` | `neoforge/build/libs/…-neoforge-1.3.0+mc1.21.1.jar` and `fabric/build/libs/…-fabric-1.3.0+mc1.21.1.jar` |

The `1.21.1` branch builds NeoForge and Fabric from the same `common` module; the first build resolves Oritech and the mappings from the network, so let it run online at least once.

## 🤝 Contributing

Contributions of all kinds are welcome!

- Submit an **Issue** to report bugs or suggest features.
- Open a **Pull Request** to contribute code or improvements.

Please make sure your changes are well-tested before submitting.

## 📄 License

This project is licensed under the **MIT License** — see the [LICENSE](LICENSE) file for details.

## 🙏 Credits

- **Rearth** — for creating the excellent [Oritech](https://github.com/Rearth/Oritech) mod.
- **DeepSeek-V41-Flash** — for providing code assistance during development.

---

*Made with ❤️ for the Oritech community.*
