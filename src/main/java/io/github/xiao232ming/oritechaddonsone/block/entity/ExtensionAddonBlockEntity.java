package io.github.xiao232ming.oritechaddonsone.block.entity;

import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import rearth.oritech.api.networking.NetworkedBlockEntity;
import rearth.oritech.api.networking.SyncType;
import rearth.oritech.api.transfer.energy.DelegatingEnergyStorage;
import rearth.oritech.api.transfer.energy.EnergyProvider;
import rearth.oritech.api.transfer.fluid.FluidProvider;
import rearth.oritech.api.transfer.item.ItemProvider;
import rearth.oritech.block.base.entity.UpgradableGeneratorBlockEntity;
import rearth.oritech.block.blocks.addons.MachineAddonBlock;
import rearth.oritech.block.blocks.pipes.GenericPipeBlock;
import rearth.oritech.block.blocks.pipes.energy.EnergyPipeBlock;
import rearth.oritech.block.blocks.pipes.energy.EnergyPipeConnectionBlock;
import rearth.oritech.block.blocks.pipes.energy.SuperConductorBlock;
import rearth.oritech.block.blocks.pipes.energy.SuperConductorConnectionBlock;
import rearth.oritech.block.entity.addons.AddonBlockEntity;
import rearth.oritech.block.entity.addons.RedstoneAddonBlockEntity.RedstoneMode;
import rearth.oritech.block.entity.interaction.AddonSplicerBlockEntity;
import rearth.oritech.config.OritechConfig;
import rearth.oritech.init.BlockContent;
import rearth.oritech.util.Geometry;
import rearth.oritech.util.MachineAddonController;
import rearth.oritech.util.MachineAddonController.BaseAddonData;
import rearth.oritech.util.MultiblockMachineController;
import rearth.oritech.util.ScreenProvider;

import io.github.xiao232ming.oritechaddonsone.Config;
import io.github.xiao232ming.oritechaddonsone.OritechAddonsOne;
import io.github.xiao232ming.oritechaddonsone.addon.AddonBonusSource;
import io.github.xiao232ming.oritechaddonsone.addon.DestroyAddons;
import io.github.xiao232ming.oritechaddonsone.addon.DestroySettings;
import io.github.xiao232ming.oritechaddonsone.addon.DestroySettingsHost;
import io.github.xiao232ming.oritechaddonsone.addon.StorageBonusHolder;
import io.github.xiao232ming.oritechaddonsone.block.ExtensionAddonBlock;
import io.github.xiao232ming.oritechaddonsone.block.ExtensionAddonType;
import io.github.xiao232ming.oritechaddonsone.block.WirelessExtensionAddonBlock;
import io.github.xiao232ming.oritechaddonsone.block.AddonSlots;
import io.github.xiao232ming.oritechaddonsone.menu.ExtensionAddonMenu;
import io.github.xiao232ming.oritechaddonsone.wireless.AnchorForceLoad;
import io.github.xiao232ming.oritechaddonsone.wireless.ForceLoadedChunks;

/**
 * Block entity of the Extension Addons (shared by type I and type II).
 * <p>
 * It stores up to {@link ExtensionAddonType#slots()} stacks of Oritech plugin items and forwards
 * their combined stats to the machine this block is connected to. The forwarding works by letting the
 * machine run its normal addon scan (this block reports neutral stats, so it does not change anything
 * by itself) and then merging the combined plugin stats into the machine's addon data.
 * {@code MachineAddonControllerMixin} does the merging at the end of {@code gatherAddonStats} - the one
 * point where the machine's own data is already computed and where the wireless docks contribute as well.
 * {@link #setControllerPos(BlockPos)} only records the machine, like Oritech's own addon blocks.
 * <p>
 * Only the plugins accepted by the block's {@link ExtensionAddonType} may be inserted. Plugins whose
 * behaviour Oritech decides by block type (quarry, silk touch, fluid, crop filter, ...) are forwarded
 * by replaying the machine's {@code getAdditionalStatFromAddon} hook for every stored plugin, so they
 * work as if they were attached directly. While a machine acceptor plugin is stored, this block also
 * offers an energy input that feeds the machine.
 * <p>
 * Since type II also accepts Oritech's inventory proxy addon, this block can additionally proxy the
 * machine's item inventory to the outside world: see {@link #getItemLookup(Direction)},
 * {@link MachineFaceStorage} and {@link ProxyFaceBindings}. Which face proxies which machine slot is
 * configured on the GUI's Item Proxy page and stored here, so it survives a save and is server
 * authoritative.
 */
