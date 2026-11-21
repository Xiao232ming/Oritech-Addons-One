package io.github.xiao232ming.oritechaddonsone.block.entity;

import net.neoforged.neoforge.fluids.FluidStack;

/**
 * One tank of the machine a fluid proxy addon works on, as the GUI needs it: the fluid currently in it
 * (with its amount) and the tank's own capacity.
 * <p>
 * This is display data only. The authoritative tank lives in the machine; the client receives a snapshot
 * of these values and must not use them for anything but drawing (see {@code FluidProxyState}).
 */
public record FluidTankInfo(FluidStack stack, long capacity) {

    /** True while the tank holds nothing. */
    public boolean isEmptyTank() {
        return stack.isEmpty() || stack.getAmount() <= 0;
    }

    /** Fraction of the tank that is filled, in {@code [0, 1]}. */
    public float fillRatio() {
        if (capacity <= 0) return 0F;
        return Math.min(1F, stack.getAmount() / (float) capacity);
    }
}
