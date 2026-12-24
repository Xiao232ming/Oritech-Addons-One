package io.github.xiao232ming.oritechaddonsone;


import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import io.github.xiao232ming.oritechaddonsone.item.ExtensionAddonItem;
import io.github.xiao232ming.oritechaddonsone.item.PluginAddonItem;
import rearth.oritech.block.blocks.addons.MachineAddonBlock;
import rearth.oritech.block.entity.addons.AddonBlockEntity;
import rearth.oritech.init.BlockEntitiesContent;

import io.github.xiao232ming.oritechaddonsone.addon.DestroyAddons;
import io.github.xiao232ming.oritechaddonsone.addon.MachineStorageBonuses;
import io.github.xiao232ming.oritechaddonsone.addon.StorageBonusHolder;
import io.github.xiao232ming.oritechaddonsone.block.ChunkAnchorAddonBlock;
import io.github.xiao232ming.oritechaddonsone.block.DestroyAddonBlock;
import io.github.xiao232ming.oritechaddonsone.block.ExtensionAddonBlock;
import io.github.xiao232ming.oritechaddonsone.block.ExtensionAddonType;
import io.github.xiao232ming.oritechaddonsone.block.PaintableChunkAnchorAddonBlock;
import io.github.xiao232ming.oritechaddonsone.block.PaintableExtensionAddonBlock;
import io.github.xiao232ming.oritechaddonsone.block.PaintableExtensionTransferAddonBlock;
import io.github.xiao232ming.oritechaddonsone.block.PaintablePluginAddonBlock;
import io.github.xiao232ming.oritechaddonsone.block.PaintableWirelessExtensionAddonBlock;
import io.github.xiao232ming.oritechaddonsone.block.PluginAddonBlock;
import io.github.xiao232ming.oritechaddonsone.block.ExtensionTransferAddonBlock;
import io.github.xiao232ming.oritechaddonsone.block.FluidProxyAddonBlock;
import io.github.xiao232ming.oritechaddonsone.block.TransferAddonBlock;
import io.github.xiao232ming.oritechaddonsone.block.WirelessExtensionAddonBlock;
import io.github.xiao232ming.oritechaddonsone.block.entity.ChunkAnchorAddonBlockEntity;
import io.github.xiao232ming.oritechaddonsone.block.entity.DestroyAddonBlockEntity;
import io.github.xiao232ming.oritechaddonsone.block.entity.ExtenderFaceStorage;
import io.github.xiao232ming.oritechaddonsone.block.entity.ExtenderFaceFluidStorage;
import io.github.xiao232ming.oritechaddonsone.block.entity.ExtensionAddonBlockEntity;
import io.github.xiao232ming.oritechaddonsone.block.entity.ExtensionTransferAddonBlockEntity;
import io.github.xiao232ming.oritechaddonsone.block.entity.FacePluginStorage;
import io.github.xiao232ming.oritechaddonsone.block.entity.FluidProxyAddonBlockEntity;
import io.github.xiao232ming.oritechaddonsone.block.entity.MachineFaceConfigs;
import io.github.xiao232ming.oritechaddonsone.block.entity.MachineSlotRoles;
import io.github.xiao232ming.oritechaddonsone.block.entity.TransferAddonBlockEntity;
import io.github.xiao232ming.oritechaddonsone.block.entity.WirelessExtensionAddonBlockEntity;
import io.github.xiao232ming.oritechaddonsone.forge.LaserAimIndex;
import io.github.xiao232ming.oritechaddonsone.menu.ExtensionAddonLayout;
import io.github.xiao232ming.oritechaddonsone.menu.ExtensionAddonMenu;
import io.github.xiao232ming.oritechaddonsone.menu.FaceFilterMenu;
import io.github.xiao232ming.oritechaddonsone.network.FilterNetworking;
import io.github.xiao232ming.oritechaddonsone.network.DestroyNetworking;
import io.github.xiao232ming.oritechaddonsone.network.FluidProxyNetworking;
import io.github.xiao232ming.oritechaddonsone.network.ProxyNetworking;
import io.github.xiao232ming.oritechaddonsone.network.RedstoneNetworking;
import io.github.xiao232ming.oritechaddonsone.network.TransferNetworking;
import io.github.xiao232ming.oritechaddonsone.wireless.AddonEnergyGuard;
import io.github.xiao232ming.oritechaddonsone.wireless.AnchorForceLoad;
import io.github.xiao232ming.oritechaddonsone.wireless.WirelessLinks;

/**
 * An addon for Oritech (26.1.2) that adds the "Extension Addon" block.
 * <p>
 * The block is an Oritech machine addon (plugin) that itself holds up to five Oritech plugin items.
 * The stats of all inserted plugins are combined and applied to the machine the block is attached to.
 */
@Mod(OritechAddonsOne.MODID)
public class OritechAddonsOne {
    /** The mod id, must match gradle.properties and the block/item namespace. */
    public static final String MODID = "oritechaddonsone";
    /** Shared logger. */
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MODID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    /**
     * 扩展插件Ⅰ型 - 5 slots for the six stat plugins.
     * <p>
     * It is registered as a regular Oritech {@link MachineAddonBlock} with neutral stats (speed/efficiency x1,
     * no bonus capacity) and without support requirement, so it can be placed in any machine addon slot.
     */
    public static final DeferredBlock<ExtensionAddonBlock> EXTENSION_ADDON_1 = BLOCKS.registerBlock(
            ExtensionAddonType.TYPE_1.id(),
            properties -> new PaintableExtensionAddonBlock(properties, addonSettings(), ExtensionAddonType.TYPE_1),
            OritechAddonsOne::blockProperties);

