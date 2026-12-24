package io.github.xiao232ming.oritechaddonsone.mixin;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import rearth.oritech.block.base.entity.MachineBlockEntity;
import rearth.oritech.init.recipes.OritechRecipe;
import rearth.oritech.util.MachineAddonController;

import io.github.xiao232ming.oritechaddonsone.addon.AddonStorageBonus;
import io.github.xiao232ming.oritechaddonsone.addon.DestroyAddons;
import io.github.xiao232ming.oritechaddonsone.addon.DestroyPolicy;

/**
 * Applies the destroy addon to the direct item-output path of 1.21.1 machines. In this version craftItem
 * writes results straight into the output stacks, so the recipe check is made policy-aware and the result
 * list is capped/filtered before it is written into those slots.
 */
@Mixin(MachineBlockEntity.class)
public abstract class MachineBlockEntityDestroyMixin {

    @Inject(method = "canOutputRecipe", at = @At("HEAD"), cancellable = true)
    private void oritechaddonsone$checkDestroyOutput(OritechRecipe recipe, CallbackInfoReturnable<Boolean> callback) {
        if (!((Object) this instanceof MachineAddonController controller)) return;
        var policy = DestroyAddons.policy(controller);
        if (policy == null || !policy.isActive()) return;

        var machine = (MachineBlockEntity) (Object) this;
        if (policy.isOverflow()) {
            callback.setReturnValue(true);
            return;
        }

        var results = machine.getCraftingResults(recipe);
        var assignments = machine.getSlotAssignments();
        for (int index = 0; index < results.size(); index++) {
            var result = results.get(index);
            if (result == null || result.isEmpty() || policy.discardsCompletely(result)) continue;

            int slotIndex = assignments.outputStart() + index;
            if (slotIndex >= assignments.outputStart() + assignments.outputCount()) {
                callback.setReturnValue(false);
                return;
            }
            var slot = machine.inventory.heldStacks.get(slotIndex);
            if (slot.isEmpty()) continue;
            if (!slot.getItem().equals(result.getItem())) {
                callback.setReturnValue(false);
                return;
            }
            if (slot.getCount() + result.getCount() > oritechaddonsone$slotLimit(controller, result)) {
                callback.setReturnValue(false);
                return;
            }
        }
        callback.setReturnValue(true);
    }

    @Redirect(
            method = "craftItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lrearth/oritech/block/base/entity/MachineBlockEntity;getCraftingResults(Lrearth/oritech/init/recipes/OritechRecipe;)Ljava/util/List;"))
    private List<ItemStack> oritechaddonsone$filterCraftResults(MachineBlockEntity machine, OritechRecipe recipe) {
        var results = machine.getCraftingResults(recipe);
        if (!(machine instanceof MachineAddonController controller)) return results;
        var policy = DestroyAddons.policy(controller);
        if (policy == null || !policy.isActive()) return results;

        var assignments = machine.getSlotAssignments();
        var adjusted = new ArrayList<ItemStack>(results.size());
        for (int index = 0; index < results.size(); index++) {
            var result = results.get(index);
            if (result == null || result.isEmpty() || policy.discardsCompletely(result)) {
                adjusted.add(ItemStack.EMPTY);
                continue;
            }
            if (!policy.isOverflow()) {
                adjusted.add(result.copy());
                continue;
            }

            int slotIndex = assignments.outputStart() + index;
            if (slotIndex >= assignments.outputStart() + assignments.outputCount()) {
                adjusted.add(ItemStack.EMPTY);
                continue;
            }
            var slot = machine.inventory.heldStacks.get(slotIndex);
            int limit = oritechaddonsone$slotLimit(controller, result);
            int free;
            if (slot.isEmpty()) {
                free = Math.min(limit, result.getMaxStackSize());
            } else if (slot.getItem().equals(result.getItem())) {
                free = Math.max(0, limit - slot.getCount());
            } else {
                free = 0;
            }
            int count = Math.min(result.getCount(), free);
            adjusted.add(count <= 0 ? ItemStack.EMPTY : result.copyWithCount(count));
        }
        return adjusted;
    }

    private static int oritechaddonsone$slotLimit(MachineAddonController controller, ItemStack result) {
        var inventory = controller.getInventoryForAddon();
        if (inventory instanceof AddonStorageBonus storage && storage.oritechaddonsone$slotBonus() > 0) {
            return 64 + storage.oritechaddonsone$slotBonus();
        }
        return result.getMaxStackSize();
    }
}
