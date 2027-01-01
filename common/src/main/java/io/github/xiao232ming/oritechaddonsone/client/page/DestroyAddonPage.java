package io.github.xiao232ming.oritechaddonsone.client.page;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

import dev.architectury.fluid.FluidStack;
import dev.architectury.hooks.fluid.FluidStackHooks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import rearth.oritech.api.fluid.FluidApi;
import rearth.oritech.api.screen.OritechSurface;
import rearth.oritech.api.screen.data.DisplayDataSource;
import rearth.oritech.api.screen.widgets.ToggleWidget;
import rearth.oritech.util.StackContext;

import io.github.xiao232ming.oritechaddonsone.addon.DestroyMode;
import io.github.xiao232ming.oritechaddonsone.addon.DestroySettings;
import io.github.xiao232ming.oritechaddonsone.block.entity.ItemFilterData;
import io.github.xiao232ming.oritechaddonsone.client.AddonPanelStyle;
import io.github.xiao232ming.oritechaddonsone.menu.ExtensionAddonLayout;

/**
 * The 销毁 page: mode selection, the 4x3 item filter grid, the row of four fluid filters under it and the three
 * switches of the item filter on their right.
 * <p>
 * <b>Why the page is laid out this way.</b> Everything has to fit the panel size every other page uses, so the page
 * is packed into the room the plugin grid leaves free: the grid takes the left four columns and stops above the
 * inventory label, the mode buttons sit in the title band, and the free strip on the right carries the three switches
 * with the four fluid filters as a 2x2 block at its right edge - half the gauge height they used to have, which is
 * what lets them stand beside the switches instead of under the grid.
 * <p>
 * <b>The switches are Oritech's own.</b> They are {@link ToggleWidget}s carrying the labels and tooltips of
 * Oritech's item filter screen ({@code FaceFilterScreen} of this mod draws the same three on a machine face), and
 * they edit the same {@link ItemFilterData} the filter is built from - so 白名单, NBT and 组件 mean what they mean
 * on an Oritech pipe, and the server answers by the same rules ({@link DestroySettings#matchesItem}). The three
 * filters are shown in both modes: the addon stores one settings object, and a player who prepares a filter before
 * switching to 筛选销毁 should not have to fill it twice. In 溢出销毁 they are <b>veiled and not clickable</b>,
 * because that mode ignores them - showing them live would invite clicks that change nothing.
 * <p>
 * The page owns no state: everything is read out of {@link DestroyPageState} on every frame and every edit is a
 * whole new {@link DestroySettings} handed to it, which is also what sends it to the server.
 */
public final class DestroyAddonPage implements AddonPage {

    public static final String ID = "destroy";
    private static final String LABEL_KEY = "gui.oritechaddonsone.page." + ID;

    private static final ResourceLocation ICON =
            ResourceLocation.fromNamespaceAndPath("oritechaddonsone", "textures/gui/destroy_tab.png");

    /** Wide enough for the English labels ("Overflow Void" is the longest), narrow enough to clear the page title. */
    private static final int MODE_WIDTH = 66;
    private static final int MODE_HEIGHT = 14;
    private static final int MODE_GAP = 6;
    /** The mode buttons share the title band: the grid below them needs its room for the filter controls. */
    private static final int MODE_Y = 2;

    private static final int GRID_COLS = 4;
    private static final int GRID_ROWS = 3;
    private static final int SLOT_SIZE = 18;
    private static final int GRID_X = 8;
    /** High enough that the grid ends above the inventory label instead of under it. */
    private static final int GRID_Y = 24;

    /**
     * The four fluid filters: half the gauge height they used to have, in a 2x2 block at the right edge of the panel -
     * the strip the switches leave free.
     */
    private static final int TANK_WIDTH = 14;
    private static final int TANK_HEIGHT = 20;
    private static final int TANK_GAP = 6;
    private static final int TANK_COLUMNS = 2;
    /** Top row of that block: below the first switch, so the tanks read as its second and third row. */
    private static final int TANK_ROW_Y = 26;
    /** Distance the block keeps from the panel's right border; the switches get the rest of the strip. */
    private static final int TANK_RIGHT_MARGIN = 6;

