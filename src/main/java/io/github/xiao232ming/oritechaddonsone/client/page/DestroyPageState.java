package io.github.xiao232ming.oritechaddonsone.client.page;

import java.util.HashMap;
import java.util.Map;
import java.util.function.UnaryOperator;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import org.jetbrains.annotations.Nullable;

import io.github.xiao232ming.oritechaddonsone.addon.DestroySettings;
import io.github.xiao232ming.oritechaddonsone.menu.ExtensionAddonMenu;
import io.github.xiao232ming.oritechaddonsone.network.DestroyNetworking;

/** Client-side cache and request/edit path of the destroy page. */
public final class DestroyPageState {

    private static final int REFRESH_TICKS = 20;
    private static final Map<GlobalPos, DestroySettings> CACHE = new HashMap<>();
    private static boolean wasVisible;
    private static int cooldown;

    private DestroyPageState() {
    }

    public static void tick(ExtensionAddonMenu menu, boolean visible) {
        if (!visible || !menu.hasDestroyAddon()) {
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
        ClientPacketDistributor.sendToServer(new DestroyNetworking.RequestState(menu.position()));
    }

    @Nullable
    public static DestroySettings view(BlockPos pos) {
        var level = Minecraft.getInstance().level;
        return level == null ? null : CACHE.get(GlobalPos.of(level.dimension(), pos));
    }

    public static void put(BlockPos pos, DestroySettings settings) {
        var level = Minecraft.getInstance().level;
        if (level == null || settings == null) return;
        CACHE.put(GlobalPos.of(level.dimension(), pos), settings);
    }

    public static void edit(BlockPos pos, UnaryOperator<DestroySettings> change) {
        // nothing loaded yet: the edit would be applied to the defaults and shipped to the server as a whole, which
        // would overwrite settings the client has simply not received yet
        var current = view(pos);
        if (current == null) return;
        var next = change.apply(current);
        if (next == null) return;
        put(pos, next);
        ClientPacketDistributor.sendToServer(new DestroyNetworking.SetSettings(pos, next));
    }

    public static void clear() {
        CACHE.clear();
        wasVisible = false;
        cooldown = 0;
    }
}
