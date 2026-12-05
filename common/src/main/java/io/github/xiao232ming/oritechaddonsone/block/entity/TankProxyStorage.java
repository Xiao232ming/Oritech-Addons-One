package io.github.xiao232ming.oritechaddonsone.block.entity;

import java.util.function.Supplier;

import rearth.oritech.api.fluid.FluidApi;
import rearth.oritech.api.fluid.containers.DelegatingFluidStorage;

/**
 * The one tank a placed 流体栏代理插件 proxies to every face of its block.
 * <p>
 * Oritech's fluid storage on this branch has no slot parameter: a handler answers a list of fluids and one
 * capacity. So this class delegates to the machine tank the player picked - resolved through the supplier on
 * every call, so a changed selection, a reloaded machine or a vanished tank takes effect at once (see
 * {@link MachineFaceStorage#machineTankStorage}). Nothing is cached: the target may be {@code null} at any
 * moment, and the base class then answers "nothing" instead of failing.
 * <p>
 * <b>It has to be a {@link DelegatingFluidStorage}.</b> This branch does not register the loader capability
 * itself: it hands its block entity types to Oritech's bridge ({@code FluidApi.BLOCK.registerBlockEntity},
 * see {@code OritechAddonsOne#init}), and that bridge wraps the storage a block entity answers with into the
 * loader's fluid handler. Its NeoForge implementation only knows three shapes - {@code MultiSlotStorage},
 * {@code SingleSlotStorage} and {@code DelegatingFluidStorage} - and answers a plain
 * {@code FluidApi.FluidStorage} with {@code null} after logging "unable to register a fluid container". A
 * plain storage therefore left this plugin without a fluid capability at all, which is why Oritech's fluid
 * pipes refused to connect to it; as a delegating storage it is wrapped and the pipes see the selected tank
 * on every face.
 */
public final class TankProxyStorage extends DelegatingFluidStorage {

    /** Creates the proxy of one tank; the supplier answers the machine tank storage, or {@code null}. */
    public TankProxyStorage(Supplier<FluidApi.FluidStorage> target) {
        super(target, null);
    }
}
