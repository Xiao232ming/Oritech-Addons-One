package io.github.xiao232ming.oritechaddonsone.block.entity;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.jetbrains.annotations.Nullable;

import rearth.oritech.block.base.entity.UpgradableGeneratorBlockEntity;
import rearth.oritech.block.entity.generators.SteamEngineEntity;
import rearth.oritech.block.entity.processing.CentrifugeBlockEntity;
import rearth.oritech.block.entity.processing.RefineryBlockEntity;
import rearth.oritech.block.entity.processing.TaintedRefineryBlockEntity;
import rearth.oritech.util.ScreenProvider;
import rearth.oritech.util.ScreenProvider.BarConfiguration;

/**
 * Where the machine's own GUI draws the tanks a fluid proxy addon can address, in that GUI's coordinate
 * system.
 * <p>
 * The Fluid Proxy page repaints the machine's GUI instead of the generic tank grid it used to draw, so the
 * gauges have to land on the rectangles the machine itself uses. Oritech keeps those rectangles in the
 * <b>screen handlers</b> of the machines ({@code RefineryScreenHandler}, {@code CentrifugeScreenHandler},
 * ...), not on the block entities, so they cannot be asked for at runtime and are copied here: each entry
 * below names the screen handler it mirrors, which is the one place to re-check when Oritech moves a bar.
 * <p>
 * The page offers the tanks of the machine's own list - its GUI tanks when it has more than one, otherwise
 * the slots of its internal storage (see {@link MachineFaceStorage#machineProxyFluidStorage}), which is
 * also the index space {@link TankProxyStorage} and {@link MachineFaceFluidStorage} work in. For a machine
 * whose GUI shows its tanks in a different order than the proxy lists them, the entry below is what puts
 * each gauge on its tank: the refinery lists input, output and its two chambers, exactly the order its
 * screen draws them, while the steam engine lists its output first.
 * <p>
 * A machine that is not in the table keeps the layout Oritech gives every machine by default: the first
 * gauge at {@link ScreenProvider#getFluidConfiguration()} and every further one a gap to its left, which is
 * how Oritech itself places a second bar (see {@code SteamEngineScreenHandler#getBoilerOutConfig}).
 */
public final class MachineTankLayout {

    /**
     * Oritech's default fluid bar ({@code ScreenProvider#getFluidConfiguration}), used while the machine
     * does not answer a screen provider at all.
     */
    private static final BarConfiguration DEFAULT_BAR = new BarConfiguration(147, 6, 21, 74);

    /** Gap Oritech keeps between two bars it lays out itself (see {@code SteamEngineScreenHandler}). */
    private static final int BAR_GAP = 8;

    /**
     * The other three bars of {@code RefineryScreenHandler}: the machine's own output tank and the two
     * chambers a player upgrades it with ({@code OUTPUT_A/B/C_CONFIG}).
     */
    private static final BarConfiguration REFINERY_OUTPUT = new BarConfiguration(92, 6, 21, 74);
    private static final BarConfiguration REFINERY_CHAMBER_A = new BarConfiguration(119, 6, 21, 74);
    private static final BarConfiguration REFINERY_CHAMBER_B = new BarConfiguration(146, 6, 21, 74);
    /** Output bar of {@code TaintedRefineryScreenHandler}. */
    private static final BarConfiguration TAINTED_REFINERY_OUTPUT = new BarConfiguration(67, 28, 18, 52);
    /** Input bar of {@code CentrifugeScreenHandler}. */
    private static final BarConfiguration CENTRIFUGE_INPUT = new BarConfiguration(28, 6, 21, 74);

    /**
     * Boiler bars of {@code UpgradableOritechScreenHandler#addFluidDisplay}: water in, steam out, drawn next
     * to the energy bar while the machine is making steam.
     */
    private static final BarConfiguration BOILER_INPUT = new BarConfiguration(8, 24, 16, 54);
    private static final BarConfiguration BOILER_OUTPUT = new BarConfiguration(27, 24, 16, 54);

    private MachineTankLayout() {
    }

    /**
     * One tank gauge of a machine GUI: which tank it shows and the rectangle it is drawn in, relative to
     * the GUI's top left corner.
     */
    public record Gauge(int tank, int x, int y, int width, int height) {

