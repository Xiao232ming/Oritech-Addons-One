package io.github.xiao232ming.oritechaddonsone.network;

import java.util.ArrayList;
import java.util.List;

import dev.architectury.fluid.FluidStack;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import rearth.oritech.api.networking.NetworkManager;

import org.jetbrains.annotations.Nullable;

import io.github.xiao232ming.oritechaddonsone.block.entity.ExtensionAddonBlockEntity;
import io.github.xiao232ming.oritechaddonsone.block.entity.FluidProxyAddonBlockEntity;
import io.github.xiao232ming.oritechaddonsone.block.entity.FluidTankInfo;
import io.github.xiao232ming.oritechaddonsone.block.entity.MachineTankLayout;
import io.github.xiao232ming.oritechaddonsone.menu.ExtensionAddonMenu;

/**
 * The packets of the Fluid Proxy page (流体栏代理) and of the placed 流体栏代理插件.
 * <p>
 * Both uses edit the same thing - which machine tank is proxied - but they store it in different places,
 * so one packet shape serves both: a <b>negative face</b> means the placed plugin's single selected tank,
 * a face means one face of an Extension Addon.
 * <ul>
 *     <li>{@link RequestTanks} - the player opened the page; the server answers with
 *     {@link TankSnapshot}, the machine's tanks, so the client can draw them without the machine's block
 *     entity being loaded,</li>
 *     <li>{@link BindTank} - the player picked a tank,</li>
 *     <li>{@link ClearTank} - the player cleared the selection.</li>
 * </ul>
 * Every C2S packet is checked against the menu the player has open, in the same three steps as
 * {@code ProxyNetworking}: the menu class, the position it belongs to, and {@code stillValid}. The server
 * then re-checks the tank against the machine, so a stale client can never point at a tank that is gone.
 */
public final class FluidProxyNetworking {

    /** Face value that addresses the placed plugin's single selection instead of a face of an addon. */
    public static final int PLACED_PLUGIN = -1;

    private FluidProxyNetworking() {
    }

    /** Registers the four packets with Oritech's loader neutral network facade. */
    public static void register() {
        NetworkManager.registerToServer(BindTank.TYPE, BindTank.CODEC, BindTank::handle);
        NetworkManager.registerToServer(RequestTanks.TYPE, RequestTanks.CODEC, RequestTanks::handle);
        NetworkManager.registerToServer(ClearTank.TYPE, ClearTank.CODEC, ClearTank::handle);
        NetworkManager.registerToClient(TankSnapshot.TYPE, TankSnapshot.CODEC, TankSnapshot::handle);
    }

    // ------------------------------------------------------------------ client -> server

    /** Points one face of an addon, or the placed plugin, at one tank of the machine. */
    public record BindTank(BlockPos pos, int face, int tank) implements CustomPacketPayload {

