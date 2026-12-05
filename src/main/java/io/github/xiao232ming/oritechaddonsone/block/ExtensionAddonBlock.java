package io.github.xiao232ming.oritechaddonsone.block;

import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import rearth.oritech.block.blocks.addons.MachineAddonBlock;
import rearth.oritech.config.OritechStartupConfig;

import io.github.xiao232ming.oritechaddonsone.block.entity.ExtensionAddonBlockEntity;

/**
 * The Extension Addon block: an Oritech machine plugin that looks like a slab (half block)
 * and holds up to five stacks of other Oritech plugins in its own inventory.
 * <p>
 * It can be placed in two orientations, like a slab can:
 * <ul>
 *     <li>clicking the <b>side</b> of a block places it standing upright (vertical half block,
 *     rotated to the player's look direction),</li>
 *     <li>clicking the <b>top</b> or <b>bottom</b> of a block places it lying flat
 *     (lower or upper half block).</li>
 * </ul>
 */
public class ExtensionAddonBlock extends MachineAddonBlock {

    /** Used for the standing orientation: which half of the block the slab occupies. */
    public static final EnumProperty<Direction> HORIZONTAL_FACING = BlockStateProperties.HORIZONTAL_FACING;

    /** How the slab is oriented. */
    public enum Placement implements StringRepresentable {
        /** Standing upright against a side; {@link #HORIZONTAL_FACING} decides which half. */
        VERTICAL("vertical"),
        /** Lying flat, occupying the lower half of the block. */
        BOTTOM("bottom"),
        /** Lying flat, occupying the upper half of the block. */
        TOP("top");

        private final String name;

        Placement(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return this.name;
        }
    }

    public static final EnumProperty<Placement> PLACEMENT = EnumProperty.create("placement", Placement.class);

    /**
     * True while a control unit (redstone) plugin is stored inside.
     * <p>
     * This is a block state on purpose: Oritech decides whether a machine shows its redstone panel on the
     * <b>client</b>, by looking at the blocks in the machine's addon slots
     * ({@code UpgradableOritechScreenHandler#showRedstoneAddon}). A block entity inventory is not synced
     * to the client, but block states are, so the flag has to live here.
     */
    public static final BooleanProperty HAS_CONTROL_UNIT = BooleanProperty.create("control_unit");

    /**
     * True while the active acceptor plugin model is drawn on top of this block: an acceptor plugin is
     * stored, the machine has taken this addon as one of its own, and an energy cable is connected to it.
     * <p>
     * A block state for the same reason as {@link #HAS_CONTROL_UNIT}: the model loader picks the overlay
     * from the (synced) block state, while the plugin inventory it is derived from is not synced to the
     * client. The value is maintained by {@code ExtensionAddonBlockEntity#updateEnergyInputState()}.
     * <p>
     * The overlay itself is {@code oritechaddonsone:block/acceptor_overlay}: Oritech's acceptor addon model
     * cut down to the part this block's slab does not cover, so only what can be seen is drawn.
     */
    public static final BooleanProperty ENERGY_INPUT = BooleanProperty.create("energy_input");

    private final ExtensionAddonType type;

    public ExtensionAddonBlock(Properties properties, AddonSettings addonSettings, ExtensionAddonType type) {
        super(properties, addonSettings);
        this.type = type;

        // The flag has to be defaulted explicitly: an unregistered boolean property defaults to true (its
        // first possible value), so without this every freshly placed or loaded addon claims a stored
        // control unit and the machine shows its redstone panel without one. Same reason
        // WirelessExtensionAddonBlock registers its own control unit flag as false. The overlay flag is
        // defaulted the same way, so a block saved by an older version of this mod draws no overlay.
        registerDefaultState(defaultBlockState()
                .setValue(HAS_CONTROL_UNIT, false)
                .setValue(ENERGY_INPUT, false));
    }

    /** Which Extension Addon this block is (decides slot count, accepted plugins and GUI). */
    public ExtensionAddonType getType() {
        return type;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PLACEMENT);
        builder.add(HORIZONTAL_FACING);
        builder.add(HAS_CONTROL_UNIT);
        builder.add(ENERGY_INPUT);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = defaultBlockState();
        var clickedFace = context.getClickedFace();

        if (clickedFace.getAxis().isHorizontal()) {
            // Placed against a side: stand the slab up, on the side the player is looking at
            // (i.e. against the machine in front of them).
            return state.setValue(PLACEMENT, Placement.VERTICAL)
                    .setValue(HORIZONTAL_FACING, context.getHorizontalDirection());
        }

