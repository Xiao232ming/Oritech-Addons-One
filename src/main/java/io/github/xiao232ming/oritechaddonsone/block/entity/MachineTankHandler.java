package io.github.xiao232ming.oritechaddonsone.block.entity;

import java.util.ArrayList;
import java.util.List;

import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/**
 * A machine's tanks as one index space, one entry per tank slot, for the Fluid Proxy feature.
 * <p>
 * A machine can answer its tanks as <b>separate storages</b> instead of slots of one storage - the refinery
 * is the one that makes this necessary: its input and output are two slots of the machine's own tank, but
 * the two chambers a player upgrades it with are storages of their own (see
 * {@code RefineryBlockEntity#nodeA}/{@code nodeB}), and only the machine's screen handler knows the list of
 * all four. A {@link ResourceHandler} is addressed by a single index, so the proxy needs this adapter to put
 * those storages next to each other: index {@code i} is the {@code i}-th slot of the {@code i}-th storage,
 * in the order the machine lists them - which is also the order its GUI draws its tank gauges in.
 * <p>
 * Every read and write is forwarded to the underlying storage and slot, with no caching: the list is built
 * per query by {@link MachineFaceStorage} and the storages themselves are the machine's live ones.
 */
public final class MachineTankHandler implements ResourceHandler<FluidResource> {

    /** One slot of one of the machine's tank storages. */
    private record TankSlot(ResourceHandler<FluidResource> handler, int slot) {
    }

    /** The machine's tank storages, in the order the machine lists them. */
    private final List<ResourceHandler<FluidResource>> tanks;
    /** Every slot of every tank storage, flattened into the index space of this handler. */
    private final List<TankSlot> slots;

    public MachineTankHandler(List<ResourceHandler<FluidResource>> tanks) {
        this.tanks = List.copyOf(tanks);

        var flattened = new ArrayList<TankSlot>(this.tanks.size());
        for (var tank : this.tanks) {
            for (int slot = 0; slot < tank.size(); slot++) {
                flattened.add(new TankSlot(tank, slot));
            }
        }
        this.slots = List.copyOf(flattened);
    }

    /** The slot behind an index, or {@code null} while the index is out of range. */
    private TankSlot slot(int index) {
        return index >= 0 && index < slots.size() ? slots.get(index) : null;
    }

    @Override
    public int size() {
        return slots.size();
    }

    @Override
    public FluidResource getResource(int index) {
        var slot = slot(index);
        return slot == null ? FluidResource.EMPTY : slot.handler().getResource(slot.slot());
    }

    @Override
    public long getAmountAsLong(int index) {
        var slot = slot(index);
        return slot == null ? 0L : slot.handler().getAmountAsLong(slot.slot());
    }

    @Override
    public long getCapacityAsLong(int index, FluidResource resource) {
        var slot = slot(index);
        return slot == null ? 0L : slot.handler().getCapacityAsLong(slot.slot(), resource);
    }

    @Override
    public boolean isValid(int index, FluidResource resource) {
        var slot = slot(index);
        return slot != null && slot.handler().isValid(slot.slot(), resource);
    }

    @Override
    public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
        var slot = slot(index);
        return slot == null ? 0 : slot.handler().insert(slot.slot(), resource, amount, transaction);
    }

    @Override
    public int insert(FluidResource resource, int amount, TransactionContext transaction) {
        var inserted = 0;
        for (var tank : tanks) {
            if (inserted >= amount) break;
            inserted += tank.insert(resource, amount - inserted, transaction);
        }
        return inserted;
    }

    @Override
    public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
        var slot = slot(index);
        return slot == null ? 0 : slot.handler().extract(slot.slot(), resource, amount, transaction);
    }

    @Override
    public int extract(FluidResource resource, int amount, TransactionContext transaction) {
        var extracted = 0;
        for (var tank : tanks) {
            if (extracted >= amount) break;
            extracted += tank.extract(resource, amount - extracted, transaction);
        }
        return extracted;
    }
}
