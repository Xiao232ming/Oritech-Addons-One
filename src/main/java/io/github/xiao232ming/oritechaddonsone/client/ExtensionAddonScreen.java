package io.github.xiao232ming.oritechaddonsone.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import io.github.xiao232ming.oritechaddonsone.client.page.AddonPage;
import io.github.xiao232ming.oritechaddonsone.client.page.AddonPageContext;
import io.github.xiao232ming.oritechaddonsone.client.page.AddonPageRegistry;
import io.github.xiao232ming.oritechaddonsone.client.page.AddonPickerPanel;
import io.github.xiao232ming.oritechaddonsone.client.page.AddonTabStrip;
import io.github.xiao232ming.oritechaddonsone.client.page.FluidProxyState;
import io.github.xiao232ming.oritechaddonsone.client.page.DestroyPageState;
import io.github.xiao232ming.oritechaddonsone.client.page.ProxyPickerState;
import io.github.xiao232ming.oritechaddonsone.client.page.ExtensionTransferPickerState;
import io.github.xiao232ming.oritechaddonsone.client.page.TransferPickerState;
import io.github.xiao232ming.oritechaddonsone.client.page.TransferAddonState;
import io.github.xiao232ming.oritechaddonsone.menu.ExtensionAddonLayout;
import io.github.xiao232ming.oritechaddonsone.menu.ExtensionAddonMenu;

/**
 * Screen of the Extension Addons and of the Wireless Extension Docks.
 * <p>
 * The panel is drawn procedurally instead of using a background texture, because the amount of plugin
 * slots is configurable (1-72): the layout is derived from the menu and extra rows are added as needed.
 * <p>
 * The panel carries a {@linkplain AddonTabStrip tab strip} on its right edge, one tab per registered
 * {@link io.github.xiao232ming.oritechaddonsone.client.page.AddonPage}. The strip is part of the GUI width
 * ({@link ExtensionAddonLayout#TOTAL_WIDTH}) so the panel and its tabs stay centred together; the panel
 * body itself is sized by the layout (vanilla width plus the layout's free strip, and tall enough for the
 * Item Proxy page's net). Only the page that is drawn inside it changes when a tab is clicked, and the
 * page list itself is refreshed while the GUI is open when the block's contents change. Pages are a
 * presentation detail: the menu slots, their positions and the sync are the same as before, and the tab
 * strip holds no state that the server ever sees.
 * <p>
 * A <b>placed fluid proxy plugin</b> is the one block shown by this screen that is not a container and has
 * exactly one page: it gets a compact window instead - the tank picker with its title icon, without the
 * addon panel and the tab strip (see {@link #compact}), which is the shape of Oritech's own inventory proxy
 * screen.
 * <p>
 * This class lives in a client only package and is only referenced from
 * {@link OritechAddonsOneClient}, so it is never loaded on a dedicated server.
 */
public class ExtensionAddonScreen extends AbstractContainerScreen<ExtensionAddonMenu> {

    /**
     * Size of the compact GUI a <b>placed</b> fluid proxy plugin gets: the tank picker panel (176x100, the
     * size of Oritech's inventory proxy screen) and the 28px title icon above it. The panel itself carries
     * the whole look - no frame, no addon panel behind it and no tab strip (see {@link #compact}).
     */
    private static final int COMPACT_WIDTH = AddonPickerPanel.WIDTH;
    private static final int COMPACT_HEIGHT = AddonPickerPanel.HEIGHT + AddonPickerPanel.ICON_SIZE + 2;

    private final ExtensionAddonLayout layout;
    private final AddonTabStrip tabs;

    /**
     * True while this screen belongs to a placed fluid proxy plugin: that block has one page and is not a
     * container, so its window is only the tank picker - no addon panel behind it and no tab strip beside
     * it, exactly the shape of Oritech's own inventory proxy screen.
     */
    private final boolean compact;

    /** Where the panel currently is; rebuilt in {@link #init()} because the screen can be resized. */
    private AddonPageContext context;

