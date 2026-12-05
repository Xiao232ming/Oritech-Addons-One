package io.github.xiao232ming.oritechaddonsone.mixin;

import java.util.HashSet;
import java.util.List;

import net.minecraft.core.BlockPos;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import rearth.oritech.api.networking.NetworkedBlockEntity;
import rearth.oritech.api.networking.SyncType;
import rearth.oritech.util.MachineAddonController;
import rearth.oritech.util.MachineAddonController.AddonBlock;

import io.github.xiao232ming.oritechaddonsone.addon.MachineStorageBonuses;
import io.github.xiao232ming.oritechaddonsone.block.entity.ExtensionAddonBlockEntity;
import io.github.xiao232ming.oritechaddonsone.block.entity.WirelessExtensionAddonBlockEntity;
import io.github.xiao232ming.oritechaddonsone.wireless.AddonEnergyGuard;
import io.github.xiao232ming.oritechaddonsone.wireless.WirelessLinks;

/**
 * Makes the plugins of the extension addons part of every addon recomputation of a machine.
 * <p>
 * Oritech recomputes a machine's addon data in {@code initAddons}: {@code gatherAddonStats} resets the
 * data to the stats of the machine's own addons, {@code writeAddons} lets those addons store their
 * machine position and {@code updateEnergyContainer} then recalculates the energy container from that
 * data - including {@code energy = min(energy, capacity)}, which throws away everything above the
 * capacity.
 * <p>
 * The plugins of this mod's addons are added at the end of {@code gatherAddonStats}: that is exactly
 * where the machine's own data is final and before the container is recalculated, so an addon can
 * neither drop stored energy nor see its stats counted twice. Both variants go through this one place -
 * a wired addon is in the scan's addon list, a wireless dock is not, so the docks are looked up by
 * their link. Every scan passes through here once, which also makes several addons of one machine
 * accumulate in a defined order (each one merges on top of the previous one).
 * <p>
 * {@code initAddons} also rebuilds the machine's addon list ({@code getConnectedAddons}) from the blocks
 * it found around the machine, which drops every wireless dock from that list again. The list is synced
 * to the client when a GUI is opened and feeds both the addon overlay of a machine screen and the
 * redstone panel check - so the second hook puts the linked docks back after every recomputation and
 * pushes the result to the clients. This is what makes the docks of a machine visible in the refinery
 * UI (which got its own addon panel through {@code OritechMachineScreenMixin}) and keeps the addon list
 * of every other machine in sync with its wireless docks.
 */
@Mixin(MachineAddonController.class)
public interface MachineAddonControllerMixin {

    /**
     * Puts the warehouse / tank bonus this mod applied to the machine back on its inventory and tanks
     * before its addon data is rebuilt.
     * <p>
     * It has to happen here and not only at the end of the scan: {@code gatherAddonStats} starts by
     * resetting the addon data to the machine's own addons, and the machine's update paths below it
     * clamp stored content to the capacity they see ({@code updateEnergyContainer} does
     * {@code amount = min(amount, capacity)}, the machine's tanks do the same when something is inserted).
     * Without the bonus the machine would shrink its own contents every time it recomputes its addons.
     */
    @Inject(method = "gatherAddonStats", at = @At("HEAD"))
    private void oritechaddonsone$restoreStorageBonuses(List<AddonBlock> addons, CallbackInfo callback) {
        MachineStorageBonuses.applyCached((MachineAddonController) (Object) this);
    }

    @Inject(method = "gatherAddonStats", at = @At("RETURN"))
    private void oritechaddonsone$applyExtensionAddons(List<AddonBlock> addons, CallbackInfo callback) {
        var controller = (MachineAddonController) (Object) this;
        var level = controller.getWorldForAddon();
        if (level == null || level.isClientSide()) return;

        var machinePos = controller.getPosForAddon();
        WirelessExtensionAddonBlockEntity.applyAllDocks(level, machinePos);

        // The wired addons apply here as well, so both variants share the one aggregation point. Oritech
        // stores the machine position only later in writeAddons; handing it over now lets the addon
        // resolve its machine on the very first scan too.
        for (var addon : addons) {
            if (!(addon.addonEntity() instanceof ExtensionAddonBlockEntity extension)) continue;

            extension.setControllerPos(machinePos);
            extension.applyCombinedStats();
        }
    }