    /** Bottom of the page's own content, i.e. what {@link #drawnHeight} measures the panel with. */
    private static final int CONTENT_BOTTOM = GRID_Y + GRID_ROWS * SLOT_SIZE;

    /**
     * Veil over the filter controls while the addon runs in 溢出销毁: the panel's own colour at half opacity, so the
     * grid, the tanks and the switches grey out without disappearing - the settings are still there and a player who
     * switches back to 筛选销毁 finds them unchanged.
     */
    private static final int DISABLED_VEIL = 0x99C6C6C6;

    /** Inset of that veil around the controls it covers, so a dimmed slot frame still reads as a frame. */
    private static final int VEIL_PADDING = 2;

    /**
     * The three switches, immediately right of the grid and one per grid row, the same way Oritech's own item filter
     * screen lines them up: 白名单 on the first row, NBT on the second, 组件 on the third. A switch is thirty pixels of
     * graphic plus its label, so the whole column stays inside the panel.
     */
    private static final int TOGGLE_X = GRID_X + GRID_COLS * SLOT_SIZE + 2;
    private static final int TOGGLE_Y = GRID_Y;
    private static final int TOGGLE_PITCH = SLOT_SIZE;

    /**
     * One switch of the item filter: its label, the two tooltips the state picks from, and how it is read out of and
     * written into the filter. The three are the switches of Oritech's own item filter, and the rules behind them
     * (including 组件 bringing NBT along) live in {@link ItemFilterData}, not here.
     */
    private enum FilterSwitch {
        WHITELIST("gui.oritechaddonsone.filter.whitelist",
                "gui.oritechaddonsone.filter.tooltip.whitelist", "gui.oritechaddonsone.filter.tooltip.blacklist",
                ItemFilterData::useWhitelist, ItemFilterData::withWhitelist),
        NBT("gui.oritechaddonsone.filter.nbt",
                "gui.oritechaddonsone.filter.tooltip.nbt", "gui.oritechaddonsone.filter.tooltip.no_nbt",
                ItemFilterData::useNbt, ItemFilterData::withNbt),
        COMPONENTS("gui.oritechaddonsone.filter.components",
                "gui.oritechaddonsone.filter.tooltip.components", "gui.oritechaddonsone.filter.tooltip.no_components",
                ItemFilterData::useComponents, ItemFilterData::withComponents);

        private final String labelKey;
        private final String onTooltipKey;
        private final String offTooltipKey;
        private final Function<ItemFilterData, Boolean> reader;
        private final BiFunction<ItemFilterData, Boolean, ItemFilterData> writer;

        FilterSwitch(String labelKey, String onTooltipKey, String offTooltipKey,
                Function<ItemFilterData, Boolean> reader, BiFunction<ItemFilterData, Boolean, ItemFilterData> writer) {
            this.labelKey = labelKey;
            this.onTooltipKey = onTooltipKey;
            this.offTooltipKey = offTooltipKey;
            this.reader = reader;
            this.writer = writer;
        }

        private boolean value(ItemFilterData items) {
            return this.reader.apply(items);
        }

        private ItemFilterData with(ItemFilterData items, boolean value) {
            return this.writer.apply(items, value);
        }

        /** Tooltip line of this switch in the state the filter is in: the label alone is ambiguous. */
        private String tooltipKey(ItemFilterData items) {
            return value(items) ? this.onTooltipKey : this.offTooltipKey;
        }
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Component label() {
        return Component.translatable(LABEL_KEY);
    }

    @Override
    public ResourceLocation icon() {
        return ICON;
    }

    @Override
    public int drawnHeight(ExtensionAddonLayout layout) {
        return layout.pageHeight(CONTENT_BOTTOM);
    }