public class ExtensionAddonBlockEntity extends AddonBlockEntity
        implements Container, MenuProvider, EnergyProvider, AddonBonusSource, ItemProvider, FluidProvider,
        DestroySettingsHost {

    private final ExtensionAddonType type;

    /**
     * Redstone state of the stored control unit (mode, monitored slot, current output and the handed-over
     * machine state). A stored control unit has no block entity of its own, so this addon keeps them; the
     * behaviour itself lives in {@link AddonRedstoneControl}.
     */
    private final AddonRedstoneControl redstone = new AddonRedstoneControl(this);

    /**
     * Index of the reserved single item slot of the wireless page, right behind the plugin storage. The
     * plugin slots keep their indices {@code 0 .. getContainerSize() - 1}, and the reserved item rides
     * along in the normal container and save format, so nothing about the plugin storage changes.
     */
    public static final int RESERVED_SLOT = AddonSlots.MAX_SLOTS;
    /** Size of the backing storage: the plugin storage plus the reserved single item slot. */
    public static final int STORAGE_SIZE = RESERVED_SLOT + 1;

    /**
     * Storage is always {@link AddonSlots#MAX_SLOTS} plugin slots (plus
     * {@linkplain #RESERVED_SLOT one} for the wireless page), the config only decides how many of these
     * slots are usable. That way lowering the configured amount never destroys stored plugins.
     */
    private final NonNullList<ItemStack> items = NonNullList.withSize(STORAGE_SIZE, ItemStack.EMPTY);

    /** Configuration of the destroy plugin stored here (or of this placed destroy plugin itself). */
    private DestroySettings destroySettings = DestroySettings.DEFAULT;

    /** Feeds the connected machine while an acceptor plugin is inserted. */
    private final EnergyHandler delegatedStorage = new DelegatingEnergyStorage(this::getMainStorage, this::isEnergyInputActive);

    /**
     * Addon data this block wrote into its machine last, used to tell whether the client has to be told
     * about a change (the machine only sends its addon data when a GUI is opened).
     */
    @Nullable
    private BaseAddonData lastApplied;

    /**
     * True while {@link #updateEnergyInputState()} still has to run for a block that was loaded: neighbours
     * are not reliably readable while the chunk is being loaded, so the flag is settled on the first tick
     * afterwards. The tick itself only pays for this boolean until then.
     */
    private boolean energyInputRefreshPending;

    /** Ticks between two reads of the overlay config option (see {@link #serverTickEnergyInput()}). */
    private static final int OVERLAY_OPTION_CHECK_TICKS = 20;

    /** Counts the ticks down to the next read of the overlay config option. */
    private int overlayOptionCheckTick;

    /** The overlay config option as last read, so only a changed value costs a block state update. */
    private boolean overlayOptionEnabled = Config.showCableConnectionOverlay();

    public ExtensionAddonBlockEntity(BlockPos pos, BlockState state) {
        this(OritechAddonsOne.EXTENSION_ADDON_ENTITY.get(), pos, state);
    }

    /**
     * Constructor for subclasses that use their own block entity type (the wireless extension addons).
     * The plugin type is always read from the owning block.
     */
    protected ExtensionAddonBlockEntity(BlockEntityType<?> entityType, BlockPos pos, BlockState state) {
        super(entityType, pos, state);

        var owner = state.getBlock();
        this.type = owner instanceof ExtensionAddonBlock wired ? wired.getType()
                : owner instanceof WirelessExtensionAddonBlock wireless ? wireless.getType()
                : ExtensionAddonType.TYPE_1;
    }

    // ------------------------------------------------------------------ plugin handling

    /** The plugin type of this block (decided by the block that created it). */
    public ExtensionAddonType pluginType() {
        return type;
    }

    /** Number of usable slots of this block, taken from the mod config. */
    public int configuredSlots() {
        return Config.slots(type);
    }

    /** True only for the Oritech plugins this block accepts. */
    public boolean isPlugin(ItemStack stack) {
        return type.accepts(stack);
    }

    private MachineAddonBlock.AddonSettings settingsOf(ItemStack stack) {
        if (!isPlugin(stack)) return null;
        return ((MachineAddonBlock) ((BlockItem) stack.getItem()).getBlock()).getAddonSettings();
    }

    /**
     * True while a machine acceptor plugin is stored, which turns this block into an energy input.
     * <p>
     * The category is what is asked, not the block: a tiered acceptor addon of another mod (Oritech
     * Things adds one per tier) is an acceptor as well, and the machine's energy input has to work with
     * it like it does with Oritech's own one.
     */
    public boolean hasAcceptorPlugin() {
        for (int slot = 0; slot < getContainerSize(); slot++) {
            var stack = items.get(slot);
            if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) continue;
            if (ExtensionAddonType.categoryOf(blockItem.getBlock()) == ExtensionAddonType.StatCategory.ACCEPTOR) {
                return true;
            }
        }
        return false;
    }

    /** True while a control unit (redstone) plugin is stored, which lets redstone control the machine. */
    public boolean hasRedstonePlugin() {
        for (int slot = 0; slot < getContainerSize(); slot++) {
            var stack = items.get(slot);
            if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) continue;
            if (blockItem.getBlock() == BlockContent.CONTROL_UNIT_ADDON.get()) return true;
        }
        return false;
    }

    /** Mode the stored control unit works in; {@code INPUT_CONTROL} while none is stored. */
    public RedstoneMode redstoneMode() {
        return redstone.mode();
    }

    /** Machine slot the {@code OUTPUT_SLOT} mode reports. */
    public int monitoredSlot() {
        return redstone.monitoredSlot();
    }

    /** Comparator output of this block, i.e. what the stored control unit currently reports. */
    public int redstoneOutput() {
        return hasRedstonePlugin() ? redstone.output() : 0;
    }

    /**
     * Writes the configuration the Redstone Control page edits. The page calls this through
     * {@code RedstoneNetworking}, so the server is what stores it; the values are saved with the block.
     */
    public void setRedstoneConfig(RedstoneMode mode, int slot) {
        redstone.configure(mode, slot);
    }

    /** True while the reserved slot of the wireless page holds a chunk anchor plugin. */
    public boolean holdsAnchor() {
        var stack = items.get(RESERVED_SLOT);
        return !stack.isEmpty() && stack.getItem() == OritechAddonsOne.CHUNK_ANCHOR_ADDON_ITEM.get();
    }

    /**
     * True while the server ticker has anything to do: a stored control unit (or a machine state this
     * addon set earlier), a chunk anchor, or transfer configuration to act on. A freshly placed addon
     * without plugins answers {@code false}, so its ticker can skip the whole poll.
     */
    public boolean needsServerTick() {
        return holdsAnchor() || redstone.needsTick() || needsTransferTick();
    }

    private boolean needsTransferTick() {
        return canTransferItems() || attachedTransferFaces != 0 || mergePending || !savedCellFaces.isEmpty();
    }

    // ------------------------------------------------------------------ connected machine (wireless page)

    /**
     * Position of the machine this addon works on, or {@code null} while it is not connected to one.
     * <p>
     * A wired addon is claimed by a machine, which writes its position as the controller position; while
     * that never happened the controller position is this block's own position, which means "nothing".
     * The wireless dock overrides this with the position it was linked to.
     */
    @Nullable
    public BlockPos connectedMachinePos() {
        var controller = getControllerPos();
        return controller == null || controller.equals(worldPosition) ? null : controller;
    }

    /**
     * Translation key of the connected machine's display name, or {@code null} while it is unknown: the
     * addon is not connected, the machine's chunk is not loaded or nothing but air stands there.
     * <p>
     * The name is resolved on the server - where the machine's chunk is loaded whenever the machine is -
     * and sent to the client with the menu, so the GUI shows the right name even when the client has the
     * machine's chunk unloaded and therefore cannot look the block up itself.
     */
    @Nullable
    public String connectedMachineNameKey() {
        return nameKeyAt(level, connectedMachinePos());
    }

    /**
     * The machine this addon works on, or {@code null} while it works on none.
     * <p>
     * It is {@link #connectedMachinePos()}, i.e. the position Oritech wrote into this block when the machine claimed
     * it - the addon's own controller offset, which is save data of a plain block entity.
     * <p>
     * <b>That makes it a server side answer.</b> The offset never leaves the server, so on a client
     * {@code getControllerPos()} answers the addon's own position and this method answers {@code null} for an addon
     * that really is in use. Anything <em>authoritative</em> therefore reads it on the server only - the capability
     * providers and the automation do - and a value a client has to draw is sent to it with the menu instead
     * ({@code ExtensionAddonMenu#transferMachinePos()}, filled from this very method on the server).
     */
    @Nullable
    public BlockPos servedMachinePos() {
        var controller = getControllerPos();
        return controller == null || controller.equals(worldPosition) ? null : controller;
    }

    /** Translation key of the block at the given position, or {@code null} while it cannot be resolved. */
    @Nullable
    public static String nameKeyAt(@Nullable Level level, @Nullable BlockPos pos) {
        if (level == null || pos == null || !level.isLoaded(pos)) return null;

        var state = level.getBlockState(pos);
        return state.isAir() ? null : state.getBlock().getDescriptionId();
    }

    /**
     * True while the chunk <b>this addon itself stands in</b> is force loaded, i.e. while something keeps that
     * chunk loaded on purpose - see {@link ForceLoadedChunks} for what counts (vanilla {@code /forceload}, the
     * spawn area and force load tickets from other mods).
     * <p>
     * It is the one value the GUI's status badge shows for both variants, and it answers for the addon's own
     * chunk on purpose: that is the chunk the anchor plugin in the wireless page's reserved slot keeps loaded
     * (see {@code AnchorForceLoad}), while the chunk of the machine this addon is attached to or linked to is
     * never forced by this mod. False while the block is not in a level, and while its chunk is only loaded
     * because a player is nearby or because this mod looked a block up - looking a block up loads its chunk
     * through vanilla's short lived {@code unknown} ticket, which is not a force load.
     * Read on the server, see {@code ExtensionAddonMenu#ownChunkForceLoaded()}.
     */
    public boolean isOwnChunkForceLoaded() {
        return ForceLoadedChunks.isForceLoaded(level, worldPosition);
    }

    // ------------------------------------------------------------------ storage bonuses

    /**
     * Item slot bonus this addon gives to every slot of its machine: one warehouse addon per stored item,
     * so a stack of {@code n} plugins counts {@code n} times.
     * <p>
     * The plugin is matched by block identity rather than by the plugin list: only this mod's block has
     * the effect implemented (see {@code MachineStorageBonuses}), so a foreign block that happens to be
     * listed with the stat plugins must not claim it.
     */
    @Override
    public int oritechaddonsone$itemSlotBonus() {
        return Config.warehouseAddonSlots() * countPlugins(OritechAddonsOne.WAREHOUSE_ADDON.get());
    }

    /** Fluid capacity bonus this addon gives to every tank of its machine, see {@link #oritechaddonsone$itemSlotBonus()}. */
    @Override
    public long oritechaddonsone$fluidCapacityBonus() {
        return Config.tankAddonCapacity() * countPlugins(OritechAddonsOne.TANK_ADDON.get());
    }

    /**
     * Number of stored items of the given plugin block (every slot that holds a stack of it, weighted by
     * the stack size).
     */
    private int countPlugins(Block plugin) {
        var count = 0;

        for (int slot = 0; slot < getContainerSize(); slot++) {
            var stack = items.get(slot);
            if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) continue;
            if (blockItem.getBlock() == plugin) count += stack.getCount();
        }

        return count;
    }

    /** Number of destroy addons stored in this block (a stack counts per item). */
    public int destroyAddonCount() {
        return countPlugins(OritechAddonsOne.DESTROY_ADDON.get());
    }

    @Override
    public boolean hasDestroyAddon() {
        return type == ExtensionAddonType.TYPE_2 && destroyAddonCount() > 0;
    }

    @Override
    public DestroySettings destroySettings() {
        return destroySettings;
    }

    @Override
    public void setDestroySettings(DestroySettings settings) {
        if (settings == null || settings.equals(destroySettings)) return;
        destroySettings = settings;
        setChanged();
        DestroyAddons.refreshForHost(this);
    }

    // ------------------------------------------------------------------ redstone input (control unit plugin)

    /**
     * Polled every server tick by {@link ExtensionAddonBlock#getTicker}. The redstone work itself is in
     * {@link AddonRedstoneControl}; this tick additionally keeps the chunk anchor registration alive.
     */
    public void serverTickRedstone() {
        if (level == null || level.isClientSide()) return;

        // A chunk anchor in the reserved slot works from here whether or not anything changed: this tick
        // runs on both variants (the wired addon ticks every tick, the wireless dock calls it from its own
        // ticker) and by then the saved link is loaded, which onLoad may be too early for. The lookup is
        // one item slot, and the reconcile behind it is a no-op while the receipt is unchanged.
        if (holdsAnchor()) {
            AnchorForceLoad.register(this);
        }

        redstone.tick();
    }

    /** Forwards the redstone signal of this block to the connected machine (see {@link AddonRedstoneControl}). */
    public void applyRedstoneSignal(boolean powered) {
        redstone.apply(powered);
    }

    /**
     * Called right before this block is removed: if this addon was the one that disabled the connected
     * machine, the machine has to be released, otherwise it would stay switched off forever.
     */
    public void releaseRedstoneOnRemoval() {
        redstone.releaseOnRemoval();
    }

    // ------------------------------------------------------------------ inventory proxy (item proxy page)

    /**
     * Which face of this block proxies which slot of the machine inventory. Empty while no inventory
     * proxy addon is stored, which is what turns every face into "not proxying".
     */
    private final ProxyFaceBindings proxyFaces = new ProxyFaceBindings();

    /**
     * One handler per face, created on demand and kept so NeoForge's capability cache always sees the same
     * object. The handlers do not cache anything themselves - they resolve the machine inventory, the proxy
     * binding and the transfer mode on every call - so keeping them is only about identity, not about
     * staleness.
     */
    private final java.util.EnumMap<Direction, MachineFaceStorage> faceStorages =
            new java.util.EnumMap<>(Direction.class);

    /** Fluid counterpart of {@link #faceStorages}; one handler per face, created on demand and kept. */
    private final java.util.EnumMap<Direction, MachineFaceFluidStorage> fluidStorages =
            new java.util.EnumMap<>(Direction.class);

    /** Number of inventory proxy addons stored in this block (a stack of them counts per item). */
    public int inventoryProxyCount() {
        return countPlugins(BlockContent.MACHINE_INVENTORY_PROXY_ADDON.get());
    }

    /**
     * True while this block holds at least one inventory proxy addon, i.e. while it may proxy items to the
     * outside at all. Type II accepts that addon, so this is what gates every part of the feature.
     */
    public boolean hasInventoryProxy() {
        return inventoryProxyCount() > 0;
    }

    /** True while the Item Proxy page has anything to offer: an inventory proxy addon is stored. */
    public boolean canProxyItems() {
        return hasInventoryProxy();
    }

    /** The per-face bindings of this block; never {@code null}, empty while nothing is configured. */
    public ProxyFaceBindings proxyFaces() {
        return proxyFaces;
    }

    /** Maximum number of configurable faces: one per stored inventory proxy addon. */
    public int maxProxyFaces() {
        return inventoryProxyCount();
    }

    // ------------------------------------------------------------------ fluid proxy (fluid proxy page)

    /**
     * Which face of this block proxies which tank of the machine. Empty while no fluid proxy addon is
     * stored, which is what turns every face into "not proxying".
     */
    private final FluidProxyFaceBindings fluidProxyFaces = new FluidProxyFaceBindings();

    /** Number of fluid proxy addons stored in this block (a stack of them counts per item). */
    public int fluidProxyCount() {
        return countPlugins(OritechAddonsOne.FLUID_PROXY_ADDON.get());
    }

    /**
     * True while this block holds at least one fluid proxy addon, i.e. while it may proxy fluids to the
     * outside at all. Type II accepts that addon, so this is what gates every part of the feature.
     */
    public boolean hasFluidProxy() {
        return fluidProxyCount() > 0;
    }

    /** True while the Fluid Proxy page has anything to offer: a fluid proxy addon is stored. */
    public boolean canProxyFluids() {
        return hasFluidProxy();
    }

    /** The per-face fluid proxy bindings of this block; never {@code null}, empty while nothing is set. */
    public FluidProxyFaceBindings fluidProxyFaces() {
        return fluidProxyFaces;
    }

    /** Maximum number of configurable faces: one per stored fluid proxy addon. */
    public int maxFluidProxyFaces() {
        return fluidProxyCount();
    }

    /**
     * Number of tanks the machine behind this block currently has, or {@code 0} while it cannot be resolved.
     * Used to refuse a binding the server cannot honour and to report what the picker may show.
     */
    public int fluidProxyTankCount() {
        var storage = MachineFaceStorage.machineProxyFluidStorage(this);
        return storage == null ? 0 : storage.size();
    }

    /**
     * A snapshot of the machine's internal tanks for the Fluid Proxy page: fluid, amount and capacity per
     * tank. It is sent to the client because a block entity inventory is not synced and the page must not
     * read the machine itself.
     */
    public List<FluidTankInfo> fluidTankSnapshot() {
        var storage = MachineFaceStorage.machineProxyFluidStorage(this);
        if (storage == null) return List.of();

        var tanks = new ArrayList<FluidTankInfo>(storage.size());
        for (int index = 0; index < storage.size(); index++) {
            var resource = storage.getResource(index);
            var amount = (int) Math.min(Integer.MAX_VALUE, storage.getAmountAsLong(index));
            var stack = resource.isEmpty() ? FluidStack.EMPTY : resource.toStack(amount);
            tanks.add(new FluidTankInfo(stack, storage.getCapacityAsLong(index, resource)));
        }
        return List.copyOf(tanks);
    }

    /**
     * The GUI gauges of the machine's tanks, in tank order: the rectangles the machine's own GUI draws its
     * fluid bars in (see {@link MachineTankLayout}). Sent to the client with the tank snapshot, because the
     * page repaints the machine's GUI and those coordinates are not part of the tank data.
     */
    public List<MachineTankLayout.Gauge> fluidTankLayout() {
        var storage = MachineFaceStorage.machineProxyFluidStorage(this);
        if (storage == null) return List.of();
        return MachineTankLayout.of(level, connectedMachinePos(), storage.size());
    }

    /**
     * Points one face at one tank of the machine. Refused while the face is not configurable: there has to
     * be a free fluid proxy addon for it, or the face was already configured before, and the tank has to
     * exist in the machine right now.
     */
    public boolean bindFluidProxyFace(Direction face, int tank) {
        if (level == null || level.isClientSide() || face == null || tank < 0) return false;
        if (!canProxyFluids()) return false;
        if (tank >= fluidProxyTankCount()) return false;
        if (!fluidProxyFaces.isConfigured(face) && fluidProxyFaces.configuredFaces() >= maxFluidProxyFaces()) {
            return false;
        }

        fluidProxyFaces.bind(face, tank);
        setChanged();
        return true;
    }

    /** Removes the fluid proxy binding of one face, so that face stops proxying anything. */
    public boolean unbindFluidProxyFace(Direction face) {
        if (level == null || level.isClientSide() || face == null) return false;
        if (!fluidProxyFaces.isConfigured(face)) return false;

        fluidProxyFaces.unbind(face);
        setChanged();
        return true;
    }

    /**
     * Drops bindings the block can no longer honour: everything once the last fluid proxy addon is gone,
     * tanks that no longer exist in the machine and faces beyond the number of stored addons. Called from
     * {@link #contentsChanged}, next to the item proxy reconciliation.
     */
    private void reconcileFluidProxyBindings() {
        if (level == null || level.isClientSide()) return;
        if (fluidProxyFaces.isEmpty()) return;

        if (!hasFluidProxy()) {
            fluidProxyFaces.clear();
            setChanged();
            return;
        }

        var changed = false;
        // a chunk that is not loaded right now tells nothing about the machine's tanks, so only an
        // resolved machine is allowed to invalidate bindings
        var storage = MachineFaceStorage.machineProxyFluidStorage(this);
        if (storage != null) {
            var tankCount = storage.size();
            for (var entry : List.copyOf(fluidProxyFaces.entries().entrySet())) {
                var tank = entry.getValue();
                if (tank == null || tank < 0 || tank >= tankCount) {
                    fluidProxyFaces.unbind(entry.getKey());
                    changed = true;
                }
            }
        }

        var max = maxFluidProxyFaces();
        for (var face : Direction.values()) {
            if (fluidProxyFaces.configuredFaces() <= max) break;
            if (fluidProxyFaces.isConfigured(face)) {
                fluidProxyFaces.unbind(face);
                changed = true;
            }
        }

        if (changed) setChanged();
    }

    // ------------------------------------------------------------------ item transfer (transfer page)

    /**
     * What each face of this block does with the machine's items - the Extension Transfer feature. Empty
     * while no transfer addon is stored, which is what turns every face into "transfers nothing".
     */
    private final TransferFaceModes transferFaces = new TransferFaceModes();

    /**
     * What every <b>individual face of every cell</b> of the machine's structure does - the model of the
     * 传输插件 page (see {@link CellFaceModes}).
     * <p>
     * <b>It is not a field of this block.</b> The settings belong to the <b>machine</b>: a machine can be
     * served by several transfer plugins - two Extension Addons around it, a wireless dock linked to it - and
     * all of them have to see and act on the same settings, otherwise a face configured through one plugin
     * would be invisible and inert in the others ({@link MachineFaceConfigs}). This block reads and writes the
     * machine's map through {@link #cellFaceModes()}; the field it keeps below is only the copy it saves, so
     * that a machine whose blocks are all unloaded still comes back with what the player configured.
     */
    private final CellFaceModes savedCellFaces = new CellFaceModes();

    /**
     * Which items may cross which of this block's six faces, and in which direction - the model of the 过滤
     * page of the Extension Transfer page (see {@link FaceFilters}).
     * <p>
     * Like {@link #savedCellFaces} this is the copy this block saves, but unlike the cell filters it belongs to
     * this block alone and is never merged into a machine's shared map: two extension transfer plugins on one
     * machine filter independently.
     */
    private final FaceFilters savedFaceFilters = new FaceFilters();

    /**
     * Which items may cross which face of which cell of the machine's structure, and in which direction - the
     * model of the 过滤 page of the 传输插件 page (see {@link CellFilters}).
     *
     * @see #savedFaceFilters
     */
    private final CellFilters savedCellFilters = new CellFilters();

    /**
     * Faces of this block a placed transfer addon hangs on, as a bitmask over {@link Direction#values()}.
     * A block that can host one reports it through {@link #scanAttachedTransferFaces()}; the wired addons and
     * the wireless dock have nothing to scan, so this stays {@code 0} on all of them. The page draws a gold
     * border around these faces and {@link #hasExtensionTransferAddon()} counts them, which is what lets the transfer
     * page show a face that is already taken by the plugin itself.
     */
    private int attachedTransferFaces;

    /** Number of 扩展传输插件 stored in this block (a stack of them counts per item). */
    public int transferAddonCount() {
        return countPlugins(OritechAddonsOne.EXTENSION_TRANSFER_ADDON.get());
    }

    /**
     * Number of 传输插件 stored in this block (a stack of them counts per item).
     * <p>
     * The two transfer plugins are separate here only because their pages are separate: 扩展传输插件 is configured
     * on the cube net of the block's own faces ({@link #hasExtensionTransferAddon()}), 传输插件 on a 3D model of the machine
     * ({@link #hasTransferAddon()}). What they do to the machine's items is the same thing, which is why
     * {@link #canTransferItems()} counts both.
     */
    public int transferPluginCount() {
        return countPlugins(OritechAddonsOne.TRANSFER_ADDON.get());
    }

    /**
     * True while this block has a 扩展传输插件 at all - one stored inside, or one placed on a block that
     * hosts placed plugins - i.e. while the "Extension Transfer" page has anything to offer. Unlike the
     * inventory proxy there is no per-addon limit here: all six faces may transfer at the same time.
     * <p>
     * Only {@link OritechAddonsOne#EXTENSION_TRANSFER_ADDON} counts. 传输插件 is a transfer plugin in every other
     * respect (see {@link #canTransferItems()}), but it is not configured on this page: its own page
     * ({@link #hasTransferAddon()}) draws the machine instead of the block's faces, so counting it here would
     * open a second, redundant page for the same six faces.
     */
    public boolean hasExtensionTransferAddon() {
        return transferAddonCount() > 0 || attachedTransferFaces != 0;
    }

    /**
     * True while this block's six-face configuration should be kept. The normal addons answer through
     * {@link #hasExtensionTransferAddon()}; a placed extension transfer plugin overrides this because the
     * block <em>is</em> the plugin - its configuration must survive its host chunk being unloaded, when the
     * attached-face mask is temporarily zero.
     */
    protected boolean keepsSixFaceTransferConfig() {
        return hasExtensionTransferAddon();
    }

    /**
     * True while the 传输插件 page has anything to show, i.e. while 传输插件 is stored in this
     * block's plugin slots.
     * <p>
     * Like the Item Proxy and Extension Transfer pages this is answered from the container, which the client holds
     * the same contents of because the plugin slots are menu slots - so the tab appears and disappears while the GUI
     * is open, without reopening it.
     */
    public boolean hasTransferAddon() {
        return transferPluginCount() > 0;
    }

    /**
     * Faces of this block a placed transfer addon hangs on, as a bitmask over {@link Direction#values()};
     * {@code 0} while none does. The page draws its gold border from this.
     */
    public int attachedTransferFaces() {
        return attachedTransferFaces;
    }

    /**
     * The block whose six faces the transfer page unfolds into its net: this block's own faces for every
     * addon and dock, because that is where their transfer faces are.
     * <p>
     * It is an overridable accessor and not {@code getBlockState().getBlock()} inside the page, because a
     * placed transfer addon shows the faces of the <b>host</b> it hangs on - the net, the gold border and the
     * modes are about that block, not about the plugin (see {@code ExtensionTransferAddonBlockEntity}).
     */
    public Block transferPageBlock() {
        return getBlockState().getBlock();
    }

    /**
     * State of {@link #transferPageBlock()}, or {@code null} while it cannot be resolved. The page needs it
     * (not only the block) because the orientation decides which texture each face is drawn with.
     */
    @Nullable
    public BlockState transferPageBlockState() {
        return getBlockState();
    }

    /**
     * Position of {@link #transferPageBlock()}: this block's own for every addon and dock, the host's for a
     * placed transfer addon. Whatever the page asks about a face of its net is asked of this block - which
     * block a face touches for its tooltip, for instance - so that the answer is about the block the net
     * really shows and never about the plugin that happens to hold the menu.
     */
    public BlockPos transferPagePos() {
        return getBlockPos();
    }

    /**
     * Faces of this block a placed transfer addon hangs on. Neither the wired addons nor the wireless dock
     * host one - a plugin standing on them is an ordinary Oritech addon - so both inherit this "nothing" and
     * only a block entity that really can host a placed plugin overrides it (see
     * {@code ExtensionTransferAddonBlockEntity}).
     */
    protected int scanAttachedTransferFaces() {
        return 0;
    }

    /**
     * Keeps {@link #attachedTransferFaces} in step with the world, called once per server tick: whatever
     * {@link #scanAttachedTransferFaces()} costs, nothing anywhere else. Losing the last attached plugin
     * drops the settings, exactly like taking the last stored one out of the container does.
     */
    protected void refreshAttachedTransferFaces() {
        var mask = scanAttachedTransferFaces();
        if (mask == attachedTransferFaces) return;

        attachedTransferFaces = mask;
        reconcileTransferModes();
    }

    /**
     * True while this block may transfer the machine's items at all, i.e. while one of the two transfer plugins
     * ({@link #hasExtensionTransferAddon()} or {@link #hasTransferAddon()}) is stored or placed on it. Both plugins
     * move the same machine's items through the same faces with the same per-face modes, so this is the one gate the
     * automation and the packet path ask.
     */
    public boolean canTransferItems() {
        return hasExtensionTransferAddon() || hasTransferAddon();
    }

    /**
     * The per-face transfer modes of this block; never {@code null}, empty while nothing is configured.
     * <p>
     * They belong to <b>this block</b>, not to the machine: two extension transfer plugins on the same machine
     * are configured independently, and taking one out or changing one must not change the other. The
     * 3D transfer plugin's cell-face settings are the ones that stay shared per machine
     * ({@link MachineFaceConfigs}); this six-face model does not use that map.
     */
    public TransferFaceModes transferModes() {
        return transferFaces;
    }

    /**
     * Sets what one face does with the machine's items and whether it does it on its own, or clears the face
     * again with {@link TransferMode#NONE}. Refused on the client and while no transfer addon is stored.
     * <p>
     * The setting belongs to this block; another extension transfer plugin on the same machine keeps its own.
     */
    public boolean setTransferConfig(Direction face, TransferMode mode, boolean automation) {
        if (level == null || level.isClientSide() || face == null || mode == null) return false;
        if (mode != TransferMode.NONE && !canTransferItems()) return false;

        var settings = transferFaces;
        settings.set(face, mode, automation);
        setChanged();
        return true;
    }

    // ------------------------------------------------------------------ item filters of the transfer faces

    /**
     * The filter that decides which items may cross one of this block's faces in one direction, or {@code null}
     * while that face was never filtered for that direction - which every caller reads as "everything may cross".
     *
     * @param flow {@link TransferMode#INPUT} for the items entering the machine, {@link TransferMode#OUTPUT} for
     *             the ones leaving it; a face set to 输入 + 输出 has one of each
     */
    @Nullable
    public ItemFilterData faceFilter(Direction face, TransferMode flow) {
        return savedFaceFilters.of(face, flow);
    }

    /** The filter of one face of one cell of the machine's structure - see {@link #faceFilter}. */
    @Nullable
    public ItemFilterData cellFilter(Vec3i cell, Direction face, TransferMode flow) {
        return MachineFaceConfigs.cellFilters(level, servedMachinePos()).of(cell, face, flow);
    }

    /**
     * Stores the filter of one of this block's faces for one direction, or clears it again by sending
     * {@link ItemFilterData#DEFAULT}. Refused on the client, while no transfer addon is stored, and while the
     * direction is neither 输入 nor 输出.
     * <p>
     * <b>What may be stored is checked here, not trusted from the client.</b> A modified client could name a
     * direction this class never stores a filter for, or a filter of any size, so both are validated before the
     * write: the direction against the two a filter exists for, and the filter against {@link ItemFilterData}
     * itself, which is the one place that knows how many items a filter may list.
     */
    public boolean setFaceFilter(Direction face, TransferMode flow, ItemFilterData data) {
        if (level == null || level.isClientSide() || face == null || data == null) return false;
        if (!isAFilterFlow(flow)) return false;
        if (!data.isEmpty() && !canTransferItems()) return false;

        var settings = savedFaceFilters;
        if (!settings.set(face, flow, data)) return true;

        setChanged();
        return true;
    }

    /**
     * Stores the filter of one face of one cell of the machine's structure, or clears it again by sending
     * {@link ItemFilterData#DEFAULT}.
     * <p>
     * The cell is checked the same way {@link #setCellFaceConfig} checks it: the offset has to be in the range one
     * entry can express <b>and</b> be a cell of the machine's own structure, so a modified client cannot make a
     * plugin filter items against a part that is not there.
     */
    public boolean setCellFilter(Vec3i cell, Direction face, TransferMode flow, ItemFilterData data) {
        if (level == null || level.isClientSide() || cell == null || face == null || data == null) return false;
        if (!isAFilterFlow(flow)) return false;
        if (!CellFaceModes.isCellOffsetInRange(cell)) return false;
        if (!data.isEmpty() && !canTransferItems()) return false;
        if (servedMachinePos() == null) return false;
        if (!data.isEmpty() && !machineCellOffsets().contains(cell)) return false;

        var settings = MachineFaceConfigs.cellFilters(level, servedMachinePos());
        if (!settings.set(cell, face, flow, data)) return true;

        setChanged();
        return true;
    }

    /** True while a filter exists for that direction of the movement; {@link TransferMode#NONE} and BOTH do not. */
    private static boolean isAFilterFlow(@Nullable TransferMode flow) {
        return flow == TransferMode.INPUT || flow == TransferMode.OUTPUT;
    }

    // ------------------------------------------------------------------ automation of the transfer faces

    /**
     * Moves items for every face whose automation is switched on. Polled once per server tick by
     * {@link ExtensionAddonBlock#getTicker} (and by the wireless dock's own ticker).
     * <p>
     * <b>A face fills while the machine has room and empties while it has something.</b> An INPUT face keeps
     * pulling from the container outside it until the machine's input slots are full, an OUTPUT face keeps
     * pushing the machine's products out until its output slots are empty, and BOTH does the two in turn -
     * each up to the configured rate per tick
     * ({@code Config#transferItemsPerTick()}), never one stack and no more.
     * <p>
     * Cheap while nothing is automated: without a configured face - the common case - it returns immediately,
     * and a face whose automation is off simply keeps offering its inventory to pipes instead of moving items
     * itself.
     */
    public void serverTickTransfer() {
        if (level == null || level.isClientSide()) return;

        // The faces of the block may have changed since the last tick (a plugin that hangs on this block was
        // placed or broken), so this runs before the early return below: on the first tick after a change
        // nothing is configured yet, but the page has to appear or disappear.
        refreshAttachedTransferFaces();

        // A world load reads a block's cell settings while its machine cannot be named yet, so the merge into
        // the machine's map is retried here, from the tick, until it can be. The six-face model is per block
        // and needs no such merge; it is loaded directly from the block's save data.
        if (mergePending) {
            var machinePos = servedMachinePos();
            if (machinePos != null) {
                syncCellFaces();
                mergePending = false;
            }
        }

        var faces = transferModes();
        if (faces.isEmpty() || !canTransferItems()) {
            // The 3D transfer plugin stores its automation in cell-face settings rather than in this
            // block's six-face map. Do not skip that path just because the ordinary map is empty.
            tickCellFaces();
            return;
        }

        var machinePos = connectedMachinePos();
        var machine = MachineFaceStorage.machineStorage(this);
        var machineFluid = MachineFaceStorage.machineFluidStorage(this);

        // The machine's own block entity is resolved once for the whole tick, not per face: the roles of its
        // slots - which of them are inputs and which are outputs - are read from the block entity the
        // inventory belongs to, and the plugin block is not that entity.
        var machineEntity = machinePos != null && level.isLoaded(machinePos)
                ? level.getBlockEntity(machinePos) : null;

        for (var face : Direction.values()) {
            var mode = faces.modeOf(face);
            if (mode == TransferMode.NONE || !faces.automationOf(face)) continue;

            // The face the machine itself sits on has no container to trade with: moving "machine to
            // neighbour" there would shuffle the machine's own items through its own inventory, so it is
            // skipped. All the other faces are free.
            if (machinePos != null && worldPosition.relative(face).equals(machinePos)) continue;

            MachineFaceStorage.moveThroughFace(level, worldPosition, face, machine, machineEntity, machineFluid,
                    mode, faceFilter(face, TransferMode.OUTPUT), faceFilter(face, TransferMode.INPUT));
        }

        // and the same for the cell-faces of the 传输插件 page, which this block carries while it holds or
        // hosts that plugin (see #cellFaceModes)
        tickCellFaces();
    }

    /**
     * Moves items for every <b>cell-face</b> of the served machine whose automation is switched on - the
     * automation of the 传输插件 page, whose settings every block serving the machine shares
     * ({@link MachineFaceConfigs}).
     * <p>
     * A configured entry names one face of one cell, so the container it trades with is the one outside that
     * face of that cell of the machine's structure: INPUT pulls from it into the machine, OUTPUT pushes the
     * machine's items into it, BOTH does the two - each up to {@link MachineFaceStorage#itemsPerTick()} per
     * entry, and only while the machine has room (INPUT) or something to give (OUTPUT), because
     * {@link MachineFaceStorage#move} keeps going until one of the two runs out.
     * <p>
     * The cell-face of the machine's controller cell that the host block of this plugin stands in is skipped:
     * a block of this mod is no container, so there is nothing to trade with there. It stays configured and
     * saved like every other cell-face (see {@link #setCellFaceConfig}).
     * <p>
     * Cheap while nothing is configured, and a no-op while this block serves no machine.
     */
    private void tickCellFaces() {
        if (level == null || level.isClientSide()) return;

        var machinePos = servedMachinePos();
        if (machinePos == null) return;

        // the machine's shared settings, not this block's copy: every plugin that serves the machine moves the
        // same configuration, so a face configured through another plugin works here as well
        var settings = cellFaceModes();
        if (settings.isEmpty()) {
            if (!savedCellFaces.isEmpty()) syncCellFaces();
            return;
        }

        var machine = MachineFaceStorage.machineStorageAt(level, machinePos);
        var machineFluid = MachineFaceStorage.machineFluidStorageAt(level, machinePos);
        if (machine == null && machineFluid == null) return;

        // Nothing automated means nothing to tick, so the loop is skipped before it starts.
        if (!hasAutomatedFace(settings)) return;

        // The machine's own block entity, so that its slot roles can be respected - an INPUT face fills the
        // input slots only and an OUTPUT face empties the output slots only (see MachineSlotRoles). A handler
        // alone does not carry that knowledge.
        var machineEntity = level.isLoaded(machinePos) ? level.getBlockEntity(machinePos) : null;
        var hostFace = hostFaceOfMachine();

        for (var entry : settings.packedEntries()) {
            var mode = entry.mode();
            if (mode == TransferMode.NONE || !entry.automation()) continue;

            if (entry.cell().equals(Vec3i.ZERO) && entry.face() == hostFace) continue;

            var neighbourPos = machinePos.offset(entry.cell());
            MachineFaceStorage.moveThroughFace(level, neighbourPos, entry.face(), machine, machineEntity,
                    machineFluid, mode,
                    cellFilter(entry.cell(), entry.face(), TransferMode.OUTPUT),
                    cellFilter(entry.cell(), entry.face(), TransferMode.INPUT));
        }
    }

    /**
     * True while at least one cell-face of the given settings is switched to automate - i.e. while
     * {@link #tickCellFaces()} has anything to do. The loop skips the entries that are not automated
     * anyway, so this is not a correctness gate: it keeps the tick cheap for the common case of a machine
     * whose faces are configured but left on manual, which is also the case in which the loop would
     * otherwise walk every entry once per tick just to skip all of them.
     */
    private static boolean hasAutomatedFace(CellFaceModes settings) {
        for (var entry : settings.packedEntries()) {
            if (entry.mode() != TransferMode.NONE && entry.automation()) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ the cell-faces of the 传输插件 page

    /**
     * Sets what one <b>face of one cell</b> of the machine does, i.e. which container outside that face of
     * that cell this block trades with on its own (see {@link #tickCellFaces()}).
     * <p>
     * <b>The server validates the offset, not the client.</b> The cell has to name a cell of the machine this
     * block serves ({@link #machineCellOffsets()}: the controller's own cell plus the multiblock's core
     * positions, rotated by the machine's facing) and it has to be inside the range one entry can express
     * ({@link CellFaceModes#isCellOffsetInRange}), so a modified client can neither configure a cell that is
     * not part of the structure nor make this block trade with something arbitrarily far away. The offset
     * arrives exactly as the client measured it, i.e. relative to the machine the page draws.
     * <p>
     * The setting is refused while this block serves no machine and while it holds no transfer plugin: both are
     * what the page exists for, and a stored setting that nothing would ever move items by is worse than a
     * refused click.
     *
     * @param cell the offset of the cell from the served machine's controller block, as the page measured it
     * @return true while the setting was accepted and written
     */
    public boolean setCellFaceConfig(Vec3i cell, Direction face, TransferMode mode, boolean automation) {
        if (level == null || level.isClientSide() || cell == null || face == null || mode == null) return false;
        if (mode != TransferMode.NONE && !canTransferItems()) return false;
        if (mode != TransferMode.NONE && servedMachinePos() == null) return false;
        if (!CellFaceModes.isCellOffsetInRange(cell)) return false;
        if (mode != TransferMode.NONE && !machineCellOffsets().contains(cell)) return false;

        // written into the machine's shared map, which is what every plugin serving that machine reads - and
        // mirrored into this block's own copy so that its save data carries the setting
        if (!cellFaceModes().set(cell, face, mode, automation)) return true;
        savedCellFaces.set(cell, face, mode, automation);

        setChanged();
        return true;
    }

    /** The cell-face settings of the machine this block serves; never {@code null}, empty while none are set. */
    public CellFaceModes cellFaceModes() {
        return MachineFaceConfigs.cellFaces(this);
    }

    /** This block's own copy of the settings, i.e. what it saves - see {@link #savedCellFaces}. */
    CellFaceModes savedCellFaces() {
        return savedCellFaces;
    }

    /** This block's own copy of the six-face filters, i.e. what it saves - see {@link #savedFaceFilters}. */
    FaceFilters savedFaceFilters() {
        return savedFaceFilters;
    }

    /** This block's own copy of the cell-face filters, i.e. what it saves - see {@link #savedCellFilters}. */
    CellFilters savedCellFilters() {
        return savedCellFilters;
    }

    /** The item filters of this block's six faces, never {@code null}; they belong to this block. */
    public FaceFilters faceFilters() {
        return savedFaceFilters;
    }

    /** The item filters of the machine's cell-faces, i.e. of the machine it serves; never {@code null}. */
    public CellFilters cellFilters() {
        return MachineFaceConfigs.cellFilters(this);
    }

    /** This block's own six-face modes; they are per block and never merged into the machine's map. */
    TransferFaceModes savedTransferFaces() {
        return transferFaces;
    }

    /**
     * True while this block has cell settings of its own that have not been merged into its machine's map yet.
     * <p>
     * It is set while the save data is read - at a moment the machine cannot be named yet - and cleared by the
     * merge, which is what the tick retries until it can run.
     */
    private boolean mergePending;

    /** Marks that this block holds cell settings the machine's map does not have yet; see {@link #mergePending}. */
    void markMergePending() {
        mergePending = true;
    }

    /**
     * Merges this block's saved cell settings into its machine's shared map if that has not happened yet.
     * <p>
     * The merge normally runs from the server tick ({@link #serverTickTransfer()}), which retries until the
     * machine can be named. A screen can open before that first successful tick - right after a world load -
     * and the map it is sent would then be the machine's still empty shared map instead of what the save file
     * holds, which is what makes the configured faces of the model lose their colour until the next change.
     * Asking here, at the moment the map is sent, closes that window.
     *
     * @return true while a pending merge ran
     */
    public boolean mergeSavedTransferSettings() {
        if (!mergePending) return false;
        if (level == null || level.isClientSide() || servedMachinePos() == null) return false;

        syncCellFaces();
        mergePending = false;
        return true;
    }

    void syncCellFaces() {
        var machinePos = servedMachinePos();
        if (level == null || level.isClientSide() || machinePos == null) return;

        // Only the 3D transfer plugin's cell-faces (and their filters) belong to the machine and are merged
        // here. The six-face model of the extension transfer plugin is per block and never goes through this
        // shared map, so two such plugins on one machine keep independent settings.
        MachineFaceConfigs.contribute(level, machinePos, savedCellFaces);
        MachineFaceConfigs.contribute(level, machinePos, savedCellFilters);

        var shared = MachineFaceConfigs.cellFaces(level, machinePos);
        savedCellFaces.clear();
        for (var entry : shared.packedEntries()) {
            savedCellFaces.set(entry.cell(), entry.face(), entry.mode(), entry.automation());
        }

        var sharedCellFilters = MachineFaceConfigs.cellFilters(level, machinePos);
        savedCellFilters.clear();
        for (var entry : sharedCellFilters.packedEntries()) {
            var key = CellFilters.unpack(entry.key());
            if (key != null) savedCellFilters.set(key.cell(), key.face(), key.flow(), entry.data());
        }

        setChanged();
    }


    /**
     * The cells of the served machine's structure, as offsets from its controller block: the controller's own
     * cell plus every cell Oritech's part list names ({@code MultiblockMachineController#getCorePositions()}),
     * each rotated by the machine's facing the way the assembled machine itself rotates them.
     * <p>
     * It is the list the server validates a client's offset against, and it is deliberately the same list the
     * page builds its model from: a one-block machine - or a machine whose block entity is not a multiblock
     * controller at all - is the one cell at the origin.
     * <p>
     * Empty while this block serves no machine or the machine's chunk is not loaded, which is what makes every
     * configuration request fail then.
     */
    public List<Vec3i> machineCellOffsets() {
        var machinePos = servedMachinePos();
        if (machinePos == null || level == null || !level.isLoaded(machinePos)) return List.of();

        var cells = new ArrayList<Vec3i>();
        cells.add(Vec3i.ZERO);

        var machineEntity = level.getBlockEntity(machinePos);
        if (machineEntity instanceof MultiblockMachineController multiblock) {
            var facing = multiblock.getFacingForMultiblock();
            for (var relative : multiblock.getCorePositions()) {
                var cell = Geometry.rotatePosition(relative, facing);
                if (!cells.contains(cell)) cells.add(cell);
            }
        }
        return List.copyOf(cells);
    }

    /**
     * The face of the machine the block this plugin hangs on stands in, or {@code null} while that block is
     * not next to the machine's core block at all - and {@code null} is also the answer this class gives.
     * <p>
     * It answers a question about the <b>neighbour</b> rather than about the face: hung directly on the machine
     * this is the face the plugin block is the neighbour of, and hung on an extender it is the face the
     * extender sits in. In both cases a block of this mod stands there instead of a possible container, which
     * is why the automation has nothing to trade with in that direction (see {@link #tickCellFaces()}).
     * <p>
     * <b>The base class does not know where its host stands.</b> Which cell of the machine an addon occupies
     * depends on the placement rules of the block, which only the block knows - and the block state cannot be
     * asked from here either, because vanilla's {@code getConnectedDirection} is protected in the class the
     * Oritech addon blocks extend. The subclasses that do know override this (see
     * {@code TransferAddonBlockEntity}); {@code null} means "skip nothing", so every cell-face is served and
     * the one the host may stand in simply finds no container.
     */
    @Nullable
    protected Direction hostFaceOfMachine() {
        return null;
    }

    /**
     * Drops every six-face mode and filter while the block no longer holds or hosts an extension transfer
     * plugin. A block that lost its last such plugin must stop feeding or emptying the machine through its
     * faces, and a later plugin inserted into the same block has to start from an empty configuration.
     * <p>
     * Only this block's own settings go away: the six-face model is per block now, so clearing it cannot
     * affect another extension transfer plugin serving the same machine. The 3D transfer plugin's cell-face
     * settings are kept, because those still belong to the machine.
     */
    private void reconcileTransferModes() {
        if (level == null || level.isClientSide()) return;
        if (transferFaces.isEmpty() && savedFaceFilters.isEmpty()) return;
        if (keepsSixFaceTransferConfig()) return;

        transferFaces.clear();
        savedFaceFilters.clear();
        setChanged();
    }

    /**
     * Slot count of the machine inventory one face would proxy, or {@code 0} while there is no machine
     * (not connected, chunk unloaded, block entity gone). Used to refuse a binding the server cannot honour.
     */
    public int proxySlotCount() {
        var storage = MachineFaceStorage.machineStorage(this);
        return storage == null ? 0 : storage.size();
    }

    /**
     * The slot layout of the machine inventory, as used by the picker of the Item Proxy page: one
     * {@code int[]} of {@code {container index, x, y}} per visible slot, exactly like Oritech's own
     * inventory proxy screen reads them. Empty while the machine cannot be resolved, which the page shows
     * as "no machine".
     */
    public List<int[]> proxyPickerSlots() {
        var machine = connectedMachinePos();
        if (machine == null || level == null || !level.isLoaded(machine)) return List.of();

        if (!(level.getBlockEntity(machine) instanceof ScreenProvider screen)) return List.of();

        var slots = new ArrayList<int[]>(screen.getGuiSlots().size());
        for (var slot : screen.getGuiSlots()) {
            slots.add(new int[]{slot.index(), slot.x(), slot.y()});
        }
        return List.copyOf(slots);
    }

    /**
     * Points one face at one slot of the machine inventory. Refused while the face is not configurable:
     * there has to be a free inventory proxy addon for it, or the face was already configured before.
     */
    public boolean bindProxyFace(Direction face, int slot) {
        if (level == null || level.isClientSide() || face == null || slot < 0) return false;
        if (!canProxyItems()) return false;
        if (!proxyFaces.isConfigured(face) && proxyFaces.configuredFaces() >= maxProxyFaces()) return false;

        proxyFaces.bind(face, slot);
        setChanged();
        return true;
    }

    /** Removes the binding of one face, so that face stops proxying anything. */
    public boolean unbindProxyFace(Direction face) {
        if (level == null || level.isClientSide() || face == null) return false;
        if (!proxyFaces.isConfigured(face)) return false;

        proxyFaces.unbind(face);
        setChanged();
        return true;
    }

    /**
     * Drops every binding while the block no longer holds an inventory proxy addon. Called from
     * {@link #contentsChanged}: a block that lost its last proxy addon must not keep offering the faces of
     * a machine it can no longer be configured for.
     */
    private void reconcileProxyBindings() {
        if (level == null || level.isClientSide()) return;
        if (proxyFaces.isEmpty()) return;
        if (hasInventoryProxy()) return;

        proxyFaces.clear();
        setChanged();
    }

    /** Polled while a pipe, hopper or other mod reads/writes through one of our faces. */
    public void onProxyUsed() {
        if (level != null && !level.isClientSide()) setChanged();
    }

    /**
     * Inventory a face of this block offers to the outside world (Oritech's {@code ItemProvider}
     * contract). The handler reports the machine's slots and then either proxies the one slot that face is
     * bound to or, with a transfer mode set, moves items in the direction that mode allows; with no binding,
     * no mode, no machine or no matching addon it reports an empty inventory, so a pipe simply sees "nothing
     * here" instead of an error.
     */
    @Override
    public ResourceHandler<ItemResource> getItemLookup(@Nullable Direction direction) {
        var face = direction == null ? Direction.NORTH : direction;
        // One object per face forever: NeoForge caches what a face answers with, and the handler reads the
        // binding and the mode on every call (see MachineFaceStorage).
        return faceStorages.computeIfAbsent(face, key -> new MachineFaceStorage(this, key));
    }

    // ------------------------------------------------------------------ energy input (acceptor plugin)

    /**
     * The boiler storage of the machine while a steam boiler addon is stored, so a pipe can fill water and
     * drain steam through this addon exactly as it could through an attached boiler addon.
     * <p>
     * The boiler addon exposes the machine's own {@code boilerStorage}; this addon has no block of its own to
     * attach that storage to, so it answers the same storage for every face. Without a boiler addon (or when
     * the machine is not a generator) it answers {@code null}.
     */
    @Override
    @Nullable
    public ResourceHandler<FluidResource> getFluidLookup(@Nullable Direction direction) {
        // A stored steam boiler answers the machine's boiler tank through every face, exactly like the boiler
        // addon itself. It takes precedence over the transfer faces: the boiler is what the player inserted.
        if (hasSteamBoilerPlugin() && level != null) {
            var machinePos = servedMachinePos();
            if (machinePos != null
                    && level.getBlockEntity(machinePos) instanceof UpgradableGeneratorBlockEntity generator) {
                return generator.boilerStorage.getExternalAccess();
            }
        }

        var face = direction == null ? Direction.NORTH : direction;
        return fluidStorages.computeIfAbsent(face, key -> new MachineFaceFluidStorage(this, key));
    }

    /** True while a steam boiler addon is stored in one of the plugin slots. */
    public boolean hasSteamBoilerPlugin() {
        for (int slot = 0; slot < getContainerSize(); slot++) {
            var stack = items.get(slot);
            if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) continue;
            if (blockItem.getBlock() == BlockContent.STEAM_BOILER_ADDON.get()) return true;
        }
        return false;
    }

    protected boolean isEnergyInputActive() {
        return isConnectedAcceptor() && getControllerEntity() instanceof MachineAddonController;
    }

    /** True while an acceptor plugin is stored and the machine has taken this addon as one of its own. */
    private boolean isConnectedAcceptor() {
        return hasAcceptorPlugin() && isMachineAddonUsed();
    }

    /** True while Oritech considers this block a connected addon (always false for the wireless ones). */
    protected boolean isMachineAddonUsed() {
        var state = getBlockState();
        return state.hasProperty(MachineAddonBlock.ADDON_USED) && state.getValue(MachineAddonBlock.ADDON_USED);
    }

    /** True while the block at our position is one of the blocks this entity belongs to. */
    protected boolean isOwnBlock() {
        return getBlockState().getBlock() instanceof ExtensionAddonBlock;
    }

    /**
     * True while the active acceptor plugin overlay has to be drawn on this block: the config option is on
     * ({@link Config#showCableConnectionOverlay()}), a connected acceptor plugin is stored and an energy
     * cable is attached to one of its faces.
     * <p>
     * The cable is read from its own block state rather than through a capability: the overlay is meant to
     * show where energy really comes in, and a cable that only touches this block (a duct, or a side the
     * player turned off with a wrench) feeds nothing.
     */
    private boolean showsEnergyInput() {
        return Config.showCableConnectionOverlay() && isConnectedAcceptor() && hasConnectedEnergyCable();
    }

    /**
     * True while an Oritech energy cable is attached to one of this block's faces and connected towards it.
     * The framed variants and the connection blocks of the energy pipes and superconductors are subclasses
     * of these four, so they count as well; the ducts cannot connect to a machine, and the fluid/item pipes
     * are no energy cables at all.
     */
    private boolean hasConnectedEnergyCable() {
        if (level == null) return false;

        for (var direction : Direction.values()) {
            var pipePos = worldPosition.relative(direction);
            var pipeState = level.getBlockState(pipePos);
            if (!(pipeState.getBlock() instanceof GenericPipeBlock pipe)) continue;
            if (!(pipe instanceof EnergyPipeBlock || pipe instanceof EnergyPipeConnectionBlock
                    || pipe instanceof SuperConductorBlock || pipe instanceof SuperConductorConnectionBlock)) {
                continue;
            }

            var property = pipe.directionToProperty(direction.getOpposite());
            if (pipeState.getValue(property) >= GenericPipeBlock.CONNECTION) return true;
        }
        return false;
    }

    /**
     * Mirrors {@link #showsEnergyInput()} into the block state, from where the model loader picks the
     * acceptor overlay (see {@link ExtensionAddonBlock#ENERGY_INPUT}). Called wherever the flag can change:
     * after a plugin was inserted or removed, after an addon scan of the machine, and after a neighbour of
     * this block changed (a connecting or disconnecting cable).
     */
    private void updateEnergyInputState() {
        if (level == null || level.isClientSide()) return;

        var state = getBlockState();
        if (!state.hasProperty(ExtensionAddonBlock.ENERGY_INPUT)) return;

        var shows = showsEnergyInput();
        if (state.getValue(ExtensionAddonBlock.ENERGY_INPUT) != shows) {
            level.setBlock(worldPosition, state.setValue(ExtensionAddonBlock.ENERGY_INPUT, shows), Block.UPDATE_ALL);
        }
    }

    /** Re-reads the overlay flag, e.g. after the cable next to this block connected or disconnected. */
    public void refreshEnergyInput() {
        updateEnergyInputState();
    }

    /**
     * Settles the overlay flag once after the block was loaded, on the first server tick, and keeps it in
     * step with the config option afterwards.
     * <p>
     * While the chunk is being loaded its neighbours are not reliably readable yet, so {@link #onLoad()} only
     * raises the pending flag and every other tick pays for nothing but the pending check. The option itself
     * can be flipped from the config screen while the world runs, and the two loaders offer no config reload
     * event this mod can share, so it is re-read once a second: only a flipped value costs an update, every
     * tick in between is a countdown.
     */
    public void serverTickEnergyInput() {
        if (energyInputRefreshPending) {
            energyInputRefreshPending = false;
            updateEnergyInputState();
            return;
        }

        if (--overlayOptionCheckTick > 0) return;
        overlayOptionCheckTick = OVERLAY_OPTION_CHECK_TICKS;

        var enabled = Config.showCableConnectionOverlay();
        if (enabled == overlayOptionEnabled) return;
        overlayOptionEnabled = enabled;
        updateEnergyInputState();
    }

    /** Block state property that mirrors {@link #hasRedstonePlugin()} (see {@link #updateControlUnitState()}). */
    protected BooleanProperty controlUnitProperty() {
        return ExtensionAddonBlock.HAS_CONTROL_UNIT;
    }

    private EnergyHandler getMainStorage() {
        return getControllerEntity() instanceof MachineAddonController controller ? controller.getStorageForAddon() : null;
    }

    protected BlockEntity getControllerEntity() {
        return level == null ? null : level.getBlockEntity(getControllerPos());
    }
    /**
     * Energy handler of this block. It always exists so capability caches stay valid, but it only
     * reports capacity / accepts energy while an acceptor plugin is inside and a machine is connected.
     */
    @Override
    public EnergyHandler getEnergyLookup(@Nullable Direction direction) {
        return delegatedStorage;
    }

    /** Combined stats of all plugins currently inserted. */
    private record CombinedStats(int count, float speedProduct, float efficiencyProduct,
                                 float speedDelta, float efficiencyDelta,
                                 long addedCapacity, long addedInsert, int chambers, int burstTicks) {
        boolean isEmpty() {
            return count == 0;
        }
    }

    private CombinedStats combinedStats() {
        var speedProduct = 1f;
        var efficiencyProduct = 1f;
        var speedDelta = 0f;
        var efficiencyDelta = 0f;
        var capacity = 0L;
        var insert = 0L;
        var chambers = 0;
        var burstTicks = 0;
        var pluginCount = 0;

        for (int slot = 0; slot < getContainerSize(); slot++) {
            var stack = items.get(slot);
            var settings = settingsOf(stack);
            if (settings == null) continue;

            // Stacked plugins count once per item, so a stack of 2 speed plugins is twice as strong
            // as a single one.
            var amount = stack.getCount();

            pluginCount += amount;
            speedProduct *= (float) Math.pow(settings.speedMultiplier(), amount);
            efficiencyProduct *= (float) Math.pow(settings.efficiencyMultiplier(), amount);
            speedDelta += amount * (1f - settings.speedMultiplier());
            efficiencyDelta += amount * (1f - settings.efficiencyMultiplier());
            capacity += amount * settings.addedCapacity();
            insert += amount * settings.addedInsert();
            chambers += amount * settings.chamberCount();
            burstTicks += amount * settings.burstTicks();
        }

        return new CombinedStats(pluginCount, speedProduct, efficiencyProduct, speedDelta, efficiencyDelta,
                capacity, insert, chambers, burstTicks);
    }

    // ------------------------------------------------------------------ forwarding to the machine

    @Override
    public void setControllerPos(BlockPos pos) {
        // Never attach to an addon splicer: the splicer must not be able to use (or consume) this
        // block. The mixin in io.github.xiao232ming.oritechaddonsone.mixin additionally stops the splicer from
        // shrinking anything while one of these blocks is connected to it.
        if (level != null && level.getBlockEntity(pos) instanceof AddonSplicerBlockEntity) return;

        // Only records the machine. The plugin stats are merged by MachineAddonControllerMixin at the end
        // of gatherAddonStats, the same place the wireless docks are applied.
        super.setControllerPos(pos);
    }

    /**
     * Forgets the addon data this block merged into its machine. Used when the block stops working on that
     * machine (a wireless dock that was moved away or broken), so that the next merge is a fresh one.
     */
    protected void forgetAppliedStats() {
        lastApplied = null;
    }

    /**
     * Adds the combined plugin stats on top of the data the machine computed for its other addons.
     * <p>
     * Called exactly once per addon recomputation of the machine, from {@code MachineAddonControllerMixin}
     * at the end of {@code gatherAddonStats}: the wired addons are applied there directly, the wireless
     * docks through {@link WirelessExtensionAddonBlockEntity#applyAllDocks}. Several extension addons of
     * one machine therefore simply accumulate on top of each other, like several addons do.
     */
    public void applyCombinedStats() {
        if (!(level instanceof ServerLevel serverLevel)) return;
        if (!isOwnBlock()) return;
        if (!(serverLevel.getBlockEntity(getControllerPos()) instanceof MachineAddonController controller)) {
            return;
        }

        // Keep the synced block state and the machine's redstone state in sync. Doing it here covers
        // placement, world loads and plugin changes, because every addon scan ends up in this method.
        updateControlUnitState();
        updateEnergyInputState();
        redstone.refreshSignal();

        // Plugins whose behaviour Oritech keys on the block type (quarry, silk touch, fluid, crop
        // filter, steam boiler, hunter, ...) are replayed through the machine's own addon hook, so
        // they take effect exactly as if they were attached to the machine directly.
        forwardSpecialBehaviours(controller);

        // A stored control unit has to be visible to the machine's GUI. Oritech shows the redstone panel
        // of a machine when it finds a control unit in its connected addons, and that list is synced to
        // the client when the GUI is opened - a wireless dock is not one of the machine's own addons, so
        // it announces itself here while it really stores a control unit (see
        // UpgradeableOritechScreenHandlerMixin, which accepts this block as a control unit too).
        var connectedAddons = controller.getConnectedAddons();
        if (hasRedstonePlugin()) {
            if (!connectedAddons.contains(worldPosition)) connectedAddons.add(worldPosition.immutable());
        } else {
            connectedAddons.remove(worldPosition);
        }

        var stats = combinedStats();
        if (stats.isEmpty()) {
            lastApplied = null;
            return;
        }

        var base = controller.getBaseAddonData();
        var additive = OritechConfig.additiveAddons.get();
        var merged = merge(base, stats, additive);
        var previous = lastApplied;

        controller.setBaseAddonData(merged);
        controller.updateEnergyContainer();
        lastApplied = merged;

        // Oritech only sends the machine's addon data to the client when its GUI is opened, and the machine
        // recomputes - i.e. drops our contribution - right before that. The client builds the speed and
        // efficiency panel from that copy, so push our result whenever it really changed (plugins inserted
        // or removed, a dock linked or unlinked, ...).
        if (!merged.equals(previous) && controller instanceof NetworkedBlockEntity networked) {
            networked.sendUpdate(SyncType.GUI_OPEN);
        }
    }

    /**
     * Replays {@link MachineAddonController#getAdditionalStatFromAddon} once per stored plugin, using a
     * synthetic addon entry that carries the plugin's block and block state. Oritech's machine
     * implementations read the block type from that entry, so the plugins behave like real addons.
     */
    private void forwardSpecialBehaviours(MachineAddonController controller) {
        for (int slot = 0; slot < getContainerSize(); slot++) {
            var stack = items.get(slot);
            if (!isPlugin(stack)) continue;

            var pluginBlock = (MachineAddonBlock) ((BlockItem) stack.getItem()).getBlock();
            var pluginState = pluginBlock.defaultBlockState();

            for (int i = 0; i < stack.getCount(); i++) {
                controller.getAdditionalStatFromAddon(
                        new MachineAddonController.AddonBlock(pluginBlock, pluginState, worldPosition, this));
            }
        }
    }

    private static BaseAddonData merge(BaseAddonData base, CombinedStats stats, boolean additive) {
        float speed;
        float efficiency;

        if (additive) {
            // Additive mode accumulates (1 - multiplier) per addon and inverts the result afterwards.
            // Undo that transform to get the accumulated delta, add ours, then apply it again.
            var speedDelta = 1f / base.speed() - 1f;
            var efficiencyDelta = base.efficiency() > 1f ? 1f - base.efficiency() : 1f / base.efficiency() - 1f;

            speedDelta += stats.speedDelta();
            efficiencyDelta += stats.efficiencyDelta();

            speed = 1f / (1f + speedDelta);
            efficiency = 1f / (1f + efficiencyDelta);
            if (efficiencyDelta < 0f) efficiency = 1f + Math.abs(efficiencyDelta);
        } else {
            speed = base.speed() * stats.speedProduct();
            efficiency = base.efficiency() * stats.efficiencyProduct();
        }

        return new BaseAddonData(speed, efficiency,
                base.energyBonusCapacity() + stats.addedCapacity(),
                base.energyBonusTransfer() + stats.addedInsert(),
                base.extraChambers() + stats.chambers(),
                base.maxBurstTicks() + stats.burstTicks());
    }

    /** Asks the connected machine to re-scan its addons after this block's contents changed. */
    protected void refreshController() {
        if (level instanceof ServerLevel serverLevel
                && serverLevel.getBlockEntity(getControllerPos()) instanceof MachineAddonController controller) {
            serverLevel.getServer().execute(controller::initAddons);
        }
    }

    private void contentsChanged() {
        setChanged();
        // a block that lost its last inventory proxy addon must not keep any face configured
        reconcileProxyBindings();
        // same for the fluid proxy bindings of a block that lost its last fluid proxy addon
        reconcileFluidProxyBindings();
        // same for the transfer modes of a block that lost its last transfer addon
        reconcileTransferModes();
        // keep the synced "has a control unit" state (and the machine) up to date right away
        updateControlUnitState();
        // an inserted or removed acceptor plugin starts or ends the overlay (and the energy input itself)
        updateEnergyInputState();
        serverTickRedstone();
        refreshController();
    }

    /**
     * Mirrors {@link #hasRedstonePlugin()} into the block state. Oritech decides whether a machine shows
     * its redstone panel on the client by looking at the blocks in the machine's addon slots, and a block
     * entity inventory is not synced to the client, so the flag is kept in the (synced) block state.
     */
    private void updateControlUnitState() {
        if (level == null || level.isClientSide()) return;

        var state = getBlockState();
        var property = controlUnitProperty();
        if (property == null || !state.hasProperty(property)) return;

        var hasControlUnit = hasRedstonePlugin();
        if (state.getValue(property) != hasControlUnit) {
            level.setBlock(worldPosition, state.setValue(property, hasControlUnit), Block.UPDATE_ALL);
        }
    }

    /**
     * Re-applies the flags this mod mirrors into the synced block state of every extension addon of a
     * machine - "a control unit is stored" ({@link #updateControlUnitState()}) and "the acceptor overlay is
     * drawn" ({@link #updateEnergyInputState()}) - once that machine's addon scan is complete.
     * <p>
     * The flags cannot be left to the updates during the scan alone: Oritech's
     * {@code MachineAddonController#writeAddons} captures the addon's block state when the scan starts and
     * writes it back <em>after</em> the stats were merged in {@code gatherAddonStats} - i.e. after
     * {@link #applyCombinedStats()} wrote them - so that write is thrown away and the state the block
     * had before the scan survives. Re-applying the flags at the end of the scan is therefore the only
     * point where they hold; it also repairs addons whose state was saved by an older version of this mod,
     * where the block still carried the default of a property.
     */
    public static void refreshSyncedFlags(Level level, Iterable<BlockPos> addons) {
        for (var pos : addons) {
            if (level.getBlockEntity(pos) instanceof ExtensionAddonBlockEntity addon) {
                addon.updateControlUnitState();
                addon.updateEnergyInputState();
            }
        }
    }

    // ------------------------------------------------------------------ inventory

    @Override
    public int getContainerSize() {
        return configuredSlots();
    }

    @Override
    public boolean isEmpty() {
        for (int slot = 0; slot < getContainerSize(); slot++) {
            if (!items.get(slot).isEmpty()) return false;
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        return items.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        var removed = ContainerHelper.removeItem(items, slot, amount);
        if (!removed.isEmpty()) {
            if (isReservedSlot(slot)) {
                setChanged();
                refreshAnchor();
            } else {
                contentsChanged();
            }
        }
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        var removed = ContainerHelper.takeItem(items, slot);
        if (!removed.isEmpty()) {
            if (isReservedSlot(slot)) {
                setChanged();
                refreshAnchor();
            } else {
                contentsChanged();
            }
        }
        return removed;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        if (isReservedSlot(slot)) {
            // The reserved item is not a plugin: it changes neither the machine's stats nor its storage,
            // so the machine must not be asked to recompute its addons because of it. One item of it may
            // still have an effect of its own: the chunk anchor force loads the chunk this block stands in.
            setChanged();
            refreshAnchor();
            return;
        }
        contentsChanged();
    }

    /**
     * Tells the chunk anchor that the reserved slot changed, so the force load of the connected machine is
     * updated at once. Called for every change of that slot, because removing the anchor is as important as
     * inserting it; a slot that holds anything else (or nothing) simply answers "release".
     */
    protected void refreshAnchor() {
        AnchorForceLoad.register(this);
    }

    /**
     * Announces a chunk anchor that was saved in the reserved slot. The force loads are restored from the
     * level's saved receipts when the server starts (see {@link AnchorForceLoad}), and this hook makes the
     * addon re-resolve its own state as soon as its chunk is loaded; the periodic reconcile and the addon's
     * own tick cover the case where the saved link is only read after this hook.
     */
    @Override
    public void onLoad() {
        super.onLoad();
        if (level == null || level.isClientSide()) return;
        AnchorForceLoad.register(this);
        // The chunks next to this one may not be loaded yet, so a pipe that decides the overlay flag is not
        // readable here. The flag is therefore settled on the first server tick instead.
        energyInputRefreshPending = true;
    }

    /** True for the index of the reserved single item slot of the wireless page. */
    public static boolean isReservedSlot(int slot) {
        return slot == RESERVED_SLOT;
    }

    @Override
    public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot >= 0 && slot < getContainerSize() && type.acceptsInSlot(slot, stack);
    }

    /** Capacity of one slot (type III can be configured above the vanilla stack limit). */
    @Override
    public int getMaxStackSize() {
        return Config.slotCapacity(type);
    }

    @Override
    public void clearContent() {
        for (int slot = 0; slot < items.size(); slot++) {
            items.set(slot, ItemStack.EMPTY);
        }
    }

    /**
     * Saves the contents in a count preserving way: {@code ItemStack.CODEC} only allows counts up to 99,
     * while type III slots can hold far more. Every stack is therefore stored with count 1 (plus
     * components) and its real count in a parallel list. Old plain "Items" data still loads through
     * {@link ContainerHelper}.
     */
    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);

        var singles = NonNullList.withSize(items.size(), ItemStack.EMPTY);
        var counts = new ArrayList<Integer>(items.size());

        for (int slot = 0; slot < items.size(); slot++) {
            var stack = items.get(slot);
            singles.set(slot, stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
            counts.add(stack.getCount());
        }

        output.store("items", ItemStack.OPTIONAL_CODEC.listOf(), singles);
        output.store("counts", Codec.INT.listOf(), counts);

        // the stored control unit's configuration, the same two values Oritech's control unit block entity saves
        redstone.save(output);

        // the per-face inventory proxy bindings of the Item Proxy page, the transfer modes of the
        // Extension Transfer page and the cell-faces of the 传输插件 page
        proxyFaces.save(output);
        fluidProxyFaces.save(output);
        transferFaces.save(output);
        // the machine's shared cell settings and this block's own six-face settings, so that this block
        // alone is enough to restore them (see MachineFaceConfigs#save)
        MachineFaceConfigs.save(this, output);
        destroySettings.save(output.child("destroy"));
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);

        // a stale binding or mode is harmless: it only resolves to an inventory while the machine is there
        proxyFaces.load(input);
        fluidProxyFaces.load(input);
        transferFaces.load(input);

        redstone.load(input);        // the machine's shared cell settings and this block's own six-face settings; the machine's controller
        // offset is read by the superclass above, so servedMachinePos() is available here
        MachineFaceConfigs.load(this, input);
        destroySettings = DestroySettings.load(input.childOrEmpty("destroy"));
        // the machine cannot be named at this moment, so the merge happens once it can (see mergePending)
        markMergePending();
        syncCellFaces();

        var counts = input.read("counts", Codec.INT.listOf()).orElse(List.of());
        if (counts.isEmpty()) {
            // Data written by an older version (plain ContainerHelper format).
            ContainerHelper.loadAllItems(input, items);
            return;
        }

        var saved = input.read("items", ItemStack.OPTIONAL_CODEC.listOf()).orElse(List.of());
        var capacity = getMaxStackSize();

        for (int slot = 0; slot < items.size(); slot++) {
            var stack = slot < saved.size() ? saved.get(slot) : ItemStack.EMPTY;
            var count = slot < counts.size() ? counts.get(slot) : 0;

            if (stack.isEmpty() || count <= 0) {
                items.set(slot, ItemStack.EMPTY);
            } else {
                items.set(slot, stack.copyWithCount(Math.min(count, capacity)));
            }
        }
    }

    // ------------------------------------------------------------------ menu

    @Override
    public Component getDisplayName() {
        // Each variant names itself, so a GUI title always says which block is open: the wired and wireless
        // addons by their type (see displayNameKey), a placed plugin by its own key.
        return Component.translatable(displayNameKey());
    }

    /** Language key of this block's GUI title; overridable for a block that is not tied to an addon type. */
    protected String displayNameKey() {
        return "container.oritechaddonsone." + type.id();
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new ExtensionAddonMenu(containerId, inventory, this);
    }
}