    /** 扩展插件Ⅱ型 - slots for every other plugin (except the Heart of the Machine / inventory proxy). */
    public static final DeferredBlock<ExtensionAddonBlock> EXTENSION_ADDON_2 = BLOCKS.registerBlock(
            ExtensionAddonType.TYPE_2.id(),
            properties -> new PaintableExtensionAddonBlock(properties, addonSettings(), ExtensionAddonType.TYPE_2),
            OritechAddonsOne::blockProperties);

    /** 扩展插件Ⅲ型 - one dedicated slot per stat plugin, configurable capacity per slot. */
    public static final DeferredBlock<ExtensionAddonBlock> EXTENSION_ADDON_3 = BLOCKS.registerBlock(
            ExtensionAddonType.TYPE_3.id(),
            properties -> new ExtensionAddonBlock(properties, addonSettings(), ExtensionAddonType.TYPE_3),
            OritechAddonsOne::blockProperties);

    /**
     * 无线扩展坞 - the same three addons as full blocks. They are not machine addons: they are linked to
     * a machine with Oritech's target designator and apply their plugins from wherever they stand.
     */
    public static final DeferredBlock<WirelessExtensionAddonBlock> WIRELESS_EXTENSION_ADDON_1 = BLOCKS.registerBlock(
            wirelessId(ExtensionAddonType.TYPE_1),
            properties -> new PaintableWirelessExtensionAddonBlock(properties, ExtensionAddonType.TYPE_1),
            OritechAddonsOne::wirelessBlockProperties);

    /** 无线扩展坞Ⅱ型 - see {@link #WIRELESS_EXTENSION_ADDON_1}. */
    public static final DeferredBlock<WirelessExtensionAddonBlock> WIRELESS_EXTENSION_ADDON_2 = BLOCKS.registerBlock(
            wirelessId(ExtensionAddonType.TYPE_2),
            properties -> new PaintableWirelessExtensionAddonBlock(properties, ExtensionAddonType.TYPE_2),
            OritechAddonsOne::wirelessBlockProperties);

    /** 无线扩展坞Ⅲ型 - see {@link #WIRELESS_EXTENSION_ADDON_1}. */
    public static final DeferredBlock<WirelessExtensionAddonBlock> WIRELESS_EXTENSION_ADDON_3 = BLOCKS.registerBlock(
            wirelessId(ExtensionAddonType.TYPE_3),
            properties -> new WirelessExtensionAddonBlock(properties, ExtensionAddonType.TYPE_3),
            OritechAddonsOne::wirelessBlockProperties);

    /**
     * 仓库插件 - a stat plugin of its own: every installed one raises the stack limit of <b>every</b>
     * item slot of the machine by {@code Config#warehouseAddonSlots()}.
     * <p>
     * It is a plain Oritech {@link MachineAddonBlock} with neutral stats, so Oritech itself treats it like
     * any other plugin (it occupies an addon slot and contributes nothing to the six stats). The effect
     * is applied by this mod, see {@code MachineStorageBonuses}. Its model reuses the base and the
     * pedestal of Oritech's machine speed addon and replaces the crystal on top of the pedestal with a
     * miniature vanilla chest, see {@code models/block/warehouse_addon.json}.
     * <p>
     * It is a {@link PluginAddonBlock} because it needs its own block entity type, see
     * {@link #PLUGIN_ADDON_ENTITY}.
     */
    public static final DeferredBlock<PluginAddonBlock> WAREHOUSE_ADDON = BLOCKS.registerBlock(
            "warehouse_addon",
            properties -> new PaintablePluginAddonBlock(properties, pluginAddonSettings()),
            OritechAddonsOne::blockProperties);

    /**
     * 储罐插件 - the fluid counterpart of {@link #WAREHOUSE_ADDON}: every installed one raises the
     * capacity of <b>every</b> fluid tank of the machine by
     * {@code Config#tankAddonCapacity()}.
     * <p>
     * Its model is the same speed addon pedestal with a miniature Oritech fluid tank on top of it, see
     * {@code models/block/tank_addon.json}.
     */
    public static final DeferredBlock<PluginAddonBlock> TANK_ADDON = BLOCKS.registerBlock(
            "tank_addon",
            properties -> new PaintablePluginAddonBlock(properties, pluginAddonSettings()),
            OritechAddonsOne::blockProperties);

    /**
     * 销毁插件 - a neutral plugin that voids machine outputs. It can be attached to a machine or stored in
     * a Type II extension addon. Its artwork temporarily reuses the warehouse addon's models and textures.
     */
    public static final DeferredBlock<DestroyAddonBlock> DESTROY_ADDON = BLOCKS.registerBlock(
            "destroy_addon",
            properties -> new DestroyAddonBlock(properties, pluginAddonSettings()),
            OritechAddonsOne::blockProperties);

