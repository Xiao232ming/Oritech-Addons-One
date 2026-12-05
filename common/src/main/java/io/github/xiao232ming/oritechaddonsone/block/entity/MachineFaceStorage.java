package io.github.xiao232ming.oritechaddonsone.block.entity;

import java.util.ArrayList;
import java.util.List;

import dev.architectury.fluid.FluidStack;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.jetbrains.annotations.Nullable;

import rearth.oritech.api.fluid.FluidApi;
import rearth.oritech.block.entity.processing.RefineryBlockEntity;
import rearth.oritech.api.fluid.containers.DelegatingFluidStorage;
import rearth.oritech.api.item.ItemApi;
import rearth.oritech.api.item.containers.DelegatingInventoryStorage;
import rearth.oritech.util.MachineAddonController;
import rearth.oritech.util.ScreenProvider;

import io.github.xiao232ming.oritechaddonsone.Config;

/**
 * The item inventory one <b>face</b> of an Extension Addon / Wireless Extension Dock offers to the outside
 * world. A face answers for exactly one of two features, read on every single call:
 * <ul>
 *     <li>its <b>transfer mode</b> (the Extension Transfer page, see {@link TransferFaceModes}): the machine's
 *     whole inventory, where {@link TransferMode#INPUT} accepts items, {@link TransferMode#OUTPUT} offers
 *     them and {@link TransferMode#BOTH} does both - each of them restricted to the machine's own slot roles
 *     (see {@link MachineSlotRoles}), so an INPUT face fills the machine's input slots and only those, an
 *     OUTPUT face empties its output slots and only those, and BOTH never inserts into an output slot nor
 *     extracts from an input one,</li>
 *     <li>its <b>proxy binding</b> (the Item Proxy page, see {@code ProxyFaceBindings}): Oritech's own
 *     inventory proxy mechanism, i.e. the machine's inventory with every slot but the bound one answering
 *     "empty".</li>
 * </ul>
 * A face with both configured transfers items - the newer, whole-inventory behaviour wins over the
 * single-slot one; taking the mode away falls back to the binding. A face with neither offers nothing.
 * <p>
 * <b>One object per face, forever.</b> The capability wrapper Oritech builds for us
 * ({@code NeoforgeItemApiImpl.ContainerStorageWrapper}) caches the storage a face answers with, so this
 * class must never be replaced by a different instance; everything that can change - the mode, the binding,
 * the machine - is therefore resolved fresh inside each call instead of being cached in a field.
 * <p>
 * <b>Fail safe:</b> the machine inventory is resolved on every call too, so a machine that was broken,
 * unloaded, replaced or never present simply yields {@code null} - the
 * {@link DelegatingInventoryStorage} then reports zero slots and accepts/offers nothing instead of
 * crashing.
 * <p>
 * The class also carries the two helpers the <b>automation</b> of a face is built from - looking a
 * neighbour's inventory up ({@link #storageAt}) and moving one stack between two handlers ({@link #move}).
 * They are static and need no face of their own, which is what lets the placed transfer addon move items
 * between a machine and the containers around the extender it hangs on (see
 * {@code ExtensionTransferAddonBlockEntity#serverTickTransfer}) with the very same logic a face of this block uses.
 */
public final class MachineFaceStorage extends DelegatingInventoryStorage {

    /**
     * Tanks of the refinery that are always there: the input tank and the machine's own output tank. Its two
     * chamber tanks come on top of these while their chamber modules are installed (see
     * {@code RefineryBlockEntity#getModuleCount()}).
     */
    private static final int REFINERY_OWN_TANKS = 2;

    /**
     * How many items automation moves per face and tick, <b>per direction</b> - read from the config
     * ({@code Config#transferItemsPerTick()}, {@code transferItemsPerTick} in
     * {@code config/oritechaddonsone-common.toml}, default 64).
     * <p>
     * A hopper moves one item per tick, an Oritech item pipe up to a stack, so the default is one full stack
     * per direction and per face - and a face that is fed and emptied at the same time gets that budget for
     * each of the two directions rather than sharing one.
     * <p>
     * The value is read on every call instead of being cached, so an edited config file takes effect on the
     * next automation step without a restart; the call is a field read of an already loaded value.
     */
    public static int itemsPerTick() {
        return Config.transferItemsPerTick();
    }

    /** How much fluid one face moves per tick and direction, in mB (see {@link Config#transferFluidPerTick()}). */
    public static int fluidsPerTick() {
        return Config.transferFluidPerTick();
    }

    private final BlockEntity owner;
    /** Face this storage belongs to, resolved against the block entity on every call. */
    private final Direction face;

    public MachineFaceStorage(BlockEntity owner, Direction face) {
        super(() -> machineStorage(owner), () -> offers(owner, face));
        this.owner = owner;
        this.face = face;
    }

