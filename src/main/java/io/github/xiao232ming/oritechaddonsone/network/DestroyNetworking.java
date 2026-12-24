package io.github.xiao232ming.oritechaddonsone.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import io.github.xiao232ming.oritechaddonsone.addon.DestroySettings;
import io.github.xiao232ming.oritechaddonsone.addon.DestroySettingsHost;
import io.github.xiao232ming.oritechaddonsone.menu.ExtensionAddonMenu;

/** Packets that keep the destroy page in sync with the destroy settings that the server owns. */
public final class DestroyNetworking {

    private DestroyNetworking() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(RequestState.TYPE, RequestState.CODEC, RequestState::handle);
        registrar.playToServer(SetSettings.TYPE, SetSettings.CODEC, SetSettings::handle);
        registrar.playToClient(State.TYPE, State.CODEC, State::handle);
    }

    public record RequestState(BlockPos pos) implements CustomPacketPayload {
        public static final Type<RequestState> TYPE = new Type<>(PayloadIds.id("destroy_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RequestState> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, RequestState::pos, RequestState::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(RequestState packet, IPayloadContext context) {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (!(player.containerMenu instanceof ExtensionAddonMenu menu)
                    || !menu.position().equals(packet.pos()) || !menu.stillValid(player)) return;
            if (!(player.level().getBlockEntity(packet.pos()) instanceof DestroySettingsHost host)
                    || !host.hasDestroyAddon()) return;
            context.reply(new State(packet.pos(), host.destroySettings()));
        }
    }

    public record SetSettings(BlockPos pos, DestroySettings settings) implements CustomPacketPayload {
        public static final Type<SetSettings> TYPE = new Type<>(PayloadIds.id("destroy_set"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SetSettings> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, SetSettings::pos,
                DestroySettings.CODEC, SetSettings::settings,
                SetSettings::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(SetSettings packet, IPayloadContext context) {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (!(player.containerMenu instanceof ExtensionAddonMenu menu)
                    || !menu.position().equals(packet.pos()) || !menu.stillValid(player)) return;
            if (!(player.level().getBlockEntity(packet.pos()) instanceof DestroySettingsHost host)
                    || !host.hasDestroyAddon()) return;
            host.setDestroySettings(packet.settings());
            context.reply(new State(packet.pos(), host.destroySettings()));
        }
    }

    public record State(BlockPos pos, DestroySettings settings) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(PayloadIds.id("destroy_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, State::pos,
                DestroySettings.CODEC, State::settings,
                State::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(State packet, IPayloadContext context) {
            ClientHandler.deliver(packet.pos(), packet.settings());
        }
    }

    public interface ClientHandler {
        void state(BlockPos pos, DestroySettings settings);

        static void deliver(BlockPos pos, DestroySettings settings) {
            clientHandler.state(pos, settings);
        }
    }

    private static ClientHandler clientHandler = (pos, settings) -> {
    };

    public static void setClientHandler(ClientHandler handler) {
        clientHandler = handler;
    }
}
