package io.github.xiao232ming.oritechaddonsone.block.entity;

import java.util.function.IntSupplier;
import java.util.function.Supplier;

import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import org.jetbrains.annotations.Nullable;

import rearth.oritech.api.transfer.fluid.DelegatingFluidStorage;

/**
 * The single tank a placed fluid proxy addon offers to the outside world: the machine's tanks with every
 * tank but the selected one refusing to be filled or emptied.
 * <p>
 * This mirrors Oritech's inventory proxy addon, whose storage is a delegating inventory that answers with
 * the whole machine inventory but only lets the selected slot accept or give items. Fluids behave the same
 * way: {@link #size()} and the read methods answer for every tank (a pipe can see what the machine holds),
 * while {@link #insert(int, FluidResource, int, TransactionContext)} and the extract methods only work on
 * the selected tank.
 * <p>
 * <b>One object, forever.</b> NeoForge caches the handler a block answers with, so this storage is created
 * once per block entity and never replaced. Everything that can change - the machine, its tanks, the
 * selected tank - is resolved fresh on every call through the two suppliers.
 */
public final class TankProxyStorage extends DelegatingFluidStorage {

    /** Tank index this storage proxies; resolved on every call so a changed selection takes effect at once. */
    private final IntSupplier tank;

    public TankProxyStorage(Supplier<ResourceHandler<FluidResource>> target, IntSupplier tank) {
        super(target, () -> valid(target, tank));
        this.tank = tank;
    }

    /** True while the machine can be resolved and the selected tank exists in it. */
    private static boolean valid(Supplier<ResourceHandler<FluidResource>> target, IntSupplier tank) {
        var storage = target.get();
        if (storage == null) return false;

        var index = tank.getAsInt();
        return index >= 0 && index < storage.size();
    }

    /**
     * Index-free insert of a pipe. It is answered by the indexed overload so a caller that only knows the
     * handler still cannot fill a tank other than the selected one.
     */
    @Override
    public int insert(FluidResource resource, int amount, TransactionContext transaction) {
        var index = tank.getAsInt();
        return index < 0 ? 0 : insert(index, resource, amount, transaction);
    }

    @Override
    public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
        if (index != tank.getAsInt()) return 0;
        return super.insert(index, resource, amount, transaction);
    }

    /** Index-free extract, answered by the indexed overload for the same reason as {@link #insert}. */
    @Override
    public int extract(FluidResource resource, int amount, TransactionContext transaction) {
        var index = tank.getAsInt();
        return index < 0 ? 0 : extract(index, resource, amount, transaction);
    }

    @Override
    public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
        if (index != tank.getAsInt()) return 0;
        return super.extract(index, resource, amount, transaction);
    }

    /** Selected tank index, or {@code -1} while none is selected. */
    public int selectedTank() {
        return tank.getAsInt();
    }

    /** True while the machine behind this storage currently has a tank at the given index. */
    public boolean hasTank(int index) {
        var storage = backingStorage.get();
        return storage != null && index >= 0 && index < storage.size();
    }

    /** The backing machine storage, or {@code null} while the machine cannot be resolved. */
    @Nullable
    public ResourceHandler<FluidResource> backing() {
        return backingStorage.get();
    }
}
