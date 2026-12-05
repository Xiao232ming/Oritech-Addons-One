package io.github.xiao232ming.oritechaddonsone.client.page;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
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
import rearth.oritech.api.screen.widgets.ItemWidget;
import rearth.oritech.api.screen.widgets.LabelWidget;
import rearth.oritech.api.screen.widgets.SurfaceWidget;
import rearth.oritech.client.ui.OritechMachineScreen;
import rearth.oritech.init.BlockContent;

import io.github.xiao232ming.oritechaddonsone.block.entity.FluidTankInfo;
import io.github.xiao232ming.oritechaddonsone.block.entity.MachineTankLayout;
import io.github.xiao232ming.oritechaddonsone.client.AddonPanelStyle;
import io.github.xiao232ming.oritechaddonsone.client.FaceTextures;
import io.github.xiao232ming.oritechaddonsone.menu.ExtensionAddonMenu;
import io.github.xiao232ming.oritechaddonsone.network.FluidProxyNetworking;

/**
 * The Fluid Proxy page (流体栏代理): the fluid counterpart of {@link ItemProxyAddonPage}.
 * <p>
 * It serves both uses the plugin has:
 * <ul>
 *     <li><b>placed plugin</b> - the page <em>is</em> the screen: the machine's own GUI, with its fluid
 *     tanks in the gauges the machine draws them in, and a click picks the one tank every face of the
 *     plugin proxies (see {@code FluidProxyAddonBlockEntity}),</li>
 *     <li><b>inside an Extension Addon</b> - the same cube net as the Item Proxy page, one tank per face:
 *     a left click on a face opens the machine's tank page for that face, a right click clears it, and the
 *     counter reads configured faces out of the stored fluid proxy addons.</li>
 * </ul>
 * <b>The picker is the machine's GUI, not a grid of our own.</b> It is the top band of Oritech's machine
 * screen - the same background texture and the same tank gauges, at the coordinates the machine's screen
 * handler passes to {@code DisplayDataSource.CreateFluid} (see {@link MachineTankLayout}) - so a tank sits
 * where the player knows it from the machine's own screen and looks exactly like it, down to Oritech's
 * gauge frame ({@link FluidDisplayWidget#renderGauge}). Below that band sits the usual prompt line; the
 * block's item is the panel's title icon, as on the Item Proxy page.
 * <p>
 * The tanks themselves are a server snapshot ({@code FluidProxyNetworking.RequestTanks}) - together with
 * their gauges, because only the server side of this addon can resolve the machine - so the page never
 * reads the machine's block entity, never sends during render (the snapshot is refreshed from the screen's
 * container tick; see {@link FluidProxyState#tick}) and never stores a binding itself: a click only sends
 * the packet, and the server's data slot paints the selection.
 */
public final class FluidProxyAddonPage implements AddonPage {

    /** Id of this page, also the suffix of its language keys. */
    public static final String ID = "fluid_proxy";

    private static final String LABEL_KEY = "gui.oritechaddonsone.page." + ID;

    /** Fallback tab texture; the tab draws Oritech's portable tank item instead (see {@link #iconStack()}). */
    private static final Identifier ICON =
            Identifier.fromNamespaceAndPath("oritechaddonsone", "textures/block/tank_addon.png");

    /**
     * Height of the machine GUI the picker repaints: everything above the player inventory of Oritech's
     * machine screens. {@code OritechScreenHandler} starts the player inventory at Y 84, so the machine's
     * own tanks and slots all live in these 84 pixels - but the last one, row 83 of
     * {@code gui_base.png}, is the dark separator Oritech draws between the machine and the inventory.
     * The band stops before it, so the prompt line below reads as part of the same panel instead of being
     * cut off by a divider.
     */
    public static final int MACHINE_BAND = 83;

    /** Height of the prompt line below the machine band, inside the picker panel. */
    private static final int PROMPT_BAND = AddonPickerPanel.HEIGHT - MACHINE_BAND;

    /**
     * Height of {@link OritechMachineScreen#BACKGROUND}: Oritech's {@code gui_base.png} is 176x166, which
     * is also the size it passes to its widget screens. Only the top {@link #MACHINE_BAND} pixels of it are
     * drawn; the rest is the player inventory area, which belongs to this GUI and not to the machine.
     */
    private static final int MACHINE_GUI_HEIGHT = 166;