    /**
     * True while the visible page is the one that drags something of its own - the 3D page of 传输插件, whose
     * model is rotated by dragging over it. Only then are {@link #mouseDragged} / {@link #mouseReleased} forwarded
     * to the page: every other page keeps vanilla's drag handling untouched, so a page can never accidentally eat
     * the drag of an item the player is moving across a slot.
     */
    private boolean pageDrags;

    /**
     * True while the visible page is the one that uses the mouse wheel - the 3D page of 传输插件, whose model is
     * zoomed by scrolling over it. It is the wheel's counterpart of {@link #pageDrags} and is set the same way
     * ({@link #syncVisiblePage}), so no other page can receive a scroll it does not expect.
     */
    private boolean pageScrolls;

    public ExtensionAddonScreen(ExtensionAddonMenu menu, Inventory inventory, Component title) {
        // the panel plus the tab strip on its right edge: the whole GUI is centred, a click on a tab counts
        // as a click inside the GUI, and no tab can leave the window. A placed fluid proxy plugin has no
        // strip and no addon panel: its window is just the picker, see COMPACT_WIDTH/COMPACT_HEIGHT.
        super(menu, inventory, title, windowWidth(menu), windowHeight(menu));
        this.layout = menu.layout();
        this.compact = menu.fluidProxyOnly();
        // the pages depend on the block this menu belongs to (wired addon or wireless dock)
        this.tabs = new AddonTabStrip(AddonPageRegistry.pages(menu));
        // The label belongs to the player inventory, so it is anchored to the first inventory row (the
        // vanilla twelve pixel gap) instead of to the panel's bottom border, which follows the page.
        this.inventoryLabelY = this.layout.inventoryLabelY();
    }

    /** Width of the window: the addon panel plus the tab strip, or the compact picker of a placed plugin. */
    private static int windowWidth(ExtensionAddonMenu menu) {
        return menu.fluidProxyOnly() ? COMPACT_WIDTH : ExtensionAddonLayout.TOTAL_WIDTH;
    }

    /** Height of the window; see {@link #windowWidth(ExtensionAddonMenu)}. */
    private static int windowHeight(ExtensionAddonMenu menu) {
        return menu.fluidProxyOnly() ? COMPACT_HEIGHT : menu.layout().imageHeight();
    }

    @Override
    protected void init() {
        super.init();
        // the panel origin is only known once super.init() has centred the screen
        this.context = new AddonPageContext(this.menu, this.layout, this.leftPos, this.topPos,
                compact ? COMPACT_WIDTH : ExtensionAddonLayout.WIDTH,
                compact ? COMPACT_HEIGHT : this.layout.imageHeight());
        this.tabs.layout(this.leftPos, this.topPos, this.width);
        this.tabs.setSelectionListener(this::syncVisiblePage);
        this.syncVisiblePage();
    }

