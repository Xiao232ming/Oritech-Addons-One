package io.github.xiao232ming.oritechaddonsone.block;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.Nullable;

import io.github.xiao232ming.oritechaddonsone.block.entity.ExtensionAddonBlockEntity;
import io.github.xiao232ming.oritechaddonsone.block.entity.WirelessExtensionAddonBlockEntity;

/**
 * Opening the screen of a block that is shown by {@code ExtensionAddonMenu} - the plugin grid, the wireless
 * page and the two face pages of this mod.
 * <p>
 * It exists as one shared place because more than one block renders that menu: the wired
 * {@link ExtensionAddonBlock} and the wireless dock open it for themselves, and a transfer addon placed on
 * an Oritech machine extender opens its own block entity with the very same menu (see
 * {@link ExtensionTransferAddonBlock}). Copying the buffer layout into every opener would mean three places that have
 * to agree on what the client constructor reads, so the layout lives here once.
 */
public final class PluginAddonMenus {

    private PluginAddonMenus() {
    }

    /**
     * Opens the menu of the block entity at {@code pos} for this player, or reports that there is nothing to
     * open ({@link InteractionResult#PASS}) - a block that is shown by this menu but has no block entity.
     * <p>
     * Nothing is opened on the client: the server is the side that decides, and vanilla tells the client
     * about the menu it opened. The client still has to <b>consume</b> the click
     * ({@link InteractionResult#SUCCESS_SERVER}), because a PASS would let vanilla run the item in the hand -
     * placing the held block on the client only, which the server then never does.
     * <p>
     * No machine is sent along; a caller that has one writes it through
     * {@link #openPluginMenu(Level, BlockPos, Player, BlockPos)}.
     */
    public static InteractionResult openPluginMenu(Level level, BlockPos pos, Player player) {
        return openPluginMenu(level, pos, player, null);
    }

    /**
     * Opens the menu of the block entity at {@code pos} and tells the client which machine that block serves, or
     * reports that there is nothing to open ({@link InteractionResult#PASS}) - see
     * {@link #openPluginMenu(Level, BlockPos, Player)}.
     * <p>
     * The machine is the one the caller resolved <b>on the server</b>, and it travels with the menu for the same
     * reason the wireless dock's link does (see {@link #writeMenuData}): 传输插件's page draws a 3D model of that
     * machine, and neither the plugin's own block entity nor the extender behind it can answer the question on a
     * client, because the answer is built from controller offsets that are plain save data and never leave the
     * server. {@code null} is a real answer here - it means "this block serves no machine", which the page shows as
     * its "no machine" state.
     * <p>
     * No machine is passed explicitly; this overload resolves it from the block entity itself, so a caller cannot
     * forget it (see {@link #resolveServedMachine}).
     */
    public static InteractionResult openPluginMenu(Level level, BlockPos pos, Player player,
            @Nullable BlockPos servedMachine) {
        if (!(level.getBlockEntity(pos) instanceof ExtensionAddonBlockEntity blockEntity)) return InteractionResult.PASS;
        // The client has to consume the click too. Answering PASS lets it run the item in the hand - i.e. place
        // the held block - while the server only opens the screen, so the predicted block appears and is
        // corrected away again. SUCCESS_SERVER is exactly "the server did it, do not predict anything here".
        if (level.isClientSide()) return InteractionResult.SUCCESS_SERVER;
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.PASS;

        serverPlayer.openMenu(blockEntity,
                buffer -> writeMenuData(buffer, blockEntity, pos,
                        servedMachine != null ? servedMachine : resolveServedMachine(blockEntity)));
        return InteractionResult.SUCCESS;
    }

    /**
     * The machine a block serves, as the block entity itself reports it, or {@code null} while it serves none.
     * <p>
     * It is {@link ExtensionAddonBlockEntity#servedMachinePos()} and nothing narrower, and that is the whole point:
     * the answer has to be asked of <b>every</b> block that owns this menu, not only of 传输插件. A transfer plugin
     * stored in an Extension Addon is reached through the addon's own screen, so the <b>addon</b> is the block the
     * opener was handed - and a type II addon, which is the one that accepts the plugin, answers that question from
     * the controller offset Oritech's addon scan wrote into <em>it</em>, i.e. with the machine it hangs on. Narrowing
     * the question to the plugin's own class answered {@code null} there, and the addon's transfer page then claimed
     * "the machine this plugin serves is not loaded" about the machine standing right next to it.
     * <p>
     * It is a server side answer: the controller offset is plain save data and never leaves the server, which is
     * why the value travels with the menu instead of being looked up on the client (see
     * {@link ExtensionAddonMenu#transferMachinePos()}).
     * <p>
     * It exists so that a caller which has no machine to pass still sends the right one, instead of sending
     * {@code null} and making the client draw an empty page for a block that does serve something.
     */
    @Nullable
    private static BlockPos resolveServedMachine(ExtensionAddonBlockEntity blockEntity) {
        return blockEntity.servedMachinePos();
    }