    @Override
    public void render(AddonPageContext context, GuiGraphics graphics, float partialTick,
            double mouseX, double mouseY) {
        var settings = DestroyPageState.view(context.menu().position());
        if (settings == null) {
            var font = Minecraft.getInstance().font;
            var text = Component.translatable("gui.oritechaddonsone.destroy.loading").getString();
            graphics.drawString(font, text, context.screenX((context.panelWidth() - font.width(text)) / 2),
                    context.screenY(GRID_Y), AddonPanelStyle.PANEL_TEXT_DIM, false);
            return;
        }

        drawModes(context, graphics, settings.mode(), mouseX, mouseY);
        drawItems(context, graphics, settings);
        drawTanks(context, graphics, settings, mouseX, mouseY);
        drawToggles(context, graphics, settings.items(), partialTick, mouseX, mouseY);
        // 溢出销毁 ignores the filters, so they are drawn under a veil instead of being left looking editable
        if (settings.mode() != DestroyMode.FILTER) {
            drawFilterVeil(context, graphics);
        }
    }

    /**
     * The veil over the filter configuration: it covers the grid, the tank row and the switch column, and nothing of
     * the mode buttons above them - those are the controls that are still live on this page.
     */
    private void drawFilterVeil(AddonPageContext context, GuiGraphics graphics) {
        graphics.fill(
                context.screenX(GRID_X - VEIL_PADDING), context.screenY(GRID_Y - VEIL_PADDING),
                context.screenX(context.panelWidth() - TANK_RIGHT_MARGIN), context.screenY(CONTENT_BOTTOM),
                DISABLED_VEIL);
    }

    /** Right aligned in the title band, so the two buttons clear the page title drawn at the panel's left edge. */
    private static int modeX(AddonPageContext context, int index) {
        int total = 2 * MODE_WIDTH + MODE_GAP;
        return context.panelWidth() - 8 - total + index * (MODE_WIDTH + MODE_GAP);
    }

    private void drawModes(AddonPageContext context, GuiGraphics graphics, DestroyMode selected,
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
            graphics.drawString(font, text, context.screenX(x + (MODE_WIDTH - font.width(text)) / 2),
                    context.screenY(MODE_Y + (MODE_HEIGHT - 8) / 2), AddonPanelStyle.PANEL_TEXT, false);
        }
    }

    private void drawItems(AddonPageContext context, GuiGraphics graphics, DestroySettings settings) {
        var font = Minecraft.getInstance().font;
        for (int row = 0; row < GRID_ROWS; row++) {
            for (int column = 0; column < GRID_COLS; column++) {
                int index = row * GRID_COLS + column;
                int x = GRID_X + column * SLOT_SIZE;
                int y = GRID_Y + row * SLOT_SIZE;
                AddonPanelStyle.drawSlot(graphics, context.screenX(x - 1), context.screenY(y - 1));
                var stack = settings.item(index);
                if (!stack.isEmpty()) {
                    graphics.renderItem(stack, context.screenX(x), context.screenY(y));
                    graphics.renderItemDecorations(font, stack, context.screenX(x), context.screenY(y));
                }
            }
        }
    }

    /** X of one tank of the 2x2 block, in panel space; the block is right aligned in the panel. */
    private static int tankX(AddonPageContext context, int index) {
        int blockWidth = TANK_COLUMNS * TANK_WIDTH + (TANK_COLUMNS - 1) * TANK_GAP;
        return context.panelWidth() - TANK_RIGHT_MARGIN - blockWidth
                + (index % TANK_COLUMNS) * (TANK_WIDTH + TANK_GAP);
    }

    /** Y of one tank of that block: the first row sits level with the switches. */
    private static int tankY(int index) {
        return TANK_ROW_Y + (index / TANK_COLUMNS) * (TANK_HEIGHT + TANK_GAP);
    }