    /**
     * Recomputes the warehouse / tank bonus from the addons that are now attached and applies it.
     * <p>
     * This runs at the end of {@code initAddons} rather than at the end of {@code gatherAddonStats}
     * because the tanks may only be clamped here: {@code gatherAddonStats} is followed by
     * {@code writeAddons} and by {@code updateEnergyContainer}, so a machine whose plugins were just
     * removed would otherwise lose its fluid to the tank limit that is still in place. At the end of
     * {@code initAddons} the addon list and the addon data are final, so the clamp is exactly one
     * operation on the final numbers.
     */
    @Inject(method = "initAddons(Lnet/minecraft/core/BlockPos;)V", at = @At("RETURN"))
    private void oritechaddonsone$applyStorageBonuses(CallbackInfo callback) {
        MachineStorageBonuses.refresh((MachineAddonController) (Object) this);
    }

    /**
     * Remembers which addons of the machine cannot be read before this scan recomputes its addon data.
     * Has to run before {@code initAddons} clears {@code getConnectedAddons()}, because that list is
     * where the addons of an unloaded chunk are still known (see {@link AddonEnergyGuard}).
     */
    @Inject(method = "initAddons(Lnet/minecraft/core/BlockPos;)V", at = @At("HEAD"))
    private void oritechaddonsone$trackUnreadableAddons(CallbackInfo callback) {
        AddonEnergyGuard.refresh((MachineAddonController) (Object) this);
    }

    /**
     * Keeps the machine's stored energy while its addon data is incomplete: {@code updateEnergyContainer}
     * ends in {@code energy = min(energy, capacity)}, and a capacity that is too small because an addon
     * could not be read would silently delete the energy the player stored with that addon.
     */
    @Inject(method = "updateEnergyContainer", at = @At("HEAD"))
    private void oritechaddonsone$captureStoredEnergy(CallbackInfo callback) {
        AddonEnergyGuard.capture((MachineAddonController) (Object) this);
    }

    @Inject(method = "updateEnergyContainer", at = @At("RETURN"))
    private void oritechaddonsone$keepStoredEnergy(CallbackInfo callback) {
        AddonEnergyGuard.restore((MachineAddonController) (Object) this);
    }

    /**
     * Puts the wireless docks back into the machine's addon list, which {@code initAddons} just rebuilt
     * from the blocks it found around the machine (a dock is not one of those). Without this the list a
     * client receives on GUI open would never contain a dock, so the addon overlay would not show it and
     * the redstone panel would not appear for a dock that stores a control unit.
     */
    @Inject(method = "initAddons(Lnet/minecraft/core/BlockPos;)V", at = @At("RETURN"))
    private void oritechaddonsone$relistWirelessDocks(CallbackInfo callback) {
        var controller = (MachineAddonController) (Object) this;
        var level = controller.getWorldForAddon();
        if (level == null || level.isClientSide()) return;

        var machinePos = controller.getPosForAddon();
        var connected = controller.getConnectedAddons();

        // The runtime index first, then the machine's own addon list. The second source is what makes the
        // list survive the moments the index is cold: right after a world load the machine recomputes its
        // addons before its docks have announced themselves, and a dock whose chunk is unloaded never
        // announces itself at all. Without that fallback the docks would drop out of the list here, which
        // both loses their plugins from the speed / efficiency panel and lets the capacity fall back to the
        // default - the latter is what made a machine's stored energy look reset in an opened GUI.
        var docks = new HashSet<BlockPos>(WirelessLinks.docksOf(level, machinePos));
        docks.addAll(WirelessLinks.docksFromAddonList(level, machinePos, connected));

        var changed = false;
        for (var dockPos : docks) {
            if (connected.contains(dockPos)) continue;
            if (!(level.getBlockEntity(dockPos) instanceof WirelessExtensionAddonBlockEntity dock)) continue;
            if (!dock.isLinkedTo(machinePos)) continue;

            connected.add(dockPos.immutable());
            changed = true;
        }

        if (changed && controller instanceof NetworkedBlockEntity networked) {
            networked.sendUpdate(SyncType.GUI_OPEN);
        }
    }

    /**
     * Re-applies the block state flags of this mod's addons once the scan is complete: "a control unit is
     * stored" and "the acceptor overlay is drawn".
     * <p>
     * The flags live in the addon's synced block state (see
     * {@code ExtensionAddonBlockEntity#refreshSyncedFlags}): the stats are merged during
     * {@code gatherAddonStats}, but {@code writeAddons} captures the block state when the scan starts and
     * writes that copy back afterwards, so the values written during the merge do not survive and the
     * flags have to be restored here - the one point after which nothing overwrites them again.
     */
    @Inject(method = "initAddons(Lnet/minecraft/core/BlockPos;)V", at = @At("RETURN"))
    private void oritechaddonsone$refreshSyncedFlags(CallbackInfo callback) {
        var controller = (MachineAddonController) (Object) this;
        var level = controller.getWorldForAddon();
        if (level == null || level.isClientSide()) return;

        ExtensionAddonBlockEntity.refreshSyncedFlags(level, controller.getConnectedAddons());
    }
}
