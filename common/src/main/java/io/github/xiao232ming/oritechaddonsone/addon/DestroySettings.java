package io.github.xiao232ming.oritechaddonsone.addon;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import dev.architectury.fluid.FluidStack;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import rearth.oritech.api.networking.NetworkManager;

import io.github.xiao232ming.oritechaddonsone.block.entity.ItemFilterData;

/** Configuration of one destroy addon source: mode, twelve item filters and four fluid filters. */
public record DestroySettings(DestroyMode mode, ItemFilterData items, List<FluidStack> fluids) {

    public static final int ITEM_SLOTS = ItemFilterData.SLOTS;
    public static final int FLUID_SLOTS = 4;

    private static final String MODE_TAG = "mode";
    private static final String ITEMS_TAG = "items";
    private static final String FLUIDS_TAG = "fluids";
    private static final String STACK_TAG = "stack";

    public static final DestroySettings DEFAULT = new DestroySettings(DestroyMode.OVERFLOW,
            ItemFilterData.DEFAULT, emptyFluids());

    public DestroySettings {
        mode = mode == null ? DestroyMode.OVERFLOW : mode;
        items = items == null ? ItemFilterData.DEFAULT : items;

        var sanitizedItems = new HashMap<Integer, ItemStack>();
        for (var entry : items.items().entrySet()) {
            var index = entry.getKey();
            var stack = entry.getValue();
            if (index == null || index < 0 || index >= ITEM_SLOTS || stack == null || stack.isEmpty()) continue;
            var single = new ItemStack(stack.getItem(), 1);
            single.applyComponents(stack.getComponents());
            sanitizedItems.put(index, single);
        }
        items = new ItemFilterData(items.useNbt(), items.useWhitelist(), items.useComponents(), sanitizedItems);

        var normalized = new ArrayList<FluidStack>(FLUID_SLOTS);
        for (int index = 0; index < FLUID_SLOTS; index++) {
            var stack = fluids != null && index < fluids.size() ? fluids.get(index) : null;
            normalized.add(stack == null || stack.isEmpty() ? FluidStack.empty() : stack.copy());
        }
        fluids = List.copyOf(normalized);
    }

    private static List<FluidStack> emptyFluids() {
        var fluids = new ArrayList<FluidStack>(FLUID_SLOTS);
        for (int index = 0; index < FLUID_SLOTS; index++) fluids.add(FluidStack.empty());
        return List.copyOf(fluids);
    }

    public ItemStack item(int index) {
        return items.slot(index);
    }

    public FluidStack fluid(int index) {
        return index >= 0 && index < fluids.size() ? fluids.get(index) : FluidStack.empty();
    }

    public DestroySettings withMode(DestroyMode mode) {
        return new DestroySettings(mode, items, fluids);
    }

    public DestroySettings withItem(int index, ItemStack stack) {
        if (index < 0 || index >= ITEM_SLOTS) return this;
        return new DestroySettings(mode, items.withItem(index, stack), fluids);
    }

    public DestroySettings withFluid(int index, FluidStack stack) {
        if (index < 0 || index >= FLUID_SLOTS) return this;
        var next = new ArrayList<>(fluids);
        var stored = stack == null || stack.isEmpty() ? FluidStack.empty() : stack.copyWithAmount(1000);
        next.set(index, stored);
        return new DestroySettings(mode, items, next);
    }

    /** Settings with the item filter replaced, i.e. with a grid slot or one of the three switches changed. */
    public DestroySettings withItems(ItemFilterData items) {
        return new DestroySettings(mode, items, fluids);
    }

    /**
     * True while the given item is answered by this filter, with the answers of the three switches
     * ({@link ItemFilterData#useWhitelist() 白名单}, {@link ItemFilterData#useNbt() NBT} and
     * {@link ItemFilterData#useComponents() 组件}) applied exactly as Oritech's own item filter applies them.
     * <p>
     * It is the filter itself that decides - {@link ItemFilterData#allows(ItemStack)} - so 白名单 off means
     * "everything but the listed items", and the NBT and component switches decide how strictly an item has to match
     * before it counts as listed. A filter that lists nothing is still the safe default: a whitelist of nothing
     * answers no to every item, which is why a fresh destroy filter destroys nothing.
     */
    public static boolean matchesItem(ItemFilterData data, ItemStack resource) {
        if (data == null || resource == null || resource.isEmpty()) return false;
        return data.allows(resource);
    }

    public static boolean matchesFluid(List<FluidStack> fluids, FluidStack resource) {
        if (fluids == null || resource == null || resource.isEmpty()) return false;
        for (var listed : fluids) {
            if (!listed.isEmpty() && listed.getFluid().equals(resource.getFluid())) return true;
        }
        return false;
    }

    public void save(CompoundTag nbt, HolderLookup.Provider registries) {
        nbt.putInt(MODE_TAG, mode.ordinal());
        var itemsTag = new CompoundTag();
        items.save(itemsTag, registries);
        nbt.put(ITEMS_TAG, itemsTag);

        var list = new ListTag();
        for (var fluid : fluids) {
            var entry = new CompoundTag();
            FluidStack.CODEC.encodeStart(NbtOps.INSTANCE, fluid).result()
                    .ifPresent(tag -> entry.put(STACK_TAG, tag));
            list.add(entry);
        }
        nbt.put(FLUIDS_TAG, list);
    }

    public static DestroySettings load(CompoundTag nbt, HolderLookup.Provider registries) {
        var mode = DestroyMode.byOrdinal(nbt.getInt(MODE_TAG));
        var items = ItemFilterData.load(nbt.getCompound(ITEMS_TAG), registries);
        var fluids = new ArrayList<FluidStack>(FLUID_SLOTS);
        if (nbt.contains(FLUIDS_TAG, Tag.TAG_LIST)) {
            var list = nbt.getList(FLUIDS_TAG, Tag.TAG_COMPOUND);
            for (int index = 0; index < list.size() && index < FLUID_SLOTS; index++) {
                var entry = list.getCompound(index);
                if (!entry.contains(STACK_TAG)) continue;
                fluids.add(FluidStack.CODEC.parse(NbtOps.INSTANCE, entry.get(STACK_TAG))
                        .result().orElse(FluidStack.empty()));
            }
        }
        return new DestroySettings(mode, items, fluids);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, DestroySettings> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, settings -> settings.mode().ordinal(),
            ItemFilterData.CODEC, DestroySettings::items,
            NetworkManager.FLUID_STACK_STREAM_CODEC.apply(ByteBufCodecs.list()), DestroySettings::fluids,
            (mode, items, fluids) -> new DestroySettings(DestroyMode.byOrdinal(mode), items, fluids));
}
