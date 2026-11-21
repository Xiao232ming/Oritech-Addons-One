package io.github.xiao232ming.oritechaddonsone.block.entity;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;

import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import org.jetbrains.annotations.Nullable;

import rearth.oritech.api.transfer.fluid.DelegatingFluidStorage;

/**
 * The fluid side of one face of an Extension Addon / Wireless Extension Dock.
 * <p>
 * It is the fluid counterpart of {@link MachineFaceStorage} and knows the same two behaviours:
 * <ul>
 *     <li><b>transfer</b> - the face has a mode (the Extension Transfer page, see {@link TransferFaceModes})
 *     and moves fluid in that direction. The machine's external fluid view is used, exactly as before, because
 *     a transfer face is the machine's normal connection to the outside world.</li>
 *     <li><b>proxy</b> - the face is bound to one tank on the Fluid Proxy page and offers only that tank. It
 *     works on the machine's <b>internal</b> tanks (see {@link MachineFaceStorage#machineInternalFluidStorage})
 *     so an input tank can be emptied and an output tank can be filled, like Oritech's inventory proxy addon
 *     does with a single slot.</li>
 * </ul>
 * A transfer configuration always wins over a proxy binding on the same face: the item proxy behaves the same
 * way, and removing the transfer mode falls back to the proxy binding without any migration.
 * <p>
 * The face answers with the machine's tank count in both behaviours, like the item face answers with the whole
 * inventory; in the proxy behaviour the reads are masked to the bound tank and only that tank accepts or gives
 * fluid. A face that configures nothing, a block without a machine or a machine without tanks answers an empty
 * handler.
 * <p>
 * The object is created once per face and kept (NeoForge caches the handler a face answers with); every
 * configuration and the machine are resolved on each call, so nothing has to be invalidated or replaced.
 */
public final class MachineFaceFluidStorage extends DelegatingFluidStorage {

    private final BlockEntity owner;
    private final Direction face;

    MachineFaceFluidStorage(BlockEntity owner, Direction face) {
        super(() -> machineFluids(owner, face), () -> offers(owner, face));
        this.owner = owner;
        this.face = face;
    }

    /**
     * The handler this face offers: the machine's external view while the face transfers, its internal tanks
     * while it proxies, and {@code null} while neither is configured.
     */
    @Nullable
    private static ResourceHandler<FluidResource> machineFluids(BlockEntity owner, Direction face) {
        if (!(owner instanceof ExtensionAddonBlockEntity addon)) return null;

        if (addon.transferModes().isConfigured(face) && addon.canTransferItems()) {
            return MachineFaceStorage.machineFluidStorage(owner);
        }
        if (addon.fluidProxyFaces().isConfigured(face) && addon.canProxyFluids()) {
            return MachineFaceStorage.machineInternalFluidStorage(owner);
        }
        return null;
    }

    /** True while one of the two features configures this face. */
    private static boolean offers(BlockEntity owner, Direction face) {
        if (!(owner instanceof ExtensionAddonBlockEntity addon)) return false;
        if (addon.transferModes().isConfigured(face) && addon.canTransferItems()) return true;
        return addon.fluidProxyFaces().isConfigured(face) && addon.canProxyFluids();
    }

    /** The mode this face transfers with, or {@link TransferMode#NONE} while it transfers nothing. */
    private TransferMode transferMode() {
        if (!(owner instanceof ExtensionAddonBlockEntity addon)) return TransferMode.NONE;
        if (!addon.canTransferItems()) return TransferMode.NONE;
        return addon.transferModes().modeOf(face);
    }

    /** Tank this face proxies, or {@code null} while the proxy feature does not configure it. */
    @Nullable
    private Integer proxyTank() {
        if (!(owner instanceof ExtensionAddonBlockEntity addon)) return null;
        if (!addon.canProxyFluids()) return null;
        return addon.fluidProxyFaces().tankOf(face);
    }

    /** True while this face moves the whole machine with a mode instead of proxying a single tank. */
    private boolean transfers() {
        return transferMode() != TransferMode.NONE;
    }

    /** Number of tanks the machine behind this face currently has. */
    private int tankCount() {
        var storage = machineFluids(owner, face);
        return storage == null ? 0 : storage.size();
    }

    /**
     * Tank index the proxy behaviour works on, or {@code -1} while the face transfers or its binding points
     * outside the machine's current tanks.
     */
    private int proxyIndex() {
        if (transfers()) return -1;

        var configured = proxyTank();
        if (configured == null) return -1;
        return configured >= 0 && configured < tankCount() ? configured : -1;
    }

    /** True while fluid may be put into the machine through this face. */
    private boolean allowsInsert() {
        if (transfers()) return transferMode().allowsInsert();
        return proxyIndex() >= 0;
    }

    /** True while fluid may be taken out of the machine through this face. */
    private boolean allowsExtract() {
        if (transfers()) return transferMode().allowsExtract();
        return proxyIndex() >= 0;
    }

    /** True while the given tank may be read or written through this face. */
    private boolean covers(int index) {
        if (!offers(owner, face)) return false;
        var proxy = proxyIndex();
        return proxy < 0 || index == proxy;
    }

    /**
     * Tank count of the machine. It is the machine's own count in both behaviours so a pipe sees a normal
     * multi-tank handler; in the proxy behaviour only the bound tank then answers. A proxy binding that points
     * outside the current tanks answers as an empty handler instead of exposing tanks it cannot address.
     */
    @Override
    public int size() {
        if (!offers(owner, face)) return 0;
        if (!transfers() && proxyIndex() < 0) return 0;
        return super.size();
    }

    @Override
    public FluidResource getResource(int index) {
        return covers(index) ? super.getResource(index) : FluidResource.EMPTY;
    }

    @Override
    public long getAmountAsLong(int index) {
        return covers(index) ? super.getAmountAsLong(index) : 0L;
    }

    @Override
    public long getCapacityAsLong(int index, FluidResource resource) {
        return covers(index) ? super.getCapacityAsLong(index, resource) : 0L;
    }

    @Override
    public boolean isValid(int index, FluidResource resource) {
        return covers(index) && super.isValid(index, resource);
    }

    @Override
    public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
        if (!allowsInsert() || !covers(index)) return 0;
        return super.insert(index, resource, amount, transaction);
    }

    /**
     * Index-free insert is answered by the indexed overload so a caller that only knows the handler still
     * cannot fill a tank other than the bound one in the proxy behaviour.
     */
    @Override
    public int insert(FluidResource resource, int amount, TransactionContext transaction) {
        if (!allowsInsert()) return 0;

        var proxy = proxyIndex();
        return proxy >= 0 ? insert(proxy, resource, amount, transaction)
                : super.insert(resource, amount, transaction);
    }

    @Override
    public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
        if (!allowsExtract() || !covers(index)) return 0;
        return super.extract(index, resource, amount, transaction);
    }

    /** Index-free extract, answered by the indexed overload for the same reason as {@link #insert}. */
    @Override
    public int extract(FluidResource resource, int amount, TransactionContext transaction) {
        if (!allowsExtract()) return 0;

        var proxy = proxyIndex();
        return proxy >= 0 ? extract(proxy, resource, amount, transaction)
                : super.extract(resource, amount, transaction);
    }
}