    /**
     * 锚点插件 - the chunk anchor: while it is attached to a machine, the chunk it stands in is force
     * loaded, so that piece of the world keeps running while no player is nearby.
     * <p>
     * It has no stats at all (neutral like the other two plugins of this mod), the effect is applied by
     * {@code AnchorForceLoad}. The same item can also be put into the reserved slot of an Extension Addon
     * or a Wireless Extension Dock, where it keeps the chunk of that addon / dock loaded.
     * <p>
     * Unlike the warehouse and tank addons this block uses its own block class and block entity
     * ({@link ChunkAnchorAddonBlock} / {@code ChunkAnchorAddonBlockEntity}), because the anchor has to learn which
     * machine claimed it - the warehouse and tank addons never need to know.
     */
    public static final DeferredBlock<ChunkAnchorAddonBlock> CHUNK_ANCHOR_ADDON = BLOCKS.registerBlock(
            "chunk_anchor_addon",
            properties -> new PaintableChunkAnchorAddonBlock(properties, pluginAddonSettings()),
            OritechAddonsOne::blockProperties);

    /**
     * 扩展传输插件 - the transfer addon: while it sits inside an Extension Addon, the machine that addon works
     * on can be filled from and emptied into through the addon's own six faces, one direction per face (see
     * the "Extension Transfer" page).
     * <p>
     * Placed in the world on Oritech's machine extender, the same plugin does this for the extender instead:
     * right clicking it opens the transfer page of the extender's own six faces, and the items are moved
     * between the machine behind the extender and the containers around it. That placed form has behaviour
     * of its own, so it uses its own block entity type ({@link #TRANSFER_ADDON_ENTITY}).
     * <p>
     * Like the warehouse and tank addons it is a neutral {@link PluginAddonBlock}, and the Extension Addon
     * Type II accepts it because that type takes every Oritech addon that is not one of the stat plugins.
     * Its model and texture are Oritech's inventory proxy addon for now, see
     * {@code models/block/transfer_addon.json}.
     */
    public static final DeferredBlock<ExtensionTransferAddonBlock> EXTENSION_TRANSFER_ADDON = BLOCKS.registerBlock(
            "extension_transfer_addon",
            properties -> new PaintableExtensionTransferAddonBlock(properties, pluginAddonSettings()),
            OritechAddonsOne::blockProperties);

    /**
     * 传输插件 - the second transfer plugin, whose <b>function</b> is exactly the one of {@link #TRANSFER_ADDON} and
     * whose page configures the faces on a rotatable 3D model of the machine it serves instead of on a cube net.
     * <p>
     * It supports both placements: hung on Oritech's machine extender it acts on the machine that extender was
     * claimed by, and hung directly on an Oritech machine it acts on that machine. In both cases a configured face
     * means a face of the <b>machine</b> and drives this plugin's own movement only - pipes, hoppers and other mods
     * connect to the machine itself, which Oritech already offers (see {@code TransferAddonBlockEntity}).
     * Because the machine is a real block of the world, 传输插件 needs its own block entity type
     * ({@link #TRANSFER_ADDON_ENTITY}).
     * <p>
     * Like the transfer addon it is a neutral {@link PluginAddonBlock}, and the Extension Addon Type II accepts it
     * because that type takes every Oritech addon that is not one of the stat plugins. Its model and textures are its
     * own, see {@code models/block/transfer_addon_on.json}.
     */
    public static final DeferredBlock<TransferAddonBlock> TRANSFER_ADDON = BLOCKS.registerBlock(
            "transfer_addon",
            properties -> new TransferAddonBlock(properties, pluginAddonSettings()),
            OritechAddonsOne::blockProperties);

    /**
     * 流体栏代理插件 - Oritech's inventory proxy addon for fluids. Placed like the transfer plugin it works on
     * the machine it hangs on (or on the machine behind the extender it hangs on) and proxies <b>one</b>
     * fluid tank of that machine to every face of the plugin (see {@link FluidProxyAddonBlockEntity}).
     * <p>
     * Its model and textures are Oritech's inventory proxy addon: the addon's own {@code .bbmodel} keeps the
     * upstream texture and only changes the shapes, so the block reads as the fluid sibling of the plugin it
     * mirrors. It is registered with Oritech's default addon settings - no tight bounding shape - because the
     * model fills the whole block, unlike the smaller plugins of this mod; and it uses its own block entity
     * type because the selected tank and the fluid handler are its own behaviour.
     */
    public static final DeferredBlock<FluidProxyAddonBlock> FLUID_PROXY_ADDON = BLOCKS.registerBlock(
            "fluid_proxy_addon",
            properties -> new FluidProxyAddonBlock(properties, MachineAddonBlock.AddonSettings.getDefaultSettings()),
            OritechAddonsOne::blockProperties);

    /**
     * Block items of all three types. They forward the block's tooltip to the item (the bridge Oritech
     * uses for its own blocks) and use the block name as their item name.
     */
    public static final DeferredItem<ExtensionAddonItem> EXTENSION_ADDON_1_ITEM = ITEMS.registerItem(
            ExtensionAddonType.TYPE_1.id(),
            properties -> new ExtensionAddonItem(EXTENSION_ADDON_1.get(), properties),
            () -> new Item.Properties().useBlockDescriptionPrefix());

