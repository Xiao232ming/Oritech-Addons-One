package io.github.xiao232ming.oritechaddonsone.client.page;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.access.ItemAccess;

import rearth.oritech.api.screen.OritechSurface;
import rearth.oritech.api.screen.data.FluidDisplayWidget;

import io.github.xiao232ming.oritechaddonsone.OritechAddonsOne;
import io.github.xiao232ming.oritechaddonsone.addon.DestroyMode;
import io.github.xiao232ming.oritechaddonsone.addon.DestroySettings;
import io.github.xiao232ming.oritechaddonsone.client.AddonPanelStyle;
import io.github.xiao232ming.oritechaddonsone.menu.ExtensionAddonLayout;

/** The 销毁 page: mode selection plus the 4x3 item and 1x4 fluid filter configuration. */
public final class DestroyAddonPage implements AddonPage {

    public static final String ID = "destroy";
    private static final String LABEL_KEY = "gui.oritechaddonsone.page." + ID;

    private static final Identifier ICON =
            Identifier.fromNamespaceAndPath("oritechaddonsone", "textures/block/warehouse_addon.png");

    private static final int MODE_WIDTH = 74;
    private static final int MODE_HEIGHT = 14;
    private static final int MODE_GAP = 6;
    private static final int MODE_Y = 14;

    private static final int GRID_COLS = 4;
    private static final int GRID_ROWS = 3;
    private static final int SLOT_SIZE = 18;
    private static final int GRID_X = 8;
    private static final int GRID_Y = 32;

    private static final int TANK_WIDTH = 14;
    private static final int TANK_HEIGHT = 40;
    private static final int TANK_GAP = 6;
    private static final int TANK_Y = 38;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Component label() {
        return Component.translatable(LABEL_KEY);
    }

    @Override
    public Identifier icon() {
        return ICON;
    }

    @Override
    public ItemStack iconStack() {
        return new ItemStack(OritechAddonsOne.DESTROY_ADDON_ITEM.get());
    }

    @Override
    public int drawnHeight(ExtensionAddonLayout layout) {
        return layout.pageHeight(GRID_Y + GRID_ROWS * SLOT_SIZE + 2);
    }

    @Override
    public void render(AddonPageContext context, GuiGraphicsExtractor graphics, float partialTick,
            double mouseX, double mouseY) {
        var settings = DestroyPageState.view(context.menu().position());
        if (settings == null) {
            var font = Minecraft.getInstance().font;
            var text = Component.translatable("gui.oritechaddonsone.destroy.loading").getString();
            graphics.text(font, text, context.screenX((context.panelWidth() - font.width(text)) / 2),
                    context.screenY(GRID_Y), AddonPanelStyle.PANEL_TEXT_DIM, false);
            return;
        }

        drawModes(context, graphics, settings.mode(), mouseX, mouseY);
        if (settings.mode() == DestroyMode.FILTER) {
            drawItems(context, graphics, settings);
            drawTanks(context, graphics, settings, mouseX, mouseY);
        }
    }

    private static int modeX(AddonPageContext context, int index) {
        int total = 2 * MODE_WIDTH + MODE_GAP;
        return (context.panelWidth() - total) / 2 + index * (MODE_WIDTH + MODE_GAP);
    }

    private void drawModes(AddonPageContext context, GuiGraphicsExtractor graphics, DestroyMode selected,
            double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;
        var modes = DestroyMode.values();
        for (int index = 0; index < modes.length; index++) {
            var mode = modes[index];
            int x = modeX(context, index);
            boolean hovered = mouseX >= x && mouseX < x + MODE_WIDTH
                    && mouseY >= MODE_Y && mouseY < MODE_Y + MODE_HEIGHT;
            var surface = mode == selected ? OritechSurface.PANEL_DARK
                    : hovered ? OritechSurface.PANEL_HOVER : OritechSurface.PANEL;
            surface.render(graphics, context.screenX(x), context.screenY(MODE_Y), MODE_WIDTH, MODE_HEIGHT);
            var text = Component.translatable(mode.labelKey()).getString();
            graphics.text(font, text, context.screenX(x + (MODE_WIDTH - font.width(text)) / 2),
                    context.screenY(MODE_Y + (MODE_HEIGHT - 8) / 2), AddonPanelStyle.PANEL_TEXT, false);
        }
    }

    private void drawItems(AddonPageContext context, GuiGraphicsExtractor graphics, DestroySettings settings) {
        var font = Minecraft.getInstance().font;
        for (int row = 0; row < GRID_ROWS; row++) {
            for (int column = 0; column < GRID_COLS; column++) {
                int index = row * GRID_COLS + column;
                int x = GRID_X + column * SLOT_SIZE;
                int y = GRID_Y + row * SLOT_SIZE;
                AddonPanelStyle.drawSlot(graphics, context.screenX(x - 1), context.screenY(y - 1));
                var stack = settings.item(index);
                if (!stack.isEmpty()) {
                    graphics.item(stack, context.screenX(x), context.screenY(y));
                    graphics.itemDecorations(font, stack, context.screenX(x), context.screenY(y));
                }
            }
        }
    }

    private static int tankX(AddonPageContext context, int index) {
        int total = 4 * TANK_WIDTH + 3 * TANK_GAP;
        return context.panelWidth() - 8 - total + index * (TANK_WIDTH + TANK_GAP);
    }