        public static final Type<BindTank> TYPE = new Type<>(PayloadIds.id("fluid_proxy_bind_tank"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BindTank> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, BindTank::pos,
                ByteBufCodecs.VAR_INT, BindTank::face,
                ByteBufCodecs.VAR_INT, BindTank::tank,
                BindTank::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(BindTank packet, Player player, RegistryAccess registryAccess) {
            if (!(player instanceof ServerPlayer serverPlayer)) return;

            // only the menu opened on this block, and still in reach, may bind one of its tanks
            if (!(serverPlayer.containerMenu instanceof ExtensionAddonMenu menu)
                    || !menu.position().equals(packet.pos())
                    || !menu.stillValid(serverPlayer)) {
                return;
            }

            if (!(serverPlayer.level().getBlockEntity(packet.pos()) instanceof ExtensionAddonBlockEntity addon)) {
                return;
            }

            if (packet.face() == PLACED_PLUGIN) {
                if (!(addon instanceof FluidProxyAddonBlockEntity plugin)) return;
                if (packet.tank() < 0 || packet.tank() >= plugin.tankCount()) return;

                plugin.selectTank(packet.tank());
                return;
            }

            var face = faceOf(packet.face());
            if (face == null || !addon.canProxyFluids()) return;
            if (packet.tank() < 0 || packet.tank() >= addon.fluidProxyTankCount()) return;

            addon.bindFluidProxyFace(face, packet.tank());
        }
    }

    /** Asks the server for the tank list of the machine the block works on. */
    public record RequestTanks(BlockPos pos) implements CustomPacketPayload {

        public static final Type<RequestTanks> TYPE = new Type<>(PayloadIds.id("fluid_proxy_tank_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RequestTanks> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, RequestTanks::pos,
                RequestTanks::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(RequestTanks packet, Player player, RegistryAccess registryAccess) {
            if (!(player instanceof ServerPlayer serverPlayer)) return;

            // the tank list belongs to the open page: a player without this block's menu gets nothing back
            if (!(serverPlayer.containerMenu instanceof ExtensionAddonMenu menu)
                    || !menu.position().equals(packet.pos())
                    || !menu.stillValid(serverPlayer)) {
                return;
            }

            if (!(serverPlayer.level().getBlockEntity(packet.pos()) instanceof ExtensionAddonBlockEntity addon)) {
                return;
            }
            // the page only exists while the block may proxy fluids at all
            if (!addon.canProxyFluids() && !(addon instanceof FluidProxyAddonBlockEntity)) return;

            var tanks = addon.fluidTankSnapshot();
            NetworkManager.sendPlayerHandle(
                    new TankSnapshot(packet.pos(), stacks(tanks), capacities(tanks), addon.fluidTankLayout()),
                    serverPlayer);
        }
    }

    /** Clears the selection of one face, or of the placed plugin. */
    public record ClearTank(BlockPos pos, int face) implements CustomPacketPayload {

        public static final Type<ClearTank> TYPE = new Type<>(PayloadIds.id("fluid_proxy_clear_tank"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ClearTank> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, ClearTank::pos,
                ByteBufCodecs.VAR_INT, ClearTank::face,
                ClearTank::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(ClearTank packet, Player player, RegistryAccess registryAccess) {
            if (!(player instanceof ServerPlayer serverPlayer)) return;

            if (!(serverPlayer.containerMenu instanceof ExtensionAddonMenu menu)
                    || !menu.position().equals(packet.pos())
                    || !menu.stillValid(serverPlayer)) {
                return;
            }

            if (!(serverPlayer.level().getBlockEntity(packet.pos()) instanceof ExtensionAddonBlockEntity addon)) {
                return;
            }

            if (packet.face() == PLACED_PLUGIN) {
                if (addon instanceof FluidProxyAddonBlockEntity plugin) plugin.clearTank();
                return;
            }

            var face = faceOf(packet.face());
            if (face != null) addon.unbindFluidProxyFace(face);
        }
    }

    // ------------------------------------------------------------------ server -> client

    /**
     * The tanks of the machine plus where the machine's own GUI draws them: the fluid and the capacity of
     * every tank in two parallel lists, and one {@link MachineTankLayout.Gauge} per tank in the GUI
     * coordinates of that machine.
     * <p>
     * The gauges travel with the snapshot because they are the layout of the <b>machine</b> - Oritech keeps
     * it in the machine's screen handler, which only the server side of this addon can look a block up for -
     * and the page repaints the machine's GUI rather than a grid of its own. An empty tank travels as
     * {@link FluidStack#empty()}; its capacity is still sent, so the client can draw an empty gauge of the
     * right size.
     */
    public record TankSnapshot(BlockPos pos, List<FluidStack> stacks, List<Integer> capacities,
            List<MachineTankLayout.Gauge> gauges) implements CustomPacketPayload {

        public static final Type<TankSnapshot> TYPE = new Type<>(PayloadIds.id("fluid_proxy_tank_snapshot"));

        /** One gauge: its tank and the rectangle the machine's GUI draws that tank in. */
        public static final StreamCodec<RegistryFriendlyByteBuf, MachineTankLayout.Gauge> GAUGE_CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.VAR_INT, MachineTankLayout.Gauge::tank,
                        ByteBufCodecs.VAR_INT, MachineTankLayout.Gauge::x,
                        ByteBufCodecs.VAR_INT, MachineTankLayout.Gauge::y,
                        ByteBufCodecs.VAR_INT, MachineTankLayout.Gauge::width,
                        ByteBufCodecs.VAR_INT, MachineTankLayout.Gauge::height,
                        MachineTankLayout.Gauge::new);

        public static final StreamCodec<RegistryFriendlyByteBuf, TankSnapshot> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, TankSnapshot::pos,
                NetworkManager.FLUID_STACK_STREAM_CODEC.apply(ByteBufCodecs.list()), TankSnapshot::stacks,
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), TankSnapshot::capacities,
                GAUGE_CODEC.apply(ByteBufCodecs.list()), TankSnapshot::gauges,
                TankSnapshot::new);

        public TankSnapshot(BlockPos pos, List<FluidStack> stacks, List<Integer> capacities,
                List<MachineTankLayout.Gauge> gauges) {
            this.pos = pos;
            this.stacks = List.copyOf(stacks);
            this.capacities = List.copyOf(capacities);
            this.gauges = List.copyOf(gauges);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(TankSnapshot packet, Level level, RegistryAccess registryAccess) {
            ClientHandler.deliver(packet.pos(), packet.stacks(), packet.capacities(), packet.gauges());
        }
    }

    // ------------------------------------------------------------------ helpers

    /** Direction of a wire value, or {@code null} while it is out of range (never trust the client). */
    @Nullable
    private static Direction faceOf(int index) {
        var values = Direction.values();
        return index >= 0 && index < values.length ? values[index] : null;
    }

    /** Capacities of a snapshot, clamped to what the packet's var-int list can carry. */
    private static List<Integer> capacities(List<FluidTankInfo> tanks) {
        var capacities = new ArrayList<Integer>(tanks.size());
        for (var tank : tanks) {
            capacities.add((int) Math.min(Integer.MAX_VALUE, Math.max(0L, tank.capacity())));
        }
        return capacities;
    }

    /** Fluids of a snapshot, in the tank order. */
    private static List<FluidStack> stacks(List<FluidTankInfo> tanks) {
        return tanks.stream().map(FluidTankInfo::stack).toList();
    }

    /**
     * Client side hook, implemented in the client only package. It is kept behind a mutable holder that
     * defaults to a no-op, so a dedicated server can load this class without ever touching a client class.
     */
    public interface ClientHandler {
        void tanks(BlockPos pos, List<FluidStack> stacks, List<Integer> capacities,
                List<MachineTankLayout.Gauge> gauges);

        /** Hands the snapshot to the installed handler (no-op on a dedicated server). */
        static void deliver(BlockPos pos, List<FluidStack> stacks, List<Integer> capacities,
                List<MachineTankLayout.Gauge> gauges) {
            clientHandler.tanks(pos, stacks, capacities, gauges);
        }
    }

    /** Replaced by the client setup; stays a no-op on a dedicated server. */
    private static ClientHandler clientHandler = (pos, stacks, capacities, gauges) -> {
    };

    public static void setClientHandler(ClientHandler handler) {
        clientHandler = handler;
    }
}