    /** Frame drawn around the picker panel, so the machine's light GUI reads against our panel body. */
    private static final int PANEL_FRAME = 2;

    /**
     * Height of the title label and the padding of its text: Oritech's own title bar builds a 14 pixel
     * label next to the 28 pixel icon ({@code OritechWidgetScreen#addTitle}), so the name is drawn on the
     * same surface and in the same size as on Oritech's inventory proxy screen.
     */
    private static final int TITLE_LABEL_HEIGHT = 14;
    private static final int TITLE_LABEL_PADDING = 5;
    /** Inset of the item inside Oritech's 28 pixel title icon box (its own {@code addTitle} values). */
    private static final int TITLE_ICON_PADDING = 2;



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

    /**
     * The tab shows Oritech's portable tank item: the plugin proxies exactly that kind of tank, and the item
     * renderer draws it the way the creative inventory does (see {@link AddonPage#iconStack()}).
     */
    @Override
    public ItemStack iconStack() {
        return new ItemStack(BlockContent.PORTABLE_TANK.get().asItem());
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(AddonPageContext context, GuiGraphicsExtractor graphics, float partialTick,
            double mouseX, double mouseY) {
        var menu = context.menu();

        // A placed plugin has exactly this page, so there is no net: the machine's GUI is the whole content.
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
     * Draws the picker: the machine's own GUI band with its tank gauges, the prompt line below it, and the
     * title icon above it.
     * <p>
     * In the Extension Addon's page this is a modal step over the net (a dark backdrop is painted first);
     * for a placed plugin it is the whole page. The panel is placed by {@link AddonPickerPanel#place}, so
     * it keeps the same position and size Oritech's own inventory proxy screen would have.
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

        drawMachineBand(graphics, panelX, panelY);

        // the prompt line lives in the band below the machine GUI, on Oritech's own light panel
        new SurfaceWidget(panelX, panelY + MACHINE_BAND, AddonPickerPanel.WIDTH, PROMPT_BAND, OritechSurface.PANEL)
                .render(graphics, 0, 0, 0f);

        var view = FluidProxyState.view(menu.position());
        if (view == null) {
            centered(graphics, font, panelX, panelY,
                    Component.translatable("gui.oritechaddonsone.fluid_proxy.loading"));
        } else if (view.tanks().isEmpty()) {
            centered(graphics, font, panelX, panelY,
                    Component.translatable("gui.oritechaddonsone.fluid_proxy.no_machine"));
        } else {
            drawGauges(graphics, menu, face, view, placed, panelX, panelY, mouseX, mouseY);
            prompt(graphics, font, panelX, panelY);
        }

        header(graphics, context, menu, placed, !modal);
    }

    /**
     * The machine's GUI band: the first {@link #MACHINE_BAND} pixels of Oritech's machine screen
     * background, drawn 1:1 so the machine's own tanks land on their own coordinates.
     */
    private static void drawMachineBand(GuiGraphicsExtractor graphics, int panelX, int panelY) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, OritechMachineScreen.BACKGROUND,
                panelX, panelY, 0, 0,
                AddonPickerPanel.WIDTH, MACHINE_BAND, AddonPickerPanel.WIDTH, MACHINE_BAND,
                AddonPickerPanel.WIDTH, MACHINE_GUI_HEIGHT);
    }