        // Placed on top of or below a block: lay the slab flat, like a vanilla slab.
        return state.setValue(PLACEMENT, clickedFace == Direction.DOWN ? Placement.TOP : Placement.BOTTOM);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        if (state.getValue(PLACEMENT) != Placement.VERTICAL) return state;
        return state.setValue(HORIZONTAL_FACING, rotation.rotate(state.getValue(HORIZONTAL_FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        if (state.getValue(PLACEMENT) != Placement.VERTICAL) return state;
        return state.setValue(HORIZONTAL_FACING, mirror.mirror(state.getValue(HORIZONTAL_FACING)));
    }

    /** Standing: full height, half of the block in the horizontal plane. Flat: half height. */
    private static VoxelShape slabShape(BlockState state) {
        return switch (state.getValue(PLACEMENT)) {
            case BOTTOM -> Block.box(0, 0, 0, 16, 8, 16);
            case TOP -> Block.box(0, 8, 0, 16, 16, 16);
            case VERTICAL -> switch (state.getValue(HORIZONTAL_FACING)) {
                case NORTH -> Block.box(0, 0, 0, 16, 16, 8);
                case SOUTH -> Block.box(0, 0, 8, 16, 16, 16);
                case WEST -> Block.box(0, 0, 0, 8, 16, 16);
                case EAST -> Block.box(8, 0, 0, 16, 16, 16);
                default -> Shapes.block();
            };
        };
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // Same startup option as Oritech's own addon blocks: with tight hitboxes disabled the full block
        // is clickable, even though the model is a slab.
        if (!OritechStartupConfig.tightMachineAddonHitboxes.get()) {
            return super.getShape(state, level, pos, context);
        }

        return slabShape(state);
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return getShape(state, level, pos, context);
    }

    @Override
    public Class<? extends BlockEntity> getBlockEntityType() {
        return ExtensionAddonBlockEntity.class;
    }

    /**
     * The stored control unit's comparator output leaves the addon through its own block, exactly like it
     * leaves Oritech's control unit block: output modes are read by a comparator next to this block, while
     * {@code INPUT_CONTROL} simply reports zero.
     */
    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
        return ExtensionAddonBlockSupport.analogOutput(level, pos);
    }

    /**
     * Server ticker that keeps re-reading the redstone state.
     * <p>
     * {@link #neighborChanged} alone is not enough: this block is a slab, so a lever is easily placed on
     * the machine next to it instead of on the block itself, and then this block never receives a
     * neighbour update. Polling covers every placement (lever on this block, on the machine, or dust).
     */
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
            BlockEntityType<T> type) {
        if (level.isClientSide()) return null;
        return (tickLevel, pos, tickState, blockEntity) -> {
            if (!(blockEntity instanceof ExtensionAddonBlockEntity pluginEntity)) return;

            // Nothing to poll while no control unit, transfer plugin or anchor is present - the common
            // case for a freshly placed addon, and the ticker runs for every addon every tick.
            if (pluginEntity.needsServerTick()) {
                pluginEntity.serverTickRedstone();
                // faces of the transfer page whose automation is on move their items here
                pluginEntity.serverTickTransfer();
            }
            // settles the overlay flag of a block that was loaded before its neighbours were (see onLoad)
            pluginEntity.serverTickEnergyInput();
        };
    }

    /**
     * Picks up redstone changes at this block, like Oritech's own control unit plugin does: while a
     * control unit plugin is stored inside, the signal at this block controls the connected machine
     * (it is turned off while powered).
     */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, Orientation orientation,
            boolean movedByPiston) {
        super.neighborChanged(state, level, pos, block, orientation, movedByPiston);
        ExtensionAddonBlockSupport.applySignalAt(level, pos);

        // A pipe next to this block could have connected or disconnected: that decides whether the active
        // acceptor plugin model is drawn (see ENERGY_INPUT).
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof ExtensionAddonBlockEntity addon) {
            addon.refreshEnergyInput();
        }
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        var opened = PluginAddonMenus.openPluginMenu(level, pos, player);
        return opened == InteractionResult.PASS ? super.useWithoutItem(state, level, pos, player, hit) : opened;
    }

    @Override
    public InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        var opened = PluginAddonMenus.openPluginMenu(level, pos, player);
        return opened == InteractionResult.PASS ? super.useItemOn(stack, state, level, pos, player, hand, hit) : opened;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        // Drop everything stored inside (including slots that are currently disabled by the config, and
        // the reserved single item slot of the wireless page), so nothing is lost when the block is mined.
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof ExtensionAddonBlockEntity blockEntity) {
            // If this addon disabled the machine through a stored control unit, hand the machine back
            // first - the block entity is gone afterwards and nothing else would release it.
            blockEntity.releaseRedstoneOnRemoval();

            ExtensionAddonBlockSupport.dropStored(level, pos, blockEntity);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public void addToTooltip(Item.TooltipContext context, Consumer<Component> consumer, TooltipFlag flag,
            DataComponentGetter components) {
        // Same behaviour as Oritech's own addon items: the description only appears while Ctrl is held.
        ExtensionAddonBlockSupport.addTooltip(consumer, () -> appendDetails(consumer));
    }

    /** All detail lines of this plugin type, shown while Ctrl is held. */
    public void appendDetails(Consumer<Component> consumer) {
        var key = "tooltip.oritechaddonsone." + type.id();

        ExtensionAddonBlockSupport.appendTypeDetails(consumer, key, type);

        consumer.accept(Component.translatable(key + ".splicer").withStyle(ChatFormatting.DARK_RED));
    }
}
