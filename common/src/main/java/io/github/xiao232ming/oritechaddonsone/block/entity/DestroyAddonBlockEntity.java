package io.github.xiao232ming.oritechaddonsone.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import io.github.xiao232ming.oritechaddonsone.OritechAddonsOne;

/** Block entity of a placed 销毁插件; it reuses the extension addon screen with its own settings. */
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
