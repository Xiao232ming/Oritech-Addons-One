package io.github.xiao232ming.oritechaddonsone.block.entity;

import java.util.List;
import java.util.function.Supplier;

import dev.architectury.fluid.FluidStack;

import org.jetbrains.annotations.Nullable;

import rearth.oritech.api.fluid.FluidApi;

/**
 * The one tank a placed 流体栏代理插件 proxies to every face of its block.
 * <p>
 * Oritech's fluid storage on this branch has no slot parameter: a handler answers a list of fluids and one
 * capacity. So this class is a small adapter that answers exactly one tank of the machine - the one the
 * player picked - by resolving that tank's own storage on every call (see
 * {@link MachineFaceStorage#machineTankStorage}). The target may be {@code null} at any moment (machine
 * unloaded, tank gone, nothing picked yet), in which case every method answers "nothing" instead of failing.
 * <p>
 * <b>The object is created once and never replaced</b>: NeoForge caches what a face answers with, so the
 * selection and the machine have to be read on every call, which is what the supplier is for.
 */
public final class TankProxyStorage extends FluidApi.FluidStorage {

    /** The selected tank of the machine, or {@code null} while it cannot be resolved. */
    private final Supplier<FluidApi.FluidStorage> target;

    public TankProxyStorage(Supplier<FluidApi.FluidStorage> target) {
        this.target = target;
    }

    /** The tank this proxy currently points at, or {@code null} while there is none. */
    @Nullable
    public FluidApi.FluidStorage backing() {
        return target.get();
    }

    @Override
    public long insert(FluidStack toInsert, boolean simulate) {
        var tank = backing();
        return tank == null ? 0 : tank.insert(toInsert, simulate);
    }

    @Override
    public long extract(FluidStack toExtract, boolean simulate) {
        var tank = backing();
        return tank == null ? 0 : tank.extract(toExtract, simulate);
    }

    @Override
    public boolean supportsInsertion() {
        var tank = backing();
        return tank != null && tank.supportsInsertion();
    }

    @Override
    public boolean supportsExtraction() {
        var tank = backing();
        return tank != null && tank.supportsExtraction();
    }

    @Override
    public List<FluidStack> getContent() {
        var tank = backing();
        return tank == null ? List.of() : tank.getContent();
    }

    @Override
    public void update() {
        var tank = backing();
        if (tank != null) tank.update();
    }

    @Override
    public long getCapacity() {
        var tank = backing();
        return tank == null ? 0 : tank.getCapacity();
    }
}
