package com.itmecasey.bei.client;

import com.itmecasey.bei.BeiConfig;
import com.itmecasey.bei.compat.GhostTarget;
import com.itmecasey.bei.compat.JeiHooks;
import com.itmecasey.bei.client.Groups.Cell;
import com.itmecasey.bei.index.FluidIndex;
import com.itmecasey.bei.index.ItemEntry;
import com.itmecasey.bei.index.ItemIndex;
import com.itmecasey.bei.index.RecipeIndex;
import com.itmecasey.bei.index.Search;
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
import com.itmecasey.bei.index.SortOrder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * The item browser: a panel flush against the right edge of the screen with the category strip on
 * its left, the item grid in the middle and the search bar and gear along the bottom. Searching
 * runs on a background thread; the grid draws only the cells in view.
 */
public final class BrowserPanel {
    private static final int CELL = 18;
    private static final int TRAY_ROW = 24;
    private static final int EDGE = 4;
    private static final int MAX_COLS = 24;

    private static final ExecutorService SEARCHER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "BEI-search");
        thread.setDaemon(true);
        return thread;
    });
    private static final AtomicInteger SEARCH_GENERATION = new AtomicInteger();

    private static String query = "";
    private static volatile List<Cell> results = List.of();
    private static volatile int matchCount;
    private static volatile boolean dirty = true;
    private static @Nullable Category category;
    /** Whether the grid lists fluids (the fluid button of the tray) instead of items. */
    private static boolean fluidMode;
    private static int scroll;
    private static boolean barDragging;
    private static int lastTotalRows;
    private static EditBox box;

    private static boolean shown;
    private static int panelX;
    private static int panelY;
    private static int panelW;
    private static int panelH;
    private static int trayX;
    private static int trayY;
    private static int gridX;
    private static int gridY;
    private static int cols;
    private static int rows;
    private static int searchY;
    private static int bookY;
    private static AbstractContainerScreen<?> shownScreen;
    private static int frameMouseX;
    private static int frameMouseY;
    private static boolean ghostActive;
    private static ItemStack ghostStack = ItemStack.EMPTY;
    private static List<GhostTarget> ghostTargets = List.of();
    private static double ghostFromX;
    private static double ghostFromY;
    private static int searchW;

    private BrowserPanel() {
    }

    // ---- layout ---------------------------------------------------------------------------------

    /** Works out where everything goes; called when the screen is set up or resized. */
    private static final com.itmecasey.bei.plugin.SearchListeners SEARCH_LISTENERS = new com.itmecasey.bei.plugin.SearchListeners();

    /** The listeners of the search text, for {@link SearchAccess}. */
    static com.itmecasey.bei.plugin.SearchListeners searchListeners() {
        return SEARCH_LISTENERS;
    }

    /** The text in the search box. */
    static String searchText() {
        return query;
    }

    /** Sets the search text from a plugin and refreshes the results; nothing happens if it is already that text. */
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
            dirty = true;
            SEARCH_LISTENERS.fire(value);
        }
    }

    public static void layout(AbstractContainerScreen<?> screen) {
        Font font = Minecraft.getInstance().font;
        compute(screen);
        box = new EditBox(font, panelX + 14, searchY + 5, searchW - 16, 8, Component.translatable("bei.search"));
        box.setBordered(false);
        box.setMaxLength(100);
        box.setHint(Component.translatable("bei.search"));
        box.setValue(query);
        box.setResponder(text -> {
            boolean changed = !text.equals(query);
            query = text;
            scroll = 0;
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

    /** Recomputes the geometry; run every frame so a settings change shows at once. */
    private static void compute(AbstractContainerScreen<?> screen) {
        int guiRight = JeiHooks.extraRight(screen, screen.getGuiLeft() + screen.getXSize());
        int trayRow = trayRowFor();
        int room = screen.width - guiRight - 6 - EDGE;
        int fitCols = Math.min(MAX_COLS, (room - 16) / CELL);
        int bookRow = Bookmarks.has() ? CELL + 4 : 0;
        int fitRows = Math.max(1, (screen.height - 2 * EDGE - 20 - trayRowFor() - 6 - 24 - 4 - bookRow) / CELL);
        cols = BeiConfig.customGrid() ? Math.min(BeiConfig.ingredientColumns(), fitCols) : fitCols;
        rows = BeiConfig.customGrid() ? Math.min(BeiConfig.ingredientRows(), fitRows) : fitRows;
        shown = BeiConfig.showBrowser() && cols >= 1;
        panelW = cols * CELL + 16;
        panelX = screen.width - EDGE - panelW;
        panelY = EDGE;
        trayX = panelX + 8;
        trayY = panelY + 20;
        gridX = panelX + 8;
        gridY = panelY + 20 + trayRow;
        bookY = gridY + rows * CELL + 4;
        searchY = gridY + rows * CELL + 6 + bookRow;
        panelH = searchY + 24 - panelY;
        searchW = panelW - 12 - 42;
    }

    // ---- searching ------------------------------------------------------------------------------

    private static void refreshResults() {
        int mine = SEARCH_GENERATION.incrementAndGet();
        String text = query;
        Category chosen = category;
        if (fluidMode) {
            // The fluid list: fluids matched by name, id and @mod, no groups and no hidden items (those work on items).
            List<ItemEntry> fluids = FluidIndex.entries();
            SEARCHER.execute(() -> {
                List<ItemEntry> found = Search.filter(fluids, text, null);
                List<Cell> cells = new java.util.ArrayList<>(found.size());
                for (ItemEntry entry : found) {
                    cells.add(new Cell(entry, null, false));
                }
                if (mine == SEARCH_GENERATION.get()) {
                    matchCount = found.size();
                    results = cells;
                }
            });
            return;
        }
        List<ItemEntry> source = ItemIndex.entries();
        SEARCHER.execute(() -> {
            Groups.Resolved resolved = Groups.resolve(source);
            List<ItemEntry> pool = source;
            if (!resolved.hidden().isEmpty()) {
                pool = new java.util.ArrayList<>(source.size());
                for (ItemEntry entry : source) {
                    if (!resolved.hidden().contains(entry.item)) {
                        pool.add(entry);
                    }
                }
            }
            List<ItemEntry> found = sortOrder().sort(Search.filter(pool, text, chosen == null ? null : chosen.filter));
            List<Cell> cells = Groups.cells(found, resolved);
            if (mine == SEARCH_GENERATION.get()) {
                matchCount = found.size();
                results = cells;
            }
        });
    }

    /** The screen position of the center of the search box (used by the screenshot tour). */
    public static int[] searchCenter() {
        return new int[] {panelX + 14 + (searchW - 16) / 2, searchY + 9};
    }

    /** Switches the grid between the item list and the fluid list (used by the screenshot tour). */
    public static void showFluids(boolean on) {
        fluidMode = on;
        category = null;
        scroll = 0;
        dirty = true;
    }

    /** Sets the search text, as if typed (used by the screenshot tour). */
    public static void search(String text) {
        query = text;
        scroll = 0;
        if (box != null) {
            box.setValue(text);
        }
        dirty = true;
    }

    /** The screen position of the center of a result cell, or null if it is not on screen (used by the screenshot tour). */
    public static int[] cellCenter(int index) {
        if (!shown || cols < 1) {
            return null;
        }
        int row = index / cols - scroll;
        if (row < 0 || row >= rows) {
            return null;
        }
        return new int[] {gridX + (index % cols) * CELL + CELL / 2, gridY + row * CELL + CELL / 2};
    }

    /** How the grid is ordered; saved in the client data. */
    public static SortOrder sortOrder() {
        return SortOrder.of(com.itmecasey.bei.BeiConfig.sortOrder());
    }

    public static void cycleSortOrder() {
        com.itmecasey.bei.BeiConfig.setSortOrder(sortOrder().next().key());
        dirty = true;
    }

    /** Runs the search again (the groups or hidden items changed). */
    public static void invalidate() {
        dirty = true;
    }

    // ---- drawing --------------------------------------------------------------------------------

    public static void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        shownScreen = screen;
        frameMouseX = mouseX;
        frameMouseY = mouseY;
        Font font = Minecraft.getInstance().font;
        compute(screen);
        box.setX(panelX + 14);
        box.setY(searchY + 5);
        box.setWidth(searchW - 16);
        if (!shown) {
            return;
        }
        if (dirty || (ItemIndex.ready() && results.isEmpty() && query.isEmpty() && category == null && !fluidMode)) {
            dirty = false;
            refreshResults();
        }
        if (BeiConfig.browserBackground()) {
            Ui.panel(graphics, panelX, panelY, panelW, panelH);
        }

        List<Cell> list = results;
        String status = ItemIndex.ready() ? matchCount + " " + I18n.get(fluidMode ? "bei.fluids" : "bei.items") : I18n.get("bei.loading");
        if (ItemIndex.ready() && query.contains("$") && ItemIndex.tooltipProgress() < 1F) {
            status += "  ·  " + I18n.get("bei.reading_tooltips") + " " + (int) (ItemIndex.tooltipProgress() * 100) + "%";
        }
        if (ItemIndex.ready() && RecipeIndex.count() == 0) {
            status += "  ·  " + I18n.get(ServerCheck.hasBei() ? "bei.no_recipes" : "bei.no_server_recipes");
        }
        graphics.text(font, status, panelX + 8, panelY + 8, Ui.dim(), false);

        Component trayTip = null;
        if (BeiConfig.tagTray()) {
            Category[] all = Category.values();
            for (int i = 0; i <= all.length && i < Math.max(cols, 1); i++) {
                int x = trayX + i * CELL;
                Category entry = i == 0 ? null : all[i - 1];
                boolean active = !fluidMode && entry == category;
                boolean hover = Ui.in(mouseX, mouseY, x, trayY, 18, 18);
                if (active || hover) {
                    Ui.round(graphics, x - 1, trayY - 1, 20, 20, active ? Ui.accentSoft() : Ui.cardHover());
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

        int totalRows = (list.size() + cols - 1) / cols;
        lastTotalRows = totalRows;
        if (barDragging) {
            if (Ui.leftDown() && totalRows > rows) {
                int barHeight = rows * CELL;
                int thumb = Math.max(10, barHeight * rows / totalRows);
                double fraction = (mouseY - gridY - thumb / 2.0) / (barHeight - thumb);
                scroll = (int) Math.round(fraction * (totalRows - rows));
            } else {
                barDragging = false;
            }
        }
        scroll = Math.max(0, Math.min(scroll, Math.max(0, totalRows - rows)));
        ItemStack hover = null;
        Groups.Group hoverGroup = null;
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int index = (scroll + r) * cols + c;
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
                if (EditMode.on() && !cell.isGroup() && EditMode.hidden(cell.item().id)) {
                    graphics.fill(x, y, x + CELL, y + CELL, 0x80B71C1C);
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
        if (Bookmarks.has()) {
            List<ItemEntry> marks = Bookmarks.entries();
            graphics.fill(panelX + 6, bookY - 2, panelX + panelW - 6, bookY - 1, Ui.dim());
            for (int i = 0; i < marks.size() && i < cols; i++) {
                int x = gridX + i * CELL;
                ItemEntry mark = marks.get(i);
                if (Ui.in(mouseX, mouseY, x, bookY, CELL, CELL)) {
                    Ui.round(graphics, x, bookY, CELL, CELL, Ui.accentSoft());
                    hover = mark.stack;
                }
                Ui.stack(graphics, mark.stack, x + 1, bookY + 1);
            }
        }
        if (totalRows > rows) {
            int barHeight = rows * CELL;
            int thumb = Math.max(10, barHeight * rows / totalRows);
            int thumbY = gridY + (barHeight - thumb) * scroll / (totalRows - rows);
            Ui.round(graphics, panelX + panelW - 7, gridY, 4, barHeight, Ui.field());
            boolean overBar = Ui.in(mouseX, mouseY, panelX + panelW - 11, gridY, 11, barHeight);
            Ui.round(graphics, panelX + panelW - 7, thumbY, 4, thumb, barDragging || overBar ? Ui.accent() : Ui.dim());
        }

        // Search bar and gear along the bottom.
        Ui.round(graphics, panelX + 6, searchY, searchW, 18, box.isFocused() ? Ui.accent() : Ui.field());
        Ui.round(graphics, panelX + 7, searchY + 1, searchW - 2, 16, Ui.field());
        box.extractRenderState(graphics, mouseX, mouseY, 0F);
        int gearX = panelX + panelW - 6 - 18;
        boolean overGear = Ui.in(mouseX, mouseY, gearX, searchY, 18, 18);
        int gearColor = Cheats.enabled() ? (overGear ? 0xFFE53935 : 0xFFC62828)
                : SettingsPopup.isOpen() ? Ui.accent() : overGear ? Ui.cardHover() : Ui.card();
        Ui.round(graphics, gearX, searchY, 18, 18, gearColor);
        Ui.gear(graphics, gearX + 4, searchY + 4, Ui.text());
        int fluidX = gearX - 20;
        boolean overFluid = Ui.in(mouseX, mouseY, fluidX, searchY, 18, 18);
        Ui.round(graphics, fluidX, searchY, 18, 18, fluidMode ? Ui.accentSoft() : overFluid ? Ui.cardHover() : Ui.card());
        Ui.stack(graphics, com.itmecasey.bei.api.FluidStacks.of(net.minecraft.world.level.material.Fluids.WATER, 0), fluidX + 1, searchY + 1);

        if (GroupTip.render(graphics, font, hoverGroup, mouseX, mouseY)) {
            // The group tooltip is drawn.
        } else if (hover != null) {
            Ui.tip(graphics, font, hover, mouseX, mouseY);
        } else if (trayTip != null) {
            Ui.tip(graphics, font, trayTip, mouseX, mouseY);
        } else if (overFluid) {
            Ui.tip(graphics, font, Component.translatable("bei.category.fluids"), mouseX, mouseY);
        } else if (overGear) {
            Ui.tip(graphics, font, Component.translatable("bei.settings.title"), mouseX, mouseY);
        }
        renderGhost(graphics);
    }

    // ---- what the JEI bridge reads ---------------------------------------------------------------

    static boolean isShown() {
        return shown;
    }

    static boolean searchFocused() {
        return shown && box != null && box.isFocused();
    }

    /** The item under the mouse in the browser grid (not a container slot), or null. */
    static @Nullable ItemStack gridStackUnderMouse() {
        if (!shown) {
            return null;
        }
        List<Cell> list = results;
        double dx = frameMouseX - gridX;
        double dy = frameMouseY - gridY;
        if (dx >= 0 && dy >= 0 && dx < cols * CELL && dy < rows * CELL) {
            int index = (scroll + (int) (dy / CELL)) * cols + (int) (dx / CELL);
            if (index < list.size() && !list.get(index).isGroup()) {
                return list.get(index).item().stack;
            }
        }
        return null;
    }

    static @Nullable ItemStack bookmarkUnderMouse() {
        if (!shown || !Bookmarks.has() || frameMouseY < bookY || frameMouseY >= bookY + CELL || frameMouseX < gridX) {
            return null;
        }
        List<ItemEntry> marks = Bookmarks.entries();
        int index = (int) ((frameMouseX - gridX) / CELL);
        return index < marks.size() && index < cols ? marks.get(index).stack : null;
    }

    /** The items the current search lists (groups left out). */
    static List<ItemStack> filteredStacks() {
        List<ItemStack> out = new java.util.ArrayList<>();
        for (Cell cell : results) {
            if (!cell.isGroup()) {
                out.add(cell.item().stack);
            }
        }
        return out;
    }

    // ---- dragging an item onto a machine screen (JEI ghost-ingredient handlers) -------------------

    /** Starts a drag when a plugin has somewhere on this screen to drop the item; otherwise the click is a normal one. */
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

    /** Draws the drag and the drop areas while the button is down; when it is released, drops or (if it barely moved) opens recipes. */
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

    /** The item under the mouse, in the grid or in a container slot. */
    public static @Nullable ItemStack hovered(AbstractContainerScreen<?> screen, double mouseX, double mouseY) {
        if (shown) {
            List<Cell> list = results;
            double dx = mouseX - gridX;
            double dy = mouseY - gridY;
            if (dx >= 0 && dy >= 0 && dx < cols * CELL && dy < rows * CELL) {
                int index = (scroll + (int) (dy / CELL)) * cols + (int) (dx / CELL);
                if (index < list.size() && !list.get(index).isGroup()) {
                    return list.get(index).item().stack;
                }
            }
        }
        if (shown && Bookmarks.has() && mouseY >= bookY && mouseY < bookY + CELL && mouseX >= gridX) {
            List<ItemEntry> marks = Bookmarks.entries();
            int index = (int) ((mouseX - gridX) / CELL);
            if (index < marks.size() && index < cols) {
                return marks.get(index).stack;
            }
        }
        Slot slot = screen.getSlotUnderMouse();
        return slot != null && slot.hasItem() ? slot.getItem() : null;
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
        if (!inPanel(x, y)) {
            if (shown) {
                box.setFocused(false);
            }
            return false;
        }
        if (Ui.in(x, y, panelX + panelW - 6 - 18 - 20, searchY, 18, 18)) {
            box.setFocused(false);
            fluidMode = !fluidMode;
            category = null;
            scroll = 0;
            dirty = true;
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
        if (lastTotalRows > rows && Ui.in(x, y, panelX + panelW - 11, gridY, 11, rows * CELL)) {
            box.setFocused(false);
            barDragging = true;
            return true;
        }
        boolean inBox = Ui.in(x, y, panelX + 6, searchY, searchW, 18);
        box.setFocused(inBox);
        if (inBox) {
            if (event.button() == 1) {
                box.setValue("");
            } else {
                box.mouseClicked(event, false);
            }
            return true;
        }
        if (BeiConfig.tagTray() && y >= trayY && y < trayY + 18 && x >= trayX
                && x < trayX + Math.min(Category.values().length + 1, Math.max(cols, 1)) * CELL) {
            int index = (int) ((x - trayX) / CELL);
            fluidMode = false;
            category = index == 0 ? null : Category.values()[index - 1];
            scroll = 0;
            dirty = true;
            return true;
        }
        if (Bookmarks.has() && Ui.in(x, y, gridX, bookY, cols * CELL, CELL)) {
            List<ItemEntry> marks = Bookmarks.entries();
            int index = (int) ((x - gridX) / CELL);
            if (index >= 0 && index < marks.size()) {
                itemClicked(marks.get(index).stack, event);
            }
            return true;
        }
        if (Ui.in(x, y, gridX, gridY, cols * CELL, rows * CELL)) {
            List<Cell> list = results;
            int index = (scroll + (int) ((y - gridY) / CELL)) * cols + (int) ((x - gridX) / CELL);
            if (index >= 0 && index < list.size()) {
                Cell cell = list.get(index);
                if (cell.isGroup()) {
                    if (event.button() == 1) {
                        Groups.toggleExpanded(cell.group());
                        dirty = true;
                    }
                } else if (!beginGhost(screen, cell.item().stack, event)) {
                    itemClicked(cell.item().stack, event);
                }
            }
        }
        return true;
    }

    /** For the screen tour: the stack in a grid cell (flattened index), or empty. */
    static ItemStack debugCell(int index) {
        List<Cell> list = results;
        return index >= 0 && index < list.size() && !list.get(index).isGroup() ? list.get(index).item().stack : ItemStack.EMPTY;
    }

    /** A click on an item: cheat mode gives it, otherwise recipes (left) or uses (right). */
    private static void itemClicked(ItemStack stack, MouseButtonEvent event) {
        if (EditMode.on()) {
            if (event.button() == 0) {
                EditMode.flip(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            }
            return;
        }
        if (com.itmecasey.bei.api.FluidStacks.fluidOf(stack) != null && stack.getItem() == net.minecraft.world.item.Items.BUCKET) {
            // A fluid without a bucket: there is no item to give and no recipe for the empty bucket to show.
            return;
        }
        if (Cheats.enabled() && event.button() == 0) {
            Cheats.give(stack, Minecraft.getInstance().hasShiftDown());
        } else if (event.button() == 0 || event.button() == 1) {
            RecipePopup.open(stack, event.button() == 1);
        }
    }

    public static boolean mouseScrolled(double mouseX, double mouseY, double deltaY) {
        if (!inPanel(mouseX, mouseY)) {
            return false;
        }
        scroll -= (int) Math.signum(deltaY) * (Minecraft.getInstance().hasShiftDown() ? rows : 2);
        return true;
    }

    public static boolean keyPressed(AbstractContainerScreen<?> screen, KeyEvent event) {
        if (shown && box.isFocused()) {
            if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
                box.setFocused(false);
                return true;
            }
            box.keyPressed(event);
            return true;
        }
        if (shown && event.key() == GLFW.GLFW_KEY_SLASH) {
            box.setFocused(true);
            return true;
        }
        Minecraft game = Minecraft.getInstance();
        ItemStack stack = hovered(screen, game.mouseHandler.getScaledXPos(game.getWindow()),
                game.mouseHandler.getScaledYPos(game.getWindow()));
        if (stack == null) {
            return false;
        }
        if (event.key() == GLFW.GLFW_KEY_A) {
            Bookmarks.toggle(Bookmarks.keyOf(stack));
            return true;
        }
        if (ClientInit.SHOW_RECIPES.matches(event)) {
            RecipePopup.open(stack, false);
            return true;
        }
        if (ClientInit.SHOW_USES.matches(event)) {
            RecipePopup.open(stack, true);
            return true;
        }
        if (ClientInit.SET_PROJECT.matches(event)) {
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