    private void drawTanks(AddonPageContext context, GuiGraphics graphics, DestroySettings settings,
            double mouseX, double mouseY) {
        for (int index = 0; index < DestroySettings.FLUID_SLOTS; index++) {
            int x = tankX(context, index);
            int y = tankY(index);
            int sx = context.screenX(x);
            int sy = context.screenY(y);
            graphics.fill(sx, sy, sx + TANK_WIDTH, sy + TANK_HEIGHT, 0xFF18252B);
            var fluid = settings.fluid(index);
            if (!fluid.isEmpty()) {
                int color = 0xFF000000 | (FluidStackHooks.getColor(fluid) & 0xFFFFFF);
                graphics.fill(sx + 1, sy + 1, sx + TANK_WIDTH - 1, sy + TANK_HEIGHT - 1, color);
            }
            graphics.fill(sx, sy, sx + TANK_WIDTH, sy + 1, 0xFF555555);
            graphics.fill(sx, sy + TANK_HEIGHT - 1, sx + TANK_WIDTH, sy + TANK_HEIGHT, 0xFFFFFFFF);
            graphics.fill(sx, sy, sx + 1, sy + TANK_HEIGHT, 0xFF555555);
            graphics.fill(sx + TANK_WIDTH - 1, sy, sx + TANK_WIDTH, sy + TANK_HEIGHT, 0xFFFFFFFF);
            if (mouseX >= x && mouseX < x + TANK_WIDTH && mouseY >= y && mouseY < y + TANK_HEIGHT) {
                graphics.fill(sx - 1, sy - 1, sx + TANK_WIDTH + 1, sy, 0xA0FFFFFF);
                graphics.fill(sx - 1, sy + TANK_HEIGHT, sx + TANK_WIDTH + 1, sy + TANK_HEIGHT + 1, 0xA0FFFFFF);
                graphics.fill(sx - 1, sy, sx, sy + TANK_HEIGHT, 0xA0FFFFFF);
                graphics.fill(sx + TANK_WIDTH, sy, sx + TANK_WIDTH + 1, sy + TANK_HEIGHT, 0xA0FFFFFF);
            }
        }
    }

    /**
     * One switch, built from the filter that is on screen right now - Oritech's own control, so the page shows the
     * same graphic as its item filter screen. Clicking it writes the filter through
     * {@link DestroyPageState#edit}, which is also what sends the new settings to the server.
     */
    private static ToggleWidget toggleWidget(AddonPageContext context, FilterSwitch which, ItemFilterData items) {
        return ToggleWidget.of(TOGGLE_X, TOGGLE_Y + which.ordinal() * TOGGLE_PITCH,
                        Component.translatable(which.labelKey), which.value(items),
                        (button, state) -> DestroyPageState.edit(context.menu().position(),
                                settings -> settings.withItems(which.with(settings.items(), state))))
                .withTextColor(AddonPanelStyle.PANEL_TEXT);
    }

