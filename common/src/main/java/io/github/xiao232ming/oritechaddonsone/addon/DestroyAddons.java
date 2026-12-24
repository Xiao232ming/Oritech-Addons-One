package io.github.xiao232ming.oritechaddonsone.addon;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import dev.architectury.fluid.FluidStack;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import rearth.oritech.api.fluid.containers.SimpleFluidStorage;
import rearth.oritech.api.fluid.containers.SimpleInOutFluidStorage;
import rearth.oritech.block.entity.processing.RefineryBlockEntity;
import rearth.oritech.util.MachineAddonController;

import io.github.xiao232ming.oritechaddonsone.block.entity.ExtensionAddonBlockEntity;
import io.github.xiao232ming.oritechaddonsone.block.entity.ItemFilterData;
import io.github.xiao232ming.oritechaddonsone.wireless.WirelessLinks;

/** Collects the active destroy addons of a machine and attaches their fluid output policy. */
public final class DestroyAddons {

    private static final Map<MachineAddonController, DestroyPolicy> POLICIES = new WeakHashMap<>();
    private static final Map<Class<?>, List<Field>> FLUID_FIELDS = new WeakHashMap<>();

    private DestroyAddons() {
    }

    public static void clearCaches() {
        POLICIES.clear();
    }

    public static DestroyPolicy policy(MachineAddonController controller) {
        return POLICIES.get(controller);
    }

    public static void refresh(MachineAddonController controller) {
        var level = controller.getWorldForAddon();
        if (level == null || level.isClientSide()) return;

        var sources = new ArrayList<DestroySettings>();
        var seen = new HashSet<BlockPos>();
        for (var pos : controller.getConnectedAddons()) {
            if (!seen.add(pos)) continue;
            addSource(level, pos, sources);
        }
        for (var pos : WirelessLinks.docksOf(level, controller.getPosForAddon())) {
            if (!seen.add(pos)) continue;
            addSource(level, pos, sources);
        }

        var overflow = false;
        var itemFilters = new ArrayList<ItemFilterData>();
        var fluidFilters = new ArrayList<FluidStack>();
        for (var settings : sources) {
            if (settings.mode() == DestroyMode.OVERFLOW) {
                overflow = true;
            } else {
                itemFilters.add(settings.items());
                fluidFilters.addAll(settings.fluids());
            }
        }

        var policy = POLICIES.computeIfAbsent(controller, ignored -> new DestroyPolicy());
        policy.update(overflow, itemFilters, fluidFilters);
        attachFluids(controller, policy);
    }

    public static void refreshForHost(BlockEntity host) {
        if (host == null || host.getLevel() == null || host.getLevel().isClientSide()) return;
        if (!(host instanceof ExtensionAddonBlockEntity addon)) return;

        var machine = addon.servedMachinePos();
        if (machine != null && host.getLevel().getBlockEntity(machine) instanceof MachineAddonController controller) {
            refresh(controller);
        }
    }

    private static void addSource(Level level, BlockPos pos, List<DestroySettings> sources) {
        if (!(level.getBlockEntity(pos) instanceof DestroySettingsHost host)) return;
        if (!host.hasDestroyAddon()) return;
        sources.add(host.destroySettings());
    }

    private static void attachFluids(MachineAddonController controller, DestroyPolicy policy) {
        if (!(controller instanceof BlockEntity entity)) return;

        for (var field : fluidFields(entity.getClass())) {
            if (Modifier.isStatic(field.getModifiers())) continue;
            try {
                var value = field.get(entity);
                if (value instanceof SimpleInOutFluidStorage storage) {
                    attach(storage, policy);
                }
            } catch (IllegalAccessException | RuntimeException ignored) {
                // an inaccessible machine field must not break the machine
            }
        }

        if (entity instanceof RefineryBlockEntity refinery) {
            attach(refinery.nodeA, policy);
            attach(refinery.nodeB, policy);
        }
    }

    private static void attach(Object handler, DestroyPolicy policy) {
        if (handler instanceof DestroyPolicyHolder holder) {
            holder.oritechaddonsone$setDestroyPolicy(policy);
        }
    }

    private static List<Field> fluidFields(Class<?> type) {
        var cached = FLUID_FIELDS.get(type);
        if (cached != null) return cached;

        var fields = new ArrayList<Field>();
        for (var current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            for (var field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) continue;
                if (!SimpleInOutFluidStorage.class.isAssignableFrom(field.getType())
                        && !SimpleFluidStorage.class.isAssignableFrom(field.getType())) continue;
                try {
                    field.setAccessible(true);
                } catch (RuntimeException ignored) {
                    continue;
                }
                fields.add(field);
            }
        }

        var result = List.copyOf(fields);
        FLUID_FIELDS.put(type, result);
        return result;
    }
}
