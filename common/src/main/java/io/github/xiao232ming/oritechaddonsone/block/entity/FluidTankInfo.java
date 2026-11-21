package io.github.xiao232ming.oritechaddonsone.block.entity;

import dev.architectury.fluid.FluidStack;

/**
 * One tank of a machine as the Fluid Proxy page draws it: the fluid it holds and how much it can hold.
 * <p>
 * The page never reads the machine's block entity itself - the machine may be in a chunk the client has not
 * loaded - so the server sends this snapshot instead (see {@code FluidProxyNetworking}).
 */
public record FluidTankInfo(FluidStack stack, long capacity) {

    /** True while the tank holds nothing. */
    public boolean isEmptyTank() {
        return stack == null || stack.isEmpty() || stack.getAmount() <= 0;
    }

    /** How full the tank is, from {@code 0} to {@code 1}, for the gauge of its cell. */
    public float fillRatio() {
        if (capacity <= 0) return 0F;
        return Math.min(1F, stack.getAmount() / (float) capacity);
    }
}