    /**
     * The inventory storage of the machine this block works on, or {@code null} while there is none.
     * <p>
     * This is the same call Oritech's own inventory proxy addon makes
     * ({@code getInventoryStorage(null)} on the machine's block entity), i.e. exactly what an Oritech item
     * pipe sees - and it follows the block's own idea of "the machine I work on", so a wireless dock
     * transfers to the machine it is linked to and a wired addon to the machine that claimed it.
     */
    @Nullable
    public static ItemApi.InventoryStorage machineStorage(BlockEntity owner) {
        if (!(owner instanceof ExtensionAddonBlockEntity addon)) return null;
        return machineStorageAt(addon.getLevel(), addon.connectedMachinePos());
    }

    /**
     * The inventory storage of the block at {@code machinePos} - the machine an addon works on - or
     * {@code null} while there is none (no position, unloaded chunk, block entity gone, a block without an
     * inventory).
     * <p>
     * It exists next to {@link #machineStorage(BlockEntity)} because the machine of a placed transfer addon
     * is not the machine of the block that holds the plugin: the plugin is asked for the extender's
     * controller position instead of its own, and this is where that position is turned into a storage.
     */
    @Nullable
    public static ItemApi.InventoryStorage machineStorageAt(@Nullable Level level, @Nullable BlockPos machinePos) {
        if (level == null || machinePos == null || !level.isLoaded(machinePos)) return null;

        var machine = level.getBlockEntity(machinePos);
        if (machine == null) return null;

        // Oritech's external machine inventory is the handler used by its own pipes. The
        // generic block-provider view can expose a different wrapper that does not include
        // the product/output slots, so prefer the controller's addon inventory here.
        if (machine instanceof MachineAddonController controller) return controller.getInventoryForAddon();
        return machine instanceof ItemApi.BlockProvider provider ? provider.getInventoryStorage(null) : null;
    }

    /**
     * The fluid storage of the machine an addon works on, or {@code null} while it has none - the fluid
     * counterpart of {@link #machineStorage(BlockEntity)}.
     */
    @Nullable
    public static FluidApi.FluidStorage machineFluidStorage(BlockEntity owner) {
        if (!(owner instanceof ExtensionAddonBlockEntity addon)) return null;
        return machineFluidStorageAt(addon.getLevel(), addon.connectedMachinePos());
    }

    /**
     * The fluid storage of the block at {@code machinePos}, or {@code null} while there is none (no position,
     * unloaded chunk, block entity gone, a block without a tank).
     */
    @Nullable
    public static FluidApi.FluidStorage machineFluidStorageAt(@Nullable Level level, @Nullable BlockPos machinePos) {
        if (level == null || machinePos == null || !level.isLoaded(machinePos)) return null;
        return FluidApi.BLOCK.find(level, machinePos, null);
    }

    /**
     * The machine's <b>internal</b> fluid storage: the one that still knows every tank separately, input
     * and output alike. The Fluid Proxy feature works on this one, because its whole point is to reach the
     * tanks a pipe could not choose itself.
     * <p>
     * It asks the machine's block entity directly ({@code getFluidStorage(null)}) instead of
     * {@link FluidApi#BLOCK}: the external view of a machine can be a delegating wrapper that answers the
     * same fluids but no longer one tank per slot, and a wrapper carries no capacity. A delegating handler
     * is unwrapped until the real container, so its slots can be read and written one by one.
     */
    @Nullable
    public static FluidApi.FluidStorage machineInternalFluidStorage(BlockEntity owner) {
        if (!(owner instanceof ExtensionAddonBlockEntity addon)) return null;
        return internalFluidStorageAt(addon.getLevel(), addon.connectedMachinePos());
    }

    /** The internal fluid storage of the block at {@code machinePos}, or {@code null} while there is none. */
    @Nullable
    public static FluidApi.FluidStorage internalFluidStorageAt(@Nullable Level level, @Nullable BlockPos machinePos) {
        if (level == null || machinePos == null || !level.isLoaded(machinePos)) return null;

        var machine = level.getBlockEntity(machinePos);
        if (machine instanceof FluidApi.BlockProvider provider) {
            return unwrapFluid(provider.getFluidStorage(null));
        }

        // A machine that does not answer as a block provider (another mod's tank) still has its external
        // storage; it is treated as one tank by the callers below.
        return FluidApi.BLOCK.find(level, machinePos, null);
    }

    /** Unwraps delegating fluid storages until the real container answers. */
    @Nullable
    private static FluidApi.FluidStorage unwrapFluid(@Nullable FluidApi.FluidStorage storage) {
        var current = storage;
        while (current instanceof DelegatingFluidStorage delegating) {
            var backend = delegating.getBackend();
            if (backend == null || backend == current) break;
            current = backend;
        }
        return current;
    }

