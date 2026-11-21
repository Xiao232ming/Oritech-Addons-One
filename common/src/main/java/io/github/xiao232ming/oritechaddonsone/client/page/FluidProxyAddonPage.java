package io.github.xiao232ming.oritechaddonsone.client.page;

import java.util.List;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;

import dev.architectury.fluid.FluidStack;
import dev.architectury.hooks.fluid.FluidStackHooks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import rearth.oritech.api.networking.NetworkManager;
import rearth.oritech.api.screen.Insets;
import rearth.oritech.api.screen.OritechSurface;
import rearth.oritech.api.screen.data.DisplayDataSource;
import rearth.oritech.api.screen.widgets.SurfaceWidget;
import rearth.oritech.util.ColorHelper;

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
 * a chunk the client has not loaded. Every cell is drawn like Oritech's own
 * {@code FluidDisplayWidget} draws a tank gauge - the fluid sprite tinted with the fluid's colour, the empty
 * part covered by the overlay and Oritech's frame blitted on top (see {@link #renderFluidGauge}) - so a cell
 * reads exactly like the tank gauges elsewhere in Oritech.
 * <p>
 * The page never reads the machine's block entity, never sends during render (the snapshot is refreshed from
 * the screen's container tick; see {@link FluidProxyState#tick}) and never stores a binding itself - a click
 * only sends the packet, and the server's data slot paints the selection.
 */
public final class FluidProxyAddonPage implements AddonPage {

    /** Id of this page, also the suffix of its language keys. */
    public static final String ID = "fluid_proxy";

    private static final String LABEL_KEY = "gui.oritechaddonsone.page." + ID;

    /** Tab icon: the tank addon's own texture, per the "reuse the tank addon art" decision. */
    private static final ResourceLocation ICON =
            ResourceLocation.fromNamespaceAndPath("oritechaddonsone", "textures/block/tank_addon.png");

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

    // ------------------------------------------------------------------ Oritech's tank gauge look

