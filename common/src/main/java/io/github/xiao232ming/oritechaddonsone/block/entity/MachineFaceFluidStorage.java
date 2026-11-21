package io.github.xiao232ming.oritechaddonsone.block.entity;

import dev.architectury.fluid.FluidStack;

import net.minecraft.core.Direction;

import org.jetbrains.annotations.Nullable;

import rearth.oritech.api.fluid.FluidApi;
import rearth.oritech.api.fluid.containers.DelegatingFluidStorage;

/**
 * The fluid side of one face of an Extension Addon / Wireless Extension Dock. It is the exact counterpart
 * of {@link MachineFaceStorage}, with the two features of that class:
 * <ul>
 *     <li>its <b>transfer mode</b> (the Extension Transfer page, see {@link TransferFaceModes}): the
 *     machine's whole fluid side, where {@link TransferMode#INPUT} only accepts fluid,
 *     {@link TransferMode#OUTPUT} only offers it and {@link TransferMode#BOTH} does both,</li>
 *     <li>its <b>fluid proxy binding</b> (the Fluid Proxy page, see {@link FluidProxyFaceBindings}):
 *     Oritech's inventory proxy idea for fluids - the machine's tanks, of which only the bound one answers.</li>
 * </ul>
 * A face with both transfers fluid - the newer, whole-machine behaviour wins; taking the mode away falls back
 * to the binding. A face with neither, a block without a machine or a machine without a tank answers an empty
 * storage, so a pipe simply sees "nothing here".
 * <p>
 * The object is created once per face and kept; the mode, the binding and the machine are resolved on every
 * call.
 */
public final class MachineFaceFluidStorage extends DelegatingFluidStorage {

    private final ExtensionAddonBlockEntity owner;
    private final Direction face;

    MachineFaceFluidStorage(ExtensionAddonBlockEntity owner, Direction face) {
        super(() -> backing(owner, face), () -> offers(owner, face));
        this.owner = owner;
        this.face = face;
    }

    /**
     * What this face answers with: the machine's whole fluid side while a transfer mode is set, the one
     * bound tank while the Fluid Proxy page configured this face, or {@code null}.
     */
    @Nullable
    private static FluidApi.FluidStorage backing(ExtensionAddonBlockEntity owner, Direction face) {
        if (owner.canTransferItems() && owner.transferModes().isConfigured(face)) {
            return MachineFaceStorage.machineFluidStorage(owner);
        }
        if (!owner.canProxyFluids()) return null;

        var tank = owner.fluidProxyFaces().tankOf(face);
        return tank == null ? null : MachineFaceStorage.machineTankStorage(owner, tank);
    }

    /** True while one of the two features configures this face. */
    private static boolean offers(ExtensionAddonBlockEntity owner, Direction face) {
        if (owner.transferModes().isConfigured(face) && owner.canTransferItems()) return true;
        return owner.fluidProxyFaces().isConfigured(face) && owner.canProxyFluids();
    }

    /** The mode this face transfers with, or {@link TransferMode#NONE} while it transfers nothing. */
    private TransferMode transferMode() {
        if (!owner.canTransferItems()) return TransferMode.NONE;
        return owner.transferModes().modeOf(face);
    }

    /** True while a transfer mode is set; the proxy behaviour has no mode and is bidirectional. */
    private boolean transfers() {
        return transferMode() != TransferMode.NONE;
    }

    private boolean allowsInsert() {
        var mode = transferMode();
        return mode == TransferMode.NONE || mode.allowsInsert();
    }

    private boolean allowsExtract() {
        var mode = transferMode();
        return mode == TransferMode.NONE || mode.allowsExtract();
    }

    @Override
    public long insert(FluidStack toInsert, boolean simulate) {
        return allowsInsert() ? super.insert(toInsert, simulate) : 0;
    }

    @Override
    public long extract(FluidStack toExtract, boolean simulate) {
        return allowsExtract() ? super.extract(toExtract, simulate) : 0;
    }

    @Override
    public boolean supportsInsertion() {
        return allowsInsert() && super.supportsInsertion();
    }

    @Override
    public boolean supportsExtraction() {
        return allowsExtract() && super.supportsExtraction();
    }
}