    /**
     * The three switches, drawn under a pose translated to the panel's origin: the widgets are positioned in panel
     * space and their hover state receives panel relative mouse coordinates, exactly like the 传输插件 page draws
     * its switch.
     */
    private void drawToggles(AddonPageContext context, GuiGraphics graphics, ItemFilterData items,
            float partialTick, double mouseX, double mouseY) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(context.screenX(0), context.screenY(0), 0);
        for (var which : FilterSwitch.values()) {
            toggleWidget(context, which, items).render(graphics, (int) mouseX, (int) mouseY, partialTick);
        }
        pose.popPose();
    }

    /** The switch under the mouse, or {@code null} while the pointer is not over one of them. */
    private static FilterSwitch toggleAt(AddonPageContext context, ItemFilterData items, double mouseX,
            double mouseY) {
        for (var which : FilterSwitch.values()) {
            var widget = toggleWidget(context, which, items);
            if (mouseX >= widget.getX() && mouseX < widget.getX() + widget.getWidth()
                    && mouseY >= widget.getY() && mouseY < widget.getY() + widget.getHeight()) {
                return which;
            }
        }
        return null;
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

        // 溢出销毁 ignores the filters, so nothing under the veil reacts to a click
        if (settings.mode() != DestroyMode.FILTER) return false;

        var toggle = toggleAt(context, settings.items(), mouseX, mouseY);
        if (toggle != null) {
            toggleWidget(context, toggle, settings.items()).handleClick(mouseX, mouseY, button);
            return true;
        }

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
            int y = tankY(index);
            if (mouseX >= x && mouseX < x + TANK_WIDTH && mouseY >= y && mouseY < y + TANK_HEIGHT) {
                final int tankIndex = index;
                // a right click empties the tank; a left click only ever sets one, so an empty hand or an item
                // without a fluid in it leaves the tank as it is
                if (button == 1) {
                    DestroyPageState.edit(context.menu().position(),
                            current -> current.withFluid(tankIndex, FluidStack.empty()));
                    return true;
                }
                var filter = fluidOf(context.menu().getCarried());
                if (filter != null) {
                    DestroyPageState.edit(context.menu().position(), current -> current.withFluid(tankIndex, filter));
                }
                return true;
            }
        }

        return false;
    }

    private static FluidStack fluidOf(ItemStack carried) {
        if (carried.isEmpty()) return null;
        var storage = FluidApi.ITEM.find(new StackContext(carried, ignored -> {
        }));
        if (storage == null) return null;
        var content = storage.getContent();
        if (content.isEmpty() || content.getFirst().isEmpty()) return null;
        var stack = content.getFirst();
        return stack.copyWithAmount(Math.min(1000L, stack.getAmount()));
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

        // nothing under the veil is a control while 溢出销毁 is selected
        if (settings.mode() != DestroyMode.FILTER) return List.of();

        var toggle = toggleAt(context, settings.items(), mouseX, mouseY);
        if (toggle != null) {
            return List.of(Component.translatable(toggle.labelKey),
                    Component.translatable(toggle.tooltipKey(settings.items())));
        }

        for (int row = 0; row < GRID_ROWS; row++) {
            for (int column = 0; column < GRID_COLS; column++) {
                int index = row * GRID_COLS + column;
                int x = GRID_X + column * SLOT_SIZE;
                int y = GRID_Y + row * SLOT_SIZE;
                if (mouseX >= x && mouseX < x + SLOT_SIZE && mouseY >= y && mouseY < y + SLOT_SIZE) {
                    var stack = settings.item(index);
                    // an empty cell lists nothing, so it describes nothing: no tooltip
                    return stack.isEmpty() ? List.of() : Screen.getTooltipFromItem(Minecraft.getInstance(), stack);
                }
            }
        }

        for (int index = 0; index < DestroySettings.FLUID_SLOTS; index++) {
            int x = tankX(context, index);
            int y = tankY(index);
            if (mouseX >= x && mouseX < x + TANK_WIDTH && mouseY >= y && mouseY < y + TANK_HEIGHT) {
                return fluidTooltip(settings.fluid(index));
            }
        }

        return List.of();
    }

    /**
     * The tooltip of one tank: the content line of Oritech's own fluid tooltip - its amount and fluid name - and
     * nothing for a tank that holds no fluid, because an empty tank has nothing to describe.
     * <p>
     * That tooltip is a single translatable component whose text contains newlines and a usage hint of Oritech's own
     * tank widget ("left-click with a fluid container to insert, right-click to extract"). The tooltip renderer does
     * not break a line at those newlines - it wraps by width, so the newline would come out as a missing glyph box in
     * the middle of one long line - and the hint is wrong here anyway: on this page a left click sets the filter and a
     * right click clears it. The text is therefore split at its first newline and only the content line is shown, the
     * same way the fluid proxy page shows its gauges.
     */
    private static List<Component> fluidTooltip(FluidStack fluid) {
        if (fluid == null || fluid.isEmpty()) return List.of();
        var text = DisplayDataSource.getFluidTooltip(fluid).getString();
        var end = text.indexOf('\n');
        return List.of(Component.literal(end < 0 ? text : text.substring(0, end)));
    }
}
