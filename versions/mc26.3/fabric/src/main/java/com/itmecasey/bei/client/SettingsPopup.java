package com.itmecasey.bei.client;

import com.itmecasey.bei.BeiConfig;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/**
 * The gear popup: three calm tabs (Browser, Look, Tools) with consistent pill toggles, separate
 * opacity sliders for the list and viewers, and grid steppers revealed only when Custom grid is on.
 * Drag the title bar to move it.
 */
public final class SettingsPopup {
    private static final int PW = 224;
    private static final int HEADER_H = 22;
    private static final int TAB_Y_OFF = 24;
    private static final int TAB_H = 16;
    private static final int BODY_Y_OFF = 44;
    private static final int ROW = 18;
    private static final int SLIDER_W = 80;

    private static final String[] TAB_KEYS = {"browser", "look", "tools"};

    private enum Row {
        BROWSER("browser"),
        NAVIGATION("navigation"),
        SORT("sort"),
        VARIANTS("variants"),
        TRAY("tray"),
        CUSTOM("custom"),
        COLUMNS("columns"),
        GRID_ROWS("rows"),
        THEME("theme"),
        LIST_OPACITY("list_opacity"),
        VIEWER_OPACITY("viewer_opacity"),
        CARD_BG("card_bg"),
        SLOT_BG("slot_bg"),
        HUD("hud"),
        CORNER("corner"),
        ENDER("ender"),
        CHEAT("cheat_target"),
        EDIT("edit_mode"),
        OPEN_PROJECT("open_project");

        final String key;

        Row(String key) {
            this.key = key;
        }
    }

    private static final WindowPos POS = new WindowPos("settings");
    private static boolean open;
    private static int activeTab;
    private static Row slidingRow;
    private static int ph;

    private SettingsPopup() {
    }

    public static boolean isOpen() {
        return open;
    }

    public static void toggle() {
        RecipePopup.close();
        open = !open;
    }

    public static void close() {
        if (slidingRow != null) {
            BeiConfig.save();
        }
        open = false;
        slidingRow = null;
    }

    /** Switches to the given tab (0 = Browser, 1 = Look, 2 = Tools). */
    public static void selectTab(int tab) {
        activeTab = Math.max(0, Math.min(TAB_KEYS.length - 1, tab));
        slidingRow = null;
    }

    private static List<Row> visibleRows() {
        List<Row> list = new ArrayList<>();
        switch (activeTab) {
            case 0 -> {
                list.add(Row.BROWSER);
                list.add(Row.NAVIGATION);
                list.add(Row.SORT);
                list.add(Row.VARIANTS);
                list.add(Row.TRAY);
                list.add(Row.CUSTOM);
                if (BeiConfig.customGrid()) {
                    list.add(Row.COLUMNS);
                    list.add(Row.GRID_ROWS);
                }
            }
            case 1 -> {
                list.add(Row.THEME);
                list.add(Row.LIST_OPACITY);
                list.add(Row.VIEWER_OPACITY);
                list.add(Row.CARD_BG);
                list.add(Row.SLOT_BG);
            }
            default -> {
                list.add(Row.HUD);
                list.add(Row.CORNER);
                list.add(Row.ENDER);
                list.add(Row.CHEAT);
                list.add(Row.EDIT);
                list.add(Row.OPEN_PROJECT);
            }
        }
        return list;
    }

    private static boolean isSlider(Row row) {
        return row == Row.LIST_OPACITY || row == Row.VIEWER_OPACITY;
    }

    private static boolean value(Row row) {
        return switch (row) {
            case BROWSER -> BeiConfig.showBrowser();
            case TRAY -> BeiConfig.tagTray();
            case HUD -> BeiConfig.hudVisible();
            case ENDER -> BeiConfig.countEnderChest();
            case CARD_BG -> BeiConfig.cardBackground();
            case SLOT_BG -> BeiConfig.slotBackground();
            case CUSTOM -> BeiConfig.customGrid();
            case VARIANTS -> BeiConfig.itemVariants();
            case EDIT -> EditMode.on();
            default -> false;
        };
    }

