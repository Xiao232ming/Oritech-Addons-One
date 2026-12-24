package io.github.xiao232ming.oritechaddonsone.block;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import rearth.oritech.block.blocks.addons.MachineAddonBlock;

import io.github.xiao232ming.oritechaddonsone.block.entity.DestroyAddonBlockEntity;

/**
 * 销毁插件 - a neutral Oritech machine addon that voids overflow output or configured output items/fluids.
 * The block can be attached directly to a machine or stored in a Type II extension addon.
 */
public class DestroyAddonBlock extends PaintablePluginAddonBlock {

    public DestroyAddonBlock(Properties properties, AddonSettings addonSettings) {
        super(properties, addonSettings);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DestroyAddonBlockEntity(pos, state);
    }

    @Override
    public InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        return openPage(level, pos, player);
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        return openPage(level, pos, player);
    }

    private static InteractionResult openPage(Level level, BlockPos pos, Player player) {
        if (level.isClientSide()) return InteractionResult.SUCCESS_SERVER;
        if (!(level.getBlockEntity(pos) instanceof DestroyAddonBlockEntity plugin)) return InteractionResult.PASS;
        return PluginAddonMenus.openPluginMenu(level, pos, player, plugin.servedMachinePos());
    }
}
