package io.github.xiao232ming.oritechaddonsone.client.page;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import io.github.xiao232ming.oritechaddonsone.client.AddonPanelStyle;
import io.github.xiao232ming.oritechaddonsone.menu.ExtensionAddonLayout;
import io.github.xiao232ming.oritechaddonsone.menu.ExtensionAddonMenu;

/**
 * The tab strip on the right edge of the panel: one tab per registered page.
 * <p>
 * The strip only holds client side state - which page is selected - and draws and hit tests its tabs. It
 * never touches the menu: every slot of every page already exists in {@code ExtensionAddonMenu}, so
 * switching a tab only changes what is drawn. Its page list is replaceable ({@link #setPages}), because a
 * page can depend on what the block holds and may therefore appear or disappear while the GUI is open.
 * The strip is also the one place that keeps the tabs inside
 * the window: the strip is part of the GUI width, so the tabs are inside the window for every window
 * Minecraft can produce, and the {@link #layout} clamp covers the theoretical case of a smaller one.
 */
public final class AddonTabStrip {

    private List<AddonTabWidget> tabs;
    private int selected;

    /** Called after the selection changed, so the screen can follow it (e.g. enable the page's slots). */
    private Runnable selectionListener = () -> {
    };

    public AddonTabStrip(ExtensionAddonMenu menu) {
        this(AddonPageRegistry.pages(menu));
    }

    public AddonTabStrip(List<AddonPage> pages) {
        this.tabs = widgets(pages);
        select(0);
    }

    /** One tab widget per page, in tab order; the index a tab selects is its position in the strip. */
    private List<AddonTabWidget> widgets(List<AddonPage> pages) {
        var built = new ArrayList<AddonTabWidget>(pages.size());
        for (int index = 0; index < pages.size(); index++) {
            final int tab = index;
            built.add(new AddonTabWidget(pages.get(index), index, () -> select(tab)));
        }
        return List.copyOf(built);
    }

    /** All tabs, in tab order (the first one is the page a freshly opened GUI shows). */
    public List<AddonTabWidget> tabs() {
        return tabs;
    }

    /**
     * True while the strip already shows exactly these pages, i.e. while a contents change does not have
     * to rebuild anything. The pages are singletons of the registry, so identity is the whole comparison.
     */
    public boolean shows(List<AddonPage> pages) {
        if (pages.size() != tabs.size()) return false;
        for (int index = 0; index < pages.size(); index++) {
            if (tabs.get(index).page() != pages.get(index)) return false;
        }
        return true;
    }

    /**
     * Replaces the pages of the strip, which is what a change of the block's contents does live.
     * <p>
     * The selected page stays selected while it is still offered; if it disappeared (the last inventory
     * proxy addon was taken out while the Item Proxy page was open) the strip falls back to the first
     * page - the plugin page - so the GUI can never show a page that is no longer registered. The
     * selection listener runs, so the screen re-enables the slots of the page that ends up visible.
     * <p>
     * The new tabs start at {@code (0, 0)}: the screen re-lays the strip out right after calling this
     * (see {@code ExtensionAddonScreen#containerTick}), because the panel origin is only known there.
     */
    public void setPages(List<AddonPage> pages) {
        var previous = selectedPage();
        this.tabs = widgets(pages);

        var index = pages.indexOf(previous);
        select(index < 0 ? 0 : index);
    }

    /** Sets what runs after {@link #select(int)} changed the visible page. */
    public void setSelectionListener(Runnable selectionListener) {
        this.selectionListener = selectionListener;
    }

    /**
     * Places the strip on the right edge of the panel at the given panel origin.
     * <p>
     * The GUI (panel plus strip) is {@value ExtensionAddonLayout#TOTAL_WIDTH} pixels wide and the screen
     * uses that as its {@code imageWidth}, so the strip is inside the window whenever the window is at
     * least that wide - which every window Minecraft can produce is. Should a window ever be narrower, the
     * strip is shifted left instead of being clipped: the tabs stay visible and clickable, they just
     * overlap the panel a little further.
     */
    public void layout(int panelLeft, int panelTop, int screenWidth) {
        int x = panelLeft + ExtensionAddonLayout.tabX();
        int overflow = panelLeft + ExtensionAddonLayout.TOTAL_WIDTH - screenWidth;
        if (overflow > 0) {
            x -= overflow;
        }
        x = Math.max(0, x);

        int panelRight = panelLeft + ExtensionAddonLayout.WIDTH;
        for (var tab : tabs) {
            tab.setPosition(x, panelTop + ExtensionAddonLayout.tabY(tab.getIndex()));
            tab.setPanelRight(panelRight);
        }
    }

    /** The page that is currently shown. */
    public AddonPage selectedPage() {
        return tabs.get(selected).page();
    }

    /** Selects the page at the given index (clamped), which is what a click on a tab does. */
    public void select(int index) {
        this.selected = Math.max(0, Math.min(index, tabs.size() - 1));
        for (var tab : tabs) {
            tab.setActive(tab.getIndex() == this.selected);
        }
        this.selectionListener.run();
    }

    /** Draws all tabs in screen coordinates, in tab order. */
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        for (var tab : tabs) {
            tab.render(graphics, mouseX, mouseY, partialTick);
        }
    }

    /**
     * Covers every visible tab with the backdrop colour of a page's open configuration panel, which the strip
     * is painted after; see {@link AddonTabWidget#veil}.
     * <p>
     * The veil is drawn at {@link AddonPanelStyle#TAB_VEIL_Z}: the tabs themselves are at z 0 and their item
     * icons at {@link AddonPanelStyle#ITEM_Z}, so on this version - where the GUI depth tests everything flat
     * - only a fill above both covers the icon of a tab as well.
     */
    public void veil(GuiGraphics graphics) {
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, AddonPanelStyle.TAB_VEIL_Z);
        for (var tab : tabs) {
            if (tab.isVisible()) tab.veil(graphics);
        }
        graphics.pose().popPose();
    }

    /**
     * Consumes a click on a tab, in screen coordinates. Returns {@code false} while the click is not on a
     * tab, so the screen can hand it to the page and then to the slot logic unchanged.
     */
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (var tab : tabs) {
            if (tab.isVisible() && tab.isMouseOver(mouseX, mouseY)) {
                return tab.handleClick(mouseX, mouseY, button);
            }
        }
        return false;
    }

    /** Draws the tooltip of the hovered tab, if any. */
    public void renderTooltip(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        for (var tab : tabs) {
            if (tab.isVisible() && tab.isMouseOver(mouseX, mouseY) && tab.hasTooltip()) {
                graphics.renderComponentTooltip(font, tab.getTooltip(), mouseX, mouseY);
                return;
            }
        }
    }
}