    /**
     * Tells the menu which page the screen shows.
     * <p>
     * A page owns its slots: the plugin slots are the plugin page's and the reserved single item slot the
     * wireless page's, so exactly one group is active - the Item Proxy page owns no menu slot at all, so
     * neither group is. The screen asks a slot for its activity before it draws it and before it hands a
     * click to it, which is why this single flag per group is what keeps the pages apart: no plugin item
     * can appear on the proxy page's net and no reserved item on the plugin grid. That is a client side
     * display and clicking decision - the server never sees it and the slots exist either way.
     */
    private void syncVisiblePage() {
        var page = this.tabs.selectedPage();
        this.menu.setPluginPageActive(page == AddonPageRegistry.pluginPage());
        this.menu.setWirelessPageActive(page == AddonPageRegistry.wirelessPage());
        // the 3D page of 传输插件 is that plugin's whole GUI: the player inventory stays out of it the way it
        // stays out of the modal step below, so nothing is drawn over the panel and no click can reach a slot
        // behind it
        this.pageDrags = page == AddonPageRegistry.transferPage();
        // and the same page is the one that zooms on the wheel, so the scroll is only forwarded to it
        this.pageScrolls = page == AddonPageRegistry.transferPage();
        // leaving one of the picking pages closes whatever picker was open on it, so coming back starts
        // fresh
        if (page != AddonPageRegistry.proxyPage()) {
            ProxyPickerState.close();
        }
        if (page != AddonPageRegistry.extensionTransferPage()) {
            ExtensionTransferPickerState.close();
        }
        // The 传输插件 page has its own modal state, because it can be shown next to the cube net page of the
        // same block: the guard above must not close the transfer page's modal the frame it opens
        if (page != AddonPageRegistry.transferPage()) {
            TransferPickerState.close();
        }
        // the Fluid Proxy page's tank picker is a modal step of that page, so leaving it closes the step
        if (page != AddonPageRegistry.fluidProxyPage()) {
            FluidProxyState.close();
        }
        // The Item Proxy, Extension Transfer and 传输插件 pages' configuration panels are opaque modal steps over
        // the whole panel, and the player inventory is extracted after the page - so the inventory is hidden while
        // one of those panels is open, which is what makes the panel read as a full page like Oritech's own
        // inventory proxy screen. The slot positions, their ids and everything the server sees are untouched.
        var modalOpen = modalOpen();
        // The 传输插件 page is a whole page of its own besides that: it is the only page of the placed plugin and one
        // tab of an Extension Addon that stores one, and while it is visible the panel is the transfer configuration -
        // the model, the counter and the hint - with no inventory under it, exactly like the placed plugin's screen.
        // This runs on every frame of the open GUI (see extractBackground) as well as on init and on every tab change,
        // so leaving the page or closing the GUI puts the slots back without anything else having to remember it.
        var transferOnly = page == AddonPageRegistry.transferPage();
        // The Redstone Control page is the control unit's own configuration screen; in OUTPUT_SLOT that panel
        // is 194 pixels tall and would be covered by the player inventory, so the page owns the panel while
        // it is visible, exactly like the transfer-only pages above.
        var redstoneOnly = page == AddonPageRegistry.redstonePage();
        // a placed 流体栏代理插件 is a single-page GUI like the placed transfer plugin, so its own screen keeps
        // the player inventory out of the way as well
        this.menu.setPlayerSlotsActive(!modalOpen && !this.menu.transferOnly() && !this.menu.fluidProxyOnly()
                && !transferOnly && !redstoneOnly);
    }

    /**
     * True while one of the pages has its configuration panel open over the panel: the picker of the Item
     * Proxy, Extension Transfer and 传输插件 pages, or the tank picker of the Fluid Proxy page. Each of them
     * is a modal step over the whole panel, which is what both the slot activity ({@link #syncVisiblePage})
     * and the veiling of the tab strip ({@link #extractBackground}) go by.
     */
    private boolean modalOpen() {
        return ProxyPickerState.isOpen(this.menu.position())
                || ExtensionTransferPickerState.isOpen(this.menu.position())
                || TransferPickerState.isOpen(this.menu.position())
                || FluidProxyState.isOpen(this.menu.position());
    }

    /**
     * Rebuilds the strip whenever the pages the menu offers changed, so the Item Proxy tab appears as soon
     * as an inventory proxy addon is put in and disappears as soon as the last one is taken out - without
     * reopening the GUI.
     * <p>
     * The page list is a function of the block's contents ({@link AddonPageRegistry#pages}), and the
     * contents are menu slots, which the client sees as soon as the server syncs them; the cheap check
     * runs once per container tick. It never runs on the server: the menu has no idea which page is open.
     * {@link AddonTabStrip#setPages} keeps the selection while the selected page survives and falls back
     * to the plugin page - the first page - when it does not.
     */
    @Override
    protected void containerTick() {
        super.containerTick();

        var pages = AddonPageRegistry.pages(this.menu);
        // the fluid page keeps its tank snapshot fresh while it is the visible page; this is the only place
        // it asks, so no render pass ever sends a packet
        FluidProxyState.tick(this.menu, this.tabs.selectedPage() == AddonPageRegistry.fluidProxyPage());
        DestroyPageState.tick(this.menu, this.tabs.selectedPage() == AddonPageRegistry.destroyPage());
        if (this.tabs.shows(pages)) return;

        this.tabs.setPages(pages);
        // the rebuilt tabs are at (0, 0) until they are placed at the panel again
        this.tabs.layout(this.leftPos, this.topPos, this.width);
    }

