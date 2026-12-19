package com.itmecasey.bei.client;

import com.itmecasey.bei.BeiConfig;
import com.itmecasey.bei.api.FluidStacks;
import com.itmecasey.bei.client.Groups.Cell;
import com.itmecasey.bei.compat.GhostTarget;
import com.itmecasey.bei.compat.JeiHooks;
import com.itmecasey.bei.index.ItemEntry;
import com.itmecasey.bei.index.ItemIndex;
import com.itmecasey.bei.index.Search;
import com.itmecasey.bei.index.SortOrder;
import org.lwjgl.glfw.GLFW;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

/**
 * The item browser: a panel flush against the right edge of the screen with a vertical mod chapter
 * rail on its left, the unified item+fluid grid in the middle, optional top page controls, and the
 * search bar and gear along the bottom. Bookmarks live in {@link BookmarkPanel} on the left edge.
 */
public final class BrowserPanel {
    private static final int CELL = 18;
    private static final int TRAY_ROW = 24;
    private static final int PAGE_BAR_H = 16;
    private static final int RAIL_W = 12;
    private static final int EDGE = 4;
    private static final int MAX_COLS = 30;

    private static final ExecutorService SEARCHER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "BEI-search");
        thread.setDaemon(true);
        return thread;
    });
    private static final AtomicInteger SEARCH_GENERATION = new AtomicInteger();

    private static String query = "";
    private static volatile List<Cell> results = List.of();
    private static volatile boolean dirty = true;
    private static @Nullable Category category;
    private static int scroll;
    private static int page;
    private static int totalPages = 1;
    private static boolean barDragging;
    private static int lastTotalRows;
    private static EditBox box;

    private static boolean shown;
    private static boolean maxedRows;
    private static int panelX;
    private static int panelY;
    private static int panelW;
    private static int panelH;
    private static int railX;
    private static int pageBarY;
    private static int trayX;
    private static int trayY;
    private static int gridX;
    private static int gridY;
    private static int cols;
    private static int rows;
    private static int searchY;
    private static int searchW;
    private static int frameMouseX;
    private static int frameMouseY;
    private static final List<String> SEARCH_HISTORY = new ArrayList<>();
    private static final int MAX_HISTORY = 50;
    private static int historyPos = -1;
    private static long lastSearchClickMs;
    private static boolean inventoryHighlight;
    private static boolean ghostActive;
    private static ItemStack ghostStack = ItemStack.EMPTY;
    private static List<GhostTarget> ghostTargets = List.of();
    private static double ghostFromX;
    private static double ghostFromY;

    private BrowserPanel() {
    }

    // ---- layout ---------------------------------------------------------------------------------

    private static final com.itmecasey.bei.plugin.SearchListeners SEARCH_LISTENERS = new com.itmecasey.bei.plugin.SearchListeners();

    static com.itmecasey.bei.plugin.SearchListeners searchListeners() {
        return SEARCH_LISTENERS;
    }

    static String searchText() {
        return query;
    }

    static void setSearchText(String text) {
        String value = text == null ? "" : text;
        if (value.equals(query)) {
            return;
        }
        if (box != null) {
            box.setValue(value);
        } else {
            query = value;
            scroll = 0;
            page = 0;
            dirty = true;
            SEARCH_LISTENERS.fire(value);
        }
    }

    public static void layout(AbstractContainerScreen<?> screen) {
        Font font = Minecraft.getInstance().font;
        compute(screen);
        box = new EditBox(font, panelX + 10, searchY + 5, Math.max(10, searchW - 12), 8, Component.translatable("bei.search"));
        box.setBordered(false);
        box.setMaxLength(100);
        box.setHint(Component.translatable("bei.search"));
        box.setValue(query);
        box.setResponder(text -> {
            boolean changed = !text.equals(query);
            query = text;
            scroll = 0;
            page = 0;
            dirty = true;
            if (changed) {
                SEARCH_LISTENERS.fire(text);
            }
        });
        dirty = true;
    }

    private static int trayRowFor() {
        return BeiConfig.tagTray() ? TRAY_ROW : 0;
    }

    private static int firstVisibleIndex() {
        return BeiConfig.usePages() ? page * rows * cols : scroll * cols;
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

    /** Recomputes the geometry; run every frame so a settings change shows at once. */
    private static void compute(AbstractContainerScreen<?> screen) {
        int guiRight = JeiHooks.extraRight(screen, screen.getGuiLeft() + screen.getXSize());
        boolean usePages = BeiConfig.usePages();
        int pageBarH = usePages ? PAGE_BAR_H : 0;
        int trayRow = trayRowFor();
        int sideExtra = RAIL_W + (usePages ? 8 : 12);

        int maxFitCols = Math.min(MAX_COLS, Math.max(0, (screen.width - guiRight - 6 - sideExtra) / CELL));
        int maxFitRows = Math.max(1, (screen.height - (2 + pageBarH + trayRow + 2 + 18 + 2)) / CELL);
        boolean maxedCols = !BeiConfig.customGrid() || BeiConfig.ingredientColumns() >= maxFitCols;
        maxedRows = !BeiConfig.customGrid() || BeiConfig.ingredientRows() >= maxFitRows;

        int outerX = maxedCols ? 0 : EDGE;
        int outerY = maxedRows ? 0 : EDGE;
        int topPad = maxedRows ? 2 : 4;
        int searchGap = maxedRows ? 2 : 4;
        int bottomPad = maxedRows ? 2 : 4;

        int room = screen.width - guiRight - 6 - outerX;
        int fitCols = Math.min(MAX_COLS, Math.max(0, (room - sideExtra) / CELL));
        int fitRows = Math.max(1, (screen.height - 2 * outerY - topPad - pageBarH - trayRow - searchGap - 18 - bottomPad) / CELL);
        cols = BeiConfig.customGrid() ? Math.min(BeiConfig.ingredientColumns(), fitCols) : fitCols;
        rows = BeiConfig.customGrid() ? Math.min(BeiConfig.ingredientRows(), fitRows) : fitRows;
        shown = BeiConfig.showBrowser() && cols >= 1;

        panelW = cols * CELL + sideExtra;
        panelX = screen.width - outerX - panelW;
        railX = panelX + 2;
        gridX = panelX + RAIL_W + 4;
        trayX = gridX;

        if (maxedRows) {
            panelY = 0;
            panelH = screen.height;
            pageBarY = topPad;
            trayY = pageBarY + pageBarH;
            gridY = trayY + trayRow;
            searchY = panelH - bottomPad - 18;
        } else {
            panelY = outerY;
            pageBarY = panelY + topPad;
            trayY = pageBarY + pageBarH;
            gridY = trayY + trayRow;
            searchY = gridY + rows * CELL + searchGap;
            panelH = searchY + 18 + bottomPad - panelY;
        }
        searchW = panelW - 12 - 22;
        BookmarkPanel.compute(screen, maxedRows);
    }

    // ---- searching ------------------------------------------------------------------------------

    private static void refreshResults() {
        int mine = SEARCH_GENERATION.incrementAndGet();
        String text = query;
        Category chosen = category;
        List<ItemEntry> source = ItemIndex.entries();
        SEARCHER.execute(() -> {
            Groups.Resolved resolved = Groups.resolve(source);
            List<ItemEntry> pool = new ArrayList<>(source.size());
            for (ItemEntry entry : source) {
                if (entry.fluid) {
                    if (EditMode.on() || !EditMode.hidden("fluid:" + entry.id)) {
                        pool.add(entry);
                    }
                } else if (!resolved.hidden().contains(entry.item)) {
                    pool.add(entry);
                }
            }
            List<ItemEntry> found = sortOrder().sort(Search.filter(pool, text, chosen == null ? null : chosen.filter));
            List<Cell> cells = Groups.cells(found, resolved);
            if (mine == SEARCH_GENERATION.get()) {
                results = cells;
            }
        });
    }

    public static void search(String text) {
        query = text;
        scroll = 0;
        page = 0;
        if (box != null) {
            box.setValue(text);
        }
        dirty = true;
    }

    /** The screen position of the center of the search box (used by the screenshot tour). */
    public static int[] searchCenter() {
        return new int[] {panelX + 10 + (searchW - 12) / 2, searchY + 9};
    }

    /** For the screen tour: the stack in a grid cell (flattened index), or empty. */
    static ItemStack debugCell(int index) {
        List<Cell> list = results;
        return index >= 0 && index < list.size() && !list.get(index).isGroup() ? list.get(index).item().stack : ItemStack.EMPTY;
    }

    public static int[] cellCenter(int index) {
        if (!shown || cols < 1) {
            return null;
        }
        int offset = index - firstVisibleIndex();
        if (offset < 0 || offset >= rows * cols) {
            return null;
        }
        int r = offset / cols;
        int c = offset % cols;
        return new int[] {gridX + c * CELL + CELL / 2, gridY + r * CELL + CELL / 2};
    }

    public static SortOrder sortOrder() {
        return SortOrder.of(BeiConfig.sortOrder());
    }

    public static void cycleSortOrder() {
        BeiConfig.setSortOrder(sortOrder().next().key());
        dirty = true;
    }

    public static void invalidate() {
        dirty = true;
    }

    // ---- drawing --------------------------------------------------------------------------------

    public static void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        frameMouseX = mouseX;
        frameMouseY = mouseY;
        Font font = Minecraft.getInstance().font;
        compute(screen);
        box.setX(panelX + 10);
        box.setY(searchY + 5);
        box.setWidth(Math.max(10, searchW - 12));
        if (!shown) {
            BookmarkPanel.render(graphics, mouseX, mouseY);
            return;
        }
        if (dirty || (ItemIndex.ready() && results.isEmpty() && query.isEmpty() && category == null)) {
            dirty = false;
            refreshResults();
        }
        double listAlpha = BeiConfig.listOpacity();
        double ctrlAlpha = Math.max(0.55, listAlpha);
        Ui.panel(graphics, panelX, panelY, panelW, panelH, listAlpha);

        List<Cell> list = results;
        boolean usePages = BeiConfig.usePages();
        int totalRows = (list.size() + cols - 1) / cols;
        lastTotalRows = totalRows;
        int perPage = Math.max(1, cols * rows);
        totalPages = Math.max(1, (list.size() + perPage - 1) / perPage);
        page = Math.max(0, Math.min(page, totalPages - 1));

        String tipKey = null;
        Component trayTip = null;

        if (usePages) {
            int prevX = gridX;
            int nextX = panelX + panelW - 4 - 14;
            boolean overPrev = Ui.in(mouseX, mouseY, prevX, pageBarY, 14, 14);
            boolean overNext = Ui.in(mouseX, mouseY, nextX, pageBarY, 14, 14);
            Ui.round(graphics, prevX, pageBarY, 14, 14, overPrev ? Ui.cardHover(ctrlAlpha) : Ui.card(ctrlAlpha));
            graphics.text(font, "‹", prevX + (14 - font.width("‹")) / 2, pageBarY + 3, Ui.text(), false);
            Ui.round(graphics, nextX, pageBarY, 14, 14, overNext ? Ui.cardHover(ctrlAlpha) : Ui.card(ctrlAlpha));
            graphics.text(font, "›", nextX + (14 - font.width("›")) / 2, pageBarY + 3, Ui.text(), false);
            String label = (page + 1) + " / " + totalPages;
            int midW = nextX - (prevX + 14);
            if (midW >= font.width(label)) {
                graphics.text(font, label, prevX + 14 + (midW - font.width(label)) / 2, pageBarY + 3, Ui.dim(), Ui.shadow());
            }
            if (overPrev) {
                tipKey = "bei.tip.prev_page";
            } else if (overNext) {
                tipKey = "bei.tip.next_page";
            }
        }

        if (BeiConfig.tagTray()) {
            Category[] all = Category.values();
            for (int i = 0; i <= all.length && i < Math.max(cols, 1); i++) {
                int x = trayX + i * CELL;
                Category entry = i == 0 ? null : all[i - 1];
                boolean active = entry == category;
                boolean hover = Ui.in(mouseX, mouseY, x, trayY, 18, 18);
                if (active || hover) {
                    Ui.round(graphics, x - 1, trayY - 1, 20, 20, active ? Ui.accentSoft() : Ui.cardHover(ctrlAlpha));
                }
                if (entry == null) {
                    String label = I18n.get("bei.category.all");
                    graphics.text(font, label, x + (18 - font.width(label)) / 2, trayY + 5, Ui.text(), false);
                } else {
                    graphics.item(entry.icon.getDefaultInstance(), x, trayY);
                }
                if (hover) {
                    trayTip = Component.translatable(entry == null ? "bei.category.all" : entry.translationKey());
                }
            }
            graphics.fill(panelX + 6, trayY + 20, panelX + panelW - 6, trayY + 21, Ui.dim());
        }

        if (!usePages && barDragging) {
            if (Ui.leftDown() && totalRows > rows) {
                int barHeight = rows * CELL;
                int thumb = Math.max(10, barHeight * rows / totalRows);
                double fraction = (mouseY - gridY - thumb / 2.0) / Math.max(1, barHeight - thumb);
                scroll = (int) Math.round(fraction * (totalRows - rows));
            } else {
                barDragging = false;
            }
        }
        scroll = Math.max(0, Math.min(scroll, Math.max(0, totalRows - rows)));

        int start = firstVisibleIndex();
        int viewStartRow = usePages ? 0 : scroll;
        ItemStack hover = null;
        Groups.Group hoverGroup = null;

        if (!ItemIndex.ready()) {
            graphics.text(font, I18n.get("bei.loading"), gridX + 4, gridY + 4, Ui.dim(), Ui.shadow());
        } else {
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    int index = start + r * cols + c;
                    if (index >= list.size()) {
                        break;
                    }
                    int x = gridX + c * CELL;
                    int y = gridY + r * CELL;
                    Cell cell = list.get(index);
                    ItemStack stack = cell.isGroup() ? cell.group().icon.getDefaultInstance() : cell.item().stack;
                    if (cell.isGroup()) {
                        boolean open = Groups.isExpanded(cell.group());
                        Ui.round(graphics, x, y, CELL, CELL, open ? Ui.accentSoft() : Ui.accentFaint());
                        graphics.outline(x, y, CELL, CELL, Ui.accent());
                    } else if (cell.member()) {
                        Ui.round(graphics, x, y, CELL, CELL, Ui.accentFaint());
                    }
                    boolean over = Ui.in(mouseX, mouseY, x, y, CELL, CELL);
                    if (over) {
                        Ui.round(graphics, x, y, CELL, CELL, Ui.accentSoft());
                        if (cell.isGroup()) {
                            hoverGroup = cell.group();
                        } else {
                            hover = stack;
                        }
                    }
                    Ui.stack(graphics, stack, x + 1, y + 1);
                    if (EditMode.on() && !cell.isGroup()) {
                        boolean isHidden = cell.item().fluid ? EditMode.hidden("fluid:" + cell.item().id) : EditMode.hidden(cell.item().id);
                        if (isHidden) {
                            graphics.fill(x, y, x + CELL, y + CELL, 0x80B71C1C);
                        }
                    }
                    if (cell.isGroup()) {
                        String count = Integer.toString(cell.group().members.size());
                        graphics.pose().pushMatrix();
                        graphics.pose().translate(x + 17 - font.width(count) * 0.6F, y + 17 - 8 * 0.6F);
                        graphics.pose().scale(0.6F, 0.6F);
                        graphics.text(font, count, 0, 0, Ui.text(), Ui.shadow());
                        graphics.pose().popMatrix();
                    }
                }
            }
        }

        // Mod chapter rail on the left edge of the grid.
        String hoveredMod = renderChapterRail(graphics, font, list, start, totalRows, viewStartRow, usePages, mouseX, mouseY);

        if (!usePages && totalRows > rows) {
            int barHeight = rows * CELL;
            int thumb = Math.max(10, barHeight * rows / totalRows);
            int thumbY = gridY + (barHeight - thumb) * scroll / (totalRows - rows);
            Ui.round(graphics, panelX + panelW - 7, gridY, 4, barHeight, Ui.field(ctrlAlpha));
            boolean overBar = Ui.in(mouseX, mouseY, panelX + panelW - 11, gridY, 11, barHeight);
            Ui.round(graphics, panelX + panelW - 7, thumbY, 4, thumb, barDragging || overBar ? Ui.accent() : Ui.dim());
        }

        // Search bar and gear along the bottom.
        Ui.round(graphics, panelX + 6, searchY, searchW, 18, box.isFocused() ? Ui.accent() : Ui.field(ctrlAlpha));
        if (inventoryHighlight) {
            Ui.round(graphics, panelX + 6, searchY, searchW, 18, 0xFFFFDD33);
        }
        Ui.round(graphics, panelX + 7, searchY + 1, searchW - 2, 16, Ui.field(ctrlAlpha));
        box.extractRenderState(graphics, mouseX, mouseY, 0F);
        int gearX = panelX + panelW - 6 - 18;
        boolean overGear = Ui.in(mouseX, mouseY, gearX, searchY, 18, 18);
        int gearColor = Cheats.enabled() ? (overGear ? 0xFFE53935 : 0xFFC62828)
                : SettingsPopup.isOpen() ? Ui.accent() : overGear ? Ui.cardHover(ctrlAlpha) : Ui.card(ctrlAlpha);
        Ui.round(graphics, gearX, searchY, 18, 18, gearColor);
        Ui.gear(graphics, gearX + 4, searchY + 4, Ui.text());

        BookmarkPanel.render(graphics, mouseX, mouseY);

        if (GroupTip.render(graphics, font, hoverGroup, mouseX, mouseY)) {
            // The group tooltip is drawn.
        } else if (hover != null) {
            Ui.tip(graphics, font, hover, mouseX, mouseY);
        } else if (hoveredMod != null) {
            Ui.tip(graphics, font, Component.literal(Ui.modDisplayName(hoveredMod)), mouseX, mouseY);
        } else if (trayTip != null) {
            Ui.tip(graphics, font, trayTip, mouseX, mouseY);
        } else if (tipKey != null) {
            Ui.tip(graphics, font, Component.translatable(tipKey), mouseX, mouseY);
        } else if (overGear) {
            Ui.tip(graphics, font, Component.translatable("bei.settings.title"), mouseX, mouseY);
        }
        renderGhost(graphics);
    }

    private static @Nullable String renderChapterRail(GuiGraphicsExtractor g, Font font, List<Cell> list, int start,
                                                      int totalRows, int viewStartRow, boolean usePages, int mouseX, int mouseY) {
        if (list.isEmpty() || cols < 1 || rows < 1) {
            return null;
        }
        List<String> rowMods;
        if (usePages) {
            rowMods = new ArrayList<>(rows);
            for (int r = 0; r < rows; r++) {
                int rStart = start + r * cols;
                if (rStart >= list.size()) {
                    break;
                }
                rowMods.add(ModChapters.rowMod(list, rStart, rStart + cols));
            }
        } else {
            rowMods = new ArrayList<>(totalRows);
            for (int r = 0; r < totalRows; r++) {
                int rStart = r * cols;
                rowMods.add(ModChapters.rowMod(list, rStart, rStart + cols));
            }
        }
        List<ModChapters.Band> bands = ModChapters.bands(rowMods);
        List<ModChapters.LabelPlacement> placements = ModChapters.layout(bands, viewStartRow, rows, gridY, CELL,
                mod -> font.width(Ui.modDisplayName(mod)));
        if (placements.isEmpty()) {
            return null;
        }
        int railBottom = gridY + rows * CELL;
        boolean inRail = Ui.in(mouseX, mouseY, railX, gridY, RAIL_W, rows * CELL);
        String hoveredMod = null;
        g.enableScissor(railX, gridY, railX + RAIL_W, railBottom);
        for (ModChapters.LabelPlacement p : placements) {
            boolean over = inRail && mouseY >= p.bandTop() && mouseY < p.bandBottom();
            if (over) {
                hoveredMod = p.band().mod();
            }
            int segTop = p.bandTop() + 1;
            int segBottom = p.bandBottom() - 1;
            if (segBottom > segTop) {
                g.fill(railX + RAIL_W - 2, segTop, railX + RAIL_W - 1, segBottom, over ? Ui.accent() : Ui.border());
            }
            if (p.bandTop() > gridY) {
                g.fill(railX + 1, p.bandTop(), railX + RAIL_W - 1, p.bandTop() + 1, Ui.border());
            }
            if (p.drawText()) {
                int spanH = p.bandBottom() - p.bandTop();
                int fullSpanH = p.band().rowCount() * CELL;
                int maxLabelW = Math.max(18, Math.max(spanH, fullSpanH) - 6);
                String display = Ui.modDisplayName(p.band().mod());
                String label = ModChapters.truncate(display, maxLabelW, font::width);
                int anchorY = ModChapters.stickyAnchor(p.bandTop(), p.bandBottom(), font.width(label));
                g.pose().pushMatrix();
                g.pose().translate(railX + 1, anchorY);
                g.pose().rotate((float) (-Math.PI / 2.0));
                g.text(font, label, 0, 0, over ? Ui.accent() : Ui.dim(), Ui.shadow());
                g.pose().popMatrix();
            }
        }
        g.disableScissor();
        return hoveredMod;
    }

    // ---- what the JEI bridge reads ---------------------------------------------------------------

    static boolean isShown() {
        return shown;
    }

    static boolean searchFocused() {
        return shown && box != null && box.isFocused();
    }

    static @Nullable ItemStack gridStackUnderMouse() {
        if (!shown) {
            return null;
        }
        List<Cell> list = results;
        double dx = frameMouseX - gridX;
        double dy = frameMouseY - gridY;
        if (dx >= 0 && dy >= 0 && dx < cols * CELL && dy < rows * CELL) {
            int index = firstVisibleIndex() + (int) (dy / CELL) * cols + (int) (dx / CELL);
            if (index >= 0 && index < list.size() && !list.get(index).isGroup()) {
                return list.get(index).item().stack;
            }
        }
        return null;
    }

    static @Nullable ItemStack bookmarkUnderMouse() {
        return BookmarkPanel.underMouse();
    }

    static List<ItemStack> filteredStacks() {
        List<ItemStack> out = new ArrayList<>();
        for (Cell cell : results) {
            if (!cell.isGroup()) {
                out.add(cell.item().stack);
            }
        }
        return out;
    }

    // ---- dragging an item onto a machine screen (JEI ghost-ingredient handlers) -------------------

    private static boolean beginGhost(AbstractContainerScreen<?> screen, ItemStack stack, MouseButtonEvent event) {
        if (event.button() != 0 || EditMode.on() || Cheats.enabled()) {
            return false;
        }
        List<GhostTarget> targets = JeiHooks.ghostTargets(screen, stack);
        if (targets.isEmpty()) {
            return false;
        }
        ghostActive = true;
        ghostStack = stack.copy();
        ghostTargets = targets;
        ghostFromX = event.x();
        ghostFromY = event.y();
        return true;
    }

    private static void renderGhost(GuiGraphicsExtractor graphics) {
        if (!ghostActive) {
            return;
        }
        if (Ui.leftDown()) {
            for (GhostTarget target : ghostTargets) {
                graphics.fill(target.x(), target.y(), target.x() + target.width(), target.y() + target.height(), 0x6600C000);
            }
            Ui.stack(graphics, ghostStack, frameMouseX - 8, frameMouseY - 8);
            return;
        }
        ghostActive = false;
        if (Math.hypot(frameMouseX - ghostFromX, frameMouseY - ghostFromY) < 4) {
            RecipePopup.open(ghostStack, false);
        } else {
            for (GhostTarget target : ghostTargets) {
                if (target.contains(frameMouseX, frameMouseY)) {
                    target.accept().accept(ghostStack.copy());
                    break;
                }
            }
        }
        if (!ghostTargets.isEmpty()) {
            ghostTargets.get(0).complete().run();
        }
        ghostTargets = List.of();
        ghostStack = ItemStack.EMPTY;
    }

    // ---- hover ----------------------------------------------------------------------------------

    public static @Nullable ItemStack hovered(AbstractContainerScreen<?> screen, double mouseX, double mouseY) {
        if (shown) {
            List<Cell> list = results;
            double dx = mouseX - gridX;
            double dy = mouseY - gridY;
            if (dx >= 0 && dy >= 0 && dx < cols * CELL && dy < rows * CELL) {
                int index = firstVisibleIndex() + (int) (dy / CELL) * cols + (int) (dx / CELL);
                if (index >= 0 && index < list.size() && !list.get(index).isGroup()) {
                    return list.get(index).item().stack;
                }
            }
        }
        ItemStack bookmark = BookmarkPanel.hovered(mouseX, mouseY);
        if (bookmark != null) {
            return bookmark;
        }
        Slot slot = screen.getSlotUnderMouse();
        return slot != null && slot.hasItem() ? slot.getItem() : null;
    }

    public static boolean inventoryHighlight() {
        return inventoryHighlight;
    }

    public static void setInventoryHighlight(boolean on) {
        inventoryHighlight = on;
    }

    /** Dims container slots whose item does not match the current search when double-click highlight mode is on. */
    public static void renderInventoryHighlight(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen) {
        if (!inventoryHighlight || query.isBlank()) {
            return;
        }
        java.util.function.Predicate<ItemEntry> filter = Search.parse(query);
        int left = screen.getGuiLeft();
        int top = screen.getGuiTop();
        for (Slot slot : screen.getMenu().slots) {
            if (!slot.isActive()) {
                continue;
            }
            if (!Search.matchesStack(filter, slot.getItem())) {
                int sx = left + slot.x;
                int sy = top + slot.y;
                g.fill(sx, sy, sx + 16, sy + 16, 0xA0000000);
            }
        }
    }

    private static void commitHistory() {
        String trimmed = query.trim();
        if (trimmed.isEmpty()) {
            historyPos = -1;
            return;
        }
        SEARCH_HISTORY.remove(trimmed);
        SEARCH_HISTORY.add(trimmed);
        if (SEARCH_HISTORY.size() > MAX_HISTORY) {
            SEARCH_HISTORY.remove(0);
        }
        historyPos = -1;
    }

    public static boolean mouseReleased(MouseButtonEvent event) {
        return BookmarkPanel.mouseReleased(event);
    }

    private static boolean inPanel(double x, double y) {
        return shown && Ui.in(x, y, panelX, panelY, panelW, panelH);
    }

    // ---- input ----------------------------------------------------------------------------------

    public static boolean mouseClicked(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
        double x = event.x();
        double y = event.y();
        if (event.button() == 0 && JeiHooks.clickAreas(screen, screen.getGuiLeft(), screen.getGuiTop(), x, y)) {
            return true;
        }
        if (GroupTip.isFrozen() && GroupTip.insideFrozen(x, y)) {
            ItemEntry picked = GroupTip.itemAt(x, y);
            if (picked != null) {
                itemClicked(picked.stack, event);
            }
            return true;
        }
        if (BookmarkPanel.mouseClicked(screen, event)) {
            if (shown) {
                box.setFocused(false);
            }
            return true;
        }
        if (!inPanel(x, y)) {
            if (shown) {
                box.setFocused(false);
            }
            return false;
        }
        if (BeiConfig.usePages() && y >= pageBarY && y < pageBarY + 14) {
            box.setFocused(false);
            int prevX = gridX;
            int nextX = panelX + panelW - 4 - 14;
            if (Ui.in(x, y, prevX, pageBarY, 14, 14)) {
                page = (page - 1 + totalPages) % totalPages;
            } else if (Ui.in(x, y, nextX, pageBarY, 14, 14)) {
                page = (page + 1) % totalPages;
            }
            return true;
        }
        if (Ui.in(x, y, panelX + panelW - 6 - 18, searchY, 18, 18)) {
            box.setFocused(false);
            if ((event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
                Cheats.toggle();
            } else {
                SettingsPopup.toggle();
            }
            return true;
        }
        if (!BeiConfig.usePages() && lastTotalRows > rows && Ui.in(x, y, panelX + panelW - 11, gridY, 11, rows * CELL)) {
            box.setFocused(false);
            barDragging = true;
            return true;
        }
        boolean inBox = Ui.in(x, y, panelX + 6, searchY, searchW, 18);
        if (!inBox && box.isFocused()) {
            commitHistory();
        }
        box.setFocused(inBox);
        if (inBox) {
            if (event.button() == 1) {
                commitHistory();
                box.setValue("");
            } else {
                if (event.button() == 0) {
                    long now = System.currentTimeMillis();
                    if (now - lastSearchClickMs <= 350L) {
                        inventoryHighlight = !inventoryHighlight;
                        lastSearchClickMs = 0L;
                    } else {
                        lastSearchClickMs = now;
                    }
                }
                box.mouseClicked(event, false);
            }
            return true;
        }
        if (BeiConfig.tagTray() && y >= trayY && y < trayY + 18 && x >= trayX
                && x < trayX + Math.min(Category.values().length + 1, Math.max(cols, 1)) * CELL) {
            int index = (int) ((x - trayX) / CELL);
            category = index == 0 ? null : Category.values()[index - 1];
            scroll = 0;
            page = 0;
            dirty = true;
            return true;
        }
        if (Ui.in(x, y, gridX, gridY, cols * CELL, rows * CELL)) {
            List<Cell> list = results;
            int index = firstVisibleIndex() + (int) ((y - gridY) / CELL) * cols + (int) ((x - gridX) / CELL);
            if (index >= 0 && index < list.size()) {
                Cell cell = list.get(index);
                if (cell.isGroup()) {
                    if (event.button() == 1) {
                        Groups.toggleExpanded(cell.group());
                        dirty = true;
                    }
                } else {
                    handleCellClick(screen, cell.item().stack, event);
                }
            }
        }
        return true;
    }

    /** Handles a click on an item or fluid cell from the browser or left bookmarks panel. */
    static void handleCellClick(AbstractContainerScreen<?> screen, ItemStack stack, MouseButtonEvent event) {
        if (!beginGhost(screen, stack, event)) {
            itemClicked(stack, event);
        }
    }

    private static void itemClicked(ItemStack stack, MouseButtonEvent event) {
        Fluid fluid = FluidStacks.fluidOf(stack);
        if (EditMode.on()) {
            if (event.button() == 0) {
                if (fluid != null) {
                    EditMode.flip("fluid:" + BuiltInRegistries.FLUID.getKey(fluid));
                } else {
                    EditMode.flip(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
                }
            }
            return;
        }
        if (Cheats.enabled() && event.button() == 0) {
            if (fluid != null) {
                if (stack.getItem() != Items.BUCKET) {
                    Cheats.give(stack.getItem().getDefaultInstance(), Minecraft.getInstance().hasShiftDown());
                }
            } else {
                Cheats.give(stack, Minecraft.getInstance().hasShiftDown());
            }
        } else {
            if (event.button() == 0 || event.button() == 1) {
                RecipePopup.open(stack, event.button() == 1);
            }
        }
    }

    public static boolean mouseScrolled(double mouseX, double mouseY, double deltaY) {
        if (BookmarkPanel.mouseScrolled(mouseX, mouseY, deltaY)) {
            return true;
        }
        if (!inPanel(mouseX, mouseY)) {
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

    public static boolean keyPressed(AbstractContainerScreen<?> screen, KeyEvent event) {
        if (shown && box.isFocused()) {
            if (event.key() == GLFW.GLFW_KEY_UP) {
                if (!SEARCH_HISTORY.isEmpty()) {
                    if (historyPos < 0) {
                        historyPos = SEARCH_HISTORY.size() - 1;
                    } else if (historyPos > 0) {
                        historyPos--;
                    }
                    box.setValue(SEARCH_HISTORY.get(historyPos));
                    box.moveCursorToEnd(false);
                }
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_DOWN) {
                if (historyPos >= 0) {
                    if (historyPos < SEARCH_HISTORY.size() - 1) {
                        historyPos++;
                        box.setValue(SEARCH_HISTORY.get(historyPos));
                    } else {
                        historyPos = -1;
                        box.setValue("");
                    }
                    box.moveCursorToEnd(false);
                }
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_ESCAPE || event.key() == GLFW.GLFW_KEY_ENTER
                    || event.key() == GLFW.GLFW_KEY_KP_ENTER) {
                commitHistory();
                box.setFocused(false);
                return true;
            }
            box.keyPressed(event);
            return true;
        }
        if (ClientInit.matches(ClientInit.TOGGLE_BROWSER, event)) {
            BeiConfig.setShowBrowser(!BeiConfig.showBrowser());
            return true;
        }
        if (ClientInit.matches(ClientInit.TOGGLE_CHEAT, event)) {
            Cheats.toggle();
            return true;
        }
        if (ClientInit.matches(ClientInit.TOGGLE_EDIT, event)) {
            EditMode.toggle();
            return true;
        }
        if (shown && ClientInit.matches(ClientInit.FOCUS_SEARCH, event)) {
            box.setFocused(true);
            return true;
        }
        if (shown && ClientInit.matches(ClientInit.PREV_PAGE, event)) {
            if (BeiConfig.usePages()) {
                stepPage(-1);
            } else {
                scroll = Math.max(0, scroll - rows);
            }
            return true;
        }
        if (shown && ClientInit.matches(ClientInit.NEXT_PAGE, event)) {
            if (BeiConfig.usePages()) {
                stepPage(1);
            } else {
                scroll = Math.min(Math.max(0, lastTotalRows - rows), scroll + rows);
            }
            return true;
        }
        Minecraft game = Minecraft.getInstance();
        ItemStack stack = hovered(screen, game.mouseHandler.getScaledXPos(game.getWindow()),
                game.mouseHandler.getScaledYPos(game.getWindow()));
        if (stack == null) {
            return false;
        }
        if (ClientInit.matches(ClientInit.BOOKMARK, event)) {
            Bookmarks.toggle(Bookmarks.keyOf(stack));
            return true;
        }
        if (ClientInit.matches(ClientInit.SHOW_RECIPES, event)) {
            RecipePopup.open(stack, false);
            return true;
        }
        if (ClientInit.matches(ClientInit.SHOW_USES, event)) {
            RecipePopup.open(stack, true);
            return true;
        }
        if (ClientInit.matches(ClientInit.SET_PROJECT, event)) {
            RecipePopup.toggleProject(stack.getItem());
            return true;
        }
        return false;
    }

    public static boolean charTyped(CharacterEvent event) {
        if (shown && box.isFocused()) {
            box.charTyped(event);
            return true;
        }
        return false;
    }
}
