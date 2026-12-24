package io.github.xiao232ming.oritechaddonsone.addon;

import java.util.List;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.resource.Resource;

import io.github.xiao232ming.oritechaddonsone.block.entity.ItemFilterData;

/**
 * Combined effect of all destroy addon sources attached to one machine. The instance is kept per machine
 * and updated in place so output handlers that already hold it can stay attached without stale state.
 */
public final class DestroyPolicy {

    private boolean active;
    private boolean overflow;
    private List<ItemFilterData> itemFilters = List.of();
    private List<FluidStack> fluidFilters = List.of();

    public void update(boolean overflow, List<ItemFilterData> itemFilters, List<FluidStack> fluidFilters) {
        this.overflow = overflow;
        this.itemFilters = itemFilters == null ? List.of() : List.copyOf(itemFilters);
        this.fluidFilters = fluidFilters == null ? List.of() : List.copyOf(fluidFilters);
        this.active = overflow || !this.itemFilters.isEmpty() || !this.fluidFilters.isEmpty();
    }

    public void clear() {
        active = false;
        overflow = false;
        itemFilters = List.of();
        fluidFilters = List.of();
    }

    public boolean matches(Resource resource) {
        if (!active) return false;
        if (resource instanceof ItemResource item) {
            for (var filter : itemFilters) {
                if (DestroySettings.matchesItem(filter, item)) return true;
            }
        } else if (resource instanceof FluidResource fluid) {
            for (var filter : fluidFilters) {
                if (DestroySettings.matchesFluid(List.of(filter), fluid)) return true;
            }
        }
        return false;
    }

    /** True when a filtered output must never enter the machine's output storage. */
    public boolean discardsCompletely(Resource resource) {
        return matches(resource);
    }

    /** True when a non-filtered output may discard the portion that does not fit. */
    public boolean discardsOverflow(Resource resource) {
        return active && overflow && !matches(resource);
    }
}