    /**
     * The tanks the Fluid Proxy feature offers, in the order the machine's GUI draws them.
     * <p>
     * It is the machine's own list of GUI tanks whenever the machine answers more than one
     * ({@link ScreenProvider#getInteractableFluidStorages()}): a machine can hold tanks that are storages of
     * their own next to its main one - the refinery's two upgraded chambers are the example - and that list
     * is also the order its screen draws its tank gauges in.
     * <p>
     * For every other machine the answer is the machine's <b>internal</b> storage, one tank per slot, which
     * is what the proxy has always offered: like Oritech's inventory proxy addon it works on the machine's
     * own storage, so an input tank can be emptied and an output tank can be filled.
     */
    public static List<FluidApi.FluidStorage> machineTanks(BlockEntity owner) {
        if (!(owner instanceof ExtensionAddonBlockEntity addon)) return List.of();
        return tanksAt(addon.getLevel(), addon.connectedMachinePos());
    }

    /** The proxy tanks of the block at {@code machinePos}; see {@link #machineTanks(BlockEntity)}. */
    private static List<FluidApi.FluidStorage> tanksAt(@Nullable Level level, @Nullable BlockPos machinePos) {
        if (level == null || machinePos == null || !level.isLoaded(machinePos)) return List.of();

        var machine = level.getBlockEntity(machinePos);
        if (machine instanceof ScreenProvider provider) {
            var listed = provider.getInteractableFluidStorages();
            if (listed.size() > 1) {
                var tanks = new ArrayList<FluidApi.FluidStorage>(listed.size());
                for (var tank : listed) {
                    if (tank != null) tanks.add(tank);
                }

                // The refinery lists its two chamber tanks whether or not the chambers are built; only the
                // installed ones are tanks of the machine (see RefineryBlockEntity#getModuleCount), so
                // removing a chamber must remove it from the page instead of leaving a tank that cannot be
                // used.
                if (machine instanceof RefineryBlockEntity refinery) {
                    var installed = Math.min(tanks.size(), REFINERY_OWN_TANKS + refinery.getModuleCount());
                    return List.copyOf(tanks.subList(0, installed));
                }

                return List.copyOf(tanks);
            }
        }

        var storage = internalFluidStorageAt(level, machinePos);
        if (storage == null) return List.of();

        if (storage instanceof FluidApi.MultiSlotStorage multi) {
            var tanks = new ArrayList<FluidApi.FluidStorage>(multi.getSlotCount());
            for (int index = 0; index < multi.getSlotCount(); index++) {
                var slot = multi.getStorageForSlot(index);
                if (slot != null) tanks.add(slot);
            }
            return List.copyOf(tanks);
        }

        // A storage with no slots of its own is one tank: index 0 is the whole thing.
        return List.of(storage);
    }

    /**
     * One tank of the machine as a fluid storage of its own, or {@code null} while it has no such tank.
     * This is what a face of the Fluid Proxy page - and the placed plugin - proxies.
     */
    @Nullable
    public static FluidApi.FluidStorage machineTankStorage(BlockEntity owner, int tank) {
        var tanks = machineTanks(owner);
        return tank >= 0 && tank < tanks.size() ? tanks.get(tank) : null;
    }

    /** Number of tanks the machine has, or {@code 0} while there is none. */
    public static int machineTankCount(BlockEntity owner) {
        return machineTanks(owner).size();
    }

    /** The machine's tanks as the Fluid Proxy page draws them: fluid and capacity per tank. */
    public static List<FluidTankInfo> machineTankSnapshot(BlockEntity owner) {
        var tanks = machineTanks(owner);
        var snapshot = new ArrayList<FluidTankInfo>(tanks.size());
        for (var tank : tanks) {
            var content = tank.getContent();
            // the page and the packet only speak non-null stacks: an empty tank travels as an empty stack
            var stack = content.isEmpty() ? FluidStack.empty() : content.getFirst();
            snapshot.add(new FluidTankInfo(stack, tank.getCapacity()));
        }
        return List.copyOf(snapshot);
    }

    /**
     * The fluid storage of the block outside one face of the block at {@code pos} - the tank automation moves
     * fluids with - or {@code null} while there is none. The side is asked for as the neighbour's own face
     * pointing back at that block, then without a side, exactly like {@link #storageAt}.
     */
    @Nullable
    public static FluidApi.FluidStorage fluidStorageAt(@Nullable Level level, BlockPos pos, Direction face) {
        if (level == null) return null;

        var neighbourPos = pos.relative(face);
        if (!level.isLoaded(neighbourPos)) return null;

        var side = FluidApi.BLOCK.find(level, neighbourPos, face.getOpposite());
        if (side != null) return side;

        return FluidApi.BLOCK.find(level, neighbourPos, null);
    }