    /**
     * Writes the layout every opener of this menu has to send, in the one place the client constructor reads it
     * (see {@code ExtensionAddonMenu(int, Inventory, RegistryFriendlyByteBuf)}).
     * <p>
     * It is a method rather than duplicated calls so a block that opens this menu for itself cannot drift from the
     * client's expectation. What is sent is only what the client cannot look up in its own level:
     * <ul>
     *     <li>the position and the slot count of the block entity,</li>
     *     <li>whether the block holds a destroy addon, which decides whether the layout reserves the room the
     *     销毁 page draws its tanks in - the client cannot answer that before its menu slots have synced (see
     *     {@code ExtensionAddonLayout#destroyPage()}),</li>
     *     <li>the machine a wireless dock is linked to, or nothing (the wired addons and the plugins are never
     *     linked),</li>
     *     <li>the machine the block serves - 传输插件's page draws it - which the caller resolved on the server,</li>
     *     <li>the name of the connected machine, resolved on the server as well: a client whose copy of that chunk
     *     is unloaded cannot look the block up itself.</li>
     * </ul>
     */
    public static void writeMenuData(RegistryFriendlyByteBuf buffer, ExtensionAddonBlockEntity blockEntity,
            BlockPos pos, @Nullable BlockPos servedMachine) {
        // The slot count is configurable, so the client needs it to build the matching layout.
        buffer.writeBlockPos(pos);
        buffer.writeVarInt(blockEntity.getContainerSize());
        // and the room the destroy page needs is only reserved for a block that really holds one
        buffer.writeBoolean(blockEntity.hasDestroyAddon());
        // wired addons are never linked, but the menu reads this field for both variants
        writeOptionalPos(buffer, null);
        // the machine 传输插件's page renders, or nothing while this block serves none
        writeOptionalPos(buffer, servedMachine);
        // name of the machine this addon is attached to, resolved here on the server (see
        // ExtensionAddonBlockEntity#connectedMachineNameKey)
        var nameKey = blockEntity.connectedMachineNameKey();
        buffer.writeUtf(nameKey == null ? "" : nameKey);
    }

    /**
     * Opens the menu of a wireless extension dock: it writes the same layout as
     * {@link #writeMenuData(RegistryFriendlyByteBuf, ExtensionAddonBlockEntity, BlockPos, BlockPos)} and the one
     * field only a dock has in front of it - the machine it is linked to.
     * <p>
     * The dock is the reason the layout lives here: it opened its menu with its own copy of the buffer before, so
     * every field added for a page had to be added twice. Both openers now write the shared part with the same
     * code, and only the link stays the dock's own.
     */
    public static InteractionResult openDockMenu(Level level, BlockPos pos, Player player) {
        if (!(level.getBlockEntity(pos) instanceof WirelessExtensionAddonBlockEntity dock)) return InteractionResult.PASS;
        // Same two sides agreement as openPluginMenu: the client must not fall through to placing the held block.
        if (level.isClientSide()) return InteractionResult.SUCCESS_SERVER;
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.PASS;

        serverPlayer.openMenu(dock, buffer -> {
            buffer.writeBlockPos(pos);
            buffer.writeVarInt(dock.getContainerSize());
            // the room the destroy page needs, sent for the same reason as the slot count (see #writeMenuData)
            buffer.writeBoolean(dock.hasDestroyAddon());
            // the GUI shows which machine this dock is linked to, so the link goes along with the menu
            writeOptionalPos(buffer, dock.linkedMachine());
            // and the machine this dock serves, which 传输插件's page draws while one of those is stored
            writeOptionalPos(buffer, dock.servedMachinePos());
            // then the name of the linked machine, resolved here on the server: a client that has its chunk
            // unloaded cannot look the block up itself (see connectedMachineNameKey)
            var nameKey = dock.connectedMachineNameKey();
            buffer.writeUtf(nameKey == null ? "" : nameKey);
        });
        return InteractionResult.SUCCESS;
    }

    /** Writes an optional block position as a presence flag plus the position, as the menu expects it. */
    private static void writeOptionalPos(RegistryFriendlyByteBuf buffer, @Nullable BlockPos pos) {
        buffer.writeBoolean(pos != null);
        if (pos != null) {
            buffer.writeBlockPos(pos);
        }
    }
}
