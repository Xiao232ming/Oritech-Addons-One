package io.github.xiao232ming.oritechaddonsone.mixin;

import net.minecraft.core.BlockPos;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import rearth.oritech.util.MachineAddonController;

import io.github.xiao232ming.oritechaddonsone.addon.DestroyAddons;

/** Refreshes the destroy addon policy whenever a machine recomputes its addons. */
@Mixin(MachineAddonController.class)
public interface MachineAddonControllerDestroyMixin {

    @Inject(method = "initAddons(Lnet/minecraft/core/BlockPos;)V", at = @At("RETURN"))
    private void oritechaddonsone$refreshDestroyPolicy(CallbackInfo callback) {
        DestroyAddons.refresh((MachineAddonController) (Object) this);
    }
}