        /** True while the given GUI relative position is on this gauge. */
        public boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        }
    }

    /**
     * The gauges of {@code machineCount} tanks of the machine at {@code machinePos}, in tank order, or an
     * empty list while the machine cannot be resolved.
     * <p>
     * The list has exactly one gauge per tank: a table entry for a tank the machine no longer has is
     * dropped, and a tank the table does not place falls back to the default layout, so a changed tank
     * count can never leave a tank unpickable.
     */
    public static List<Gauge> of(@Nullable Level level, @Nullable BlockPos machinePos, int machineCount) {
        if (level == null || machinePos == null || machineCount <= 0) return List.of();
        // no chunk lookup: the caller resolved the machine's storage a moment ago, this is only its GUI
        var machine = level.isLoaded(machinePos) ? level.getBlockEntity(machinePos) : null;

        var placed = tableOf(machine);
        var gauges = new ArrayList<Gauge>(machineCount);
        var seen = new BitSet(machineCount);

        for (var gauge : placed) {
            if (gauge.tank() < 0 || gauge.tank() >= machineCount || seen.get(gauge.tank())) continue;
            seen.set(gauge.tank());
            gauges.add(gauge);
        }

        if (gauges.size() < machineCount) {
            var config = configOf(machine);
            for (int tank = 0; tank < machineCount; tank++) {
                if (seen.get(tank)) continue;
                gauges.add(defaultGauge(config, tank));
            }
        }

        gauges.sort((left, right) -> Integer.compare(left.tank(), right.tank()));
        return List.copyOf(gauges);
    }

    /**
     * The gauges Oritech's own screen handler of that machine draws, or an empty list for a machine without
     * one. Every rectangle is the one the named handler passes to {@code DisplayDataSource.CreateFluid}.
     */
    private static List<Gauge> tableOf(@Nullable BlockEntity machine) {
        if (machine instanceof RefineryBlockEntity) {
            // the machine lists input, output and its two chambers, the same order its screen draws them
            return List.of(gaugeAt(0, configOf(machine)), gaugeAt(1, REFINERY_OUTPUT),
                    gaugeAt(2, REFINERY_CHAMBER_A), gaugeAt(3, REFINERY_CHAMBER_B));
        }
        if (machine instanceof TaintedRefineryBlockEntity) {
            return List.of(gaugeAt(0, configOf(machine)), gaugeAt(1, TAINTED_REFINERY_OUTPUT));
        }
        if (machine instanceof CentrifugeBlockEntity) {
            return List.of(gaugeAt(0, CENTRIFUGE_INPUT), gaugeAt(1, configOf(machine)));
        }
        // before UpgradableGeneratorBlockEntity: a steam engine is one of those as well. Its machine lists
        // its output first and its input second, which is the order its screen draws them in.
        if (machine instanceof SteamEngineEntity) {
            var config = configOf(machine);
            return List.of(gaugeAt(0, config), gaugeAt(1, steamEngineInput(config)));
        }
        if (machine instanceof UpgradableGeneratorBlockEntity generator && generator.isProducingSteam) {
            return List.of(gaugeAt(0, BOILER_INPUT), gaugeAt(1, BOILER_OUTPUT));
        }
        return List.of();
    }

    /** The bar configuration the machine advertises, or Oritech's default while it has none. */
    private static BarConfiguration configOf(@Nullable BlockEntity machine) {
        return machine instanceof ScreenProvider provider ? provider.getFluidConfiguration() : DEFAULT_BAR;
    }

    /** Input bar of a steam engine: one bar plus a gap to the left of its output bar (its own handler). */
    private static BarConfiguration steamEngineInput(BarConfiguration output) {
        return new BarConfiguration(output.x() - output.width() - BAR_GAP, output.y(),
                output.width(), output.height());
    }

    /** Oritech's default placement: the given bar, or a copy of it one bar gap further left per tank. */
    private static Gauge defaultGauge(BarConfiguration config, int tank) {
        var x = Math.max(0, config.x() - tank * (config.width() + BAR_GAP));
        return new Gauge(tank, x, config.y(), config.width(), config.height());
    }

    /** The gauge of a {@link BarConfiguration}, in the tank it starts at. */
    private static Gauge gaugeAt(int tank, BarConfiguration config) {
        return new Gauge(tank, config.x(), config.y(), config.width(), config.height());
    }
}
