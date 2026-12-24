package io.github.xiao232ming.oritechaddonsone.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import io.github.xiao232ming.oritechaddonsone.OritechAddonsOne;

/**
 * Block entity of a placed 销毁插件. It reuses the extension addon block entity because a placed destroy
 * addon has the same one-page screen, but it has no plugin container of its own.
 */
public class DestroyAddonBlockEntity extends ExtensionAddonBlockEntity {

    public DestroyAddonBlockEntity(BlockPos pos, BlockState state) {
        super(OritechAddonsOne.DESTROY_ADDON_ENTITY.get(), pos, state);
    }

    @Override
    public boolean hasDestroyAddon() {
        return true;
    }

    @Override
    protected String displayNameKey() {
        return "container.oritechaddonsone.destroy_addon";
    }
}
