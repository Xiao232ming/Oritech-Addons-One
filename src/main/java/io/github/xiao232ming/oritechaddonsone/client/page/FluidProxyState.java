package io.github.xiao232ming.oritechaddonsone.client.page;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.fluids.FluidStack;

import org.jetbrains.annotations.Nullable;

import io.github.xiao232ming.oritechaddonsone.block.entity.FluidTankInfo;
import io.github.xiao232ming.oritechaddonsone.block.entity.MachineTankLayout;
import io.github.xiao232ming.oritechaddonsone.menu.ExtensionAddonMenu;
import io.github.xiao232ming.oritechaddonsone.network.FluidProxyNetworking;

/**
 * Client side state of the Fluid Proxy page (流体栏代理): the tank list the server sent for one block, which
 * picker is open, and the one <em>request</em> this page is allowed to make.
 * <p>
 * The machine may be in a chunk the client has not loaded - the same reason the Item Proxy page asks for its
 * slot layout - so the tanks are a server snapshot, cached by the block position. The cache is keyed by
 * {@link GlobalPos} because a bare {@code BlockPos} is not a full identity: two dimensions can hold the same
 * coordinate, and a GUI opened in one must never show the other's machine.
 * <p>
 * <b>Nothing here sends on the render path.</b> {@link #tick} is driven from the screen's
 * {@code containerTick}, where it asks once when the page becomes visible and then every
 * {@link #REFRESH_TICKS} ticks, which keeps a running machine's gauges fresh without a packet per frame.
 * Everything else is presentation; the binding that really makes a face proxy a tank lives on the block
 * entity.
 */
public final class FluidProxyState {

    /** Ticks between two tank refreshes while the page is visible. */
    private static final int REFRESH_TICKS = 20;

    /** Face value that addresses the placed plugin's single selection. */
    public static final int PLACED_PLUGIN = FluidProxyNetworking.PLACED_PLUGIN;

    /** Tanks the server sent, keyed by block identity (dimension + position). */
    private static final Map<GlobalPos, TankView> TANKS = new HashMap<>();

    /** Position of the open picker, or {@code null}. */
    @Nullable
    private static BlockPos openPos;
    /** Face whose picker is open, or {@link #PLACED_PLUGIN}. */
    private static int openFace = PLACED_PLUGIN;

    /**
     * Tank the open picker has just bound, until the menu's data slot catches up; dropped with the picker,
     * for the same one-tick flicker reason as {@code ProxyPickerState#pendingSlot}.
     */
    @Nullable
    private static Integer pendingTank;

    /** True while the fluid page was visible last tick, so a page change asks at once. */
    private static boolean wasVisible;
    /** Ticks left until the next refresh. */
    private static int cooldown;

    private FluidProxyState() {
    }

    // ------------------------------------------------------------------ picker

    /** Opens the tank picker of one face (or of the placed plugin, for {@link #PLACED_PLUGIN}). */
    public static void open(BlockPos pos, int face) {
        openPos = pos;
        openFace = face;
        pendingTank = null;
    }

    /** Closes the picker (a click outside it, or the page going away). */
    public static void close() {
        openPos = null;
        openFace = PLACED_PLUGIN;
        pendingTank = null;
    }

    /** Remembers the tank just picked, so its cell appears selected in the same frame as the click. */
    public static void select(int tank) {
        pendingTank = tank;
    }

    /** The tank the open picker bound a moment ago, or {@code null}. */
    @Nullable
    public static Integer pendingTank() {
        return pendingTank;
    }

    /** True while a picker of this block is open. */
    public static boolean isOpen(BlockPos pos) {
        return openPos != null && openPos.equals(pos);
    }

    /** The face whose picker is open, or {@link #PLACED_PLUGIN}. Only meaningful while {@link #isOpen} is true. */
    public static int openFace() {
        return openFace;
    }

    /** Direction of a wire face value, or {@code null} for {@link #PLACED_PLUGIN} and out of range values. */
    @Nullable
    public static Direction faceOf(int face) {
        var values = Direction.values();
        return face >= 0 && face < values.length ? values[face] : null;
    }

    // ------------------------------------------------------------------ tank snapshot

    /**
     * What the server last sent for one block: the machine's tanks and the gauges the machine's own GUI
     * draws them in (see {@link MachineTankLayout}). Both travel together because the page repaints that
     * GUI, so a tank without its rectangle could not be drawn at all.
     */
    public record TankView(List<FluidTankInfo> tanks, List<MachineTankLayout.Gauge> gauges) {

        /** The gauge of the given tank, or {@code null} while the layout does not place it. */
        @Nullable
        public MachineTankLayout.Gauge gaugeOf(int tank) {
            for (var gauge : gauges) {
                if (gauge.tank() == tank) return gauge;
            }
            return null;
        }
    }

    /** Stores a snapshot the server sent, pairing the two parallel lists back into one tank list. */
    public static void putTanks(BlockPos pos, List<FluidStack> stacks, List<Integer> capacities,
            List<MachineTankLayout.Gauge> gauges) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;

        var tanks = new ArrayList<FluidTankInfo>(stacks.size());
        for (int i = 0; i < stacks.size(); i++) {
            var capacity = i < capacities.size() ? capacities.get(i) : 0;
            tanks.add(new FluidTankInfo(stacks.get(i), capacity));
        }
        TANKS.put(GlobalPos.of(level.dimension(), pos.immutable()), new TankView(List.copyOf(tanks), gauges));
    }

    /** The tanks last sent for this block, or {@code null} while the server has not answered yet. */
    @Nullable
    public static TankView view(BlockPos pos) {
        var level = Minecraft.getInstance().level;
        if (level == null) return null;
        return TANKS.get(GlobalPos.of(level.dimension(), pos));
    }

    // ------------------------------------------------------------------ refreshing

    /**
     * Ask for the tank list when the page becomes visible and then once per {@link #REFRESH_TICKS} ticks.
     * Called from the screen's container tick, never from a render pass.
     */
    public static void tick(ExtensionAddonMenu menu, boolean visible) {
        if (!visible || !menu.hasFluidProxy()) {
            wasVisible = false;
            return;
        }

        if (!wasVisible) {
            wasVisible = true;
            cooldown = 0;
        }
        if (cooldown > 0) {
            cooldown--;
            return;
        }

        cooldown = REFRESH_TICKS;
        ClientPacketDistributor.sendToServer(new FluidProxyNetworking.RequestTanks(menu.position()));
    }

    /** Drops the open picker and every cached tank list, called when the GUI closes. */
    public static void clear() {
        close();
        TANKS.clear();
        wasVisible = false;
        cooldown = 0;
    }
}