    public static final DeferredItem<ExtensionAddonItem> EXTENSION_ADDON_2_ITEM = ITEMS.registerItem(
            ExtensionAddonType.TYPE_2.id(),
            properties -> new ExtensionAddonItem(EXTENSION_ADDON_2.get(), properties),
            () -> new Item.Properties().useBlockDescriptionPrefix());

    public static final DeferredItem<ExtensionAddonItem> EXTENSION_ADDON_3_ITEM = ITEMS.registerItem(
            ExtensionAddonType.TYPE_3.id(),
            properties -> new ExtensionAddonItem(EXTENSION_ADDON_3.get(), properties),
            () -> new Item.Properties().useBlockDescriptionPrefix());

    public static final DeferredItem<ExtensionAddonItem> WIRELESS_EXTENSION_ADDON_1_ITEM = ITEMS.registerItem(
            wirelessId(ExtensionAddonType.TYPE_1),
            properties -> new ExtensionAddonItem(WIRELESS_EXTENSION_ADDON_1.get(), properties),
            () -> new Item.Properties().useBlockDescriptionPrefix());

    public static final DeferredItem<ExtensionAddonItem> WIRELESS_EXTENSION_ADDON_2_ITEM = ITEMS.registerItem(
            wirelessId(ExtensionAddonType.TYPE_2),
            properties -> new ExtensionAddonItem(WIRELESS_EXTENSION_ADDON_2.get(), properties),
            () -> new Item.Properties().useBlockDescriptionPrefix());

    public static final DeferredItem<ExtensionAddonItem> WIRELESS_EXTENSION_ADDON_3_ITEM = ITEMS.registerItem(
            wirelessId(ExtensionAddonType.TYPE_3),
            properties -> new ExtensionAddonItem(WIRELESS_EXTENSION_ADDON_3.get(), properties),
            () -> new Item.Properties().useBlockDescriptionPrefix());

    /**
     * Block items of the warehouse and tank addons. They use {@link PluginAddonItem} because these two
     * plugins are neutral Oritech addons: Oritech's own tooltip describes nothing about them, so the item
     * states the effect this mod gives them (see the {@code tooltip.oritechaddonsone.*.desc} keys). The
     * bonus they show is read from the config the effect uses.
     */
    public static final DeferredItem<BlockItem> WAREHOUSE_ADDON_ITEM = ITEMS.registerItem(
            "warehouse_addon",
            properties -> new PluginAddonItem(WAREHOUSE_ADDON.get(), properties,
                    () -> "+" + Config.warehouseAddonSlots()),
            () -> new Item.Properties().useBlockDescriptionPrefix());

    /** Block item of the tank addon, see {@link #WAREHOUSE_ADDON_ITEM}. */
    public static final DeferredItem<BlockItem> TANK_ADDON_ITEM = ITEMS.registerItem(
            "tank_addon",
            properties -> new PluginAddonItem(TANK_ADDON.get(), properties,
                    () -> "+" + Config.tankAddonCapacity() + " mB"),
            () -> new Item.Properties().useBlockDescriptionPrefix());

    /** Block item of 销毁插件; its description line has no bonus number. */
    public static final DeferredItem<BlockItem> DESTROY_ADDON_ITEM = ITEMS.registerItem(
            "destroy_addon",
            properties -> new PluginAddonItem(DESTROY_ADDON.get(), properties),
            () -> new Item.Properties().useBlockDescriptionPrefix());

    /**
     * Block item of the anchor plugin. Its description line has no number of its own - the plugin forces a
     * chunk, it does not change a stat - so the item is registered without a green bonus argument and the
     * language key has no placeholder, see {@link PluginAddonItem#PluginAddonItem}.
     */
    public static final DeferredItem<BlockItem> CHUNK_ANCHOR_ADDON_ITEM = ITEMS.registerItem(
            "chunk_anchor_addon",
            properties -> new PluginAddonItem(CHUNK_ANCHOR_ADDON.get(), properties),
            () -> new Item.Properties().useBlockDescriptionPrefix());

    /**
     * Block item of the transfer addon. Like the anchor it changes no stat, so it is registered without a
     * bonus number and its description key has no placeholder.
     */
    public static final DeferredItem<BlockItem> EXTENSION_TRANSFER_ADDON_ITEM = ITEMS.registerItem(
            "extension_transfer_addon",
            properties -> new PluginAddonItem(EXTENSION_TRANSFER_ADDON.get(), properties),
            () -> new Item.Properties().useBlockDescriptionPrefix());

    /**
     * Block item of 传输插件. Like the anchor and the transfer addon it changes no stat, so it is
     * registered without a bonus number and its description key has no placeholder.
     */
    public static final DeferredItem<BlockItem> TRANSFER_ADDON_ITEM = ITEMS.registerItem(
            "transfer_addon",
            properties -> new PluginAddonItem(TRANSFER_ADDON.get(), properties),
            () -> new Item.Properties().useBlockDescriptionPrefix());