    /**
     * Forgets the slot layouts the Item Proxy page asked the server for and the pickers both item pages had
     * open, and the rendered model state of the 传输插件 page. The layouts describe one machine, so keeping
     * them past the GUI would only leak memory (and show a stale machine after a relink); the model state holds a
     * built 3D model of one machine, which is rebuilt when its GUI is opened again.
     */
    @Override
    public void removed() {
        super.removed();
        ProxyPickerState.clear();
        ExtensionTransferPickerState.clear();
        TransferPickerState.clear();
        FluidProxyState.clear();
        DestroyPageState.clear();
        // only this GUI's own model: another addon screen can be open at the same time
        var level = this.minecraft == null ? null : this.minecraft.level;
        if (level != null) {
            TransferAddonState.clear(GlobalPos.of(level.dimension(), this.menu.position()));
        }
        // and the cell-face map the server sent for this block, for the same reason - the next time this GUI is
        // opened the server sends it again with the menu. It is dropped under the position it is held under, which
        // is the plugin's and not this menu's: an addon's screen shows a transfer plugin standing in its slots
        // (see ExtensionAddonMenu#transferPluginPos), and one that was taken out meanwhile has no position of its
        // own to drop - its map then simply stays until the client's next GUI is closed, which clears every map.
        // The cell-face map the server sends (TransferFaceState) is deliberately NOT dropped here.
        //
        // It used to be, under the position of the block this GUI belongs to, and that is wrong twice over now:
        // the map is keyed by the *machine* (one machine can be served by several transfer plugins, and all of
        // their pages draw the same settings - see MachineFaceConfigs), so dropping it by a block position either
        // misses the entry or, when the two happen to be equal, wipes the whole client-side cache. What the player
        // then sees is a page whose settings are gone although the server still has them, and the only cure is a
        // round trip that may not happen again: the server sends its map when a menu opens and after every change,
        // and a stale cache entry for a machine that is no longer served costs one small map and nothing else.
    }

