package io.github.xiao232ming.oritechaddonsone.client.page;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import org.jetbrains.annotations.Nullable;

import rearth.oritech.api.screen.Insets;
import rearth.oritech.api.screen.OritechSurface;
import rearth.oritech.api.screen.data.DisplayDataSource;
import rearth.oritech.api.screen.data.FluidDisplayWidget;
import rearth.oritech.api.screen.widgets.SurfaceWidget;

import io.github.xiao232ming.oritechaddonsone.block.entity.FluidTankInfo;
import io.github.xiao232ming.oritechaddonsone.client.AddonPanelStyle;
import io.github.xiao232ming.oritechaddonsone.client.FaceTextures;
import io.github.xiao232ming.oritechaddonsone.menu.ExtensionAddonMenu;
import io.github.xiao232ming.oritechaddonsone.network.FluidProxyNetworking;

/**
 * The Fluid Proxy page (流体代理): the fluid counterpart of {@link ItemProxyAddonPage}.
 * <p>
 * It serves both uses the plugin has:
 * <ul>
 *     <li><b>placed plugin</b> - the page <em>is</em> the screen. A 176x100 panel (the size of Oritech's own
 *     inventory proxy screen) shows the machine's tanks, and a click picks the one tank every face of the
 *     plugin proxies (see {@code FluidProxyAddonBlockEntity}),</li>
 *     <li><b>inside an Extension Addon</b> - the same cube net as the Item Proxy page, one tank per face:
 *     a left click on a face opens the tank picker for that face, a right click clears it, and the counter
 *     reads configured faces out of the stored fluid proxy addons.</li>
 * </ul>
 * The tanks are a server snapshot ({@code FluidProxyNetworking.RequestTanks}), because the machine may be in
 * a chunk the client has not loaded. Each cell is drawn with Oritech's own
 * {@link FluidDisplayWidget#renderGauge}, so its fluid colour, fill level and frame look exactly like the
 * tank gauges elsewhere in Oritech. The page never reads the machine's block entity, never sends during
 * render (the snapshot is refreshed from the screen's container tick; see {@link FluidProxyState#tick}) and
 * never stores a binding itself - a click only sends the packet, and the server's data slot paints the
 * selection.
 */
public final class FluidProxyAddonPage implements AddonPage {

    /** Id of this page, also the suffix of its language keys. */
    public static final String ID = "fluid_proxy";

    private static final String LABEL_KEY = "gui.oritechaddonsone.page." + ID;

    /** Tab icon: the tank addon's own texture, per the "reuse the tank addon art" decision. */
    private static final Identifier ICON =
            Identifier.fromNamespaceAndPath("oritechaddonsone", "textures/block/tank_addon.png");

    // ------------------------------------------------------------------ tank grid

    /** Columns and rows of the tank grid: eight by four, thirty-two tanks. */
    private static final int COLUMNS = 8;
    private static final int ROWS = 4;
    /** Size of one tank cell and the gap between cells. */
    private static final int CELL = 16;
    private static final int GAP = 2;
    /** Width and height of the whole grid, and its position inside the 176x100 panel. */
    private static final int GRID_WIDTH = COLUMNS * CELL + (COLUMNS - 1) * GAP;
    private static final int GRID_HEIGHT = ROWS * CELL + (ROWS - 1) * GAP;
    private static final int GRID_X = (AddonPickerPanel.WIDTH - GRID_WIDTH) / 2;
    private static final int GRID_Y = 6;
    /** Number of tanks the grid can show; a machine with more only shows its first thirty-two. */
    private static final int MAX_TANKS = COLUMNS * ROWS;

    /** Frame drawn around the modal panel, so Oritech's light panel reads against our light grey body. */
    private static final int PANEL_FRAME = 2;

