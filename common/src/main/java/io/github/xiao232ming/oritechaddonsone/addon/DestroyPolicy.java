package io.github.xiao232ming.oritechaddonsone.addon;

import java.util.List;

import dev.architectury.fluid.FluidStack;

import net.minecraft.world.item.ItemStack;

import io.github.xiao232ming.oritechaddonsone.block.entity.ItemFilterData;

/** Combined effect of all destroy addon sources attached to one machine. */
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

    public boolean isActive() {
        return active;
    }

    public boolean isOverflow() {
        return active && overflow;
    }

    public boolean matchesItem(ItemStack stack) {
        if (!active || stack == null || stack.isEmpty()) return false;
        for (var filter : itemFilters) {
            if (DestroySettings.matchesItem(filter, stack)) return true;
        }
        return false;
    }

    public boolean matchesFluid(FluidStack stack) {
        if (!active || stack == null || stack.isEmpty()) return false;
        for (var filter : fluidFilters) {
            if (DestroySettings.matchesFluid(List.of(filter), stack)) return true;
        }
        return false;
    }

    public boolean discardsCompletely(ItemStack stack) {
        return matchesItem(stack);
    }

    public boolean discardsOverflow(ItemStack stack) {
        return isOverflow() && !matchesItem(stack);
    }

    public boolean discardsCompletely(FluidStack stack) {
        return matchesFluid(stack);
    }

    public boolean discardsOverflow(FluidStack stack) {
        return isOverflow() && !matchesFluid(stack);
    }
}