    /**
     * Moves up to {@code amount} mB of fluid from {@code from} to {@code to} and reports how much was moved.
     * No filters and no slot roles: a face moves whatever fluid its two handlers hold, in the direction its
     * mode allows.
     */
    public static long moveFluid(@Nullable FluidApi.FluidStorage from, @Nullable FluidApi.FluidStorage to,
            long amount) {
        if (from == null || to == null) return 0;

        var budget = Math.max(1L, Math.min(amount, fluidsPerTick()));
        long moved = 0;

        for (var stack : from.getContent()) {
            if (budget <= 0) break;
            if (stack == null || stack.isEmpty()) continue;

            var offered = stack.copyWithAmount(Math.min(budget, stack.getAmount()));
            var accepted = to.insert(offered.copy(), true);
            if (accepted <= 0) continue;

            var extracted = from.extract(offered.copyWithAmount(accepted), false);
            if (extracted <= 0) continue;

            var inserted = to.insert(offered.copyWithAmount(extracted), false);
            if (inserted == extracted) {
                from.update();
                to.update();
                moved += inserted;
                budget -= inserted;
            } else {
                // Put back what the target did not take, so a failed insert cannot delete fluid.
                if (extracted > inserted) from.insert(offered.copyWithAmount(extracted - inserted), false);
                from.update();
                to.update();
            }
        }

        return moved;
    }

    /**
     * Does one face's share of the automation: both item directions and both fluid directions, each gated by
     * the mode and the configured per-tick budget.
     * <p>
     * The three callers - the block's own six-face map, the cell-face map of the machine and a plugin hanging
     * on an extender - differ only in where their containers sit and in which filter applies, so the rules of
     * a direction live here once instead of three times: OUTPUT takes from the machine, INPUT puts into it, and
     * each direction is gated by its own filter. No neighbour means nothing to do.
     *
     * @param source        the block whose face is traded through
     * @param machine       the machine side of the item trade, or {@code null} while it has no inventory
     * @param machineEntity the machine's block entity, so its slot roles are respected, or {@code null}
     * @param machineFluid  the machine side of the fluid trade, or {@code null} while it has no tank
     * @param outFilter     what may leave the machine through this face, or {@code null} while unfiltered
     * @param inFilter      what may enter the machine through this face, or {@code null} while unfiltered
     */
    public static void moveThroughFace(Level level, BlockPos source, Direction face,
            @Nullable ItemApi.InventoryStorage machine, @Nullable BlockEntity machineEntity,
            @Nullable FluidApi.FluidStorage machineFluid, TransferMode mode,
            @Nullable ItemFilterData outFilter, @Nullable ItemFilterData inFilter) {
        var neighbour = storageAt(level, source, face);
        var neighbourFluid = fluidStorageAt(level, source, face);
        if (neighbour == null && neighbourFluid == null) return;

        if (neighbour != null && machine != null) {
            if (mode.allowsExtract()) {
                move(machine, machineEntity, neighbour, null, itemsPerTick(), outFilter);
            }
            if (mode.allowsInsert()) {
                move(neighbour, null, machine, machineEntity, itemsPerTick(), inFilter);
            }
        }

        // Fluids use the same two directions and the same per-tick budget, without slot roles or item filters.
        if (mode.allowsExtract()) {
            moveFluid(machineFluid, neighbourFluid, fluidsPerTick());
        }
        if (mode.allowsInsert()) {
            moveFluid(neighbourFluid, machineFluid, fluidsPerTick());
        }
    }

    /**
     * one place the machine position is derived from the addon, so the inventory
     * ({@link #machineStorage(BlockEntity)}) and the slot roles of that inventory
     * ({@link MachineSlotRoles}) can never be looked up for two different machines.
     */
    @Nullable
    static BlockPos machinePos(BlockEntity owner) {
        // Transfer automation passes the real machine as the owner so slot roles can be read.
        // An addon owner still resolves its connected machine; any other owner is itself.
        return owner instanceof ExtensionAddonBlockEntity addon ? addon.connectedMachinePos()
                : owner == null ? null : owner.getBlockPos();
    }

    /**
     * Level the machine an addon works on lives in, or {@code null} while this block does not work on one.
     * A placed transfer addon is in the same world as the machine behind its extender, so the addon's own
     * level is the machine's level in both cases.
     */
    @Nullable
    static Level machineLevel(BlockEntity owner) {
        return owner instanceof ExtensionAddonBlockEntity addon ? addon.getLevel()
                : owner == null ? null : owner.getLevel();
    }

    /**
     * The item storage of the block outside one face of the block at {@code pos} - the container automation
     * moves items with - or {@code null} while there is none (air, a machine without an inventory, an
     * unloaded chunk). The side is asked for as the neighbour's own face pointing back at that block, which
     * is what Oritech's own item pipe asks with (see {@code ItemPipeInterfaceEntity}, which does
     * {@code ItemApi.BLOCK.find(world, sourcePos, direction)} with the direction pointing from the neighbour
     * back at the pipe).
     */
    @Nullable
    public static ItemApi.InventoryStorage storageAt(@Nullable Level level, BlockPos pos, Direction face) {
        if (level == null) return null;

        var neighbourPos = pos.relative(face);
        if (!level.isLoaded(neighbourPos)) return null;

        // The side that points back at us is asked first, exactly as a pipe would - and only first, because not
        // every block offers its inventory per side: a block that registers its handler without sides answers
        // null to a directional query, and refusing that block would mean the automation finds no container
        // although there is one right behind the face.
        var side = ItemApi.BLOCK.find(level, neighbourPos, face.getOpposite());
        if (side != null) return side;

        return ItemApi.BLOCK.find(level, neighbourPos, null);
    }