    /** Block item of 流体栏代理插件, see {@link #TRANSFER_ADDON_ITEM}. */
    public static final DeferredItem<BlockItem> FLUID_PROXY_ADDON_ITEM = ITEMS.registerItem(
            "fluid_proxy_addon",
            properties -> new PluginAddonItem(FLUID_PROXY_ADDON.get(), properties),
            () -> new Item.Properties().useBlockDescriptionPrefix());

    /** All plugin types share one block entity type, the type is read from the owning block. */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ExtensionAddonBlockEntity>> EXTENSION_ADDON_ENTITY =
            BLOCK_ENTITIES.register("extension_addon",
                    () -> new BlockEntityType<>(ExtensionAddonBlockEntity::new,
                            EXTENSION_ADDON_1.get(), EXTENSION_ADDON_2.get(), EXTENSION_ADDON_3.get()));

    /** The wireless addons have their own block entity type because they are a different block class. */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WirelessExtensionAddonBlockEntity>> WIRELESS_EXTENSION_ADDON_ENTITY =
            BLOCK_ENTITIES.register("wireless_extension_addon",
                    () -> new BlockEntityType<>(WirelessExtensionAddonBlockEntity::new,
                            WIRELESS_EXTENSION_ADDON_1.get(), WIRELESS_EXTENSION_ADDON_2.get(),
                            WIRELESS_EXTENSION_ADDON_3.get()));

    /**
     * Block entity type of the warehouse, tank and anchor addons.
     * <p>
     * The block entities are Oritech's ordinary {@link AddonBlockEntity} - the anchor uses
     * {@link ChunkAnchorAddonBlockEntity}, a subclass of it; the type exists because Minecraft validates the
     * block state against the block entity's type when the block entity is created
     * ({@code BlockEntity#validateBlockState}). Oritech's shared {@code oritech:addon} type only
     * lists Oritech's own addon blocks, so this type lists the plugin blocks of this mod instead and is
     * used by {@link PluginAddonBlock#newBlockEntity} as well as by the factory below (which is what
     * creates the block entities when a saved chunk is loaded again).
     * <p>
     * <b>Every new plugin block has to be listed here.</b> A block that is missing from this list throws
     * {@code IllegalStateException: Invalid block entity} as soon as it is placed.
     * <p>
     * The factory cannot be {@code AddonBlockEntity::new}: that two argument constructor passes Oritech's
     * shared type, which would fail the very same validation on load. The three argument constructor
     * takes the type explicitly, which is why the factory is a method of this class
     * ({@link #pluginAddonEntity}).
     */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AddonBlockEntity>> PLUGIN_ADDON_ENTITY =
            BLOCK_ENTITIES.register("plugin_addon",
                    () -> new BlockEntityType<AddonBlockEntity>(OritechAddonsOne::pluginAddonEntity,
                            WAREHOUSE_ADDON.get(), TANK_ADDON.get(), CHUNK_ANCHOR_ADDON.get(),
                            EXTENSION_TRANSFER_ADDON.get()));

    /** Placed destroy plugin has its own block entity because it stores the destroy configuration. */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DestroyAddonBlockEntity>> DESTROY_ADDON_ENTITY =
            BLOCK_ENTITIES.register("destroy_addon",
                    () -> new BlockEntityType<>(DestroyAddonBlockEntity::new, DESTROY_ADDON.get()));

    /**
     * Block entity type of the transfer addon. It is not part of {@link #PLUGIN_ADDON_ENTITY}: the placed
     * plugin has behaviour of its own (see {@link ExtensionTransferAddonBlockEntity}), so it uses the menu and the
     * face settings of an Extension Addon - a subclass, which is what its registered block entity has to be.
     */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ExtensionTransferAddonBlockEntity>> EXTENSION_TRANSFER_ADDON_ENTITY =
            BLOCK_ENTITIES.register("extension_transfer_addon",
                    () -> new BlockEntityType<>(ExtensionTransferAddonBlockEntity::new, EXTENSION_TRANSFER_ADDON.get()));

    /**
     * Block entity type of 传输插件: the same shape as {@link #EXTENSION_TRANSFER_ADDON_ENTITY} - the plugin
     * is an {@code ExtensionAddonBlockEntity} subclass, so it uses the menu and the per-face settings of an Extension
     * Addon - and its own type because it works on a different machine (see {@code TransferAddonBlockEntity}).
     */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TransferAddonBlockEntity>> TRANSFER_ADDON_ENTITY =
            BLOCK_ENTITIES.register("transfer_addon",
                    () -> new BlockEntityType<>(TransferAddonBlockEntity::new, TRANSFER_ADDON.get()));

    /**
     * Block entity type of 流体栏代理插件: an {@code ExtensionAddonBlockEntity} subclass like the transfer
     * plugin's, so it uses the shared menu and screen, and its own type because its fluid handler and selected
     * tank are its own behaviour (see {@link FluidProxyAddonBlockEntity}).
     */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluidProxyAddonBlockEntity>> FLUID_PROXY_ADDON_ENTITY =
            BLOCK_ENTITIES.register("fluid_proxy_addon",
                    () -> new BlockEntityType<>(FluidProxyAddonBlockEntity::new, FLUID_PROXY_ADDON.get()));

    public static final DeferredHolder<MenuType<?>, MenuType<ExtensionAddonMenu>> EXTENSION_ADDON_MENU =
            MENUS.register("extension_addon", () -> IMenuTypeExtension.create(ExtensionAddonMenu::new));

