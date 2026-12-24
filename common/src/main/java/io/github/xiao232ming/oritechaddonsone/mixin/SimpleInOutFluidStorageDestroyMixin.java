package io.github.xiao232ming.oritechaddonsone.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import rearth.oritech.api.fluid.containers.SimpleInOutFluidStorage;

import io.github.xiao232ming.oritechaddonsone.addon.DestroyPolicy;
import io.github.xiao232ming.oritechaddonsone.addon.DestroyPolicyHolder;

/** Carries the machine's destroy policy on the enclosing in/out fluid storage. */
@Mixin(SimpleInOutFluidStorage.class)
public abstract class SimpleInOutFluidStorageDestroyMixin implements DestroyPolicyHolder {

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
}