    // ------------------------------------------------------------------ page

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

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(AddonPageContext context, GuiGraphicsExtractor graphics, float partialTick,
            double mouseX, double mouseY) {
        var menu = context.menu();

        // A placed plugin has exactly this page, so there is no net: the tank panel is the whole content.
        if (menu.fluidProxyOnly()) {
            drawTankPanel(context, graphics, menu, FluidProxyState.PLACED_PLUGIN, mouseX, mouseY, false);
            return;
        }

        // Inside an Extension Addon: the net of this block's faces, exactly like the Item Proxy page.
        var textures = FaceTextures.of(menu.addonBlock(), menu.addonBlockState());
        var cells = AddonFaceNet.cells(textures);
        for (var face : Direction.values()) {
            AddonFaceNet.drawFace(context, graphics, face, cells, textures,
                    menu.isFluidProxyFaceConfigured(face) ? CONFIGURED : null);
        }

        drawCounter(context, graphics, menu.configuredFluidProxyFaces(), menu.fluidProxyAddonCount());

        if (FluidProxyState.isOpen(menu.position())) {
            drawTankPanel(context, graphics, menu, FluidProxyState.openFace(), mouseX, mouseY, true);
        }
    }

    /** Wash of a face that proxies a tank: the same green marker the Item Proxy page uses. */
    private static final AddonFaceNet.Wash CONFIGURED = (graphics, x, y, size) -> {
        graphics.fill(x, y, x + size, y + size, 0x552ECC71);
        graphics.fill(x, y, x + size, y + 1, 0xFF2ECC71);
        graphics.fill(x, y + size - 1, x + size, y + size, 0xFF1E8C4C);
        graphics.fill(x, y, x + 1, y + size, 0xFF2ECC71);
        graphics.fill(x + size - 1, y, x + size, y + size, 0xFF1E8C4C);
    };

    /** The "Configurable: x/x" counter, on the title row like the Item Proxy page's. */
    private void drawCounter(AddonPageContext context, GuiGraphicsExtractor graphics, int configured, int maximum) {
        var font = Minecraft.getInstance().font;
        var text = Component.translatable("gui.oritechaddonsone.fluid_proxy.counter", configured, maximum)
                .getString();
        var layout = context.layout();

        graphics.text(font, text, context.screenX(layout.counterRight() - font.width(text)),
                context.screenY(layout.counterY()), AddonPanelStyle.PANEL_TEXT, false);
    }

    /**
     * Draws the tank panel: Oritech's own 176x100 bedrock panel with the machine's tanks as gauges.
     * <p>
     * In the Extension Addon's page this is a modal step over the net (a dark backdrop is painted first);
     * for a placed plugin it is the whole page. The panel is placed by {@link AddonPickerPanel#place}, so it
     * keeps the same position and size Oritech's own inventory proxy screen would have.
     */
    private void drawTankPanel(AddonPageContext context, GuiGraphicsExtractor graphics, ExtensionAddonMenu menu,
            int face, double mouseX, double mouseY, boolean modal) {
        var placed = AddonPickerPanel.place(context);
        var font = Minecraft.getInstance().font;

        if (modal) {
            graphics.fill(context.left(), context.top(), context.panelRight(), context.panelBottom(), 0xD0000000);
        }

        int panelX = context.screenX(placed.innerX());
        int panelY = context.screenY(placed.innerY());

        new SurfaceWidget(panelX - PANEL_FRAME, panelY - PANEL_FRAME,
                AddonPickerPanel.WIDTH + 2 * PANEL_FRAME, AddonPickerPanel.HEIGHT + 2 * PANEL_FRAME,
                OritechSurface.PANEL_DARK).render(graphics, 0, 0, 0f);
        new SurfaceWidget(panelX, panelY, AddonPickerPanel.WIDTH, AddonPickerPanel.HEIGHT, OritechSurface.PANEL)
                .render(graphics, 0, 0, 0f);

        header(graphics, context, menu, placed);

        var tanks = FluidProxyState.tanks(menu.position());
        if (tanks == null) {
            centered(graphics, font, panelX, panelY,
                    Component.translatable("gui.oritechaddonsone.fluid_proxy.loading"));
            return;
        }
        if (tanks.isEmpty()) {
            centered(graphics, font, panelX, panelY,
                    Component.translatable("gui.oritechaddonsone.fluid_proxy.no_machine"));
            return;
        }

        drawTanks(context, graphics, menu, face, placed, tanks, mouseX, mouseY);
        prompt(graphics, font, panelX, panelY, Component.translatable("gui.oritechaddonsone.fluid_proxy.prompt"));
    }

