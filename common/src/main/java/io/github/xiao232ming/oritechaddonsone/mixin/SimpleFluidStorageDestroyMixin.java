package io.github.xiao232ming.oritechaddonsone.mixin;

import dev.architectury.fluid.FluidStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import rearth.oritech.api.fluid.containers.SimpleFluidStorage;

import io.github.xiao232ming.oritechaddonsone.addon.DestroyPolicy;
import io.github.xiao232ming.oritechaddonsone.addon.DestroyPolicyHolder;

/** Applies the destroy addon to single-slot output tanks such as the refinery's node A/B. */
@Mixin(SimpleFluidStorage.class)
public abstract class SimpleFluidStorageDestroyMixin implements DestroyPolicyHolder {

    @Unique
    private DestroyPolicy oritechaddonsone$destroyPolicy;

    @Override
    public void oritechaddonsone$setDestroyPolicy(DestroyPolicy policy) {
        this.oritechaddonsone$destroyPolicy = policy;
    }

    @Override
    public DestroyPolicy oritechaddonsone$destroyPolicy() {
        return this.oritechaddonsone$destroyPolicy;
    }

    @Inject(method = "insert", at = @At("HEAD"), cancellable = true)
    private void oritechaddonsone$discardFiltered(FluidStack stack, boolean simulate,
            CallbackInfoReturnable<Long> callback) {
        var policy = this.oritechaddonsone$destroyPolicy;
        if (policy != null && policy.discardsCompletely(stack)) callback.setReturnValue(stack.getAmount());
    }

    @Inject(method = "insert", at = @At("RETURN"), cancellable = true)
    private void oritechaddonsone$discardOverflow(FluidStack stack, boolean simulate,
            CallbackInfoReturnable<Long> callback) {
        var policy = this.oritechaddonsone$destroyPolicy;
        var amount = stack.getAmount();
        if (policy != null && callback.getReturnValue() < amount && policy.discardsOverflow(stack)) {
            callback.setReturnValue(amount);
        }
    }
}
