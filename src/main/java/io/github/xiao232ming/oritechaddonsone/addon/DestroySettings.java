package io.github.xiao232ming.oritechaddonsone.addon;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;

import io.github.xiao232ming.oritechaddonsone.block.entity.ItemFilterData;

/**
 * Configuration of one destroy addon source: the selected mode, up to twelve item filters and up to four
 * fluid filters. The item grid reuses {@link ItemFilterData} so its save format, its twelve-slot convention and its
 * three switches (白名单, NBT, 组件) are the same as the existing Oritech-style filter pages - and so are the answers
 * they give: {@link #matchesItem} asks the filter itself instead of comparing item types only.
 */
public record DestroySettings(DestroyMode mode, ItemFilterData items, List<FluidStack> fluids) {

    public static final int ITEM_SLOTS = ItemFilterData.SLOTS;
    public static final int FLUID_SLOTS = 4;

    private static final String MODE_TAG = "mode";
    private static final String ITEMS_TAG = "items";
    private static final String FLUIDS_TAG = "fluids";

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
            normalized.add(stack == null || stack.isEmpty() ? FluidStack.EMPTY : stack.copy());
        }
        fluids = List.copyOf(normalized);
    }

    private static List<FluidStack> emptyFluids() {
        var fluids = new ArrayList<FluidStack>(FLUID_SLOTS);
        for (int index = 0; index < FLUID_SLOTS; index++) fluids.add(FluidStack.EMPTY);
        return List.copyOf(fluids);
    }

    public ItemStack item(int index) {
        return items.slot(index);
    }

    public FluidStack fluid(int index) {
        return index >= 0 && index < fluids.size() ? fluids.get(index) : FluidStack.EMPTY;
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
        var stored = stack == null || stack.isEmpty() ? FluidStack.EMPTY : stack.copyWithAmount(1000);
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
     * It is the filter itself that decides - {@link ItemFilterData#allows(ItemResource)} - so 白名单 off means
     * "everything but the listed items", and the NBT and component switches decide how strictly an item has to
     * match before it counts as listed. A filter that lists nothing is still the safe default: a whitelist of
     * nothing answers no to every item, which is why a fresh destroy filter destroys nothing.
     */
    public static boolean matchesItem(ItemFilterData data, ItemResource resource) {
        if (data == null || resource == null || resource.isEmpty()) return false;
        return data.allows(resource);
    }

    public static boolean matchesFluid(List<FluidStack> fluids, FluidResource resource) {
        if (fluids == null || resource == null || resource.isEmpty()) return false;
        for (var listed : fluids) {
            if (!listed.isEmpty() && listed.getFluid().equals(resource.getFluid())) return true;
        }
        return false;
    }

    public void save(ValueOutput output) {
        output.putInt(MODE_TAG, mode.ordinal());
        items.save(output.child(ITEMS_TAG));
        output.store(FLUIDS_TAG, FluidStack.OPTIONAL_CODEC.listOf(), fluids);
    }

    public static DestroySettings load(ValueInput input) {
        var mode = DestroyMode.byOrdinal(input.getIntOr(MODE_TAG, DEFAULT.mode().ordinal()));
        var items = ItemFilterData.load(input.childOrEmpty(ITEMS_TAG));
        var fluids = input.read(FLUIDS_TAG, FluidStack.OPTIONAL_CODEC.listOf()).orElse(List.of());
        return new DestroySettings(mode, items, fluids);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, DestroySettings> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, settings -> settings.mode().ordinal(),
            ItemFilterData.CODEC, DestroySettings::items,
            FluidStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list()), DestroySettings::fluids,
            (mode, items, fluids) -> new DestroySettings(DestroyMode.byOrdinal(mode), items, fluids));
}