    /**
     * The tank gauges, one per cell. Every cell is both drawn and hit tested from the same rectangle, so
     * "what the player sees is what the player clicks".
     */
    private void drawTanks(AddonPageContext context, GuiGraphicsExtractor graphics, ExtensionAddonMenu menu,
            int face, AddonPickerPanel.Placed placed, List<FluidTankInfo> tanks, double mouseX, double mouseY) {
        var selected = selectedTank(menu, face);
        int shown = Math.min(tanks.size(), MAX_TANKS);

        for (int index = 0; index < shown; index++) {
            int x = placed.innerX() + GRID_X + (index % COLUMNS) * (CELL + GAP);
            int y = placed.innerY() + GRID_Y + (index / COLUMNS) * (CELL + GAP);
            var tank = tanks.get(index);

            FluidDisplayWidget.renderGauge(graphics, context.screenX(x), context.screenY(y), CELL, CELL,
                    tank.fillRatio(), tank.stack());

            if (selected != null && selected == index) {
                // the same green frame the Item Proxy page gives a configured face
                graphics.fill(context.screenX(x - 1), context.screenY(y - 1),
                        context.screenX(x + CELL + 1), context.screenY(y), 0xFF2ECC71);
                graphics.fill(context.screenX(x - 1), context.screenY(y + CELL),
                        context.screenX(x + CELL + 1), context.screenY(y + CELL + 1), 0xFF2ECC71);
                graphics.fill(context.screenX(x - 1), context.screenY(y),
                        context.screenX(x), context.screenY(y + CELL), 0xFF2ECC71);
                graphics.fill(context.screenX(x + CELL), context.screenY(y),
                        context.screenX(x + CELL + 1), context.screenY(y + CELL), 0xFF2ECC71);
            } else if (isOverTank(placed, index, mouseX, mouseY)) {
                graphics.fill(context.screenX(x), context.screenY(y),
                        context.screenX(x + CELL), context.screenY(y + CELL), 0x33FFFFFF);
            }
        }
    }

    /** The tank the page paints as selected: this page's just-clicked one, else the menu's binding. */
    @Nullable
    private static Integer selectedTank(ExtensionAddonMenu menu, int face) {
        var pending = FluidProxyState.pendingTank();
        if (pending != null) return pending;

        if (face == FluidProxyState.PLACED_PLUGIN) return orNull(menu.selectedFluidProxyTank());

        var direction = FluidProxyState.faceOf(face);
        return direction == null ? null : menu.fluidProxyTankOf(direction);
    }

    @Nullable
    private static Integer orNull(int value) {
        return value < 0 ? null : value;
    }

    /** The panel of the opened tank picker, in panel relative coordinates. */
    private static void prompt(GuiGraphicsExtractor graphics, Font font, int panelX, int panelY,
            Component text) {
        var string = text.getString();
        graphics.text(font, string, panelX + (AddonPickerPanel.WIDTH - font.width(string)) / 2,
                panelY + AddonPickerPanel.PROMPT_Y, AddonPanelStyle.PANEL_TEXT, false);
    }

    /** One centred line of the panel, for the loading and "no machine" states. */
    private static void centered(GuiGraphicsExtractor graphics, Font font, int panelX, int panelY,
            Component text) {
        var string = text.getString();
        graphics.text(font, string, panelX + (AddonPickerPanel.WIDTH - font.width(string)) / 2,
                panelY + (AddonPickerPanel.HEIGHT - 8) / 2, AddonPanelStyle.PANEL_TEXT, false);
    }

    /** The plugin's own item as the panel's title icon, like Oritech's widget screens. */
    private static void header(GuiGraphicsExtractor graphics, AddonPageContext context, ExtensionAddonMenu menu,
            AddonPickerPanel.Placed placed) {
        int left = context.screenX(placed.iconX());
        int top = context.screenY(placed.iconY());

        new SurfaceWidget(left, top, AddonPickerPanel.ICON_SIZE, AddonPickerPanel.ICON_SIZE, OritechSurface.PANEL)
                .withPadding(Insets.of(0, AddonPickerPanel.ICON_PADDING, AddonPickerPanel.ICON_PADDING,
                        AddonPickerPanel.ICON_PADDING))
                .render(graphics, 0, 0, 0f);

        graphics.item(icon(menu), left + AddonPickerPanel.ICON_PADDING, top + AddonPickerPanel.ICON_PADDING);
    }

    private static ItemStack icon(ExtensionAddonMenu menu) {
        var block = menu.addonBlock();
        return block == null ? ItemStack.EMPTY : new ItemStack(block);
    }

    // ------------------------------------------------------------------ clicks

