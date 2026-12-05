package io.github.xiao232ming.oritechaddonsone.fabric.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import net.neoforged.neoforge.common.ModConfigSpec;

import io.github.xiao232ming.oritechaddonsone.Config;
import io.github.xiao232ming.oritechaddonsone.block.AddonSlots;

/**
 * Fabric 侧的配置界面（由 Mod Menu 承载）。
 * <p>
 * NeoForge 侧用自带的 {@code ConfigurationScreen}，Fabric 没有等价物，所以这里提供一个原版控件组成的
 * 配置页：整数配置一行一个输入框，布尔配置一行一个开关按钮，Done 时才校验并写入 {@link Config#SPEC}，
 * Cancel 关闭时不会改动任何值。配置数据仍然是 common 里的那一份 {@code ModConfigSpec}。
 * <p>
 * 数值范围就是配置项自己的范围：Ⅰ/Ⅱ型格数、Ⅲ型容量、仓库/储罐插件加成、物品/流体传输速度。文本标签
 * 使用 {@code oritechaddonsone.configuration.*} 翻译键，不再写死英文。布尔项的名字太长，放不进按钮，
 * 所以名字画在按钮上方（放不下时截断，完整名字在按钮的提示里），按钮本身只显示开/关。
 */
public class AddonsConfigScreen extends Screen {

    private static final int ROW_HEIGHT = 30;
    private static final int FIELD_HEIGHT = 16;

    private final Screen parent;
    private final List<Field> fields = new ArrayList<>();
    private final List<Toggle> toggles = new ArrayList<>();

    private Component error;

