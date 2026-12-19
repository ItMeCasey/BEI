package com.itmecasey.bei.client;

import com.itmecasey.bei.BeiConfig;
import com.itmecasey.bei.client.Bookmarks.BookmarkItem;
import com.itmecasey.bei.compat.JeiHooks;
import com.itmecasey.bei.index.BeiRecipe;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Left-side bookmarks panel, sharing the ingredient list's opacity and Scroll/Pages navigation setting.
 * Supports item, variant, fluid, and recipe bookmarks as well as drag-to-reorder.
 */
public final class BookmarkPanel {
    private static final int CELL = 18;
    private static final int EDGE = 4;
    private static final int PAGE_BAR_H = 16;

    private static boolean shown;
    private static int panelX;
    private static int panelY;
    private static int panelW;
    private static int panelH;
    private static int gridX;
    private static int gridY;
    private static int pageBarY;
    private static int cols;
    private static int rows;
    private static int scroll;
    private static int page;
    private static int totalPages = 1;
    private static int lastTotalRows;
    private static boolean showPageBar;
    private static boolean showScrollbar;
    private static boolean barDragging;
    private static int dragFromIndex = -1;
    private static boolean draggingBookmark;
    private static double dragStartX;
    private static double dragStartY;
    private static @Nullable AbstractContainerScreen<?> dragScreen;
    private static @Nullable MouseButtonEvent dragEvent;
    private static int frameMouseX;
    private static int frameMouseY;

    private BookmarkPanel() {
    }

    public static boolean isShown() {
        return shown;
    }

    public static void onNavigationModeChanged(boolean nowPages) {
        if (cols < 1 || rows < 1) {
            scroll = 0;
            page = 0;
            return;
        }
        if (nowPages) {
            page = scroll / rows;
        } else {
            scroll = page * rows;
        }
    }