    /**
     * Moves up to {@link #itemsPerTick()} items from {@code from} to {@code to} and reports nothing: it is the
     * four argument form without owners, i.e. for two storages whose machines are not known here - a caller that
     * has the machine's block entity passes it so the machine's slot roles can be respected.
     */
    public static void move(ItemApi.InventoryStorage from, ItemApi.InventoryStorage to) {
        move(from, null, to, null);
    }

    /**
     * The full form of {@link #move(ItemApi.InventoryStorage, ItemApi.InventoryStorage)}, for a caller that
     * knows which machines it is moving between - the automation of a face, which holds the machine and the
     * container next to their storages.
     * <p>
     * Oritech's {@code ItemApi.InventoryStorage} has no transaction: both sides are therefore asked first and
     * really moved afterwards. The target is asked how much it would take with a simulated insert, the source
     * with a simulated extract, and only then is exactly that amount taken out and put in. Whatever the target
     * ends up refusing (it can only refuse because something else filled it in between) is handed straight back
     * to the source, so no item can be lost even then.
     * <p>
     * The owners are what make the machine's slot roles ({@link MachineSlotRoles}) enforceable here: an item
     * is only taken out of a slot the source may give away and only put into a slot the target may take it
     * in - never out of a machine's input slot and never into one of its output slots. A {@code null} owner
     * is a container with no roles to respect: a chest, a pipe, another mod's inventory.
     * <p>
     * It delegates to the form the automation uses, i.e. one dose of up to {@link #itemsPerTick()} items
     * ({@link #move(ItemApi.InventoryStorage, BlockEntity, ItemApi.InventoryStorage, BlockEntity, int)}).
     */
    public static void move(ItemApi.InventoryStorage from, @Nullable BlockEntity fromOwner,
            ItemApi.InventoryStorage to, @Nullable BlockEntity toOwner) {
        move(from, fromOwner, to, toOwner, itemsPerTick());
    }

    /**
     * The form the <b>automation of a face</b> calls: it moves as many items as the two sides and the budget
     * allow, in one step, instead of one stack per step.
     * <p>
     * <b>Filling a slot up to its maximum is exactly what this makes possible.</b> A slot that already holds
     * some of the item has room for "its maximum minus what is in there", and a step that may only insert one
     * stack's worth stops at that difference: the slot creeps towards its maximum instead of being filled. A
     * dose takes the budget as its target and hands it to the target's slots in order, so the first slot that
     * accepts the item is topped up to its maximum and whatever is left over flows into the next one - the face
     * set to INPUT fills until the machine's input slots are full, and the face set to OUTPUT empties the output
     * slots as soon as something is in them. The same dose walks <b>every</b> source slot, so a machine whose
     * items sit in several output slots is emptied in one tick instead of one slot per tick; the rate per slot and
     * per direction is the configured one ({@code Config#transferItemsPerTick()}).
     * <p>
     * Nothing can be lost: Oritech's storage has no transaction, so the target is asked with a simulated insert
     * first and only the amount it really takes is extracted; whatever a target refuses in between is handed
     * straight back. Every source slot is served by one dose, so the rate below is a rate per slot and per
     * direction, not a rate for the whole face. A dose that moves nothing ends the loop, so a target that refuses
     * everything cannot spin.
     *
     * @param amount total number of items this call may move, i.e. the cap of one dose
     */
    public static int move(ItemApi.InventoryStorage from, @Nullable BlockEntity fromOwner,
            ItemApi.InventoryStorage to, @Nullable BlockEntity toOwner, int amount) {
        return move(from, fromOwner, to, toOwner, amount, null);
    }

    /**
     * The form the automation of a face calls <b>with the face's item filter</b>: the same move as above, but an
     * item the filter refuses is never taken out of the source in the first place.
     * <p>
     * <b>The filter gates the walk over the source, not the insert into the target.</b> One refusal point is
     * enough: an item the filter does not allow is skipped exactly like a slot the machine's roles refuse, so the
     * dry run and the insert behind it never see it either - and the item is not pulled out of the source and put
     * back, which would cost a write per item per tick for nothing.
     * <p>
     * <b>26.1.2 asks the filter about a {@code ItemResource}; this branch asks about the {@link ItemStack} the
     * slot hands out.</b> The walk below therefore reads {@code from.getStackInSlot(slot)} first and asks the
     * filter about that stack, which is the same question with the same answer - the Oritech storage has no
     * resource object on this branch to ask about.
     *
     * @param filter the face's filter for the direction this move runs in, or {@code null} while the face is not
     *               filtered - which is what a face without a 过滤 configuration answers, and moves everything
     */
    public static int move(ItemApi.InventoryStorage from, @Nullable BlockEntity fromOwner,
            ItemApi.InventoryStorage to, @Nullable BlockEntity toOwner, int amount,
            @Nullable ItemFilterData filter) {
        var budget = Math.max(1, Math.min(amount, itemsPerTick()));
        var total = 0;

        while (budget > 0) {
            // Slot roles are a hard boundary: never fall back to an unrestricted move, or an
            // INPUT face could fill a product slot and an OUTPUT face could drain ingredients.
            var moved = moveDose(from, fromOwner, to, toOwner, budget, true, filter);
            if (moved <= 0) return total;

            budget -= moved;
            total += moved;
        }

        return total;
    }

