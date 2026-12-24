package io.github.xiao232ming.oritechaddonsone.mixin;

import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import rearth.oritech.api.transfer.SlotRangeResourceHandler;

import io.github.xiao232ming.oritechaddonsone.addon.DestroyPolicy;
import io.github.xiao232ming.oritechaddonsone.addon.DestroyPolicyHolder;

/**
 * Applies the destroy addon to machine output views. A filtered resource is discarded before it can enter
 * storage; for overflow mode the normal insert runs and the remainder that did not fit is reported as
 * accepted so the machine's output check succeeds while only the actually stored part remains in storage.
 */
@Mixin(value = SlotRangeResourceHandler.class, priority = 1500)
public abstract class SlotRangeResourceHandlerDestroyMixin implements DestroyPolicyHolder {

    @Unique
    private DestroyPolicy oritechaddonsone$destroyPolicy;

    @Override
    public void oritechaddonsone$setDestroyPolicy(DestroyPolicy policy) {
        this.oritechaddonsone$destroyPolicy = policy;
    }

    @Inject(method = "insert(ILnet/neoforged/neoforge/transfer/resource/Resource;ILnet/neoforged/neoforge/transfer/transaction/TransactionContext;)I",
            at = @At("HEAD"), cancellable = true)
    private void oritechaddonsone$discardFiltered(int index, Resource resource, int amount,
            TransactionContext transaction, CallbackInfoReturnable<Integer> callback) {
        var policy = this.oritechaddonsone$destroyPolicy;
        if (policy != null && policy.discardsCompletely(resource)) callback.setReturnValue(amount);
    }

    @Inject(method = "insert(ILnet/neoforged/neoforge/transfer/resource/Resource;ILnet/neoforged/neoforge/transfer/transaction/TransactionContext;)I",
            at = @At("RETURN"), cancellable = true)
    private void oritechaddonsone$discardOverflow(int index, Resource resource, int amount,
            TransactionContext transaction, CallbackInfoReturnable<Integer> callback) {
        var policy = this.oritechaddonsone$destroyPolicy;
        if (policy != null && callback.getReturnValueI() < amount && policy.discardsOverflow(resource)) {
            callback.setReturnValue(amount);
        }
    }
}