    /**
     * Adds the tooltip of the hovered tab and of whatever the visible page put under the mouse.
     * <p>
     * On 26.1.2 tooltips are collected while the frame is extracted and shown afterwards, so this runs
     * after {@code super.extractRenderState} - which collects the hovered item tooltip - exactly like
     * Oritech's own widget screens do it. The tab strip is outside every slot, so only one of the two
     * tooltips can ever be hovered at a time.
     */
    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (!this.compact) {
            this.tabs.renderTooltip(graphics, this.font, mouseX, mouseY);
        }
        extractPageTooltip(graphics, mouseX, mouseY);
    }

    /**
     * Hands the tooltip a page offers for its own controls to the frame, unless the mouse is over an item
     * - an item's own tooltip is the more interesting one, and a page only has to explain a control that
     * holds no item of its own. No page uses this today (the wireless page's reserved slot shows no text
     * at all), but the hook is what such a control would be explained with.
     */
    private void extractPageTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (this.context == null) return;
        if (this.hoveredSlot != null && this.hoveredSlot.hasItem()) return;

        var lines = this.tabs.selectedPage().tooltipAt(this.context, mouseX - this.leftPos, mouseY - this.topPos);
        if (!lines.isEmpty()) {
            graphics.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
        }
    }

    /**
     * Draws the panel's title, and the player inventory's label only while the inventory is really shown.
     * <p>
     * Vanilla's {@link AbstractContainerScreen#extractLabels} always draws both labels and it runs after the
     * background, so the inventory label ("物品栏") used to stay visible in the middle of the Item Proxy
     * page's configuration panel - a light grey box floating next to Oritech's page, over an inventory the
     * modal step hides anyway. The title stays: it belongs to the panel itself.
     */
    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        // the compact window of a placed plugin has no title row: the picker's own icon labels it
        if (this.compact) return;
        if (this.menu.playerSlotsActive()) {
            super.extractLabels(graphics, mouseX, mouseY);
            return;
        }
        graphics.text(this.font, this.title, this.titleLabelX, this.titleLabelY, -12566464, false);
    }

    /**
     * Tabs are handled before the slot logic, and a click on a tab is consumed by the strip: vanilla
     * treats a click next to the panel as a click outside the GUI, which would start a quick craft or
     * throw the carried item into the world. A click that is not on a tab goes to the visible page first
     * and then to the slots, unchanged.
     */
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!this.compact && this.tabs.mouseClicked(event.x(), event.y(), event.button())) return true;

        var relativeX = event.x() - this.leftPos;
        var relativeY = event.y() - this.topPos;
        if (this.context != null && this.tabs.selectedPage().mouseClicked(this.context, relativeX, relativeY, event.button())) {
            return true;
        }

        return super.mouseClicked(event, doubleClick);
    }

    /**
     * Forwards a drag to the visible page while it is the page that drags something of its own - the 3D preview of
     * 传输插件, which rotates its model while the player drags over it. The page decides whether the drag belongs to
     * it by remembering where its own click landed ({@link AddonPage#mouseClicked}), so a drag that started on a
     * slot reaches vanilla's item dragging unchanged.
     * <p>
     * The coordinates are converted to the page's panel relative space exactly like they are for
     * {@link #mouseClicked}, and the movement is passed along so a page never has to remember the previous mouse
     * position itself.
     */
    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (!this.pageDrags || this.context == null) {
            return super.mouseDragged(event, dragX, dragY);
        }

        var relativeX = event.x() - this.leftPos;
        var relativeY = event.y() - this.topPos;
        if (this.tabs.selectedPage().mouseDragged(this.context, relativeX, relativeY, dragX, dragY, event.button())) {
            return true;
        }

        return super.mouseDragged(event, dragX, dragY);
    }

    /**
     * Tells the visible page that the button is up, so it can end a drag of its own even when the mouse left the
     * control it started on. The release is forwarded for the drag pages only, exactly like
     * {@link #mouseDragged}, and the click itself still reaches vanilla afterwards - a page that only watched a
     * drag must not swallow the release of a click that belongs to a slot.
     */
    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (this.pageDrags && this.context != null) {
            this.tabs.selectedPage().mouseReleased(this.context, event.x() - this.leftPos, event.y() - this.topPos,
                    event.button());
        }

        return super.mouseReleased(event);
    }

    /**
     * Forwards the mouse wheel to the visible page while the page is the one that uses it - the 3D preview of
     * 传输插件, which zooms its model. It is the wheel's counterpart of {@link #mouseDragged}.
     * <p>
     * The page decides whether the scroll belongs to it, by hit testing its own control itself: it is asked with the
     * same panel relative coordinates as {@link #mouseClicked}, and only a scroll over the model's own panel is
     * consumed. Everywhere else - and for every other page - this returns whatever vanilla answers, so the wheel goes
     * on doing what it did in the GUI.
     * <p>
     * {@code AbstractContainerScreen} does not override {@code mouseScrolled} (the inherited default only asks the
     * screen's child widgets, and this screen's page host has none that scroll), so {@code super} here is the same
     * answer vanilla would have given without this override.
     */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!this.pageScrolls || this.context == null) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }

        if (this.tabs.selectedPage().mouseScrolled(this.context, mouseX - this.leftPos, mouseY - this.topPos,
                scrollX, scrollY)) {
            return true;
        }

        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    /**
     * Draws the panel and its chrome: the panel body, the one selected page, the player inventory frames
     * and the tab strip.
     * <p>
     * The page gate: exactly one page is drawn per frame, and it is the one the strip selected
     * ({@code this.tabs.selectedPage()}), so no page's text, counter, frame or modal overlay can leak into
     * another page. The other half of the gate is the slot activity
     * ({@link #syncVisiblePage}): a slot's item is extracted only while the slot is active, and only the
     * selected page's slots are active, so no page shows another page's items either.
     * <p>
     * This runs before the slots themselves are extracted, so the dim plugin hints of type III end up
     * behind any plugin that is actually inserted.
     * <p>
     * The panel body is {@link ExtensionAddonLayout#WIDTH} wide; its bottom border is drawn at the height
     * the visible page asks for ({@link AddonPage#drawnHeight}), not at the menu's own height. The menu
     * keeps {@code layout.imageHeight()} - that is the geometry the server and the client derive the slot
     * coordinates from - but the plugin page and the wireless page only need the player inventory, so
     * their panel ends right below it instead of showing the band the Item Proxy page reserves for its net
     * and counter. The GUI stays centred on the menu's height either way, so switching a tab moves
     * nothing. The tab strip is painted over its right border, which is what makes the selected tab look
     * connected to the panel.
     */
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);

        // The page can open or close its configuration panel on a click, and that changes whether the
        // player's inventory is extracted at all; syncing here (once per frame, and idempotent) keeps the
        // menu's slot activity correct without the page having to reach into the menu.
        syncVisiblePage();

        // A placed fluid proxy plugin draws only its own page (the tank picker): there is no addon panel
        // behind it, no player inventory and no tab strip - the window is the picker and the title icon.
        if (this.compact) {
            if (this.context != null) {
                this.tabs.selectedPage().render(this.context, graphics, partialTick,
                        mouseX - this.leftPos, mouseY - this.topPos);
            }
            return;
        }

        int xo = this.leftPos;
        int yo = this.topPos;
        int right = xo + ExtensionAddonLayout.WIDTH;

        var page = this.tabs.selectedPage();
        int panelHeight = page.drawnHeight(this.layout);

        // classic container panel with a light top/left and dark bottom/right bevel
        graphics.fill(xo, yo, right, yo + panelHeight, AddonPanelStyle.PANEL);
        graphics.fill(xo, yo, right, yo + 2, AddonPanelStyle.PANEL_LIGHT);
        graphics.fill(xo, yo, xo + 2, yo + panelHeight, AddonPanelStyle.PANEL_LIGHT);
        graphics.fill(xo, yo + panelHeight - 2, right, yo + panelHeight, AddonPanelStyle.PANEL_DARK);
        graphics.fill(right - 2, yo, right, yo + panelHeight, AddonPanelStyle.PANEL_DARK);

        // the content of the selected page only (the plugin page draws the plugin slots and the type III
        // hints, the wireless page its info text and the Item Proxy page the net, counter and picker).
        // The page draws in panel space while the mouse arrives in screen space, so the origin is
        // subtracted exactly once, here - every hit test of a page then measures what it drew.
        if (this.context != null) {
            page.render(this.context, graphics, partialTick, mouseX - xo, mouseY - yo);
        }

        // player inventory (3 rows of 9) and the hotbar - these frames came from the background
        // texture before, so they have to be drawn here as well. They sit at the menu's coordinates,
        // which every page's drawn height covers. While the Item Proxy page's configuration panel is
        // open they are skipped together with their items and their label: that panel is an opaque modal
        // step over the whole panel, and these frames are painted after it, so they used to show up as a
        // grid of empty slots on top of Oritech's configuration page.
        if (this.menu.playerSlotsActive()) {
            for (int row = 0; row < 3; row++) {
                for (int column = 0; column < 9; column++) {
                    AddonPanelStyle.drawSlot(graphics, xo + 7 + column * 18, yo + layout.playerRowsY() + row * 18 - 1);
                }
            }
            for (int column = 0; column < 9; column++) {
                AddonPanelStyle.drawSlot(graphics, xo + 7 + column * 18, yo + layout.hotbarY() - 1);
            }
        }

        // the tab strip on the right edge, painted last so the selected tab covers the panel border
        this.tabs.render(graphics, mouseX, mouseY, partialTick);

        // while a configuration panel is open the strip belongs to the page behind that modal's backdrop like
        // everything else in the panel. It is painted after the backdrop, so it is veiled with its colour here -
        // otherwise the selected tab stayed the one bright shape next to a dark modal
        if (modalOpen()) this.tabs.veil(graphics);
    }
}