    /**
     * The container behind the 过滤 page of a transfer face. Its own type because the filter is a dozen items and
     * three switches rather than a page of settings, and because it is opened for <em>one filter</em> instead of
     * for a whole block - see {@code FaceFilterMenu}.
     */
    public static final DeferredHolder<MenuType<?>, MenuType<FaceFilterMenu>> FACE_FILTER_MENU =
            MENUS.register("face_filter", () -> IMenuTypeExtension.create(FaceFilterMenu::new));

    /** Own creative tab, so the blocks are always reachable even if Oritech changes its own tabs. */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("extension_addons",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.oritechaddonsone"))
                    .icon(() -> new ItemStack(EXTENSION_ADDON_1_ITEM.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(EXTENSION_ADDON_1_ITEM.get());
                        output.accept(EXTENSION_ADDON_2_ITEM.get());
                        output.accept(EXTENSION_ADDON_3_ITEM.get());
                        output.accept(WIRELESS_EXTENSION_ADDON_1_ITEM.get());
                        output.accept(WIRELESS_EXTENSION_ADDON_2_ITEM.get());
                        output.accept(WIRELESS_EXTENSION_ADDON_3_ITEM.get());
                        output.accept(WAREHOUSE_ADDON_ITEM.get());
                        output.accept(TANK_ADDON_ITEM.get());
                        output.accept(DESTROY_ADDON_ITEM.get());
                        output.accept(CHUNK_ANCHOR_ADDON_ITEM.get());
                        output.accept(EXTENSION_TRANSFER_ADDON_ITEM.get());
                        output.accept(TRANSFER_ADDON_ITEM.get());
                        output.accept(FLUID_PROXY_ADDON_ITEM.get());
                    })
                    .build());

    /**
     * Settings of this mod's own plugin holders ({@link #EXTENSION_ADDON_1} and friends). They are
     * deliberately placeable without support: an Extension Addon is put into a machine's addon slot and is
     * not attached to one particular face, so it must not fall off when a neighbour changes.
     */
    private static MachineAddonBlock.AddonSettings addonSettings() {
        return MachineAddonBlock.AddonSettings.getDefaultSettings().withNeedsSupport(false);
    }

    /**
     * Settings of {@link #WAREHOUSE_ADDON} and {@link #TANK_ADDON}.
     * <p>
     * Unlike the Extension Addons these two are plain Oritech plugins the player attaches to one face of a
     * machine, so they use Oritech's default settings and therefore {@code needsSupport = true} - exactly
     * like Oritech's own addons. That flag is also what gives them the {@code facing} and {@code face}
     * properties (see {@code MachineAddonBlock#createBlockStateDefinition}) and makes
     * {@code getStateForPlacement} derive them from the clicked face: the block state stores which face
     * the plugin hangs on, and the blockstate file rotates the model to match. Without it the blocks would
     * only have {@code addon_used} and would always stand upright, wherever they were placed.
     * <p>
     * The support requirement is what makes the blocks behave like Oritech's own addons: they are attached
     * to a solid face, they fall off when that block is removed, and the machine's addon scan looks at the
     * face they hang on first.
     * <p>
     * The bounding shape is the tight box of the models, see {@link PluginAddonBlock#PLUGIN_ADDON_SHAPE}:
     * without it the outline and the collision box of a placed plugin would be a full block.
     */
    private static MachineAddonBlock.AddonSettings pluginAddonSettings() {
        return MachineAddonBlock.AddonSettings.getDefaultSettings()
                .withBoundingShape(PluginAddonBlock.PLUGIN_ADDON_SHAPE);
    }