    private void drawTanks(AddonPageContext context, GuiGraphicsExtractor graphics, DestroySettings settings,
            double mouseX, double mouseY) {
        for (int index = 0; index < DestroySettings.FLUID_SLOTS; index++) {
            int x = tankX(context, index);
            int y = TANK_Y;
            var fluid = settings.fluid(index);
            FluidDisplayWidget.renderGauge(graphics, context.screenX(x), context.screenY(y),
                    TANK_WIDTH, TANK_HEIGHT, fluid.isEmpty() ? 0f : 1f, fluid);
            if (mouseX >= x && mouseX < x + TANK_WIDTH && mouseY >= y && mouseY < y + TANK_HEIGHT) {
                graphics.fill(context.screenX(x - 1), context.screenY(y - 1),
                        context.screenX(x + TANK_WIDTH + 1), context.screenY(y + TANK_HEIGHT + 1),
                        0x80FFFFFF);
            }
        }
    }

    @Override
    public boolean mouseClicked(AddonPageContext context, double mouseX, double mouseY, int button) {
        var settings = DestroyPageState.view(context.menu().position());
        if (settings == null) return false;

        var modes = DestroyMode.values();
        for (int index = 0; index < modes.length; index++) {
            int x = modeX(context, index);
            if (mouseX >= x && mouseX < x + MODE_WIDTH && mouseY >= MODE_Y && mouseY < MODE_Y + MODE_HEIGHT) {
                var mode = modes[index];
                if (mode != settings.mode()) {
                    DestroyPageState.edit(context.menu().position(), current -> current.withMode(mode));
                }
                return true;
            }
        }

        if (settings.mode() != DestroyMode.FILTER) return false;

        for (int row = 0; row < GRID_ROWS; row++) {
            for (int column = 0; column < GRID_COLS; column++) {
                int index = row * GRID_COLS + column;
                int x = GRID_X + column * SLOT_SIZE;
                int y = GRID_Y + row * SLOT_SIZE;
                if (mouseX >= x && mouseX < x + SLOT_SIZE && mouseY >= y && mouseY < y + SLOT_SIZE) {
                    var menu = context.menu();
                    var stack = button == 1 ? ItemStack.EMPTY : menu.getCarried();
                    DestroyPageState.edit(context.menu().position(), current -> current.withItem(index, stack));
                    return true;
                }
            }
        }

        for (int index = 0; index < DestroySettings.FLUID_SLOTS; index++) {
            int x = tankX(context, index);
            int y = TANK_Y;
            if (mouseX >= x && mouseX < x + TANK_WIDTH && mouseY >= y && mouseY < y + TANK_HEIGHT) {
                var menu = context.menu();
                var carried = menu.getCarried();
                FluidStack selected = button == 1 ? FluidStack.EMPTY : fluidOf(carried);
                if (button == 0 && selected == null && !carried.isEmpty()) return true;
                if (button == 0 && carried.isEmpty()) selected = FluidStack.EMPTY;
                var filter = selected == null ? FluidStack.EMPTY : selected;
                final int tankIndex = index;
                DestroyPageState.edit(context.menu().position(), current -> current.withFluid(tankIndex, filter));
                return true;
            }
        }

        return false;
    }

    private static FluidStack fluidOf(ItemStack carried) {
        if (carried.isEmpty()) return null;
        var storage = carried.getCapability(Capabilities.Fluid.ITEM, ItemAccess.forStack(carried));
        if (storage == null || storage.size() == 0) return null;
        var resource = storage.getResource(0);
        if (resource == null || resource.isEmpty()) return null;
        long amount = storage.getAmountAsLong(0);
        if (amount <= 0) return null;
        return resource.toStack((int) Math.min(1000L, amount));
    }

    @Override
    public List<Component> tooltipAt(AddonPageContext context, double mouseX, double mouseY) {
        var settings = DestroyPageState.view(context.menu().position());
        if (settings == null) return List.of();

        var modes = DestroyMode.values();
        for (int index = 0; index < modes.length; index++) {
            int x = modeX(context, index);
            if (mouseX >= x && mouseX < x + MODE_WIDTH && mouseY >= MODE_Y && mouseY < MODE_Y + MODE_HEIGHT) {
                return List.of(Component.translatable(modes[index].labelKey()));
            }
        }

        if (settings.mode() != DestroyMode.FILTER) return List.of();

        for (int row = 0; row < GRID_ROWS; row++) {
            for (int column = 0; column < GRID_COLS; column++) {
                int index = row * GRID_COLS + column;
                int x = GRID_X + column * SLOT_SIZE;
                int y = GRID_Y + row * SLOT_SIZE;
                if (mouseX >= x && mouseX < x + SLOT_SIZE && mouseY >= y && mouseY < y + SLOT_SIZE) {
                    var stack = settings.item(index);
                    if (!stack.isEmpty()) {
                        return Screen.getTooltipFromItem(Minecraft.getInstance(), stack);
                    }
                    return List.of(Component.translatable("gui.oritechaddonsone.destroy.items"),
                            Component.translatable("gui.oritechaddonsone.destroy.tooltip.item"));
                }
            }
        }

        for (int index = 0; index < DestroySettings.FLUID_SLOTS; index++) {
            int x = tankX(context, index);
            int y = TANK_Y;
            if (mouseX >= x && mouseX < x + TANK_WIDTH && mouseY >= y && mouseY < y + TANK_HEIGHT) {
                return List.of(Component.translatable("gui.oritechaddonsone.destroy.fluids"),
                        Component.translatable("gui.oritechaddonsone.destroy.tooltip.fluid"));
            }
        }

        return List.of();
    }
}