    /**
     * Moves one dose: every source slot the roles let go of, each up to {@code amount}, into the target's
     * accepting slots.
     * <p>
     * <b>Every source slot, not just the first one.</b> A machine can have several output slots, and serving only
     * one of them per call meant the second slot's items waited for the first slot to be emptied - a machine with
     * four full output slots needed four passes to push them all out, which is exactly the "one slot lags behind"
     * the automation is supposed to avoid. The dose therefore walks the source slots in order and moves what each
     * of them holds, so items in <em>any</em> output slot leave in the same tick.
     * <p>
     * The other side of the same coin is {@link #insertInto}, which spreads a dose over the target's accepting
     * slots in order: a partially filled slot of the same item is topped up to its maximum first and the rest
     * flows into the following slots, so every input slot of a machine is reachable in one dose as well. The
     * target is asked with a simulated insert of exactly the dose, which is what makes that answer the real
     * capacity of those slots.
     * <p>
     * Nothing can be lost: the simulated extract means only what the source really gives is taken, and whatever
     * a target refuses in between is handed straight back.
     *
     * @return number of items moved, or {@code 0} while nothing could be moved
     */
    private static int moveDose(ItemApi.InventoryStorage from, @Nullable BlockEntity fromOwner,
            ItemApi.InventoryStorage to, @Nullable BlockEntity toOwner, int amount, boolean useRoles,
            @Nullable ItemFilterData filter) {
        // A side that could not be resolved is nothing to move between, and both handlers are looked up per
        // tick: a machine that is broken, replaced or unloaded in between leaves a null here, which used to
        // reach the target and crash the server on the tick.
        if (from == null || to == null) return 0;
        if (!from.supportsExtraction() || !to.supportsInsertion()) return 0;

        // the machine's slot roles and the face's item filter are both decided once for this dose: asking the
        // world for them per slot is what made a pipe's neighbour walk cost a block entity lookup per slot
        var fromRoles = useRoles ? MachineSlotRoles.of(fromOwner) : null;
        var moved = 0;

        for (int slot = 0; slot < from.getSlotCount(); slot++) {
            if (fromRoles != null
                    && (slot >= fromRoles.length || !fromRoles[slot].allowsExtract())) {
                continue;
            }

            var stack = from.getStackInSlot(slot);
            if (stack.isEmpty()) continue;

            // the face's filter: an item it does not allow is skipped like a slot the roles refuse, so it is
            // never taken out of the source at all
            if (filter != null && !filter.allows(stack)) continue;

            // dry run: how much of the dose would the target take, and how much can this slot give?
            var offered = stack.copyWithCount(Math.min(stack.getCount(), amount));
            var wanted = acceptedBy(to, toOwner, offered, useRoles);
            if (wanted <= 0) continue;

            var takeable = from.extractFromSlot(offered.copyWithCount(wanted), slot, true);
            if (takeable <= 0) continue;

            var extracted = from.extractFromSlot(offered.copyWithCount(takeable), slot, false);
            if (extracted <= 0) continue;

            var inserted = insertInto(to, toOwner, offered.copyWithCount(extracted), false, useRoles);
            if (inserted < extracted) {
                // the target changed its mind in between: give the refused items back to where they came from
                from.insert(offered.copyWithCount(extracted - inserted), false);
            }

            moved += inserted;
        }

        return moved;
    }

    /**
     * How much of {@code offered} the target would take right now, counting only the slots a machine target
     * may take it in. It is the same simulated insert {@link #move} has always made, just with the machine's
     * slot roles respected; a target that is not a machine - a chest, a pipe, another mod's inventory - has
     * no roles and is asked exactly as before.
     */
    private static int acceptedBy(ItemApi.InventoryStorage to, @Nullable BlockEntity toOwner, ItemStack offered,
            boolean useRoles) {
        return insertInto(to, toOwner, offered, true, useRoles);
    }

    /**
     * Inserts into the target's accepting slots, in slot order, up to the offered amount in total: a slot that
     * already holds part of the item is filled to its maximum first, and the rest goes to the following ones.
     * <p>
     * The slots Oritech reserved for a machine's outputs are skipped while the target is a machine whose roles
     * are known; the candidate slots are tried one at a time because a role is a property of a slot while
     * Oritech's storage only offers the whole-inventory insert as an alternative.
     */
    private static int insertInto(ItemApi.InventoryStorage to, @Nullable BlockEntity toOwner, ItemStack offered,
            boolean simulate) {
        return insertInto(to, toOwner, offered, simulate, true);
    }

