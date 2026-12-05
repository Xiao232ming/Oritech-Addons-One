package io.github.xiao232ming.oritechaddonsone.block.entity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.DelegatingResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import org.jetbrains.annotations.Nullable;

import rearth.oritech.api.transfer.fluid.FluidProvider;
import rearth.oritech.block.entity.processing.RefineryBlockEntity;
import rearth.oritech.api.transfer.item.DelegatingInventoryStorage;
import rearth.oritech.api.transfer.item.ItemProvider;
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
 * <b>One object per face, forever.</b> NeoForge caches the handler a face answers with, so this class must
 * never be replaced by a different instance; everything that can change - the mode, the binding, the machine
 * - is therefore resolved fresh inside each call instead of being cached in a field.
 * <p>
 * <b>Fail safe:</b> the machine inventory is resolved on every call too, so a machine that was broken,
 * unloaded, replaced or never present simply yields {@code null} - this handler then reports zero slots and
 * accepts/offers nothing instead of crashing.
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
     * The inventory handler of the machine this block works on, or {@code null} while there is none.
     * <p>
     * This is the same call Oritech's own inventory proxy addon makes ({@code getInventoryForAddon()} first,
     * then {@code getItemLookup(null)} on the machine), i.e. exactly what an Oritech item pipe sees - and it
     * follows the block's own idea of "the machine I work on", so a wireless dock transfers to the machine it
     * is linked to and a wired addon to the machine that claimed it.
     */
    @Nullable
    public static ResourceHandler<ItemResource> machineStorage(BlockEntity owner) {
        if (!(owner instanceof ExtensionAddonBlockEntity addon)) return null;
        return machineStorageAt(addon.getLevel(), addon.connectedMachinePos());
    }

    /**
     * The inventory handler of the block at {@code machinePos} - the machine an addon works on - or
     * {@code null} while there is none (no position, unloaded chunk, block entity gone, a block without an
     * inventory).
     * <p>
     * It exists next to {@link #machineStorage(BlockEntity)} because the machine of a placed transfer addon
     * is not the machine of the block that holds the plugin: the plugin is asked for the extender's
     * controller position instead of its own, and this is where that position is turned into a handler.
     */
    @Nullable
    public static ResourceHandler<ItemResource> machineStorageAt(@Nullable Level level, @Nullable BlockPos machinePos) {
        if (level == null || machinePos == null || !level.isLoaded(machinePos)) return null;

        var machine = level.getBlockEntity(machinePos);
        if (machine == null) return null;

        // the machine's own addon inventory is what Oritech's proxy uses first; the machine's item lookup is
        // the fallback for the few machines that do not offer one
        if (machine instanceof MachineAddonController controller) return controller.getInventoryForAddon();
        return machine instanceof ItemProvider provider ? provider.getItemLookup(null) : null;
    }

    /**
     * The fluid handler of the machine an addon works on, or {@code null} while it has none - the fluid
     * counterpart of {@link #machineStorage(BlockEntity)}.
     */
    @Nullable
    public static ResourceHandler<FluidResource> machineFluidStorage(BlockEntity owner) {
        if (!(owner instanceof ExtensionAddonBlockEntity addon)) return null;
        return machineFluidStorageAt(addon.getLevel(), addon.connectedMachinePos());
    }

    /**
     * The fluid handler of the block at {@code machinePos}, or {@code null} while there is none: a machine's
     * registered block capability is asked first, then Oritech's {@link FluidProvider} for machines that do
     * not register one.
     */
    @Nullable
    public static ResourceHandler<FluidResource> machineFluidStorageAt(@Nullable Level level, @Nullable BlockPos machinePos) {
        if (level == null || machinePos == null || !level.isLoaded(machinePos)) return null;

        var machine = level.getBlockEntity(machinePos);
        if (machine == null) return null;

        var state = level.getBlockState(machinePos);
        var side = level.getCapability(Capabilities.Fluid.BLOCK, machinePos, state, machine, null);
        if (side != null) return side;

        return machine instanceof FluidProvider provider ? provider.getFluidLookup(null) : null;
    }

    /**
     * The tanks the Fluid Proxy feature offers, as one index space, or {@code null} while there is none.
     * <p>
     * It is the machine's own list of GUI tanks whenever the machine answers more than one
     * ({@link ScreenProvider#getInteractableFluidStorages()}): a machine can hold tanks that are storages of
     * their own next to the slots of its main one - the refinery's two upgraded chambers are the example -
     * and that list is also the order its screen draws its tank gauges in.
     * <p>
     * For every other machine the answer is the machine's <b>internal</b> storage, one tank per slot, which
     * is what the proxy has always offered: like Oritech's inventory proxy addon it works on the machine's
     * own storage, so an input tank can be emptied and an output tank can be filled. Oritech machines answer
     * their external view with a {@link DelegatingResourceHandler} around the internal
     * {@code FluidStacksResourceHandler} (see {@code InOutFluidStorage#getExternalAccess()}); the delegation
     * is unwrapped here. A handler that is not such a delegation - for example a slot range view - is used as
     * it is, which is the best answer available and still a working fluid handler.
     */
    @Nullable
    public static ResourceHandler<FluidResource> machineProxyFluidStorage(BlockEntity owner) {
        if (!(owner instanceof ExtensionAddonBlockEntity addon)) return null;
        return proxyFluidStorageAt(addon.getLevel(), addon.connectedMachinePos());
    }

    /** The proxy tanks of the block at {@code machinePos}; see {@link #machineProxyFluidStorage(BlockEntity)}. */
    @Nullable
    public static ResourceHandler<FluidResource> proxyFluidStorageAt(@Nullable Level level, @Nullable BlockPos machinePos) {
        if (level == null || machinePos == null || !level.isLoaded(machinePos)) return null;

        var listed = listedTanks(level.getBlockEntity(machinePos));
        if (listed.size() > 1) return new MachineTankHandler(listed);

        return internalFluidStorageAt(level, machinePos);
    }

    /**
     * The tanks a machine lists for its GUI, in its own order, without the entry that stands for the whole
     * machine: a machine that also answers its complete fluid handler in that list (the steam generators do)
     * would otherwise offer every tank twice once the list is flattened by {@link MachineTankHandler}.
     */
    private static List<ResourceHandler<FluidResource>> listedTanks(@Nullable BlockEntity machine) {
        if (!(machine instanceof ScreenProvider provider)) return List.of();

        var whole = machine instanceof FluidProvider fluid ? fluid.getFluidLookup(null) : null;
        var listed = provider.getInteractableFluidStorages();
        var tanks = new ArrayList<ResourceHandler<FluidResource>>(listed.size());
        for (var tank : listed) {
            if (tank == null || tank == whole) continue;
            tanks.add(tank);
        }

        // The refinery lists its two chamber tanks whether or not the chambers are built; only the
        // installed ones are tanks of the machine (see RefineryBlockEntity#getModuleCount), so removing a
        // chamber must remove it from the page instead of leaving a tank that cannot be used.
        if (machine instanceof RefineryBlockEntity refinery) {
            var installed = Math.min(tanks.size(), REFINERY_OWN_TANKS + refinery.getModuleCount());
            return new ArrayList<>(tanks.subList(0, installed));
        }

        return tanks;
    }

    /**
     * The internal fluid handler of the block at {@code machinePos}, or {@code null} while there is none.
     * See {@link #machineProxyFluidStorage(BlockEntity)} for why the external view is unwrapped.
     */
    @Nullable
    public static ResourceHandler<FluidResource> internalFluidStorageAt(@Nullable Level level, @Nullable BlockPos machinePos) {
        var storage = machineFluidStorageAt(level, machinePos);
        return unwrapFluidStorage(storage);
    }

    /**
     * Unwraps NeoForge delegations until the real handler is reached. The unwrapping does not look at index
     * conversions of the delegation: the result is the underlying storage in its own index space, which is
     * exactly what the proxy needs (all of its tanks).
     */
    @Nullable
    @SuppressWarnings("unchecked")
    private static ResourceHandler<FluidResource> unwrapFluidStorage(@Nullable ResourceHandler<FluidResource> storage) {
        var current = storage;
        while (current instanceof DelegatingResourceHandler<?> delegate) {
            current = (ResourceHandler<FluidResource>) delegate.getDelegate();
        }
        return current;
    }

    /**
     * The fluid handler of the block outside one face of the block at {@code pos} - the tank automation moves
     * fluids with - or {@code null} while there is none. The side is asked for as the neighbour's own face
     * pointing back at that block, then without a side, exactly like {@link #storageAt}.
     */
    @Nullable
    public static ResourceHandler<FluidResource> fluidStorageAt(@Nullable Level level, BlockPos pos, Direction face) {
        if (level == null) return null;

        var neighbourPos = pos.relative(face);
        if (!level.isLoaded(neighbourPos)) return null;

        var state = level.getBlockState(neighbourPos);
        var blockEntity = level.getBlockEntity(neighbourPos);

        var side = level.getCapability(Capabilities.Fluid.BLOCK, neighbourPos, state, blockEntity, face.getOpposite());
        if (side != null) return side;

        return level.getCapability(Capabilities.Fluid.BLOCK, neighbourPos, state, blockEntity, null);
    }

    /**
     * Moves up to {@code amount} mB of fluid from {@code from} to {@code to} and reports how much was moved.
     * No filters and no slot roles: a face moves whatever fluid its two handlers hold, in the direction its
     * mode allows.
     */
    public static int moveFluid(@Nullable ResourceHandler<FluidResource> from,
            @Nullable ResourceHandler<FluidResource> to, int amount) {
        if (from == null || to == null) return 0;

        var budget = Math.max(1, Math.min(amount, fluidsPerTick()));
        var moved = 0;

        for (var slot = 0; slot < from.size() && budget > 0; slot++) {
            var resource = from.getResource(slot);
            if (resource.isEmpty()) continue;

            var accepted = 0;
            try (var probe = Transaction.openRoot()) {
                accepted = to.insert(resource, budget, probe);
            }
            if (accepted <= 0) continue;

            var inserted = 0;
            try (var transaction = Transaction.openRoot()) {
                var extracted = from.extract(slot, resource, accepted, transaction);
                if (extracted > 0) {
                    inserted = to.insert(resource, extracted, transaction);
                    if (inserted == extracted) {
                        transaction.commit();
                    } else {
                        // the transaction is rolled back, so nothing moved
                        inserted = 0;
                    }
                }
            }

            moved += inserted;
            budget -= inserted;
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
            @Nullable ResourceHandler<ItemResource> machine, @Nullable BlockEntity machineEntity,
            @Nullable ResourceHandler<FluidResource> machineFluid, TransferMode mode,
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
     * is what a pipe would ask with.
     */
    @Nullable
    public static ResourceHandler<ItemResource> storageAt(@Nullable Level level, BlockPos pos, Direction face) {
        if (level == null) return null;

        var neighbourPos = pos.relative(face);
        if (!level.isLoaded(neighbourPos)) return null;

        var state = level.getBlockState(neighbourPos);
        var blockEntity = level.getBlockEntity(neighbourPos);

        // The side that points back at us is asked first, exactly as a pipe would - and only first, because not
        // every block offers its inventory per side: a block that registers its handler without sides answers
        // null to a directional query, and refusing that block would mean the automation finds no container
        // although there is one right behind the face.
        var side = level.getCapability(Capabilities.Item.BLOCK, neighbourPos, state, blockEntity, face.getOpposite());
        if (side != null) return side;

        return level.getCapability(Capabilities.Item.BLOCK, neighbourPos, state, blockEntity, null);
    }

    /**
     * Moves up to {@link #itemsPerTick()} items from {@code from} to {@code to} and reports nothing: it is the
     * four argument form without owners, i.e. for two handlers whose machines are not known here - a caller that
     * has the machine's block entity passes it so the machine's slot roles can be respected.
     */
    public static void move(ResourceHandler<ItemResource> from, ResourceHandler<ItemResource> to) {
        move(from, null, to, null);
    }

    /**
     * The full form of {@link #move(ResourceHandler, ResourceHandler)}, for a caller that knows which
     * machines it is moving between - the automation of a face, which holds the machine and the container
     * next to their handlers.
     * <p>
     * Both halves run in a transaction, so nothing can be lost: the target is first asked how much it would
     * take (that transaction is closed without committing, i.e. rolled back), and only then is exactly that
     * amount extracted and re-inserted. The step is committed only while the two amounts match; if the
     * inventory changed in between (another pipe, a target that filled up) the whole step rolls back instead
     * of dropping items on the floor.
     * <p>
     * The owners are what make the machine's slot roles ({@link MachineSlotRoles}) enforceable here: an item
     * is only taken out of a slot the source may give away and only put into a slot the target may take it
     * in - never out of a machine's input slot and never into one of its output slots. A {@code null} owner
     * is a container with no roles to respect: a chest, a pipe, another mod's inventory.
     * <p>
     * It delegates to the form the automation uses, i.e. one dose of up to {@link #itemsPerTick()} items
     * ({@link #move(ResourceHandler, BlockEntity, ResourceHandler, BlockEntity, int)}).
     */
    public static void move(ResourceHandler<ItemResource> from, @Nullable BlockEntity fromOwner,
            ResourceHandler<ItemResource> to, @Nullable BlockEntity toOwner) {
        move(from, fromOwner, to, toOwner, itemsPerTick());
    }

    /**
     * The form the <b>automation of a face</b> calls: it moves as many items as the two sides and the budget
     * allow, in <b>one</b> transaction, instead of one stack per step.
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
     * A dose is still all-or-nothing per slot: the target is asked how much it would take (a dry run that is
     * rolled back), and only while the source can really give exactly that amount is it committed - so nothing
     * is ever duplicated or dropped, and the machine's slot roles ({@link MachineSlotRoles}) decide which slots
     * count as a destination. Every source slot is served by one dose, so the rate below is a rate per slot and
     * per direction, not a rate for the whole face. A dose that moves nothing ends the loop, so a target that
     * refuses everything cannot spin.
     *
     * @param amount total number of items this call may move, i.e. the cap of one dose
     */
    public static int move(ResourceHandler<ItemResource> from, @Nullable BlockEntity fromOwner,
            ResourceHandler<ItemResource> to, @Nullable BlockEntity toOwner, int amount) {
        return move(from, fromOwner, to, toOwner, amount, null);
    }

    /**
     * The form the automation of a face calls <b>with the face's item filter</b>: the same move as above, but an
     * item the filter refuses is never taken out of the source in the first place.
     * <p>
     * <b>The filter gates the walk over the source, not the insert into the target.</b> One refusal point is
     * enough: a resource the filter does not allow is skipped exactly like a slot the machine's roles refuse, so
     * the dry run and the insert behind it never see it either - and the item is not pulled out of the source and
     * put back, which would cost a transaction per item per tick for nothing.
     *
     * @param filter the face's filter for the direction this move runs in, or {@code null} while the face is not
     *               filtered - which is what a face without a 过滤 configuration answers, and moves everything
     */
    public static int move(ResourceHandler<ItemResource> from, @Nullable BlockEntity fromOwner,
            ResourceHandler<ItemResource> to, @Nullable BlockEntity toOwner, int amount,
            @Nullable ItemFilterData filter) {
        var budget = Math.max(1, Math.min(amount, itemsPerTick()));
        var total = 0;

        while (budget > 0) {
            var moved = moveDose(from, fromOwner, to, toOwner, budget, true, filter);
            if (moved <= 0) {
                // Slot roles are a hard boundary: do not fall back to an unrestricted move.
                return total;
            }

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
     * flows into the following slots, so every input slot of a machine is reachable in one dose as well.
     * <p>
     * Each source slot is its own transaction, and a slot whose dose cannot travel - the target does not want
     * that item, or cannot give it - is skipped instead of ending the dose, so one blocked slot does not hold up
     * the slots behind it.
     *
     * @return number of items moved, or {@code 0} while nothing could be moved
     */
    private static int moveDose(ResourceHandler<ItemResource> from, @Nullable BlockEntity fromOwner,
            ResourceHandler<ItemResource> to, @Nullable BlockEntity toOwner, int amount, boolean useRoles,
            @Nullable ItemFilterData filter) {
        // A side that could not be resolved is nothing to move between, and both handlers are looked up per
        // tick: a machine that is broken, replaced or unloaded in between leaves a null here, which used to
        // reach the target and crash the server on the tick (see insertInto).
        if (from == null || to == null) return 0;

        // the machine's slot roles and the face's item filter are both decided once for this dose: asking the
        // world for them per slot is what made a pipe's neighbour walk cost a block entity lookup per slot
        var fromRoles = useRoles ? MachineSlotRoles.of(fromOwner) : null;
        var moved = 0;

        for (var slot = 0; slot < from.size(); slot++) {
            if (fromRoles != null && (slot < 0 || slot >= fromRoles.length
                    || !fromRoles[slot].allowsExtract())) {
                continue;
            }

            var resource = from.getResource(slot);
            if (resource.isEmpty()) continue;
            // the face's filter: an item it does not allow is skipped like a slot the roles refuse, so it is
            // never taken out of the source at all
            if (filter != null && !filter.allows(resource)) continue;

            var wanted = amountAccepted(to, toOwner, resource, amount, useRoles);
            if (wanted <= 0) continue;

            // the amount that really travelled; the transaction is not committed unless extract and insert
            // agree, and a slot whose dose does not travel leaves the loop to try the next one
            var inserted = 0;

            try (var transaction = Transaction.openRoot()) {
                var extracted = from.extract(slot, resource, wanted, transaction);
                if (extracted > 0) {
                    inserted = insertInto(to, toOwner, resource, extracted, transaction, useRoles);
                    if (inserted == extracted) transaction.commit();
                }
            }

            moved += inserted;
        }

        return moved;
    }

    /**
     * How much of {@code resource} the target would take right now, counting only the slots a machine target
     * may take it in. The probe runs in a transaction of its own, so the target is left untouched - the same
     * dry run {@link #move} has always made, just with the machine's slot roles respected.
     */
    private static int amountAccepted(ResourceHandler<ItemResource> to, @Nullable BlockEntity toOwner,
            ItemResource resource, int amount, boolean useRoles) {
        try (var probe = Transaction.openRoot()) {
            return insertInto(to, toOwner, resource, amount, probe, useRoles);
        }
    }

    /**
     * Inserts into the target's accepting slots, in slot order, up to {@code amount} in total: a slot that
     * already holds part of the item is filled to its maximum first, and the rest goes to the following ones.
     * <p>
     * The slots Oritech reserved for a machine's outputs are skipped while the target is a machine whose roles
     * are known; a target that is not a machine - a chest, a pipe, another mod's inventory - has no roles and is
     * asked exactly as before.
     */
    private static int insertInto(ResourceHandler<ItemResource> to, @Nullable BlockEntity toOwner,
            ItemResource resource, int amount, TransactionContext transaction, boolean useRoles) {
        if (to == null) return 0;

        var roles = !useRoles || toOwner == null ? null : MachineSlotRoles.of(toOwner);
        if (roles == null) return to.insert(resource, amount, transaction);

        var inserted = 0;
        for (var slot = 0; slot < roles.length && inserted < amount; slot++) {
            // the roles are already in hand, so they are read straight out of the array: asking
            // MachineSlotRoles again per slot would resolve the whole machine again for every slot of every dose
            if (!roles[slot].allowsInsert()) continue;

            var remaining = amount - inserted;
            // the receiving slot's own view of "how much of this item fits here" is what tops a partial stack up
            // to its maximum instead of stopping at what one stack of it would add
            var capacity = (int) Math.min(remaining, to.getCapacityAsLong(slot, resource));
            if (capacity <= 0) continue;

            inserted += to.insert(slot, resource, capacity, transaction);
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
     * True while this face offers the machine's inventory at all: one of the two features configures it and
     * the machine can be resolved.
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
    public int size() {
        return offers(owner, face) && machineStorage(owner) != null ? super.size() : 0;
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
        if (!offers(owner, face) || machineStorage(owner) == null) return false;
        var proxy = proxyIndex();
        return proxy < 0 || index == proxy;
    }

    @Override
    public ItemResource getResource(int index) {
        return covers(index) ? super.getResource(index) : ItemResource.EMPTY;
    }

    @Override
    public long getAmountAsLong(int index) {
        return covers(index) ? super.getAmountAsLong(index) : 0L;
    }

    @Override
    public long getCapacityAsLong(int index, ItemResource resource) {
        return covers(index) ? super.getCapacityAsLong(index, resource) : 0L;
    }

    @Override
    public boolean isValid(int index, ItemResource resource) {
        return covers(index) && super.isValid(index, resource);
    }

    /**
     * Indexed insert of a pipe or a hopper. Two gates run here: the face's mode (an OUTPUT face takes
     * nothing) and the machine's slot roles ({@link MachineSlotRoles}) - an INPUT face fills the machine's
     * input slots and never a slot Oritech reserved for its results. The item proxy behaviour, which has no
     * mode, is only gated by the role of its one bound slot, which is what keeps a face bound to an output
     * slot from pushing items into it.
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
    private boolean allows(TransferMode flow, ItemResource resource) {
        var filter = filter(flow);
        return filter == null || filter.allows(resource);
    }

    @Override
    public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
        if (!allowsInsert() || !covers(index)) return 0;
        if (!allows(TransferMode.INPUT, resource)) return 0;
        if (!MachineSlotRoles.allowsInsertAt(machineEntity(), index)) return 0;
        return super.insert(index, resource, amount, transaction);
    }

    /**
     * Index-free insert of a pipe or a hopper. It is answered by the indexed overload so the role gate
     * applies to both - a caller that only knows the handler must not be able to fill an output slot - and
     * it walks the slots itself, because the machine's roles decide which ones may be filled at all.
     */
    @Override
    public int insert(ItemResource resource, int amount, TransactionContext transaction) {
        if (!allowsInsert()) return 0;

        var proxy = proxyIndex();
        if (proxy >= 0) return insert(proxy, resource, amount, transaction);

        var supported = machineStorage(owner);
        if (supported == null) return 0;

        var inserted = 0;
        for (var index = 0; index < supported.size() && inserted < amount; index++) {
            inserted += insert(index, resource, amount - inserted, transaction);
        }
        return inserted;
    }

    /** Indexed extract; gated by the mode and the machine's slot roles - see {@link #insert(int, ItemResource, int, TransactionContext)}. */
    @Override
    public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
        if (!allowsExtract() || !covers(index)) return 0;
        if (!allows(TransferMode.OUTPUT, resource)) return 0;
        if (!MachineSlotRoles.allowsExtractAt(machineEntity(), index)) return 0;
        return super.extract(index, resource, amount, transaction);
    }

    /**
     * Index-free extract, answered by the indexed overload. It starts at the first slot the machine's roles
     * let go of, so an OUTPUT face really offers the machine's products and never its ingredients.
     */
    @Override
    public int extract(ItemResource resource, int amount, TransactionContext transaction) {
        if (!allowsExtract()) return 0;

        var proxy = proxyIndex();
        if (proxy >= 0) return extract(proxy, resource, amount, transaction);

        var supported = machineStorage(owner);
        if (supported == null) return 0;

        var extracted = 0;
        for (var index = 0; index < supported.size() && extracted < amount; index++) {
            extracted += extract(index, resource, amount - extracted, transaction);
        }
        return extracted;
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
}