    @Override
    public boolean mouseClicked(AddonPageContext context, double mouseX, double mouseY, int button) {
        var menu = context.menu();
        var placed = AddonPickerPanel.place(context);

        if (menu.fluidProxyOnly()) {
            return handleTankClick(menu, FluidProxyState.PLACED_PLUGIN, placed, mouseX, mouseY, button);
        }

        // A click while the tank picker is open belongs to it: a tank binds that face and keeps the panel
        // up (so the green frame stays readable), anything else closes it.
        if (FluidProxyState.isOpen(menu.position())) {
            if (button == 1) {
                FluidProxyState.close();
                return true;
            }
            if (!isOverAnyTank(placed, mouseX, mouseY)) {
                FluidProxyState.close();
                return true;
            }
            return handleTankClick(menu, FluidProxyState.openFace(), placed, mouseX, mouseY, button);
        }

        var cells = AddonFaceNet.cells(FaceTextures.of(menu.addonBlock(), menu.addonBlockState()));
        var face = AddonFaceNet.faceAt(cells, mouseX, mouseY);
        if (face == null) return false;

        var configured = menu.isFluidProxyFaceConfigured(face);

        // right click on a configured face clears it again
        if (button == 1) {
            if (configured) {
                FluidProxyState.close();
                send(new FluidProxyNetworking.ClearTank(menu.position(), face.ordinal()));
            }
            return true;
        }

        // a face that proxies nothing needs a free fluid proxy addon; a configured one can always be reopened
        if (!configured && menu.configuredFluidProxyFaces() >= menu.fluidProxyAddonCount()) return true;

        FluidProxyState.open(menu.position(), face.ordinal());
        return true;
    }

    /** Binds the clicked tank to the given face (or to the placed plugin), or clears it on a right click. */
    private boolean handleTankClick(ExtensionAddonMenu menu, int face, AddonPickerPanel.Placed placed,
            double mouseX, double mouseY, int button) {
        var index = tankAt(placed, mouseX, mouseY);
        if (index == null) return false;

        var current = selectedTank(menu, face);
        if (button == 1) {
            if (current != null) {
                FluidProxyState.close();
                send(new FluidProxyNetworking.ClearTank(menu.position(), face));
            }
            return true;
        }

        if (current != null && current == index) return true;

        FluidProxyState.select(index);
        send(new FluidProxyNetworking.BindTank(menu.position(), face, index));
        return true;
    }

    @Override
    public List<Component> tooltipAt(AddonPageContext context, double mouseX, double mouseY) {
        var menu = context.menu();
        var placed = AddonPickerPanel.place(context);

        if (!menu.fluidProxyOnly() && !FluidProxyState.isOpen(menu.position())) return List.of();
        if (!menu.fluidProxyOnly() && !isOverAnyTank(placed, mouseX, mouseY)) return List.of();

        var index = tankAt(placed, mouseX, mouseY);
        var tanks = FluidProxyState.tanks(menu.position());
        if (index == null || tanks == null || index >= tanks.size()) return List.of();

        return List.of(DisplayDataSource.getFluidTooltip(tanks.get(index).stack()));
    }

    // ------------------------------------------------------------------ helpers

    /** Tank index under the mouse, or {@code null} while it is not on a drawn cell. */
    @Nullable
    private static Integer tankAt(AddonPickerPanel.Placed placed, double mouseX, double mouseY) {
        for (int index = 0; index < MAX_TANKS; index++) {
            if (isOverTank(placed, index, mouseX, mouseY)) return index;
        }
        return null;
    }

    private static boolean isOverAnyTank(AddonPickerPanel.Placed placed, double mouseX, double mouseY) {
        return tankAt(placed, mouseX, mouseY) != null;
    }

    private static boolean isOverTank(AddonPickerPanel.Placed placed, int index, double mouseX, double mouseY) {
        int x = placed.innerX() + GRID_X + (index % COLUMNS) * (CELL + GAP);
        int y = placed.innerY() + GRID_Y + (index / COLUMNS) * (CELL + GAP);
        return mouseX >= x && mouseX < x + CELL && mouseY >= y && mouseY < y + CELL;
    }

    /** Sends a packet to the server; the page is client only, so this is its one way to talk back. */
    private static void send(CustomPacketPayload payload) {
        ClientPacketDistributor.sendToServer(payload);
    }
}