    /**
     * The same insert with the machine's slot roles switchable: the roles are read once here and then read
     * straight out of the array, because asking {@link MachineSlotRoles} again per slot would resolve the whole
     * machine again for every slot of every dose.
     */
    private static int insertInto(ItemApi.InventoryStorage to, @Nullable BlockEntity toOwner, ItemStack offered,
            boolean simulate, boolean useRoles) {
        if (to == null) return 0;

        var roles = !useRoles || toOwner == null ? null : MachineSlotRoles.of(toOwner);
        if (roles == null) return to.insert(offered, simulate);

        var inserted = 0;
        for (var slot = 0; slot < to.getSlotCount() && inserted < offered.getCount(); slot++) {
            if (slot >= roles.length || !roles[slot].allowsInsert()) continue;
            inserted += to.insertToSlot(offered.copyWithCount(offered.getCount() - inserted), slot, simulate);
        }
        return inserted;
    }

    /** The mode this face transfers with, or {@link TransferMode#NONE} while it transfers nothing. */
    private TransferMode transferMode() {
        if (!(owner instanceof ExtensionAddonBlockEntity addon)) return TransferMode.NONE;
        if (!addon.canTransferItems()) return TransferMode.NONE;
        return addon.transferModes().modeOf(face);
    }

    /** Slot this face proxies, or {@code null} while the proxy feature does not configure it. */
    @Nullable
    private Integer proxySlot() {
        if (!(owner instanceof ExtensionAddonBlockEntity addon)) return null;
        if (!addon.canProxyItems()) return null;
        return addon.proxyFaces().slotOf(face);
    }

    /**
     * True while this face offers the machine's inventory at all: one of the two features configures it.
     * That the machine can be resolved as well is what the parent's own {@code canUseBackend} check adds, so
     * every call below still answers "nothing" while the machine is gone.
     */
    private static boolean offers(BlockEntity owner, Direction face) {
        if (!(owner instanceof ExtensionAddonBlockEntity addon)) return false;
        if (addon.transferModes().isConfigured(face) && addon.canTransferItems()) return true;
        if (addon.proxyFaces().isConfigured(face) && addon.canProxyItems()) return true;
        return false;
    }

    /** True while this face moves whole inventories with a mode instead of proxying a single slot. */
    private boolean transfers() {
        return transferMode() != TransferMode.NONE;
    }

    /**
     * Slot count of the machine inventory. It is the machine's own slot count in both behaviours - like
     * Oritech's inventory proxy addon - so a pipe sees a normal inventory; in the proxy behaviour only the
     * bound slot then accepts or offers items.
     */
    @Override
    public int getSlotCount() {
        return offers(owner, face) ? super.getSlotCount() : 0;
    }

    /** Index of the slot the proxy behaviour works on, or {@code -1} while the face transfers whole stacks. */
    private int proxyIndex() {
        if (transfers()) return -1;
        var configured = proxySlot();
        return configured == null ? -1 : configured;
    }

    /**
     * The block entity the machine's slot roles are read from, or {@code null} while it cannot be resolved.
     * <p>
     * The roles belong to the machine, and {@code MachineSlotRoles} derives them from the <b>machine's</b> own
     * block entity - so handing it the addon the face belongs to answers "no roles", and "no roles" means every
     * slot is allowed. That is why a face configured as OUTPUT still took items from a pipe: the gate that was
     * supposed to refuse them never had anything to refuse with.
     */
    @Nullable
    private BlockEntity machineEntity() {
        var machinePos = machinePos(owner);
        if (machinePos == null || owner.getLevel() == null) return null;
        var level = owner.getLevel();
        return level.isLoaded(machinePos) ? level.getBlockEntity(machinePos) : null;
    }

    /** True while the given slot may be read or written through this face. */
    private boolean covers(int index) {
        if (!offers(owner, face)) return false;
        var proxy = proxyIndex();
        return proxy < 0 || index == proxy;
    }

    /** True while items may be put into the machine through this face. */
    private boolean allowsInsert() {
        var mode = transferMode();
        // no transfer mode means the proxy behaviour, which is bidirectional on its one slot
        return mode == TransferMode.NONE || mode.allowsInsert();
    }

    /** True while items may be taken out of the machine through this face. */
    private boolean allowsExtract() {
        var mode = transferMode();
        return mode == TransferMode.NONE || mode.allowsExtract();
    }

    /**
     * True while a pipe may push into this face at all. An output-only face answers {@code false}, which is
     * what tells a pipe not to try, and the parent already answers {@code false} while the machine is gone.
     */
    @Override
    public boolean supportsInsertion() {
        return allowsInsert() && super.supportsInsertion();
    }

    /** True while a pipe may pull out of this face at all; see {@link #supportsInsertion()}. */
    @Override
    public boolean supportsExtraction() {
        return allowsExtract() && super.supportsExtraction();
    }