    /**
     * Oritech's own tank gauge art: the frame is the top left 14x50 region of its machine GUI components,
     * stretched over the cell, and the fluid is drawn from that same texture sheet like
     * {@code FluidDisplayWidget} does in 1.21.1.
     */
    private static final ResourceLocation GUI_COMPONENTS =
            ResourceLocation.fromNamespaceAndPath("oritech", "textures/gui/modular/machine_gui_components.png");
    private static final int FRAME_REGION_WIDTH = 14;
    private static final int FRAME_REGION_HEIGHT = 50;
    private static final int FLUID_BACKGROUND = ColorHelper.argb(0.06F, 0.18F, 0.24F);
    private static final int OVERLAY_COLOR = ColorHelper.argb(0.31F, 0.31F, 0.31F);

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

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(AddonPageContext context, GuiGraphics graphics, float partialTick,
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
    private void drawCounter(AddonPageContext context, GuiGraphics graphics, int configured, int maximum) {
        var font = Minecraft.getInstance().font;
        var text = Component.translatable("gui.oritechaddonsone.fluid_proxy.counter", configured, maximum)
                .getString();
        var layout = context.layout();

        graphics.drawString(font, text, context.screenX(layout.counterRight() - font.width(text)),
                context.screenY(layout.counterY()), AddonPanelStyle.PANEL_TEXT, false);
    }

    /**
     * Draws the tank panel: Oritech's own 176x100 bedrock panel with the machine's tanks as gauges.
     * <p>
     * In the Extension Addon's page this is a modal step over the net (a dark backdrop is painted first);
     * for a placed plugin it is the whole page. The panel is placed by {@link AddonPickerPanel#place}, so it
     * keeps the same position and size Oritech's own inventory proxy screen would have.
     */
    private void drawTankPanel(AddonPageContext context, GuiGraphics graphics, ExtensionAddonMenu menu,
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
    private void drawTanks(AddonPageContext context, GuiGraphics graphics, ExtensionAddonMenu menu,
            int face, AddonPickerPanel.Placed placed, List<FluidTankInfo> tanks, double mouseX, double mouseY) {
        var selected = selectedTank(menu, face);
        int shown = Math.min(tanks.size(), MAX_TANKS);

        for (int index = 0; index < shown; index++) {
            int x = placed.innerX() + GRID_X + (index % COLUMNS) * (CELL + GAP);
            int y = placed.innerY() + GRID_Y + (index / COLUMNS) * (CELL + GAP);
            var tank = tanks.get(index);

            renderFluidGauge(graphics, context.screenX(x), context.screenY(y), CELL, CELL,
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

    /**
     * One tank cell in Oritech's gauge look.
     * <p>
     * This is the 1.21.1 port of Oritech's {@code FluidDisplayWidget.renderGauge}, which only exists on
     * 26.1.2: its fluid background, the still sprite of the fluid tiled over the cell and tinted with the
     * fluid's colour, the overlay over the empty part, and the frame region of Oritech's machine GUI
     * components on top. It is written here instead of touching Oritech, as agreed, and it reads the very
     * same Oritech helpers ({@link FluidStackHooks}, {@link ColorHelper}) so the cell matches the gauges in
     * Oritech's own screens.
     */
    private static void renderFluidGauge(GuiGraphics graphics, int x, int y, int width, int height,
            float fillRatio, @Nullable FluidStack stack) {
        var sprite = stack == null || stack.isEmpty() ? null : FluidStackHooks.getStillTexture(stack);
        var color = stack == null || stack.isEmpty() ? 0xFFFFFFFF : ColorHelper.makeOpaque(FluidStackHooks.getColor(stack));
        var ratio = Math.max(0F, Math.min(1F, fillRatio));

        graphics.fill(x, y, x + width, y + height, FLUID_BACKGROUND);
        if (sprite != null && ratio > 0F) {
            renderFluidSprite(graphics, x, y, width, height, sprite, color);
        }

        int overlayHeight = (int) (height * (1F - ratio) * 0.98F);
        if (overlayHeight > 0) graphics.fill(x, y, x + width, y + overlayHeight, OVERLAY_COLOR);

        graphics.blit(GUI_COMPONENTS, x, y, width, height, 48F, 0F,
                FRAME_REGION_WIDTH, FRAME_REGION_HEIGHT, 98, 96);
    }

    /**
     * The fluid's still sprite over the whole cell, tiled when the sprite is smaller than the cell and
     * tinted with the fluid colour - Oritech's own {@code FluidDisplayWidget#renderFluidSprite}.
     */
    private static void renderFluidSprite(GuiGraphics graphics, int x, int y, int width, int height,
            TextureAtlasSprite sprite, int color) {
        float red = (color >> 16 & 0xFF) / 255F;
        float green = (color >> 8 & 0xFF) / 255F;
        float blue = (color & 0xFF) / 255F;

        RenderSystem.setShaderTexture(0, sprite.atlasLocation());
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        Matrix4f matrix = graphics.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance().begin(Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);

        float u0 = sprite.getU0();
        float v0 = sprite.getV0();
        float u1 = sprite.getU1();
        float v1 = sprite.getV1();
        int spriteWidth = Math.max(sprite.contents().width(), 16);
        int spriteHeight = Math.max(sprite.contents().height(), 16);

        for (int tileY = 0; tileY < height; tileY += spriteHeight) {
            for (int tileX = 0; tileX < width; tileX += spriteWidth) {
                int drawWidth = Math.min(spriteWidth, width - tileX);
                int drawHeight = Math.min(spriteHeight, height - tileY);
                float tileU1 = u0 + (u1 - u0) * drawWidth / spriteWidth;
                float tileV1 = v0 + (v1 - v0) * drawHeight / spriteHeight;
                buffer.addVertex(matrix, x + tileX, y + tileY + drawHeight, 0F).setUv(u0, tileV1).setColor(red, green, blue, 1F);
                buffer.addVertex(matrix, x + tileX + drawWidth, y + tileY + drawHeight, 0F).setUv(tileU1, tileV1).setColor(red, green, blue, 1F);
                buffer.addVertex(matrix, x + tileX + drawWidth, y + tileY, 0F).setUv(tileU1, v0).setColor(red, green, blue, 1F);
                buffer.addVertex(matrix, x + tileX, y + tileY, 0F).setUv(u0, v0).setColor(red, green, blue, 1F);
            }
        }

        BufferUploader.drawWithShader(buffer.buildOrThrow());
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

    /** The prompt line of the tank panel, centred at the same Y as Oritech's own proxy screen. */
    private static void prompt(GuiGraphics graphics, Font font, int panelX, int panelY, Component text) {
        var string = text.getString();
        graphics.drawString(font, string, panelX + (AddonPickerPanel.WIDTH - font.width(string)) / 2,
                panelY + AddonPickerPanel.PROMPT_Y, AddonPanelStyle.PANEL_TEXT, false);
    }

    /** One centred line of the panel, for the loading and "no machine" states. */
    private static void centered(GuiGraphics graphics, Font font, int panelX, int panelY, Component text) {
        var string = text.getString();
        graphics.drawString(font, string, panelX + (AddonPickerPanel.WIDTH - font.width(string)) / 2,
                panelY + (AddonPickerPanel.HEIGHT - 8) / 2, AddonPanelStyle.PANEL_TEXT, false);
    }

    /** The plugin's own item as the panel's title icon, like Oritech's widget screens. */
    private static void header(GuiGraphics graphics, AddonPageContext context, ExtensionAddonMenu menu,
            AddonPickerPanel.Placed placed) {
        int left = context.screenX(placed.iconX());
        int top = context.screenY(placed.iconY());

        new SurfaceWidget(left, top, AddonPickerPanel.ICON_SIZE, AddonPickerPanel.ICON_SIZE, OritechSurface.PANEL)
                .withPadding(Insets.of(0, AddonPickerPanel.ICON_PADDING, AddonPickerPanel.ICON_PADDING,
                        AddonPickerPanel.ICON_PADDING))
                .render(graphics, 0, 0, 0f);

        graphics.renderItem(icon(menu), left + AddonPickerPanel.ICON_PADDING, top + AddonPickerPanel.ICON_PADDING);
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
        NetworkManager.sendToServer(payload);
    }
}