    private static void flip(Row row) {
        switch (row) {
            case BROWSER -> BeiConfig.setShowBrowser(!BeiConfig.showBrowser());
            case TRAY -> BeiConfig.setTagTray(!BeiConfig.tagTray());
            case HUD -> BeiConfig.setHudVisible(!BeiConfig.hudVisible());
            case CORNER -> {
                BeiConfig.Corner[] all = BeiConfig.Corner.values();
                BeiConfig.setHudCorner(all[(BeiConfig.hudCorner().ordinal() + 1) % all.length]);
            }
            case ENDER -> BeiConfig.setCountEnderChest(!BeiConfig.countEnderChest());
            case CARD_BG -> BeiConfig.setCardBackground(!BeiConfig.cardBackground());
            case SLOT_BG -> BeiConfig.setSlotBackground(!BeiConfig.slotBackground());
            case CUSTOM -> BeiConfig.setCustomGrid(!BeiConfig.customGrid());
            case NAVIGATION -> {
                boolean next = !BeiConfig.usePages();
                BeiConfig.setUsePages(next);
                BrowserPanel.onNavigationModeChanged(next);
                BookmarkPanel.onNavigationModeChanged(next);
            }
            case THEME -> BeiConfig.setTheme(Themes.next());
            case CHEAT -> BeiConfig.setCheatTarget(BeiConfig.cheatTarget() == BeiConfig.CheatTarget.CURSOR
                    ? BeiConfig.CheatTarget.INVENTORY : BeiConfig.CheatTarget.CURSOR);
            case VARIANTS -> {
                BeiConfig.setItemVariants(!BeiConfig.itemVariants());
                com.itmecasey.bei.index.ItemIndex.rebuild();
                BrowserPanel.invalidate();
            }
            case SORT -> BrowserPanel.cycleSortOrder();
            case EDIT -> EditMode.toggle();
            case OPEN_PROJECT -> {
                close();
                Minecraft.getInstance().setScreenAndShow(new ProjectScreen(Minecraft.getInstance().gui.screen()));
            }
            default -> {
            }
        }
    }

    private static int rowY(int index) {
        return POS.y() + BODY_Y_OFF + index * ROW;
    }

    private static int rightEdge(int px) {
        return px + PW - 12;
    }

    private static int stepX(int px, boolean plus) {
        int r = rightEdge(px);
        return plus ? r - 13 : r - 13 - 28 - 13;
    }

    private static int sliderX(int px) {
        return rightEdge(px) - SLIDER_W;
    }

    private static void setOpacityFrom(Row row, double mouseX, int px) {
        double fraction = Math.max(0.0, Math.min(1.0, (mouseX - sliderX(px)) / SLIDER_W));
        if (row == Row.LIST_OPACITY) {
            BeiConfig.setListOpacity(fraction);
        } else if (row == Row.VIEWER_OPACITY) {
            BeiConfig.setViewerOpacity(fraction);
        }
    }