    /**
     * Factory of {@link #PLUGIN_ADDON_ENTITY}, used when a saved chunk is loaded again: Oritech's ordinary
     * {@link AddonBlockEntity}, or the anchor's own subclass for the anchor block, both created with this
     * mod's own block entity type (see there why the two argument constructor is not usable).
     * <p>
     * It is a method instead of an inline lambda only because a static field cannot refer to itself by
     * simple name inside its own initializer.
     */
    private static AddonBlockEntity pluginAddonEntity(BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof ChunkAnchorAddonBlock) {
            return new ChunkAnchorAddonBlockEntity(pos, state);
        }
        return new AddonBlockEntity(PLUGIN_ADDON_ENTITY.get(), pos, state);
    }

    /**
     * Block properties of every addon of this mod: the very same ones Oritech gives its own addons.
     * <p>
     * Oritech's reference plugin - the synergy matrix addon ({@code oritech:synergy_matrix_addon},
     * "协同矩阵插件") - is registered in Oritech's {@code BlockContent} as
     * {@code Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion()}, so it is hardness 5 /
     * blast resistance 6, metal map colour, iron sound and {@code requiresCorrectToolForDrops}.
     * This method and {@link #wirelessBlockProperties()} are deliberately the same expression, which
     * keeps the two mods' plugin blocks indistinguishable in mining behaviour.
     * <p>
     * The wire flag matters: {@code requiresCorrectToolForDrops} means a block only drops when the
     * tool in hand is a correct one for it, and a pickaxe counts as correct exactly for the blocks in
     * {@code minecraft:mineable/pickaxe}. Oritech lists every one of its addons in that tag; this mod
     * has to do the same for its own blocks, see
     * {@code data/minecraft/tags/block/mineable/pickaxe.json}. Without that tag the blocks would
     * break but drop nothing.
     */
    private static BlockBehaviour.Properties blockProperties() {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion();
    }

    /**
     * The wireless addons are ordinary full blocks, so they keep the normal occluding properties.
     * See {@link #blockProperties()} for why the copy of {@link Blocks#IRON_BLOCK} has to be paired with
     * the {@code mineable/pickaxe} tag.
     */
    private static BlockBehaviour.Properties wirelessBlockProperties() {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK);
    }

    /** Registry path of the wireless variant of a type, e.g. {@code wireless_extension_addon_1}. */
    private static String wirelessId(ExtensionAddonType type) {
        return "wireless_" + type.id();
    }

    public OritechAddonsOne(IEventBus modEventBus, ModContainer modContainer) {
        // Must run before any RegisterEvent of the aliased registries, which DeferredRegister#addAlias enforces.
        TransferAddonMigration.register();
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        MENUS.register(modEventBus);
        TABS.register(modEventBus);
        modEventBus.addListener(this::registerCapabilities);
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        modEventBus.addListener(this::onCommonSetup);
        // the four packets of the Item Proxy page (see ProxyNetworking) and the transfer page's mode packet
        modEventBus.addListener(ProxyNetworking::register);
        modEventBus.addListener(TransferNetworking::register);
        modEventBus.addListener(FluidProxyNetworking::register);
        modEventBus.addListener(FilterNetworking::register);
        modEventBus.addListener(RedstoneNetworking::register);
        modEventBus.addListener(DestroyNetworking::register);

        // The machine caches are static and keyed by dimension and position; a server that stops has to drop
        // them, or the next world in the same client process would read the previous one's settings and the old
        // levels could never be collected.
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> clearServerCaches());

        // The plugin categories are decided by block tags (see ExtensionAddonType#categoryOf), which a datapack
        // reload or a server's tag packet can change on either side. Cache the answer, but never across an update.
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent event) -> ExtensionAddonType.invalidateCategoryCache());

        LOGGER.info("Oritech Addons One loaded: {}, {}, {} and the wireless variants {} registered",
                EXTENSION_ADDON_1.getId(), EXTENSION_ADDON_2.getId(), EXTENSION_ADDON_3.getId(),
                WIRELESS_EXTENSION_ADDON_1.getId());
    }

    /**
     * Drops every static cache that describes a world - machines, their hosts, the wireless indexes and the
     * force-load receipts; see the listener in the constructor. Anything that caches per-world state has to
     * be cleared here, so that a cache added later cannot silently keep entries of a stopped server.
     */
    public static void clearServerCaches() {
        MachineFaceConfigs.clear();
        MachineSlotRoles.clear();
        FacePluginStorage.clear();
        ExtenderFaceFluidStorage.clear();
        WirelessLinks.clear();
        AddonEnergyGuard.clear();
        AnchorForceLoad.clear();
        LaserAimIndex.clear();
        MachineStorageBonuses.clearCaches();
        DestroyAddons.clearCaches();
        ExtensionAddonType.invalidateCategoryCache();
    }

    /**
     * Resolves the plugin sets once after registration and logs them, which makes it easy to check
     * which plugins each type accepts.
     */
    private void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {

            var type2 = ExtensionAddonType.type2Plugins().stream()
                    .map(block -> BuiltInRegistries.BLOCK.getKey(block).toString())
                    .sorted()
                    .toList();

            var type1 = ExtensionAddonType.type1Plugins().stream()
                    .map(block -> BuiltInRegistries.BLOCK.getKey(block).toString())
                    .sorted()
                    .toList();

            LOGGER.debug("Extension Addon type I / III accept every plugin of the stat categories; Oritech's reference plugins ({}): {}", type1.size(), type1);
            LOGGER.debug("Extension Addon type II accepts {} plugins: {}", type2.size(), type2);

            // Types I and III accept plugins by category, so log the category of every registered addon
            // block. This makes it easy to check that tiered plugins from other addon mods (e.g. Oritech
            // Things) are classified as expected.
            var categorized = new java.util.TreeMap<String, String>();
            for (var block : BuiltInRegistries.BLOCK) {
                var category = ExtensionAddonType.categoryOf(block);
                if (category != null) {
                    categorized.put(BuiltInRegistries.BLOCK.getKey(block).toString(), category.name());
                }
            }
            LOGGER.debug("Extension Addon stat categories ({} blocks): {}", categorized.size(), categorized);

            var type3Slots = ExtensionAddonType.type3Slots();
            LOGGER.debug("Extension Addon type III: {} slots = {} categories x {} tiers, capacity {} each: {}",
                    type3Slots.size(), ExtensionAddonType.StatCategory.values().length,
                    ExtensionAddonType.Type3Slot.rowCount(), Config.slotCapacity(ExtensionAddonType.TYPE_3),
                    type3Slots.stream()
                            .map(slot -> slot.category() + "/tier" + slot.tier() + "="
                                    + (slot.reference() == null ? "-" : BuiltInRegistries.BLOCK.getKey(slot.reference()).toString()))
                            .toList());

            for (var pluginType : ExtensionAddonType.values()) {
                var layout = ExtensionAddonLayout.forType(pluginType, Config.slots(pluginType));
                LOGGER.debug("Extension Addon {}: {} slots ({}x{}, panel {}x{}, columnMajor={})",
                        pluginType.id(), layout.slots(), layout.columns(), layout.rows(),
                        layout.imageWidth(), layout.imageHeight(), layout.columnMajor());
            }
        });
    }


    /**
     * Registers the energy capability of the Extension Addons and their item capability.
     * <p>
     * The energy handler only becomes active while a machine acceptor plugin is inserted, so the block can
     * then be used as an energy input of the machine it is attached to.
     * <p>
     * The item capability is what makes the Item Proxy page work: it exposes
     * {@link ExtensionAddonBlockEntity#getItemLookup} - the machine slot a face was bound to - so Oritech's
     * own item pipes (which look a neighbouring inventory up through {@code Capabilities.Item.BLOCK}), as
     * well as hoppers and other mods, really see and use that machine inventory through this block.
     * <p>
     * A placed transfer addon is registered for the item capability as well, but with an empty answer: the
     * machine it works on is reachable through the faces of the extender it hangs on, never through its own
     * (see {@link ExtensionTransferAddonBlockEntity#getItemLookup}).
     * <p>
     * <b>传输插件 is deliberately not registered at all.</b> A machine that wants pipes
     * already offers its own faces to them - Oritech registers an item provider for every machine it has - so a
     * second connection through the plugin would only be a second meaning for the same six directions: the plugin's
     * page and its automation understand a face as a face of the <em>machine</em>, while a capability on the plugin
     * would answer for the plugin's own block. Its configured faces therefore drive the plugin's own movement only
     * (see {@code TransferAddonBlockEntity#serverTickTransfer()}), and the plugin's block entity answers
     * {@code null} for every face instead.
     * <p>
     * The last registration is for Oritech's own addon block entity type, because the machine extender a
     * placed transfer addon hangs on has to be a real connection of its own: Oritech registers no item
     * provider for that type (its addons work through Oritech's own {@code ItemProvider} interface and,
     * for the inventory proxy, as a face of the addon itself), so without this provider a pipe or a hopper
     * asking the extender would be told "no inventory" and the modes the transfer page sets on the
     * extender's faces would reach nothing but the plugin's own automation. The provider answers for every
     * addon of Oritech's block entity type and still offers something on exactly one kind of block - a
     * machine extender with a placed transfer plugin on the asked face (see
     * {@link ExtenderFaceStorage#handlerAt}), which is why registering it for the shared type is safe:
     * every other addon answers {@code null}, exactly as it did before.
     */
    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Energy.BLOCK, EXTENSION_ADDON_ENTITY.get(),
                (blockEntity, side) -> blockEntity.getEnergyLookup(side));
        event.registerBlockEntity(Capabilities.Energy.BLOCK, WIRELESS_EXTENSION_ADDON_ENTITY.get(),
                (blockEntity, side) -> blockEntity.getEnergyLookup(side));

        event.registerBlockEntity(Capabilities.Item.BLOCK, EXTENSION_ADDON_ENTITY.get(),
                (blockEntity, side) -> blockEntity.getItemLookup(side));
        event.registerBlockEntity(Capabilities.Item.BLOCK, WIRELESS_EXTENSION_ADDON_ENTITY.get(),
                (blockEntity, side) -> blockEntity.getItemLookup(side));
        event.registerBlockEntity(Capabilities.Item.BLOCK, TRANSFER_ADDON_ENTITY.get(),
                (blockEntity, side) -> blockEntity.getItemLookup(side));

        // The Extension Addons can hold a steam boiler addon; while they do, their faces answer the machine's
        // boiler storage, so water can be piped in and steam out through the addon like through the boiler
        // addon itself (see ExtensionAddonBlockEntity#getFluidLookup).
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, EXTENSION_ADDON_ENTITY.get(),
                (blockEntity, side) -> blockEntity.getFluidLookup(side));
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, WIRELESS_EXTENSION_ADDON_ENTITY.get(),
                (blockEntity, side) -> blockEntity.getFluidLookup(side));
        // 流体栏代理插件 answers fluids on every face with the one selected tank of the machine it serves.
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, FLUID_PROXY_ADDON_ENTITY.get(),
                (blockEntity, side) -> blockEntity.getFluidLookup(side));

        // Oritech's machine extender: a face with a placed transfer plugin on it is the connection the
        // transfer page configures, so a pipe can fill or empty the machine behind the extender through it.
        // See ExtenderFaceStorage for the mode lookup.
        var extenderType = BlockEntitiesContent.ADDON.get();
        event.registerBlockEntity(Capabilities.Item.BLOCK, extenderType,
                (blockEntity, side) -> ExtenderFaceStorage.handlerAt(blockEntity, side));

        // The same extender faces answer fluids while an extension transfer plugin hangs on it: the item side
        // (ExtenderFaceStorage) decides which faces are connections, this one exposes the machine's tanks.
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, extenderType,
                (blockEntity, side) -> ExtenderFaceFluidStorage.handlerAt(blockEntity, side));
    }
}
