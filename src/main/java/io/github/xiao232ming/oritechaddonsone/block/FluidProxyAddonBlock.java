package io.github.xiao232ming.oritechaddonsone.block;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import rearth.oritech.block.blocks.addons.MachineAddonBlock;
import rearth.oritech.init.BlockContent;

import io.github.xiao232ming.oritechaddonsone.block.entity.FluidProxyAddonBlockEntity;

/**
 * 流体栏代理插件 - Oritech's inventory proxy addon for <b>fluids</b>, placed as a block of its own.
 * <p>
 * It hangs on an Oritech machine or on one of Oritech's extenders, the two hosts {@code transfer_addon}
 * supports, and right clicking it opens its own screen while it serves a machine. Which host it stands on
 * decides what it works on, exactly like the transfer plugin:
 * <ul>
 *     <li>on a <b>machine extender</b> it works on the machine behind that extender - the extender itself has
 *     no screen, so this plugin is the only way to configure it,</li>
 *     <li>on a <b>machine</b> it becomes one of that machine's plugins and works on the machine itself.</li>
 * </ul>
 * The screen shows the machine's fluid tanks; picking one proxies that tank to every face of the plugin (see
 * {@link FluidProxyAddonBlockEntity}). The tank list and the selection are the server's; the page only draws
 * what it was sent.
 * <p>
 * Placed on a wall - i.e. on something that is neither a machine nor an extender - the block keeps Oritech's
 * ordinary addon behaviour and answers nothing on its faces.
 */
public class FluidProxyAddonBlock extends PaintablePluginAddonBlock {

    public FluidProxyAddonBlock(Properties properties, AddonSettings addonSettings) {
        super(properties, addonSettings);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FluidProxyAddonBlockEntity(pos, state);
    }

    /**
     * The plugin with an item in the hand. Since 1.21.9 a block only reaches its own "empty hand" hook
     * ({@link #useWithoutItem}) when the item hook gives the click back with
     * {@link InteractionResult#TRY_WITH_EMPTY_HAND}; the default of {@code BlockBehaviour} does exactly that.
     * Returning {@code PASS} here would consume the click before the empty hand hook is reached, so the
     * plugin's screen could not be opened at all.
     */
    @Override
    public InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (!canOpenScreen(state, level, pos)) return InteractionResult.TRY_WITH_EMPTY_HAND;

        return openPluginMenu(level, pos, player);
    }

    /** Right-clicking a placed plugin that serves a machine opens its own tank page. */
    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (!canOpenScreen(state, level, pos)) return super.useWithoutItem(state, level, pos, player, hit);

        return openPluginMenu(level, pos, player);
    }

    /**
     * True while the player's click should open the plugin's screen instead of reaching Oritech.
     * <p>
     * Both sides have to agree without a value the other cannot see: the controller position of a claimed
     * addon is plain save data that never reaches a client, so this asks the two synced facts instead - the
     * neighbouring block state (an extender) and the {@code addon_used} flag Oritech's addon scan writes into
     * a claimed plugin. Both are true in either placement and false for a plugin on a wall.
     */
    private static boolean canOpenScreen(BlockState state, Level level, BlockPos pos) {
        if (isAttachedToExtender(state, level, pos)) return true;

        return state.hasProperty(MachineAddonBlock.ADDON_USED) && state.getValue(MachineAddonBlock.ADDON_USED);
    }

    /** True while the block this plugin was placed against is one of Oritech's extender hosts. */
    private static boolean isAttachedToExtender(BlockState state, Level level, BlockPos pos) {
        var hostPos = pos.relative(FaceAttachedHorizontalDirectionalBlock.getConnectedDirection(state).getOpposite());
        if (!level.isLoaded(hostPos)) return false;

        var host = level.getBlockState(hostPos);
        return host.is(BlockContent.MACHINE_EXTENDER.get())
                || host.is(BlockContent.POWER_BANK_ADDON_EXTENDER.get());
    }

    /**
     * Opens the plugin's own screen for a plugin that serves a machine, and reports {@code PASS} - i.e.
     * "leave this click to Oritech" - for every other placement.
     * <p>
     * The client only consumes the click (the server owns menus and tells the client about the one it
     * opened); the server resolves the machine it serves and sends it along with the menu, because the
     * client cannot look it up and the page needs it for its "no machine" state.
     */
    private static InteractionResult openPluginMenu(Level level, BlockPos pos, Player player) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof FluidProxyAddonBlockEntity plugin)) return InteractionResult.PASS;

        return PluginAddonMenus.openPluginMenu(level, pos, player, plugin.servedMachinePos());
    }
}