    /**
     * The stack of one machine slot, or nothing while this face does not cover it: a proxy face covers only
     * its bound slot, a transfer face the whole inventory.
     */
    @Override
    public ItemStack getStackInSlot(int index) {
        return covers(index) ? super.getStackInSlot(index) : ItemStack.EMPTY;
    }

    /** Slot limit of one machine slot, or {@code 0} while this face does not cover it; see {@link #covers}. */
    @Override
    public int getSlotLimit(int index) {
        return covers(index) ? super.getSlotLimit(index) : 0;
    }

    /**
     * Index-free insert of a pipe or a hopper. The mode gates it (an OUTPUT face takes nothing) and the
     * slots are walked here, because the machine's slot roles ({@link MachineSlotRoles}) decide which ones
     * may be filled at all - an INPUT face fills the machine's input slots and never a slot Oritech reserved
     * for its results. Walking the slots keeps the indexed overload the single place both gates live in.
     */
    @Override
    public int insert(ItemStack inserted, boolean simulate) {
        if (!allowsInsert()) return 0;

        var proxy = proxyIndex();
        if (proxy >= 0) return insertToSlot(inserted, proxy, simulate);

        var supported = machineStorage(owner);
        if (supported == null) return 0;

        var insertedTo = 0;
        for (var index = 0; index < supported.getSlotCount() && insertedTo < inserted.getCount(); index++) {
            insertedTo += insertToSlot(inserted.copyWithCount(inserted.getCount() - insertedTo), index, simulate);
        }
        return insertedTo;
    }

    /**
     * Index-free extract, gated like {@link #insert(ItemStack, boolean)}: an OUTPUT face offers the
     * machine's own output slots and never its ingredients.
     */
    @Override
    public int extract(ItemStack extracted, boolean simulate) {
        if (!allowsExtract()) return 0;

        var proxy = proxyIndex();
        if (proxy >= 0) return extractFromSlot(extracted, proxy, simulate);

        var supported = machineStorage(owner);
        if (supported == null) return 0;

        var extractedFrom = 0;
        for (var index = 0; index < supported.getSlotCount() && extractedFrom < extracted.getCount(); index++) {
            extractedFrom += extractFromSlot(extracted.copyWithCount(extracted.getCount() - extractedFrom), index, simulate);
        }
        return extractedFrom;
    }

    /**
     * Indexed insert of a pipe or a hopper. Two gates run here: the face's mode (an OUTPUT face takes
     * nothing) and the machine's slot roles ({@link MachineSlotRoles}) - an INPUT face fills the machine's
     * input slots and never a slot Oritech reserved for its results. The item proxy behaviour, which has no
     * mode, is only gated by the role of its one bound slot, which is what keeps a face bound to an output
     * slot from pushing items into it.
     * <p>
     * The face's item filter for the direction is a third gate ({@link #allows}), so a pipe cannot push an item
     * through a face whose filter refuses it. The index free {@link #insert(ItemStack, boolean)} walks the slots
     * through here, which is what makes it obey the filter as well.
     */
    /**
     * The face's item filter for one direction of the movement, or {@code null} while this face is not filtered
     * in that direction - which is what every face without a 过滤 configuration answers.
     */
    @Nullable
    private ItemFilterData filter(TransferMode flow) {
        if (!(owner instanceof ExtensionAddonBlockEntity addon)) return null;
        return addon.faceFilter(face, flow);
    }

    /** True while the face's filter for that direction lets the given item through. */
    private boolean allows(TransferMode flow, ItemStack stack) {
        var filter = filter(flow);
        return filter == null || filter.allows(stack);
    }

    @Override
    public int insertToSlot(ItemStack inserted, int index, boolean simulate) {
        if (!allowsInsert() || !covers(index)) return 0;
        if (!allows(TransferMode.INPUT, inserted)) return 0;
        if (!MachineSlotRoles.allowsInsertAt(machineEntity(), index)) return 0;
        return super.insertToSlot(inserted, index, simulate);
    }

    /** Indexed extract, gated like {@link #insertToSlot(ItemStack, int, boolean)}. */
    @Override
    public int extractFromSlot(ItemStack extracted, int index, boolean simulate) {
        if (!allowsExtract() || !covers(index)) return 0;
        if (!allows(TransferMode.OUTPUT, extracted)) return 0;
        if (!MachineSlotRoles.allowsExtractAt(machineEntity(), index)) return 0;
        return super.extractFromSlot(extracted, index, simulate);
    }

    /**
     * A pipe that pulled an item out or pushed one in asks us to persist the change. The backing storage
     * belongs to the machine, whose own handler already marks itself dirty, so only our block entity has
     * to be told that the face was used (it holds no items itself, but this is where a future state would
     * be flushed).
     */
    @Override
    public void update() {
        if (owner instanceof ExtensionAddonBlockEntity addon) addon.onProxyUsed();
    }
}
