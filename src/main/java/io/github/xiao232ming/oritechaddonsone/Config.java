package io.github.xiao232ming.oritechaddonsone;

import net.neoforged.neoforge.common.ModConfigSpec;

import io.github.xiao232ming.oritechaddonsone.block.ExtensionAddonType;
import io.github.xiao232ming.oritechaddonsone.block.AddonSlots;

/**
 * Common config of the mod. The inventory of the three plugin types can be adjusted here:
 * the slot count of type I and II (1-72) and the capacity of every slot of type III.
 * The rate the transfer plugins automate at can be adjusted here as well, and whether the
 * extension addons draw the energised acceptor plugin while a cable is connected.
 * The file is created at {@code config/oritechaddonsone-common.toml}.
 */
public final class Config {

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue TYPE_1_SLOTS = BUILDER
            .comment("Plugin slots of the Extension Addon I.",
                    "扩展插件Ⅰ型的插件格数。")
            .defineInRange("type1Slots", 5, AddonSlots.MIN_SLOTS, AddonSlots.MAX_SLOTS);

    public static final ModConfigSpec.IntValue TYPE_2_SLOTS = BUILDER
            .comment("Plugin slots of the Extension Addon II.",
                    "扩展插件Ⅱ型的插件格数。")
            .defineInRange("type2Slots", 5, AddonSlots.MIN_SLOTS, AddonSlots.MAX_SLOTS);

    public static final ModConfigSpec.IntValue TYPE_3_SLOT_CAPACITY = BUILDER
            .comment("Capacity of one Extension Addon III slot.",
                    "扩展插件Ⅲ型每格的容量。")
            .defineInRange("type3SlotCapacity", 1024, 1, Integer.MAX_VALUE);

    public static final ModConfigSpec.IntValue WAREHOUSE_ADDON_SLOTS = BUILDER
            .comment("Item slots one warehouse addon adds per machine slot.",
                    "每个仓库插件为每个机器物品槽增加的格数。")
            .defineInRange("warehouseAddonSlots", 16, 1, 64);

    public static final ModConfigSpec.IntValue TANK_ADDON_CAPACITY = BUILDER
            .comment("Fluid (mB) one tank addon adds per machine tank.",
                    "每个储罐插件为每个机器流体罐增加的容量（mB）。")
            .defineInRange("tankAddonCapacity", 8000, 1000, 32000);

    public static final ModConfigSpec.IntValue TRANSFER_ITEMS_PER_TICK = BUILDER
            .comment("Items one configured face moves per tick.",
                    "每个已配置面每 tick 搬运的物品数。")
            .defineInRange("transferItemsPerTick", 64, 1, 6400);

    public static final ModConfigSpec.IntValue TRANSFER_FLUID_PER_TICK = BUILDER
            .comment("Fluid (mB) one configured face moves per tick.",
                    "每个已配置面每 tick 搬运的流体量（mB）。")
            .defineInRange("transferFluidPerTick", 1000, 1, 1_000_000);

    public static final ModConfigSpec.BooleanValue SHOW_WIRELESS_DOCKS_IN_ADDON_PAGE = BUILDER
            .comment("Show wireless extension docks in the machine addon page and its 3D preview.",
                    "在机器插件页面及其三维预览中显示无线扩展坞。")
            .define("showWirelessDocksInAddonPage", true);

    public static final ModConfigSpec.BooleanValue SHOW_CABLE_CONNECTION_OVERLAY = BUILDER
            .comment("Draw the energised acceptor plugin on an extension addon while an energy cable is connected to it.",
                    "扩展插件连接线缆时，在方块上叠加显示能量适配器插件的激活模型。")
            .define("showCableConnectionOverlay", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }

    /**
     * Configured amount of slots of the given type, clamped to the supported range.
     * <p>
     * Type III derives its slot count from the installed plugins: one slot per (category, tier) pair, so
     * the grid grows a row for every tier another addon mod provides - see
     * {@link ExtensionAddonType#type3Slots()}. The other two types read their count from the config.
     */
    public static int slots(ExtensionAddonType type) {
        if (type == ExtensionAddonType.TYPE_3) return ExtensionAddonType.type3Slots().size();

        var value = type == ExtensionAddonType.TYPE_1 ? TYPE_1_SLOTS : TYPE_2_SLOTS;
        return Math.max(AddonSlots.MIN_SLOTS,
                Math.min(AddonSlots.MAX_SLOTS, intOr(value, type.defaultSlots())));
    }

    /**
     * How many items one configured face of a transfer plugin moves per tick, per direction
     * ({@link #TRANSFER_ITEMS_PER_TICK}). Never below 1, so an automation face can never end up doing
     * nothing at all, and clamped like the other accessors for the stages the values are not readable in.
     */
    public static int transferItemsPerTick() {
        return Math.max(1, intOr(TRANSFER_ITEMS_PER_TICK));
    }

    /**
     * How much fluid (in mB) one configured face of a transfer plugin moves per tick, per direction
     * ({@link #TRANSFER_FLUID_PER_TICK}). Clamped like the other accessors for the stages the values are not
     * readable in.
     */
    public static int transferFluidPerTick() {
        return Math.max(1, intOr(TRANSFER_FLUID_PER_TICK));
    }

    /** Configured capacity of one slot of the given type (only type III supports more than 64). */
    public static int slotCapacity(ExtensionAddonType type) {
        if (type != ExtensionAddonType.TYPE_3) return 64;
        return Math.max(1, intOr(TYPE_3_SLOT_CAPACITY));
    }

    /**
     * Item slots one warehouse addon adds to every slot of the machine
     * ({@link #WAREHOUSE_ADDON_SLOTS}, default 16, range 1-64). Read on the addon scan, so a changed value
     * applies to the next scan rather than to already modified stacks.
     */
    public static int warehouseAddonSlots() {
        return Math.max(1, Math.min(64, intOr(WAREHOUSE_ADDON_SLOTS)));
    }

    /**
     * Fluid capacity in mB one tank addon adds to every tank of the machine
     * ({@link #TANK_ADDON_CAPACITY}, default 8000, range 1000-32000).
     */
    public static long tankAddonCapacity() {
        return Math.max(1000L, Math.min(32000L, intOr(TANK_ADDON_CAPACITY)));
    }

    /**
     * Whether the addon pages list the machine's wireless extension addons and their 3D preview models.
     * Both pages ask this - the stock page of the upgradable machines and the one this mod adds to the
     * machines that have none - so turning it off restores Oritech's original page everywhere.
     */
    public static boolean showWirelessDocksInAddonPage() {
        try {
            return SHOW_WIRELESS_DOCKS_IN_ADDON_PAGE.get();
        } catch (IllegalStateException notLoadedYet) {
            return SHOW_WIRELESS_DOCKS_IN_ADDON_PAGE.getDefault();
        }
    }

    /**
     * Whether an extension addon draws the energised acceptor plugin model while an energy cable is
     * connected to it ({@link #SHOW_CABLE_CONNECTION_OVERLAY}, default on). The overlay is a synced block
     * state, so the server decides; a flipped option is picked up by the addon's own tick, see
     * {@code ExtensionAddonBlockEntity#serverTickEnergyInput()}.
     */
    public static boolean showCableConnectionOverlay() {
        try {
            return SHOW_CABLE_CONNECTION_OVERLAY.get();
        } catch (IllegalStateException notLoadedYet) {
            return SHOW_CABLE_CONNECTION_OVERLAY.getDefault();
        }
    }

    /**
     * Reads a config integer, falling back to the default declared in the file definition while the config is
     * not bound yet - some early loading stages ask for these values before NeoForge has loaded the file.
     */
    private static int intOr(ModConfigSpec.IntValue value) {
        return intOr(value, value.getDefault());
    }

    private static int intOr(ModConfigSpec.IntValue value, int fallback) {
        try {
            return value.get();
        } catch (IllegalStateException notLoadedYet) {
            return fallback;
        }
    }
}
