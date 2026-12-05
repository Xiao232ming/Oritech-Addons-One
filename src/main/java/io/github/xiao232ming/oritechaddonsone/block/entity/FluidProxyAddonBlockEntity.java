package io.github.xiao232ming.oritechaddonsone.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

import org.jetbrains.annotations.Nullable;

import io.github.xiao232ming.oritechaddonsone.OritechAddonsOne;

/**
 * Block entity of 流体栏代理插件 - the fluid counterpart of Oritech's inventory proxy addon, placed as a
 * block of its own.
 * <p>
 * The block hangs on a machine or on an Oritech machine extender like {@code transfer_addon} does, and it
 * proxies <b>one</b> fluid tank of the machine behind it to <b>every</b> face of the plugin. Which tank is
 * picked on the plugin's own page (see {@link #selectTank(int)}) and stored in the save data, so the
 * server stays authoritative.
 * <p>
 * The tanks are the machine's own ones - input and output alike, and additionally every tank the machine
 * lists for its own GUI, which is how the refinery's two upgraded chambers show up (see
 * {@link MachineFaceStorage#machineProxyFluidStorage}). That is the same set the Extension Addon's
 * Fluid Proxy page offers, so a placed plugin and the page inside an Extension Addon address exactly the
 * same tanks.
 * <p>
 * One {@link TankProxyStorage} answers every face and is never replaced: NeoForge caches what a face
 * answers with, so the machine and the selected tank are resolved on every call instead.
 */
public class FluidProxyAddonBlockEntity extends ExtensionAddonBlockEntity {

    /** Save key of the selected tank. */
    private static final String TANK_TAG = "fluid_proxy_tank";
    /** Value the selected tank has while nothing is selected. */
    private static final int NO_TANK = -1;

    /** Tank of the served machine this plugin proxies, or {@link #NO_TANK} while none is selected. */
    private int tank = NO_TANK;

    /**
     * The single handler every face of this block answers with. It reads {@link #tank} and the machine on
     * every call, so a changed selection or a reloaded machine takes effect at once.
     */
    private final TankProxyStorage storage = new TankProxyStorage(this::machineFluidStorage, () -> tank);

    public FluidProxyAddonBlockEntity(BlockPos pos, BlockState state) {
        super(OritechAddonsOne.FLUID_PROXY_ADDON_ENTITY.get(), pos, state);
    }

    /** The served machine's internal tanks, or {@code null} while it cannot be resolved. */
    @Nullable
    private ResourceHandler<FluidResource> machineFluidStorage() {
        return MachineFaceStorage.machineProxyFluidStorage(this);
    }

    /**
     * Every face of this block proxies the one selected tank, so pipes, hoppers and other mods reach the
     * machine's tank through any side of the plugin. Without a machine or a selected tank the handler
     * reports nothing, which is what makes the plugin a quiet neighbour instead of an error.
     */
    @Override
    @Nullable
    public ResourceHandler<FluidResource> getFluidLookup(@Nullable Direction direction) {
        return storage;
    }

    /** Number of tanks of the served machine, or {@code 0} while it has none or cannot be resolved. */
    public int tankCount() {
        return fluidProxyTankCount();
    }

    /** Selected tank index, or {@link #NO_TANK} while none is selected. */
    public int selectedTank() {
        return tank;
    }

    /**
     * Points this plugin at one tank of the machine. Server only, and the index is checked against what the
     * machine currently has: the page can only offer tanks it was sent, but the packet is still validated
     * here because it is the authority.
     */
    public boolean selectTank(int index) {
        if (level == null || level.isClientSide()) return false;
        if (index < 0 || index >= tankCount()) return false;
        if (tank == index) return true;

        tank = index;
        setChanged();
        return true;
    }

    /** Drops the selection, so every face stops proxying anything. */
    public void clearTank() {
        if (level == null || level.isClientSide() || tank == NO_TANK) return;

        tank = NO_TANK;
        setChanged();
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt(TANK_TAG, tank);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        // A negative value means "not selected"; a value the machine no longer has is kept as it is, so a
        // chunk that loads without its machine does not silently forget the player's choice.
        tank = Math.max(NO_TANK, input.getIntOr(TANK_TAG, NO_TANK));
    }

    @Override
    protected String displayNameKey() {
        return "container.oritechaddonsone." + OritechAddonsOne.FLUID_PROXY_ADDON.getId().getPath();
    }
}