    public static void compute(AbstractContainerScreen<?> screen, boolean maxedRows) {
        if (!BeiConfig.showBrowser() || !Bookmarks.has()) {
            shown = false;
            return;
        }
        List<BookmarkItem> marks = Bookmarks.items();
        if (marks.isEmpty()) {
            shown = false;
            return;
        }
        int screenLeft = screen.getGuiLeft();
        for (Object child : screen.children()) {
            if (child instanceof net.minecraft.client.gui.screens.recipebook.RecipeBookComponent book && book.isVisible()) {
                screenLeft -= 178;
                break;
            }
        }
        int guiLeft = JeiHooks.extraLeft(screen, screenLeft);
        int outerX = maxedRows ? 0 : EDGE;
        int outerY = maxedRows ? 0 : EDGE;
        int topPad = maxedRows ? 2 : 4;
        int bottomPad = maxedRows ? 2 : 4;
        int room = guiLeft - 6 - outerX;
        int fitCols = Math.min(30, (room - 12) / CELL);
        if (fitCols < 1) {
            shown = false;
            return;
        }
        boolean usePages = BeiConfig.usePages();
        int fitRowsNoBar = Math.max(1, (screen.height - 2 * outerY - topPad - bottomPad) / CELL);
        int fitRowsWithBar = Math.max(1, (screen.height - 2 * outerY - topPad - bottomPad - PAGE_BAR_H) / CELL);
        cols = Math.min(fitCols, Math.max(1, marks.size()));
        int fitRows = usePages ? fitRowsWithBar : fitRowsNoBar;
        int neededRows = (marks.size() + cols - 1) / cols;
        if (usePages && marks.size() > cols * fitRowsNoBar) {
            showPageBar = true;
            fitRows = fitRowsWithBar;
            if (cols < 3 && fitCols >= 3) {
                cols = Math.min(fitCols, 3);
                neededRows = (marks.size() + cols - 1) / cols;
            }
        } else {
            showPageBar = false;
            fitRows = fitRowsNoBar;
        }
        rows = Math.max(1, Math.min(fitRows, neededRows));
        lastTotalRows = neededRows;
        int perPage = Math.max(1, cols * rows);
        totalPages = Math.max(1, (marks.size() + perPage - 1) / perPage);
        page = Math.max(0, Math.min(page, totalPages - 1));
        showScrollbar = !usePages && neededRows > rows;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, neededRows - rows)));

        panelW = cols * CELL + (showScrollbar ? 12 : 8);
        panelX = outerX;
        panelY = outerY;
        pageBarY = panelY + topPad;
        gridX = panelX + 4;
        gridY = pageBarY + (showPageBar ? PAGE_BAR_H : 0);
        panelH = gridY + rows * CELL + bottomPad - panelY;
        shown = true;
    }

    private static int firstVisibleIndex() {
        return BeiConfig.usePages() ? page * rows * cols : scroll * cols;
    }

    public static void render(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        frameMouseX = mouseX;
        frameMouseY = mouseY;
        if (!shown) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        List<BookmarkItem> marks = Bookmarks.items();
        if (marks.isEmpty()) {
            shown = false;
            return;
        }
        if (dragFromIndex >= 0 && !draggingBookmark && Ui.leftDown()) {
            if (Math.hypot(mouseX - dragStartX, mouseY - dragStartY) > 4.0) {
                draggingBookmark = true;
            }
        }
        double listAlpha = BeiConfig.listOpacity();
        double ctrlAlpha = Math.max(0.55, listAlpha);
        Ui.panel(g, panelX, panelY, panelW, panelH, listAlpha);

        String tipKey = null;
        if (showPageBar) {
            int btnY = pageBarY;
            int prevX = gridX;
            int nextX = panelX + panelW - 4 - 14;
            boolean overPrev = Ui.in(mouseX, mouseY, prevX, btnY, 14, 14);
            boolean overNext = Ui.in(mouseX, mouseY, nextX, btnY, 14, 14);
            Ui.round(g, prevX, btnY, 14, 14, overPrev ? Ui.cardHover(ctrlAlpha) : Ui.card(ctrlAlpha));
            g.text(font, "‹", prevX + (14 - font.width("‹")) / 2, btnY + 3, Ui.text(), false);
            Ui.round(g, nextX, btnY, 14, 14, overNext ? Ui.cardHover(ctrlAlpha) : Ui.card(ctrlAlpha));
            g.text(font, "›", nextX + (14 - font.width("›")) / 2, btnY + 3, Ui.text(), false);
            String label = (page + 1) + "/" + totalPages;
            int midW = nextX - (prevX + 14);
            if (midW >= font.width(label)) {
                g.text(font, label, prevX + 14 + (midW - font.width(label)) / 2, btnY + 3, Ui.dim(), false);
            }
            if (overPrev) {
                tipKey = "bei.tip.prev_page";
            } else if (overNext) {
                tipKey = "bei.tip.next_page";
            }
        }

        if (barDragging) {
            if (Ui.leftDown() && showScrollbar && lastTotalRows > rows) {
                int barHeight = rows * CELL;
                int thumb = Math.max(10, barHeight * rows / lastTotalRows);
                double fraction = (mouseY - gridY - thumb / 2.0) / Math.max(1, barHeight - thumb);
                scroll = (int) Math.round(fraction * (lastTotalRows - rows));
                scroll = Math.max(0, Math.min(scroll, Math.max(0, lastTotalRows - rows)));
            } else {
                barDragging = false;
            }
        }

        int hoverIdx = indexAt(mouseX, mouseY, marks.size());
        int start = firstVisibleIndex();
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int index = start + r * cols + c;
                if (index >= marks.size()) {
                    break;
                }
                int x = gridX + c * CELL;
                int y = gridY + r * CELL;
                BookmarkItem mark = marks.get(index);
                boolean isTarget = draggingBookmark && index == hoverIdx;
                if (isTarget || (!draggingBookmark && index == hoverIdx)) {
                    Ui.round(g, x, y, CELL, CELL, isTarget ? Ui.accent() : Ui.accentSoft());
                }
                Ui.stack(g, mark.stack(), x + 1, y + 1);
                if (mark.isRecipe()) {
                    Ui.bookmarkGlyph(g, x + CELL - 6, y + 1, true, Ui.accent());
                }
            }
        }

        if (showScrollbar && lastTotalRows > rows) {
            int barHeight = rows * CELL;
            int thumb = Math.max(10, barHeight * rows / lastTotalRows);
            int thumbY = gridY + (barHeight - thumb) * scroll / (lastTotalRows - rows);
            int barX = panelX + panelW - 6;
            Ui.round(g, barX, gridY, 4, barHeight, Ui.field(ctrlAlpha));
            boolean overBar = Ui.in(mouseX, mouseY, barX - 3, gridY, 10, barHeight);
            Ui.round(g, barX, thumbY, 4, thumb, barDragging || overBar ? Ui.accent() : Ui.dim());
        }

        if (draggingBookmark && dragFromIndex >= 0 && dragFromIndex < marks.size()) {
            g.nextStratum();
            Ui.stack(g, marks.get(dragFromIndex).stack(), mouseX - 8, mouseY - 8);
            return;
        }
        if (tipKey != null) {
            Ui.tip(g, font, Component.translatable(tipKey), mouseX, mouseY);
        } else if (hoverIdx >= 0) {
            BookmarkItem mark = marks.get(hoverIdx);
            if (mark.isRecipe()) {
                List<Component> lines = new ArrayList<>();
                lines.add(mark.stack().getHoverName());
                BeiRecipe rec = mark.recipe();
                String station = rec.category() != null ? rec.category().title().getString()
                        : (!rec.stations().isEmpty() ? rec.stations().get(0).getHoverName().getString() : rec.type());
                lines.add(Component.literal(station));
                Ui.tip(g, font, lines, mouseX, mouseY);
            } else {
                Ui.tip(g, font, mark.stack(), mouseX, mouseY);
            }
        }
    }

    private static int indexAt(double mouseX, double mouseY, int size) {
        if (!shown) {
            return -1;
        }
        double dx = mouseX - gridX;
        double dy = mouseY - gridY;
        if (dx >= 0 && dy >= 0 && dx < cols * CELL && dy < rows * CELL) {
            int index = firstVisibleIndex() + (int) (dy / CELL) * cols + (int) (dx / CELL);
            if (index >= 0 && index < size) {
                return index;
            }
        }
        return -1;
    }

    public static @Nullable ItemStack hovered(double mouseX, double mouseY) {
        List<BookmarkItem> marks = Bookmarks.items();
        int idx = indexAt(mouseX, mouseY, marks.size());
        return idx < 0 ? null : marks.get(idx).stack();
    }

    public static @Nullable BookmarkItem hoveredBookmark(double mouseX, double mouseY) {
        List<BookmarkItem> marks = Bookmarks.items();
        int idx = indexAt(mouseX, mouseY, marks.size());
        return idx < 0 ? null : marks.get(idx);
    }

    static @Nullable ItemStack underMouse() {
        return hovered(frameMouseX, frameMouseY);
    }

    public static boolean contains(double x, double y) {
        return shown && Ui.in(x, y, panelX, panelY, panelW, panelH);
    }

    public static boolean mouseClicked(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
        double x = event.x();
        double y = event.y();
        if (!contains(x, y)) {
            return false;
        }
        if (showPageBar && y >= pageBarY && y < pageBarY + 14) {
            int prevX = gridX;
            int nextX = panelX + panelW - 4 - 14;
            if (Ui.in(x, y, prevX, pageBarY, 14, 14)) {
                page = (page - 1 + totalPages) % totalPages;
                return true;
            }
            if (Ui.in(x, y, nextX, pageBarY, 14, 14)) {
                page = (page + 1) % totalPages;
                return true;
            }
            return true;
        }
        if (showScrollbar && lastTotalRows > rows && Ui.in(x, y, panelX + panelW - 9, gridY, 10, rows * CELL)) {
            barDragging = true;
            return true;
        }
        List<BookmarkItem> marks = Bookmarks.items();
        int idx = indexAt(x, y, marks.size());
        if (idx >= 0) {
            if (MouseButtons.isLeft(event.button())) {
                dragFromIndex = idx;
                draggingBookmark = false;
                dragStartX = x;
                dragStartY = y;
                dragScreen = screen;
                dragEvent = event;
            } else {
                clickBookmark(screen, marks.get(idx), event);
            }
        }
        return true;
    }

    public static boolean mouseReleased(MouseButtonEvent event) {
        if (dragFromIndex < 0) {
            return false;
        }
        int from = dragFromIndex;
        boolean wasDrag = draggingBookmark;
        AbstractContainerScreen<?> screen = dragScreen;
        MouseButtonEvent orig = dragEvent;
        dragFromIndex = -1;
        draggingBookmark = false;
        dragScreen = null;
        dragEvent = null;
        List<BookmarkItem> marks = Bookmarks.items();
        if (wasDrag) {
            int target = indexAt(event.x(), event.y(), marks.size());
            if (target >= 0 && target != from) {
                Bookmarks.move(from, target);
            }
            return true;
        }
        if (from < marks.size() && screen != null && orig != null) {
            clickBookmark(screen, marks.get(from), orig);
        }
        return true;
    }

    private static void clickBookmark(AbstractContainerScreen<?> screen, BookmarkItem mark, MouseButtonEvent event) {
        if (mark.isRecipe()) {
            BeiRecipe rec = mark.recipe();
            if (MouseButtons.isLeft(event.button())) {
                if (Minecraft.getInstance().hasShiftDown() && AutoFill.canFill(rec)) {
                    AutoFill.fill(rec, false);
                } else {
                    RecipePopup.openRecipe(rec);
                }
            } else if (MouseButtons.isRight(event.button())) {
                RecipePopup.open(mark.stack(), true);
            }
        } else {
            BrowserPanel.handleCellClick(screen, mark.stack(), event);
        }
    }

    public static boolean mouseScrolled(double mouseX, double mouseY, double deltaY) {
        if (!contains(mouseX, mouseY)) {
            return false;
        }
        if (BeiConfig.usePages()) {
            stepPage(deltaY < 0 ? 1 : -1);
        } else {
            scroll -= (int) Math.signum(deltaY) * (Minecraft.getInstance().hasShiftDown() ? rows : 2);
            scroll = Math.max(0, Math.min(scroll, Math.max(0, lastTotalRows - rows)));
        }
        return true;
    }

    private static void stepPage(int delta) {
        if (totalPages > 1) {
            page = Math.max(0, Math.min(page + delta, totalPages - 1));
        }
    }
}