    public AddonsConfigScreen(Screen parent) {
        super(Component.translatable("oritechaddonsone.configuration.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        fields.clear();
        toggles.clear();
        error = null;

        int columnWidth = Math.max(120, Math.min(250, (this.width - 30) / 2));
        int gap = 10;
        int left = this.width / 2 - columnWidth - gap / 2;
        int right = this.width / 2 + gap / 2;
        int top = Math.max(42, this.height / 2 - 100);

        addField(left, top + ROW_HEIGHT * 0, columnWidth, "type1Slots",
                Config.TYPE_1_SLOTS, AddonSlots.MIN_SLOTS, AddonSlots.MAX_SLOTS);
        addField(left, top + ROW_HEIGHT * 1, columnWidth, "type2Slots",
                Config.TYPE_2_SLOTS, AddonSlots.MIN_SLOTS, AddonSlots.MAX_SLOTS);
        addField(left, top + ROW_HEIGHT * 2, columnWidth, "type3SlotCapacity",
                Config.TYPE_3_SLOT_CAPACITY, 1, Integer.MAX_VALUE);
        addField(left, top + ROW_HEIGHT * 3, columnWidth, "warehouseAddonSlots",
                Config.WAREHOUSE_ADDON_SLOTS, 1, 64);

        addField(right, top + ROW_HEIGHT * 0, columnWidth, "tankAddonCapacity",
                Config.TANK_ADDON_CAPACITY, 1000, 32000);
        addField(right, top + ROW_HEIGHT * 1, columnWidth, "transferItemsPerTick",
                Config.TRANSFER_ITEMS_PER_TICK, 1, 6400);
        addField(right, top + ROW_HEIGHT * 2, columnWidth, "transferFluidPerTick",
                Config.TRANSFER_FLUID_PER_TICK, 1, 1_000_000);

        // The boolean options share the row below the fields, one per column, so every option the common
        // config has is reachable from here and the page keeps the height it always had.
        addToggle(left, top + ROW_HEIGHT * 4, columnWidth, "showWirelessDocksInAddonPage",
                Config.SHOW_WIRELESS_DOCKS_IN_ADDON_PAGE);
        addToggle(right, top + ROW_HEIGHT * 4, columnWidth, "showCableConnectionOverlay",
                Config.SHOW_CABLE_CONNECTION_OVERLAY);

        // below the toggle buttons (they end at the bottom of their row) and above the error line
        var footer = top + ROW_HEIGHT * 4 + 34;
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> saveAndClose())
                .bounds(this.width / 2 - 102, footer, 100, 20)
                .build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), button -> onClose())
                .bounds(this.width / 2 + 2, footer, 100, 20)
                .build());
    }

    private void addField(int x, int y, int width, String key, ModConfigSpec.IntValue spec, int min, int max) {
        var box = new EditBox(this.font, x, y + 11, width, FIELD_HEIGHT,
                Component.translatable("oritechaddonsone.configuration." + key));
        box.setMaxLength(10);
        box.setFilter(value -> value.isEmpty() || value.chars().allMatch(Character::isDigit));
        box.setValue(Integer.toString(intValue(spec)));
        box.setResponder(value -> error = null);
        addRenderableWidget(box);
        fields.add(new Field(key, spec, min, max, box));
    }

    /** Boolean option: its name is drawn above a button that only says which state it is in. */
    private void addToggle(int x, int y, int width, String key, ModConfigSpec.BooleanValue spec) {
        var label = Component.translatable("oritechaddonsone.configuration." + key);
        var toggle = new Toggle(key, spec, boolValue(spec));
        toggle.button = Button.builder(Toggle.stateLabel(toggle.value), button -> {
                    toggle.flip();
                    error = null;
                })
                .bounds(x, y + 11, width, 20)
                .tooltip(Tooltip.create(label))
                .build();
        addRenderableWidget(toggle.button);
        toggles.add(toggle);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);

        graphics.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFF);
        graphics.drawCenteredString(this.font,
                Component.translatable("gui.oritechaddonsone.config.note"),
                this.width / 2, 24, 0xA0A0A0);

        for (var field : fields) {
            graphics.drawString(this.font, field.label(), field.box().getX(), field.box().getY() - 10, 0xFFFFFF);
        }

        for (var toggle : toggles) {
            // the name does not fit the button, so it is truncated here; the tooltip shows it in full
            graphics.drawString(this.font, this.truncate(toggle.label(), toggle.button.getWidth()),
                    toggle.button.getX(), toggle.button.getY() - 10, 0xFFFFFF);
        }

        if (error != null) {
            graphics.drawCenteredString(this.font, error, this.width / 2,
                    fields.getFirst().box().getY() + ROW_HEIGHT * 4 + 56, 0xFF5555);
        }
    }

    /** The label cut to the given width, with an ellipsis when something had to be dropped. */
    private Component truncate(Component label, int width) {
        var text = label.getString();
        if (this.font.width(text) <= width) return label;

        var ellipsis = "…";
        return Component.literal(this.font.plainSubstrByWidth(text, Math.max(0, width - this.font.width(ellipsis)))
                + ellipsis);
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(parent);
    }

    private void saveAndClose() {
        var values = new int[fields.size()];
        for (int index = 0; index < fields.size(); index++) {
            var field = fields.get(index);
            var text = field.box().getValue().trim();
            try {
                if (text.isEmpty()) throw new NumberFormatException();
                var value = Integer.parseInt(text);
                if (value < field.min() || value > field.max()) throw new NumberFormatException();
                values[index] = value;
            } catch (NumberFormatException invalid) {
                error = Component.translatable("gui.oritechaddonsone.config.invalid", field.label());
                return;
            }
        }

        try {
            for (int index = 0; index < fields.size(); index++) {
                fields.get(index).spec().set(values[index]);
            }
            for (var toggle : toggles) {
                toggle.spec.set(toggle.value);
            }
            Config.SPEC.save();
        } catch (Throwable failure) {
            io.github.xiao232ming.oritechaddonsone.OritechAddonsOne.LOGGER.warn(
                    "Could not save oritechaddonsone config from the Mod Menu screen", failure);
            error = Component.translatable("gui.oritechaddonsone.config.save_failed");
            return;
        }

        this.minecraft.setScreen(parent);
    }

    private static int intValue(ModConfigSpec.IntValue value) {
        try {
            return value.get();
        } catch (IllegalStateException notLoadedYet) {
            return value.getDefault();
        }
    }

    private static boolean boolValue(ModConfigSpec.BooleanValue value) {
        try {
            return value.get();
        } catch (IllegalStateException notLoadedYet) {
            return value.getDefault();
        }
    }

    /** One numeric config option and its input field. */
    private record Field(String key, ModConfigSpec.IntValue spec, int min, int max, EditBox box) {

        Component label() {
            return Component.translatable("oritechaddonsone.configuration." + key).withStyle(ChatFormatting.WHITE);
        }
    }

    /** One boolean config option: its value, its config entry and the button that flips it. */
    private static final class Toggle {

        private final String key;
        private final ModConfigSpec.BooleanValue spec;
        private boolean value;
        private Button button;

        private Toggle(String key, ModConfigSpec.BooleanValue spec, boolean value) {
            this.key = key;
            this.spec = spec;
            this.value = value;
        }

        private void flip() {
            value = !value;
            button.setMessage(stateLabel(value));
        }

        private Component label() {
            return Component.translatable("oritechaddonsone.configuration." + key).withStyle(ChatFormatting.WHITE);
        }

        private static Component stateLabel(boolean value) {
            return Component.translatable(value ? "options.on" : "options.off");
        }
    }
}