    public static void render(GuiGraphicsExtractor g, int screenW, int screenH, int mx, int my) {
        if (!open) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        List<Row> rows = visibleRows();
        ph = BODY_Y_OFF + rows.size() * ROW + 6;
        POS.update(mx, my, screenW, screenH, PW, ph);
        int px = POS.x();
        int py = POS.y();
        if (slidingRow != null) {
            if (Ui.leftDown()) {
                setOpacityFrom(slidingRow, mx, px);
            } else {
                slidingRow = null;
                BeiConfig.save();
            }
        }
        g.nextStratum();
        Ui.panel(g, px, py, PW, ph);
        if (BeiConfig.viewerOpacity() < 0.25) {
            g.outline(px, py, PW, ph, Ui.border());
        }
        String tip = null;
        Ui.gear(g, px + 7, py + 6, Ui.accent());
        g.text(font, I18n.get("bei.settings.title"), px + 24, py + 8, Ui.text(), Ui.shadow());
        boolean overClose = Ui.in(mx, my, px + PW - 18, py + 5, 12, 12);
        Ui.round(g, px + PW - 18, py + 5, 12, 12, overClose ? Ui.bad() : Ui.card());
        g.text(font, "×", px + PW - 15, py + 7, Ui.text(), false);
        if (overClose) {
            tip = "bei.tip.close";
        }

        // Tabs: Browser | Look | Tools
        int tabAreaW = PW - 12;
        int tabW = tabAreaW / TAB_KEYS.length;
        int tabY = py + TAB_Y_OFF;
        for (int i = 0; i < TAB_KEYS.length; i++) {
            int tx = px + 6 + i * tabW;
            int w = (i == TAB_KEYS.length - 1) ? (px + PW - 6 - tx) : tabW - 2;
            boolean active = i == activeTab;
            boolean over = Ui.in(mx, my, tx, tabY, w, TAB_H);
            Ui.round(g, tx, tabY, w, TAB_H, active ? Ui.cardHover() : over ? Ui.cardHover() : Ui.card());
            if (active) {
                g.fill(tx, tabY + TAB_H - 2, tx + w, tabY + TAB_H, Ui.accent());
            }
            String label = I18n.get("bei.settings.tab." + TAB_KEYS[i]);
            g.text(font, label, tx + (w - font.width(label)) / 2, tabY + 4, active ? Ui.text() : Ui.dim(), false);
        }

        int rEdge = rightEdge(px);
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int y = rowY(i);
            boolean hover = Ui.in(mx, my, px + 6, y, PW - 12, ROW - 2);
            Ui.round(g, px + 6, y, PW - 12, ROW - 2, hover ? Ui.cardHover() : Ui.card());
            g.text(font, I18n.get("bei.settings." + row.key), px + 12, y + 4, Ui.text(), false);
            switch (row) {
                case THEME -> {
                    String name = Themes.current().name();
                    g.text(font, name, rEdge - font.width(name), y + 4, Ui.accent(), false);
                }
                case NAVIGATION -> {
                    String mode = I18n.get(BeiConfig.usePages() ? "bei.nav.pages" : "bei.nav.scroll");
                    g.text(font, mode, rEdge - font.width(mode), y + 4, Ui.accent(), false);
                }
                case CHEAT -> {
                    String target = I18n.get("bei.cheat." + BeiConfig.cheatTarget().name().toLowerCase(Locale.ROOT));
                    g.text(font, target, rEdge - font.width(target), y + 4, Ui.accent(), false);
                }
                case SORT -> {
                    String order = I18n.get("bei.sort." + BrowserPanel.sortOrder().key());
                    g.text(font, order, rEdge - font.width(order), y + 4, Ui.accent(), false);
                }
                case CORNER -> {
                    String corner = I18n.get("bei.settings.corner." + BeiConfig.hudCorner().name().toLowerCase(Locale.ROOT));
                    g.text(font, corner, rEdge - font.width(corner), y + 4, Ui.accent(), false);
                }
                case LIST_OPACITY, VIEWER_OPACITY -> {
                    int sx = sliderX(px);
                    double fraction = row == Row.LIST_OPACITY ? BeiConfig.listOpacity() : BeiConfig.viewerOpacity();
                    Ui.round(g, sx, y + 7, SLIDER_W, 2, Ui.field());
                    Ui.round(g, sx, y + 7, (int) (SLIDER_W * fraction), 2, Ui.accent());
                    Ui.round(g, sx + (int) (SLIDER_W * fraction) - 2, y + 3, 4, 10, Ui.text());
                    String percent = Math.round(fraction * 100) + "%";
                    g.text(font, percent, sx - 6 - font.width(percent), y + 4, Ui.dim(), false);
                }
                case COLUMNS, GRID_ROWS -> {
                    int value = row == Row.COLUMNS ? BeiConfig.ingredientColumns() : BeiConfig.ingredientRows();
                    int minusX = stepX(px, false);
                    int plusX = stepX(px, true);
                    Ui.button(g, font, minusX, y + 1, 13, 14, "-", Ui.in(mx, my, minusX, y + 1, 13, 14), false);
                    Ui.button(g, font, plusX, y + 1, 13, 14, "+", Ui.in(mx, my, plusX, y + 1, 13, 14), false);
                    String text = Integer.toString(value);
                    g.text(font, text, minusX + 13 + (28 - font.width(text)) / 2, y + 4, Ui.accent(), false);
                }
                case OPEN_PROJECT -> g.text(font, "›", rEdge - 6, y + 4, Ui.dim(), false);
                default -> Ui.toggle(g, rEdge - 24, y + 2, value(row));
            }
        }
        if (tip != null && slidingRow == null) {
            Ui.tip(g, font, Component.translatable(tip), mx, my);
        }
    }

    public static boolean mouseClicked(MouseButtonEvent event) {
        if (!open) {
            return false;
        }
        double mx = event.x();
        double my = event.y();
        int px = POS.x();
        int py = POS.y();
        if (!Ui.in(mx, my, px, py, PW, ph) || Ui.in(mx, my, px + PW - 18, py + 5, 12, 12)) {
            close();
            return true;
        }
        if (Ui.in(mx, my, px, py, PW - 24, HEADER_H)) {
            POS.startDrag(mx, my);
            return true;
        }
        int tabY = py + TAB_Y_OFF;
        if (my >= tabY && my < tabY + TAB_H && mx >= px + 6 && mx < px + PW - 6) {
            int tabW = (PW - 12) / TAB_KEYS.length;
            int picked = (int) ((mx - (px + 6)) / tabW);
            selectTab(picked);
            return true;
        }
        List<Row> rows = visibleRows();
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int y = rowY(i);
            if (!Ui.in(mx, my, px + 6, y, PW - 12, ROW - 2)) {
                continue;
            }
            if (isSlider(row)) {
                slidingRow = row;
                setOpacityFrom(row, mx, px);
            } else if (row == Row.COLUMNS || row == Row.GRID_ROWS) {
                int delta = Ui.in(mx, my, stepX(px, true), y + 1, 13, 14) ? 1 : Ui.in(mx, my, stepX(px, false), y + 1, 13, 14) ? -1 : 0;
                if (delta != 0) {
                    if (row == Row.COLUMNS) {
                        BeiConfig.setIngredientColumns(BeiConfig.ingredientColumns() + delta);
                    } else {
                        BeiConfig.setIngredientRows(BeiConfig.ingredientRows() + delta);
                    }
                }
            } else {
                flip(row);
            }
            break;
        }
        return true;
    }

    public static boolean mouseScrolled(double deltaY) {
        return open;
    }

    public static boolean keyPressed(KeyEvent event) {
        if (!open) {
            return false;
        }
        if (event.key() == InputConstants.KEY_ESCAPE) {
            close();
        }
        return true;
    }
}
