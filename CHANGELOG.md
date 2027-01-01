# Changelog

**🌐 Language:** [English](CHANGELOG.md) | [简体中文](CHANGELOG.zh-CN.md)

All notable changes to Oritech Addons One are listed here.

## [1.3.0]

Two new addons, Oritech colour variants for every addon block, and a review pass over the whole transfer and filter UI.

### Added

- **Destroy Addon** — a machine addon that voids output. Two modes: **Overflow void** destroys whatever no longer fits into the machine, **Filter void** destroys matching items and fluids before they enter it. The filter page holds a `4 × 3` item grid, four fluid filters, and the three switches **white list**, **NBT** and **components**, which follow the rules of Oritech's own item filter. It attaches to a machine directly or is stored in a Type II extension addon.
- **Fluid Proxy Addon** — shows the fluid tanks of the machine it serves and puts the chosen tank on every face of the block it stands on. Works on a machine and on Oritech's machine extender, and offers every tank the machine lists in its own GUI, including the refinery chambers.
- **Colour variants** — every addon block takes Oritech's colour palette. Warehouse chests, transfer planks, state lights and the status gems of the anchor stay uncoloured, and the face and interface textures of the extension addons are rotated to match the way Oritech mirrors them.
- **Acceptor overlay** — connected extension addons show Oritech's energised acceptor plugin. Only the part of the model the addon does not cover is drawn, it is limited to addons a machine actually uses, superconductor cables count as connections, and it can be switched off with `showCableConnectionOverlay`.
- **Face tooltips** — hovering a face of a transfer addon names its direction and the block it touches; the extension transfer addon also names the neighbours of the block it serves.
- **Surrounding block preview** — the transfer page draws the blocks around the machine, so neighbouring sides of a machine are told apart at a glance. On 26.1.2 these are drawn as whole block models.
- **Jade integration** — wireless addons report the machine they are bound to in Jade's tooltip.
- **Config option** `showWirelessDocksInAddonPage` — lists the machine's wireless addons in its addon page and hides their models from the 3D preview when turned off.

### Changed

- The three filter switches of the destroy page, and the switches of the face filters, are Oritech's own toggle widgets, so they look and behave like the ones in Oritech's item filter.
- In **Overflow void** mode the destroy filter grids are greyed out and ignore clicks, because that mode does not read them.
- Destroy filter cells and fluid filters describe their content only when one is set, and a fluid filter names the fluid without an amount, since a filter stores no quantity.
- On the destroy page, an empty hand clears a filter cell or a fluid filter, a container sets the fluid, and a right click clears either.
- Addon recipes use item tags for their ingredients, so the ingredients follow the tags of packs that change them.
- Picker panels, the fluid proxy title bar and the modal backdrop were redrawn to match Oritech's screens, and the tab strip is veiled while a configuration panel is open.

### Fixed

- The drone port duplicated overflow items when the receiving block could not hold the package.
- Registering the addon colour property could crash a block during construction depending on the registration order.
- The fluid proxy gauge answered hovering outside its fill area.
- Refinery chamber tanks stayed in the fluid proxy picker after their module was removed.
- Addon packets are validated against the menu the player has open, so a client cannot edit the settings of a block it is not using.
- The destroy page no longer lets a click during the first state request overwrite the server's settings, and no longer accepts an out-of-range filter slot.
- Long English labels no longer overflow the destroy mode buttons or run into the fluid filters.

### Internal

- Client caches are cleared through one entry point, and the slot-role cache is keyed by dimension and position.
- The per-face transfer code is unified, the transfer map is tracked by a revision instead of being rescanned, and the plugin category is cached per block.
- Slot limits were moved out of the GUI layout, the fluid face handlers were deduplicated, and the transfer page drawing is shared between the two transfer addons.
- The redstone control page was moved out of the addon block entity, and the extension addon blocks and addon stats were aligned with upstream Oritech.
- Added repository notes on the build JDK, the jar delivery step and the development rules.

## [1.2.2]

The previous release. Adds the Redstone Control page for Extension Addon II, fluid transfer, per-block extension transfer settings and the in-game configuration screen.