    /**
     * The machine's tanks, each at the rectangle its own GUI draws it in. The fluid, its colour and its
     * fill level come straight from Oritech's {@link FluidDisplayWidget#renderGauge}, so a gauge is pixel
     * for pixel the one the machine's screen shows.
     * <p>
     * The tank the open face proxies is framed in green (the same marker a configured face uses on the
     * net), so the page shows what is configured before the player changes it; the tank under the mouse
     * gets a light wash.
     */
    private void drawGauges(GuiGraphicsExtractor graphics, ExtensionAddonMenu menu, int face,
            FluidProxyState.TankView view, AddonPickerPanel.Placed placed, int panelX, int panelY,
            double mouseX, double mouseY) {
        var selected = selectedTank(menu, face);

        for (var gauge : view.gauges()) {
            if (gauge.tank() < 0 || gauge.tank() >= view.tanks().size()) continue;

            int x = panelX + gauge.x();
            int y = panelY + gauge.y();
            var tank = view.tanks().get(gauge.tank());

            FluidDisplayWidget.renderGauge(graphics, x, y, gauge.width(), gauge.height(),
                    tank.fillRatio(), tank.stack());

            if (selected != null && selected == gauge.tank()) {
                graphics.fill(x - 1, y - 1, x + gauge.width() + 1, y, 0xFF2ECC71);
                graphics.fill(x - 1, y + gauge.height(), x + gauge.width() + 1, y + gauge.height() + 1, 0xFF1E8C4C);
                graphics.fill(x - 1, y, x, y + gauge.height(), 0xFF2ECC71);
                graphics.fill(x + gauge.width(), y, x + gauge.width() + 1, y + gauge.height(), 0xFF1E8C4C);
            } else if (isOverGauge(gauge, placed.innerX(), placed.innerY(), mouseX, mouseY)) {
                graphics.fill(x, y, x + gauge.width(), y + gauge.height(), 0x33FFFFFF);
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

    /** The prompt of the picker, centred in the band below the machine GUI. */
    private static void prompt(GuiGraphicsExtractor graphics, Font font, int panelX, int panelY) {
        var string = Component.translatable("gui.oritechaddonsone.fluid_proxy.prompt").getString();
        graphics.text(font, string, panelX + (AddonPickerPanel.WIDTH - font.width(string)) / 2,
                panelY + MACHINE_BAND + (PROMPT_BAND - 8) / 2, AddonPanelStyle.PANEL_TEXT, false);
    }

    /** One centred line of the machine band, for the loading and "no machine" states. */
    private static void centered(GuiGraphicsExtractor graphics, Font font, int panelX, int panelY,
            Component text) {
        var string = text.getString();
        graphics.text(font, string, panelX + (AddonPickerPanel.WIDTH - font.width(string)) / 2,
                panelY + (MACHINE_BAND - 8) / 2, AddonPanelStyle.PANEL_TEXT, false);
    }

    /** The plugin's own item as the panel's title icon, like Oritech's widget screens. */
    /**
     * The header above the picker: the plugin's item as the panel's title icon, like Oritech's widget
     * screens. A placed plugin gets Oritech's whole title bar - the icon box and, to its right, the plugin's
     * name on a panel label - built from Oritech's own {@link ItemWidget} and {@link LabelWidget} and with
     * the same geometry {@code OritechWidgetScreen#addTitle} uses, so the icon is drawn at the widget's
     * inner size instead of a bare 16x16 item and the name sits right next to it, exactly like Oritech's
     * inventory proxy screen. The Extension Addon's panel already carries a title of its own, so the modal
     * picker of that page shows the icon alone.
     */
    private static void header(GuiGraphicsExtractor graphics, AddonPageContext context, ExtensionAddonMenu menu,
            AddonPickerPanel.Placed placed, boolean titled) {
        var font = Minecraft.getInstance().font;
        var title = titled ? title(menu) : null;
        var labelWidth = title == null ? 0 : font.width(title) + TITLE_LABEL_PADDING * 2;

        // Oritech puts the title bar slightly right of centre, and right aligns it when the name is long
        int iconPanelX = placed.innerX();
        if (title == null) {
            iconPanelX = placed.iconX();
        } else {
            var combined = AddonPickerPanel.ICON_SIZE + labelWidth + 2;
            var offset = title.getString().length() > 15
                    ? AddonPickerPanel.WIDTH - combined
                    : (AddonPickerPanel.WIDTH - combined) * 65 / 100;
            iconPanelX += Math.max(0, offset);
        }

        int left = context.screenX(iconPanelX);
        int top = context.screenY(placed.iconY());

        var iconWidget = new ItemWidget(left, top, AddonPickerPanel.ICON_SIZE, icon(menu));
        iconWidget.withSurface(OritechSurface.PANEL);
        iconWidget.withPadding(Insets.of(0, TITLE_ICON_PADDING, TITLE_ICON_PADDING + 1, TITLE_ICON_PADDING));
        iconWidget.withShowOverlay(false);
        iconWidget.withTooltipFromStack(false);
        iconWidget.render(graphics, 0, 0, 0f);

        if (title == null) return;

        int labelX = left + AddonPickerPanel.ICON_SIZE + TITLE_ICON_PADDING + 6;
        var label = new LabelWidget(labelX, top + 9, labelWidth, TITLE_LABEL_HEIGHT, title);
        label.withSurface(OritechSurface.PANEL);
        label.withPadding(Insets.of(5, 0, 1, 10));
        label.withDarkColor();
        label.render(graphics, 0, 0, 0f);
    }

    /** The title of the page on this GUI: the name of the plugin block. */
    @Nullable
    private static Component title(ExtensionAddonMenu menu) {
        var block = menu.addonBlock();
        if (block == null) return null;
        var name = block.getName();
        return name.getString().isEmpty() ? null : name;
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
            if (!isOverAnyGauge(placed, menu, mouseX, mouseY)) {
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
        var tank = tankAt(placed, menu, mouseX, mouseY);
        if (tank == null) return false;

        var current = selectedTank(menu, face);
        if (button == 1) {
            if (current != null) {
                FluidProxyState.close();
                send(new FluidProxyNetworking.ClearTank(menu.position(), face));
            }
            return true;
        }

        if (current != null && current.equals(tank)) return true;

        FluidProxyState.select(tank);
        send(new FluidProxyNetworking.BindTank(menu.position(), face, tank));
        return true;
    }

    @Override
    public List<Component> tooltipAt(AddonPageContext context, double mouseX, double mouseY) {
        var menu = context.menu();
        var placed = AddonPickerPanel.place(context);

        if (!menu.fluidProxyOnly() && !FluidProxyState.isOpen(menu.position())) return List.of();
        if (!menu.fluidProxyOnly() && !isOverAnyGauge(placed, menu, mouseX, mouseY)) return List.of();

        var tank = tankAt(placed, menu, mouseX, mouseY);
        var view = FluidProxyState.view(menu.position());
        if (tank == null || view == null || tank >= view.tanks().size()) return List.of();

        return fluidTooltip(view.tanks().get(tank));
    }

    /**
     * The tooltip of one gauge: the content line of Oritech's own fluid tooltip - its amount and fluid name,
     * or "empty" - and nothing else.
     * <p>
     * That tooltip is a single translatable component whose text contains newlines and a usage hint of
     * Oritech's own tank widget ("left-click with a fluid container to insert, right-click to extract"). The
     * tooltip renderer does not break a line at those newlines - it wraps by width, so the newline came out
     * as a missing glyph box in the middle of one long line - and the hint is wrong here anyway: on this
     * page a left click picks the tank and a right click clears it. The text is therefore split at its first
     * newline and only the content line is shown.
     */
    private static List<Component> fluidTooltip(FluidTankInfo tank) {
        var text = DisplayDataSource.getFluidTooltip(tank.stack()).getString();
        var end = text.indexOf('\n');
        return List.of(Component.literal(end < 0 ? text : text.substring(0, end)));
    }

    // ------------------------------------------------------------------ helpers

    /** Tank index under the mouse, or {@code null} while it is not on a drawn gauge. */
    @Nullable
    private static Integer tankAt(AddonPickerPanel.Placed placed, ExtensionAddonMenu menu,
            double mouseX, double mouseY) {
        var view = FluidProxyState.view(menu.position());
        if (view == null) return null;

        for (var gauge : view.gauges()) {
            if (gauge.tank() >= 0 && gauge.tank() < view.tanks().size()
                    && isOverGauge(gauge, placed.innerX(), placed.innerY(), mouseX, mouseY)) {
                return gauge.tank();
            }
        }
        return null;
    }

    private static boolean isOverAnyGauge(AddonPickerPanel.Placed placed, ExtensionAddonMenu menu,
            double mouseX, double mouseY) {
        return tankAt(placed, menu, mouseX, mouseY) != null;
    }

    /** True while a panel relative position is on the given gauge; the gauge's own coordinates are GUI ones. */
    private static boolean isOverGauge(MachineTankLayout.Gauge gauge, int panelX, int panelY,
            double mouseX, double mouseY) {
        return gauge.contains(mouseX - panelX, mouseY - panelY);
    }

    /** Sends a packet to the server; the page is client only, so this is its one way to talk back. */
    private static void send(CustomPacketPayload payload) {
        ClientPacketDistributor.sendToServer(payload);
    }
}
