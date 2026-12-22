package com.itmecasey.bei.client;

import com.itmecasey.bei.BeiConfig;
import com.itmecasey.bei.index.BeiRecipe;
import com.itmecasey.bei.plugin.TransferDispatch;
import com.itmecasey.bei.plugin.TransferHost;
import com.itmecasey.bei.index.RecipeIndex;
import com.itmecasey.bei.project.InventoryScanner;
import com.itmecasey.bei.project.Project;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import com.mojang.blaze3d.platform.InputConstants;

/**
 * A slim popup over the inventory screen listing the recipes that make an item (or use it), like
 * JEI's. Recipes are grouped by the station they are made in, one button per station, the ones
 * you can make right now first. Drag the title bar to move it, click an item inside to follow it.
 */
public final class RecipePopup {
    private static final int SLOT = 18;
    private static final int CARD_GAP = 4;
    private static final int STATION = 20;

    /** What the popup shows: the recipes of an item, every recipe of one category, or a single bookmarked recipe. */
    private record Entry(Item item, boolean uses, @Nullable String type, @Nullable ItemStack variant, @Nullable String pinnedRecipeId) {
        Entry(Item item, boolean uses) {
            this(item, uses, null, null, null);
        }

        Entry(Item item, boolean uses, @Nullable String type) {
            this(item, uses, type, null, null);
        }

        Entry(Item item, boolean uses, @Nullable String type, @Nullable ItemStack variant) {
            this(item, uses, type, variant, null);
        }
    }

    private record Hit(int x, int y, ItemStack stack, List<ItemStack> options) {
    }

    private record HeaderHit(int x, int y, int w, int h, String typeKey) {
    }

    private record Button(int x, int y, BeiRecipe recipe, boolean handler) {
        Button(int x, int y, BeiRecipe recipe) {
            this(x, y, recipe, false);
        }
    }

    /** A dimmed plus button of a transfer handler, with why it cannot be used. */
    private record Dimmed(int x, int y, Component reason) {
    }

    private record StationButton(int x, int y, Station station) {
    }

    /** The recipes made at one station. {@code craftable} means at least one can be made from what you hold. */
    private record Station(String key, ItemStack icon, String label, List<BeiRecipe> recipes, boolean craftable) {
    }

    private static final Deque<Entry> HISTORY = new ArrayDeque<>();
    private static final Deque<Entry> FORWARD = new ArrayDeque<>();
    private static final List<Hit> HITS = new ArrayList<>();
    private static final List<Button> PLUS = new ArrayList<>();
    private static final List<Dimmed> DIMMED = new ArrayList<>();
    private static final List<Button> PROJECT = new ArrayList<>();
    private static final List<Button> BOOKMARK_BTNS = new ArrayList<>();
    private static final List<HeaderHit> HEADERS = new ArrayList<>();
    private static final List<StationButton> STATIONS = new ArrayList<>();
    private static @Nullable String hoveredPlusRecipeId;
    private static long frozenSecond;
    private static boolean wasShiftFrozen;
    /** The area each custom card painted this frame, for the painter's tooltips. */
    private record CustomArea(int x, int y, BeiRecipe recipe) {
    }

    private static final List<CustomArea> CUSTOM = new ArrayList<>();
    private static int frameMouseX;
    private static int frameMouseY;
    private static final WindowPos POS = new WindowPos("recipe");
    private static @Nullable String selectedKey;
    private static int scroll;
    private static int page;
    private static int totalPages = 1;
    private static boolean barDragging;
    private static boolean alone;
    private static int contentTotal;
    private static int headerH;
    private static int bodyTop;
    private static int bodyBottom;
    private static int pw;
    private static int ph;
    private static boolean backShown;
    private static boolean forwardShown;

    private RecipePopup() {
    }

    /** Whether the mouse is over the open popup, so what lies behind it must not react (no hover, no tooltips). */
    public static boolean coversMouse() {
        if (HISTORY.isEmpty()) {
            return false;
        }
        Minecraft game = Minecraft.getInstance();
        double mx = game.mouseHandler.getScaledXPos(game.getWindow());
        double my = game.mouseHandler.getScaledYPos(game.getWindow());
        return Ui.in(mx, my, POS.x(), POS.y(), pw, ph);
    }

    public static boolean isOpen() {
        return !HISTORY.isEmpty();
    }

    /** Whether the open popup shows uses (true) or recipes (false); null when it is closed. For tests and the screen tour. */
    public static @Nullable Boolean showingUses() {
        Entry top = HISTORY.peek();
        return top == null ? null : top.uses();
    }

    /** Opens the popup on a browser entry: a variant or fluid shows only the recipes of that exact stack. */
    public static void open(ItemStack stack, boolean uses) {
        if (!RecipeIndex.isVariant(stack) && com.itmecasey.bei.api.FluidStacks.fluidOf(stack) == null) {
            open(stack.getItem(), uses);
            return;
        }
        SettingsPopup.close();
        ItemStack one = stack.copy();
        one.setCount(1);
        HISTORY.push(new Entry(stack.getItem(), uses, null, one));
        FORWARD.clear();
        selectedKey = null;
        scroll = 0;
        page = 0;
    }

    /** Like {@link #open(Item, boolean)} for a screen that wants only the recipe card: the item list and bookmarks stay away until it closes. */
    public static void openAlone(Item item, boolean uses) {
        open(item, uses);
        alone = true;
    }

    /** Whether the open popup was asked for without the item list. */
    public static boolean isAlone() {
        return alone && isOpen();
    }

    public static void open(Item item, boolean uses) {
        SettingsPopup.close();
        HISTORY.push(new Entry(item, uses));
        FORWARD.clear();
        selectedKey = null;
        scroll = 0;
        page = 0;
    }

    /** Opens the popup on every recipe of one category (a recipe click area on a machine screen). */
    public static void openType(String typeUid) {
        List<BeiRecipe> all = RecipeIndex.ofType(typeUid);
        Item item = all.isEmpty() || all.get(0).stations().isEmpty() ? net.minecraft.world.item.Items.BOOK : all.get(0).stations().get(0).getItem();
        SettingsPopup.close();
        HISTORY.push(new Entry(item, false, typeUid));
        FORWARD.clear();
        selectedKey = null;
        scroll = 0;
        page = 0;
    }

    /** Opens the popup directly to one specific recipe (e.g., from a recipe bookmark). */
    public static void openRecipe(BeiRecipe recipe) {
        if (recipe == null) {
            return;
        }
        Item icon = !recipe.outputs().isEmpty() ? recipe.outputs().get(0).getItem()
                : !recipe.stations().isEmpty() ? recipe.stations().get(0).getItem()
                : Items.BOOK;
        SettingsPopup.close();
        HISTORY.push(new Entry(icon, false, null, null, recipe.id()));
        FORWARD.clear();
        selectedKey = null;
        scroll = 0;
        page = 0;
    }

    public static void close() {
        alone = false;
        barDragging = false;
        HISTORY.clear();
        FORWARD.clear();
        selectedKey = null;
        scroll = 0;
        page = 0;
    }

    private static void back() {
        FORWARD.push(HISTORY.pop());
        selectedKey = null;
        scroll = 0;
        page = 0;
    }

    private static void forward() {
        if (!FORWARD.isEmpty()) {
            HISTORY.push(FORWARD.pop());
            selectedKey = null;
            scroll = 0;
            page = 0;
        }
    }

    /** Splits recipes into contiguous pages that fit inside {@code viewport} (gap only between cards); every page holds at least one recipe. */
    static List<List<BeiRecipe>> paginate(List<BeiRecipe> list, int viewport, int gap, java.util.function.ToIntFunction<BeiRecipe> heightFn) {
        List<List<BeiRecipe>> pages = new ArrayList<>();
        if (list.isEmpty()) {
            return pages;
        }
        List<BeiRecipe> current = new ArrayList<>();
        int used = 0;
        for (BeiRecipe recipe : list) {
            int h = Math.max(1, heightFn.applyAsInt(recipe));
            int needed = current.isEmpty() ? h : gap + h;
            if (!current.isEmpty() && used + needed > viewport) {
                pages.add(current);
                current = new ArrayList<>();
                used = 0;
                needed = h;
            }
            current.add(recipe);
            used += needed;
        }
        if (!current.isEmpty()) {
            pages.add(current);
        }
        return pages;
    }

    // ---- grouping by station ----------------------------------------------------------------------

    private static Entry cachedFor;
    private static List<Station> cached = List.of();
    private static long cachedAt;

    private static List<BeiRecipe> recipes(Entry entry) {
        if (entry.pinnedRecipeId() != null) {
            BeiRecipe pinned = RecipeIndex.byId(entry.pinnedRecipeId());
            if (pinned != null) {
                return List.of(pinned);
            }
        }
        if (entry.type() != null) {
            return RecipeIndex.ofType(entry.type());
        }
        List<BeiRecipe> found = entry.variant() != null
                ? (entry.uses() ? RecipeIndex.using(entry.variant()) : RecipeIndex.producing(entry.variant()))
                : (entry.uses() ? RecipeIndex.using(entry.item()) : RecipeIndex.producing(entry.item()));
        return oncePerId(found);
    }

    /**
     * A recipe the server synced and a plugin card that describes the same recipe share an id; the list shows it once, as the
     * plugin's card (a plugin registers a category for a reason).
     */
    private static List<BeiRecipe> oncePerId(List<BeiRecipe> recipes) {
        Map<String, BeiRecipe> byId = new LinkedHashMap<>();
        for (BeiRecipe recipe : recipes) {
            BeiRecipe have = byId.get(recipe.id());
            if (have == null || have.category() == null && recipe.category() != null) {
                byId.put(recipe.id(), recipe);
            }
        }
        return byId.size() == recipes.size() ? recipes : new ArrayList<>(byId.values());
    }

    /** The stations for this item, those with something you can make first; redone about once a second. */
    private static List<Station> stations(Entry entry) {
        long now = System.currentTimeMillis();
        if (entry.equals(cachedFor) && now - cachedAt < 1000) {
            return cached;
        }
        Minecraft game = Minecraft.getInstance();
        Map<Item, Integer> owned = game.player == null ? Map.of() : InventoryScanner.snapshot(game.player);
        Map<String, List<BeiRecipe>> buildable = new LinkedHashMap<>();
        Map<String, List<BeiRecipe>> rest = new LinkedHashMap<>();
        Map<String, ItemStack> icons = new HashMap<>();
        Map<String, String> labels = new HashMap<>();
        for (BeiRecipe recipe : recipes(entry)) {
            String key = stationKey(recipe);
            if (!icons.containsKey(key)) {
                ItemStack icon = recipe.stations().isEmpty() ? new ItemStack(Items.BOOK) : recipe.stations().get(0);
                icons.put(key, icon);
                labels.put(key, tabLabel(recipe, icon));
            }
            (canBuild(recipe, owned) ? buildable : rest).computeIfAbsent(key, k -> new ArrayList<>()).add(recipe);
        }
        List<Station> out = new ArrayList<>();
        for (String key : icons.keySet()) {
            List<BeiRecipe> mine = new ArrayList<>(buildable.getOrDefault(key, List.of()));
            boolean craftable = !mine.isEmpty();
            mine.addAll(rest.getOrDefault(key, List.of()));
            out.add(new Station(key, icons.get(key), labels.get(key), mine, craftable));
        }
        out.sort(Comparator.comparing((Station s) -> !s.craftable()).thenComparing((Station s) -> -s.recipes().size())
                .thenComparing(Station::label));
        cachedFor = entry;
        cached = out;
        cachedAt = now;
        return out;
    }

    private static String stationKey(BeiRecipe recipe) {
        if (recipe.category() != null) {
            return "cat:" + recipe.category().id();
        }
        return recipe.stations().isEmpty() ? "type:" + recipe.type()
                : BuiltInRegistries.ITEM.getKey(recipe.stations().get(0).getItem()).toString();
    }

    /** The station tab's name: the category's title, or when a category gives none, its station's name, then its id. */
    private static String tabLabel(BeiRecipe recipe, ItemStack icon) {
        if (recipe.category() != null) {
            String title = recipe.category().title().getString();
            if (!title.isBlank()) {
                return title;
            }
            if (!recipe.category().station().isEmpty()) {
                return recipe.category().station().getHoverName().getString();
            }
            return recipe.category().id().getPath();
        }
        return recipe.stations().isEmpty() ? labelOf(recipe) : icon.getHoverName().getString();
    }

    private static String labelOf(BeiRecipe recipe) {
        if (recipe.category() != null) {
            return recipe.category().title().getString();
        }
        String key = "bei.recipe_type." + recipe.type().toLowerCase(Locale.ROOT);
        return net.minecraft.locale.Language.getInstance().has(key) ? I18n.get(key) : recipe.type();
    }

    private static @Nullable Station selected(List<Station> stations) {
        for (Station station : stations) {
            if (station.key().equals(selectedKey)) {
                return station;
            }
        }
        return stations.isEmpty() ? null : stations.get(0);
    }

    /** Whether the owned items cover every ingredient slot, each item counted once. */
    private static boolean canBuild(BeiRecipe recipe, Map<Item, Integer> owned) {
        Map<Item, Integer> left = new HashMap<>(owned);
        boolean any = false;
        for (List<ItemStack> options : recipe.inputs()) {
            if (options.isEmpty()) {
                continue;
            }
            any = true;
            boolean found = false;
            for (ItemStack option : options) {
                if (left.getOrDefault(option.getItem(), 0) > 0) {
                    left.merge(option.getItem(), -1, Integer::sum);
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return any;
    }

    // ---- card geometry ----------------------------------------------------------------------------

    private static int gridWidth(BeiRecipe recipe) {
        int count = Math.max(1, recipe.inputs().size());
        if (recipe.isCrafting()) {
            return 3;
        }
        if (BeiConfig.customGrid()) {
            int columns = BeiConfig.ingredientColumns();
            int rows = BeiConfig.ingredientRows();
            if (columns * rows < count) {
                columns = (count + rows - 1) / rows;
            }
            return Math.max(1, Math.min(columns, count));
        }
        int w = recipe.width() > 0 ? recipe.width() : count;
        return Math.max(1, w);
    }

    private static int gridRows(BeiRecipe recipe) {
        if (recipe.isCrafting()) {
            return 3;
        }
        return Math.max(1, (recipe.inputs().size() + gridWidth(recipe) - 1) / gridWidth(recipe));
    }

    private static int cardHeight(BeiRecipe recipe) {
        if (recipe.category() != null) {
            return 15 + recipe.category().height() + 4;
        }
        return 15 + gridRows(recipe) * SLOT + 4;
    }

    /** Width of the grid, arrow and outputs together, as drawn. */
    private static int contentWidth(BeiRecipe recipe) {
        return gridWidth(recipe) * SLOT + 20 + Math.min(recipe.outputs().size(), 4) * SLOT;
    }

    private static int cardWidth(BeiRecipe recipe) {
        if (recipe.category() != null) {
            return recipe.category().width() + 2 * 12;
        }
        return contentWidth(recipe) + 2 * 24;
    }

    // ---- drawing --------------------------------------------------------------------------------

    public static void render(GuiGraphicsExtractor g, int screenW, int screenH, int mx, int my) {
        Entry entry = HISTORY.peek();
        if (entry == null) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        List<Station> stations = stations(entry);
        Station chosen = selected(stations);
        List<BeiRecipe> list = chosen == null ? List.of() : chosen.recipes();
        int widest = 200;
        for (BeiRecipe recipe : recipes(entry)) {
            widest = Math.max(widest, cardWidth(recipe) + 12);
        }
        int total = 0;
        for (BeiRecipe recipe : list) {
            total += cardHeight(recipe) + CARD_GAP;
        }
        pw = Math.min(screenW - 16, widest);
        backShown = HISTORY.size() > 1;
        forwardShown = !FORWARD.isEmpty();
        int perRow = Math.max(1, (pw - 12 - (backShown ? 20 : 0) - (forwardShown ? 20 : 0)) / (STATION + 2));
        int stationRows = stations.isEmpty() ? 0 : (stations.size() + perRow - 1) / perRow;
        boolean usePages = BeiConfig.usePages();
        int pageBarH = usePages ? 18 : 0;
        headerH = 26 + stationRows * (STATION + 2) + 4;
        ph = Math.min(Math.min(screenH - 16, 300), Math.max(70 + pageBarH, headerH + total + 8 + pageBarH));
        POS.update(mx, my, screenW, screenH, pw, ph);
        int px = POS.x();
        int py = POS.y();

        g.nextStratum();
        Ui.panel(g, px, py, pw, ph);
        if (BeiConfig.viewerOpacity() < 0.25) {
            g.outline(px, py, pw, ph, Ui.border());
        }
        String tip = null;
        List<Component> tipLines = null;

        ItemStack icon = entry.variant() != null ? entry.variant() : entry.item().getDefaultInstance();
        Ui.stack(g, icon, px + 5, py + 4);
        String name = entry.type() != null ? I18n.get("bei.popup.type", icon.getHoverName().getString())
                : (entry.uses() ? I18n.get("bei.popup.uses") + ": " : "") + icon.getHoverName().getString();
        int nameMax = pw - 24 - 26;
        while (font.width(name) > nameMax && name.length() > 3) {
            name = name.substring(0, name.length() - 2);
        }
        g.text(font, name, px + 25, py + 8, Ui.text(), Ui.shadow());
        boolean overClose = Ui.in(mx, my, px + pw - 18, py + 5, 12, 12);
        Ui.round(g, px + pw - 18, py + 5, 12, 12, overClose ? Ui.bad() : Ui.card());
        g.text(font, "×", px + pw - 15, py + 7, Ui.text(), false);
        if (overClose) {
            tip = "bei.tip.close";
        }

        // Back button and one button per station.
        STATIONS.clear();
        int rowY = py + 26;
        int firstX = px + 6;
        if (backShown) {
            boolean over = Ui.in(mx, my, firstX, rowY, 16, STATION);
            Ui.button(g, font, firstX, rowY, 16, STATION, "‹", over, false);
            if (over) {
                tip = "bei.tip.back";
            }
            firstX += 20;
        }
        if (forwardShown) {
            boolean over = Ui.in(mx, my, firstX, rowY, 16, STATION);
            Ui.button(g, font, firstX, rowY, 16, STATION, "›", over, false);
            if (over) {
                tip = "bei.tip.forward";
            }
            firstX += 20;
        }
        for (int i = 0; i < stations.size(); i++) {
            Station station = stations.get(i);
            int x = firstX + (i % perRow) * (STATION + 2);
            int y = rowY + (i / perRow) * (STATION + 2);
            boolean active = station == chosen;
            boolean over = Ui.in(mx, my, x, y, STATION, STATION);
            Ui.round(g, x, y, STATION, STATION, active ? Ui.accentSoft() : over ? Ui.cardHover() : Ui.card());
            if (active) {
                g.outline(x, y, STATION, STATION, Ui.accent());
            }
            g.item(station.icon(), x + 2, y + 2);
            if (station.craftable()) {
                Ui.round(g, x + STATION - 5, y + 1, 4, 4, Ui.good());
            }
            STATIONS.add(new StationButton(x, y, station));
            if (over) {
                tipLines = new ArrayList<>();
                tipLines.add(Component.literal(station.label()));
                tipLines.add(Component.translatable("bei.station.count", station.recipes().size()));
            }
        }

        bodyTop = py + headerH;
        bodyBottom = py + ph - (usePages ? 22 : 6);
        HITS.clear();
        PLUS.clear();
        DIMMED.clear();
        PROJECT.clear();
        BOOKMARK_BTNS.clear();
        HEADERS.clear();
        CUSTOM.clear();
        frameMouseX = mx;
        frameMouseY = my;
        long rawSecond = System.currentTimeMillis() / 1000;
        boolean freeze = Minecraft.getInstance().hasShiftDown() && Ui.in(mx, my, px, bodyTop, pw, bodyBottom - bodyTop);
        if (freeze) {
            if (!wasShiftFrozen) {
                frozenSecond = rawSecond;
                wasShiftFrozen = true;
            }
        } else {
            wasShiftFrozen = false;
        }
        long displaySecond = freeze ? frozenSecond : rawSecond;
        if (list.isEmpty()) {
            totalPages = 1;
            page = 0;
            String none = I18n.get(RecipeIndex.count() == 0 ? (ServerCheck.hasBei() ? "bei.recipes.loading" : "bei.recipes.no_server") : "bei.recipes.none");
            g.text(font, none, px + 8, bodyTop + 4, Ui.dim(), false);
        } else if (usePages) {
            contentTotal = total;
            int viewport = Math.max(1, bodyBottom - bodyTop);
            List<List<BeiRecipe>> pages = paginate(list, viewport, CARD_GAP, RecipePopup::cardHeight);
            totalPages = Math.max(1, pages.size());
            page = Math.max(0, Math.min(page, totalPages - 1));
            g.enableScissor(px, bodyTop, px + pw, bodyBottom);
            int y = bodyTop;
            for (BeiRecipe recipe : pages.get(page)) {
                int h = cardHeight(recipe);
                drawCard(g, font, recipe, px + 6, y, pw - 12, h, displaySecond);
                y += h + CARD_GAP;
            }
            g.disableScissor();
            pumpCapture(mx, my);
        } else {
            contentTotal = total;
            int viewport = bodyBottom - bodyTop;
            if (barDragging) {
                if (Ui.leftDown() && total > viewport) {
                    int thumb = Math.max(10, viewport * viewport / total);
                    scroll = (int) ((my - bodyTop - thumb / 2.0) / (viewport - thumb) * (total - viewport));
                } else {
                    barDragging = false;
                }
            }
            scroll = Math.max(0, Math.min(scroll, Math.max(0, total - viewport)));
            g.enableScissor(px, bodyTop, px + pw, bodyBottom);
            int y = bodyTop - scroll;
            for (BeiRecipe recipe : list) {
                int h = cardHeight(recipe);
                if (y + h >= bodyTop && y <= bodyBottom) {
                    drawCard(g, font, recipe, px + 6, y, pw - 12 - (total > viewport ? 8 : 0), h, displaySecond);
                }
                y += h + CARD_GAP;
            }
            g.disableScissor();
            pumpCapture(mx, my);
            if (total > viewport) {
                int thumb = Math.max(10, viewport * viewport / total);
                int thumbY = bodyTop + (viewport - thumb) * scroll / (total - viewport);
                Ui.round(g, px + pw - 6, bodyTop, 4, viewport, Ui.field());
                boolean overBar = Ui.in(mx, my, px + pw - 10, bodyTop, 10, viewport);
                Ui.round(g, px + pw - 6, thumbY, 4, thumb, barDragging || overBar ? Ui.accent() : Ui.dim());
            }
        }
        if (usePages) {
            int barY = py + ph - 18;
            int prevX = px + 6;
            int nextX = px + pw - 22;
            double ctrlAlpha = Math.max(0.55, BeiConfig.viewerOpacity());
            boolean overPrev = Ui.in(mx, my, prevX, barY, 16, 14);
            boolean overNext = Ui.in(mx, my, nextX, barY, 16, 14);
            Ui.round(g, prevX, barY, 16, 14, overPrev ? Ui.cardHover(ctrlAlpha) : Ui.card(ctrlAlpha));
            g.text(font, "‹", prevX + (16 - font.width("‹")) / 2, barY + 3, Ui.text(), false);
            Ui.round(g, nextX, barY, 16, 14, overNext ? Ui.cardHover(ctrlAlpha) : Ui.card(ctrlAlpha));
            g.text(font, "›", nextX + (16 - font.width("›")) / 2, barY + 3, Ui.text(), false);
            String label = (page + 1) + " / " + totalPages;
            g.text(font, label, px + (pw - font.width(label)) / 2, barY + 3, Ui.dim(), Ui.shadow());
            if (overPrev) {
                tip = "bei.tip.prev_page";
            } else if (overNext) {
                tip = "bei.tip.next_page";
            }
        }
        hoveredPlusRecipeId = null;
        if (Ui.in(mx, my, px, bodyTop, pw, bodyBottom - bodyTop)) {
            for (CustomArea area : CUSTOM) {
                var painter = area.recipe().category().painter();
                if (painter != null && tipLines == null) {
                    try {
                        tipLines = painter.tooltip(area.recipe().custom(), mx - area.x(), my - area.y());
                    } catch (RuntimeException e) {
                        // A broken painter only loses its tooltip.
                    }
                }
            }
            for (Button plus : PLUS) {
                if (Ui.in(mx, my, plus.x(), plus.y(), 12, 12)) {
                    hoveredPlusRecipeId = plus.recipe().id();
                    if (!plus.handler()) {
                        tip = "bei.tip.autofill";
                    } else if (tipLines == null) {
                        tipLines = List.of(Component.translatable("bei.tip.transfer"));
                    }
                }
            }
            for (Dimmed dimmed : DIMMED) {
                if (Ui.in(mx, my, dimmed.x(), dimmed.y(), 12, 12)) {
                    if (tipLines == null) {
                        tipLines = List.of(Component.translatable("bei.tip.transfer_unavailable"), dimmed.reason());
                    }
                }
            }
            for (Button bm : BOOKMARK_BTNS) {
                if (Ui.in(mx, my, bm.x(), bm.y(), 12, 12)) {
                    tip = Bookmarks.containsRecipe(bm.recipe().id()) ? "bei.tip.unbookmark_recipe" : "bei.tip.bookmark_recipe";
                }
            }
            for (Button project : PROJECT) {
                if (Ui.in(mx, my, project.x(), project.y(), 12, 12)) {
                    tip = isProjectRecipe(project.recipe()) ? "bei.tip.project_clear" : "bei.tip.project_recipe";
                }
            }
            for (Hit hit : HITS) {
                if (Ui.in(mx, my, hit.x(), hit.y(), 16, 16)) {
                    List<Component> extra = new ArrayList<>(slotLines(mx, my, hit.stack()));
                    if (hit.options().size() > 1) {
                        String commonTag = commonTag(hit.options());
                        if (commonTag != null) {
                            extra.add(Component.translatable("bei.tip.accepts_tag", "#" + commonTag));
                        }
                    }
                    if (extra.isEmpty()) {
                        Ui.tip(g, font, hit.stack(), mx, my);
                    } else {
                        List<Component> lines = new ArrayList<>();
                        lines.add(hit.stack().getHoverName());
                        lines.addAll(extra);
                        Ui.tip(g, font, lines, mx, my);
                    }
                    return;
                }
            }
        }
        if (tipLines != null) {
            Ui.tip(g, font, tipLines, mx, my);
        } else if (tip != null) {
            Ui.tip(g, font, Component.translatable(tip), mx, my);
        }
    }

    private static boolean isProjectRecipe(BeiRecipe recipe) {
        return !recipe.outputs().isEmpty() && Project.item() == recipe.outputs().get(0).getItem()
                && recipe.id().equals(Project.recipeId());
    }

    private static void drawCard(GuiGraphicsExtractor g, Font font, BeiRecipe recipe, int x, int y, int w, int h, long second) {
        if (BeiConfig.cardBackground()) {
            Ui.round(g, x, y, w, h, Ui.card());
        }
        String hdr = labelOf(recipe);
        boolean overHdr = Ui.in(frameMouseX, frameMouseY, x + 5, y + 4, font.width(hdr), 9);
        g.text(font, hdr, x + 5, y + 4, overHdr ? Ui.accent() : Ui.dim(), false);
        String catType = recipe.category() != null ? recipe.category().id().toString()
                : recipe.recipeType() != null ? recipe.recipeType() : recipe.type();
        HEADERS.add(new HeaderHit(x + 5, y + 4, font.width(hdr), 9, catType));
        if (recipe.category() != null) {
            drawCustom(g, font, recipe, x, y, w, second);
            cardButtons(g, font, recipe, x, y, w, h);
            return;
        }
        java.util.Set<Integer> missing = recipe.id().equals(hoveredPlusRecipeId) ? AutoFill.missingSlots(recipe) : java.util.Set.of();
        int gw = gridWidth(recipe);
        int rows = gridRows(recipe);
        int gy = y + 15;
        // The grid, arrow and outputs are centered in the card as one piece.
        int startX = x + (w - contentWidth(recipe)) / 2;
        for (int cell = 0; cell < gw * rows; cell++) {
            slotBox(g, startX + (cell % gw) * SLOT, gy + (cell / gw) * SLOT);
        }
        for (int slot = 0; slot < recipe.inputs().size(); slot++) {
            List<ItemStack> options = recipe.inputs().get(slot);
            int cell = recipe.isCrafting() && recipe.width() > 0 ? (slot / recipe.width()) * 3 + slot % recipe.width() : slot;
            if (!options.isEmpty() && cell < gw * rows) {
                int sx = startX + (cell % gw) * SLOT;
                int sy = gy + (cell / gw) * SLOT;
                if (missing.contains(slot)) {
                    g.fill(sx, sy, sx + 16, sy + 16, 0x70FF3030);
                }
                item(g, font, options.get((int) (second % options.size())), sx, sy, options);
            }
        }
        int outY = gy + (rows - 1) * SLOT / 2;
        int arrowX = startX + gw * SLOT + 6;
        g.text(font, "→", arrowX, outY + 5, Ui.accent(), false);
        int outX = arrowX + 14;
        int shown = 0;
        for (ItemStack output : recipe.outputs()) {
            if (shown++ == 4) {
                break;
            }
            slotBox(g, outX, outY);
            item(g, font, output, outX, outY, List.of());
            outX += SLOT;
        }
        cardButtons(g, font, recipe, x, y, w, h);
    }

    /** A card whose layout and extras come from a plugin's category. */
    private static void drawCustom(GuiGraphicsExtractor g, Font font, BeiRecipe recipe, int x, int y, int w, long second) {
        var category = recipe.category();
        int ox = x + (w - category.width()) / 2;
        int oy = y + 15;
        java.util.Set<Integer> missing = recipe.id().equals(hoveredPlusRecipeId) ? AutoFill.missingSlots(recipe) : java.util.Set.of();
        var painter = category.painter();
        if (painter != null) {
            g.pose().pushMatrix();
            g.pose().translate(ox, oy);
            try {
                painter.paint(g, recipe.custom(), frameMouseX - ox, frameMouseY - oy);
            } catch (RuntimeException e) {
                // A broken painter only loses its extras.
            }
            g.pose().popMatrix();
        }
        CUSTOM.add(new CustomArea(ox, oy, recipe));
        int inputIndex = 0;
        int outputIndex = 0;
        for (var slot : category.slots()) {
            int sx = ox + slot.x();
            int sy = oy + slot.y();
            slotBox(g, sx, sy);
            if (slot.output()) {
                if (outputIndex < recipe.outputs().size()) {
                    item(g, font, recipe.outputs().get(outputIndex), sx, sy, List.of());
                }
                outputIndex++;
            } else {
                if (inputIndex < recipe.inputs().size() && !recipe.inputs().get(inputIndex).isEmpty()) {
                    List<ItemStack> options = recipe.inputs().get(inputIndex);
                    if (missing.contains(inputIndex)) {
                        g.fill(sx, sy, sx + 16, sy + 16, 0x70FF3030);
                    }
                    item(g, font, options.get((int) (second % options.size())), sx, sy, options);
                }
                inputIndex++;
            }
        }
        if (painter != null) {
            g.pose().pushMatrix();
            g.pose().translate(ox, oy);
            try {
                painter.paintOverlay(g, recipe.custom(), frameMouseX - ox, frameMouseY - oy);
            } catch (RuntimeException e) {
                // A broken painter only loses its overlay.
            }
            g.pose().popMatrix();
        }
    }

    /** P (Master Project) over + (auto-fill), bottom right of a card. */
    private static void cardButtons(GuiGraphicsExtractor g, Font font, BeiRecipe recipe, int x, int y, int w, int h) {
        if (com.itmecasey.bei.compat.ModJsCompat.isInfo(recipe)) {
            return;
        }
        int bx = x + w - 15;
        int plusY = y + h - 15;
        int projectY = plusY - 14;
        var cardCategory = recipe.category();
        if (cardCategory != null && cardCategory.painter() != null) {
            int[] wanted = cardCategory.painter().transferButton(recipe.custom());
            if (wanted != null) {
                bx = x + (w - cardCategory.width()) / 2 + wanted[0];
                plusY = y + 15 + wanted[1];
                projectY = plusY - 14;
            }
        }
        boolean active = isProjectRecipe(recipe);
        Ui.round(g, bx, projectY, 12, 12, active ? Ui.accent() : Ui.cardHover());
        g.text(font, "P", bx + 3, projectY + 2, active ? Ui.onAccent() : Ui.text(), false);
        PROJECT.add(new Button(bx, projectY, recipe));
        var menu = AutoFill.menu();
        boolean builtIn = AutoFill.canFill(recipe);
        TransferHost.View view = menu == null
                ? new TransferHost.View(builtIn ? TransferDispatch.Mode.BUILT_IN : TransferDispatch.Mode.HIDDEN, null)
                : TransferHost.view(menu, recipe, builtIn, Minecraft.getInstance().hasShiftDown(), Minecraft.getInstance().hasControlDown());
        boolean hasPlus = view.mode() != TransferDispatch.Mode.HIDDEN;
        int bmX = hasPlus ? bx - 14 : bx;
        boolean bookmarked = Bookmarks.containsRecipe(recipe.id());
        boolean overBm = Ui.in(frameMouseX, frameMouseY, bmX, plusY, 12, 12);
        Ui.round(g, bmX, plusY, 12, 12, bookmarked ? Ui.accent() : Ui.cardHover());
        Ui.bookmarkGlyph(g, bmX + 3, plusY + 2, bookmarked, bookmarked ? Ui.onAccent() : overBm ? Ui.accent() : Ui.text());
        BOOKMARK_BTNS.add(new Button(bmX, plusY, recipe));
        switch (view.mode()) {
            case HANDLER, BUILT_IN -> {
                PLUS.add(new Button(bx, plusY, recipe, view.mode() == TransferDispatch.Mode.HANDLER));
                Ui.round(g, bx, plusY, 12, 12, Ui.accent());
                g.text(font, "+", bx + 3, plusY + 2, Ui.onAccent(), false);
            }
            case DISABLED -> {
                DIMMED.add(new Dimmed(bx, plusY, view.reason() != null ? view.reason() : Component.translatable("bei.tip.transfer_unavailable")));
                Ui.round(g, bx, plusY, 12, 12, Ui.cardHover());
                g.text(font, "+", bx + 3, plusY + 2, Ui.dim(), false);
            }
            default -> {
            }
        }
    }

    private static void slotBox(GuiGraphicsExtractor g, int x, int y) {
        if (BeiConfig.slotBackground()) {
            Ui.round(g, x - 1, y - 1, 18, 18, Ui.field());
        }
        g.outline(x - 1, y - 1, 18, 18, Ui.border());
    }

    private static void item(GuiGraphicsExtractor g, Font font, ItemStack stack, int x, int y, List<ItemStack> options) {
        Ui.stack(g, stack, x, y);
        g.itemDecorations(font, stack, x, y);
        HITS.add(new Hit(x, y, stack, options));
    }

    private static @Nullable String commonTag(List<ItemStack> options) {
        if (options.size() < 2) {
            return null;
        }
        java.util.Set<String> common = null;
        for (ItemStack opt : options) {
            java.util.Set<String> tags = new java.util.HashSet<>();
            opt.tags().forEach(t -> tags.add(t.location().toString()));
            if (common == null) {
                common = tags;
            } else {
                common.retainAll(tags);
            }
            if (common.isEmpty()) {
                return null;
            }
        }
        return common == null || common.isEmpty() ? null : common.iterator().next();
    }

    // ---- input ----------------------------------------------------------------------------------

    // ---- input forwarded to a plugin's card (buttons, scroll boxes, widgets) ---------------------------

    private static @Nullable CustomArea capture;
    private static int captureButton;
    private static double captureX;
    private static double captureY;

    private static @Nullable CustomArea customAreaAt(double mx, double my) {
        for (int i = CUSTOM.size() - 1; i >= 0; i--) {
            CustomArea area = CUSTOM.get(i);
            var category = area.recipe().category();
            if (Ui.in(mx, my, area.x(), area.y(), category.width(), category.height())) {
                return area;
            }
        }
        return null;
    }

    /** Hands a click inside a custom card to its painter; true when the painter used it. */
    private static boolean forwardClick(double mx, double my, int button) {
        CustomArea area = customAreaAt(mx, my);
        if (area == null || area.recipe().category().painter() == null) {
            return false;
        }
        try {
            if (area.recipe().category().painter().mouseClicked(area.recipe().custom(), (int) (mx - area.x()), (int) (my - area.y()), button)) {
                capture = area;
                captureButton = button;
                captureX = mx;
                captureY = my;
                return true;
            }
        } catch (RuntimeException e) {
            // A broken painter only loses its input.
        }
        return false;
    }

    /** While a plugin's part holds the mouse, passes drags to it and the release when the button comes up. */
    private static void pumpCapture(int mx, int my) {
        CustomArea held = capture;
        if (held == null) {
            return;
        }
        var painter = held.recipe().category().painter();
        if (painter == null) {
            capture = null;
            return;
        }
        try {
            if (Ui.leftDown()) {
                double dx = mx - captureX;
                double dy = my - captureY;
                if (dx != 0 || dy != 0) {
                    painter.mouseDragged(held.recipe().custom(), mx - held.x(), my - held.y(), captureButton, dx, dy);
                }
                captureX = mx;
                captureY = my;
            } else {
                painter.mouseReleased(held.recipe().custom(), mx - held.x(), my - held.y(), captureButton);
                capture = null;
            }
        } catch (RuntimeException e) {
            capture = null;
        }
    }

    /** Extra tooltip lines a plugin's card adds for an item in one of its slots. */
    private static List<Component> slotLines(double mx, double my, ItemStack stack) {
        CustomArea area = customAreaAt(mx, my);
        if (area == null || area.recipe().category().painter() == null) {
            return List.of();
        }
        try {
            List<Component> extra = area.recipe().category().painter().slotTooltip(area.recipe().custom(), stack);
            return extra == null ? List.of() : extra;
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    private static @Nullable ItemStack hovered(double mx, double my) {
        if (!Ui.in(mx, my, POS.x(), bodyTop, pw, bodyBottom - bodyTop)) {
            return null;
        }
        for (Hit hit : HITS) {
            if (Ui.in(mx, my, hit.x(), hit.y(), 16, 16)) {
                return hit.stack();
            }
        }
        return null;
    }

    /** Handles a click inside the popup; false means the click was outside it and the caller decides what it does. */
    public static boolean mouseClicked(MouseButtonEvent event) {
        double mx = event.x();
        double my = event.y();
        if (HISTORY.isEmpty()) {
            return false;
        }
        int px = POS.x();
        int py = POS.y();
        if (Ui.in(mx, my, px + pw - 18, py + 5, 12, 12)) {
            close();
            return true;
        }
        if (!Ui.in(mx, my, px, py, pw, ph)) {
            // A click outside never closes the popup (Escape or the close button does); the caller routes it on.
            return false;
        }
        if (backShown && Ui.in(mx, my, px + 6, py + 26, 16, STATION)) {
            back();
            return true;
        }
        if (forwardShown && Ui.in(mx, my, px + 6 + (backShown ? 20 : 0), py + 26, 16, STATION)) {
            forward();
            return true;
        }
        for (StationButton button : STATIONS) {
            if (Ui.in(mx, my, button.x(), button.y(), STATION, STATION)) {
                if (MouseButtons.isRight(event.button())) {
                    String k = button.station().key();
                    String typeUid = k.startsWith("cat:") ? k.substring(4) : k.startsWith("type:") ? k.substring(5) : null;
                    if (typeUid == null && !button.station().recipes().isEmpty()) {
                        BeiRecipe first = button.station().recipes().get(0);
                        typeUid = first.recipeType() != null ? first.recipeType() : first.type();
                    }
                    if (typeUid != null) {
                        openType(typeUid);
                        return true;
                    }
                }
                selectedKey = button.station().key();
                scroll = 0;
                page = 0;
                return true;
            }
        }
        if (Ui.in(mx, my, px, py, pw - 24, 22)) {
            POS.startDrag(mx, my);
            return true;
        }
        if (BeiConfig.usePages()) {
            int barY = py + ph - 18;
            if (yIn(my, barY, 14)) {
                if (Ui.in(mx, my, px + 6, barY, 16, 14)) {
                    page = (page - 1 + totalPages) % totalPages;
                    return true;
                }
                if (Ui.in(mx, my, px + pw - 22, barY, 16, 14)) {
                    page = (page + 1) % totalPages;
                    return true;
                }
            }
        } else if (contentTotal > bodyBottom - bodyTop && Ui.in(mx, my, px + pw - 10, bodyTop, 10, bodyBottom - bodyTop)) {
            barDragging = true;
            return true;
        }
        if (Ui.in(mx, my, px, bodyTop, pw, bodyBottom - bodyTop)) {
            for (Button plus : PLUS) {
                if (Ui.in(mx, my, plus.x(), plus.y(), 12, 12)) {
                    if (clickPlus(plus, Minecraft.getInstance().hasShiftDown(), Minecraft.getInstance().hasControlDown())) {
                        close();
                    }
                    return true;
                }
            }
            for (Button bm : BOOKMARK_BTNS) {
                if (Ui.in(mx, my, bm.x(), bm.y(), 12, 12)) {
                    Bookmarks.toggleRecipe(bm.recipe());
                    return true;
                }
            }
            for (Button project : PROJECT) {
                if (Ui.in(mx, my, project.x(), project.y(), 12, 12)) {
                    toggleRecipeProject(project.recipe());
                    return true;
                }
            }
            for (HeaderHit hdr : HEADERS) {
                if (Ui.in(mx, my, hdr.x(), hdr.y(), hdr.w(), hdr.h())) {
                    openType(hdr.typeKey());
                    return true;
                }
            }
        }
        if (forwardClick(mx, my, MouseButtons.toApi(event.button()))) {
            return true;
        }
        ItemStack stack = hovered(mx, my);
        Boolean uses = MouseButtons.usesFor(event.button());
        if (stack != null && uses != null) {
            open(stack, uses);
        }
        return true;
    }

    private static boolean yIn(double my, int y, int h) {
        return my >= y && my < y + h;
    }

    /** Clicks a plus button: a plugin's transfer handler when it answers for the open menu, otherwise BEI's own fill. */
    private static boolean clickPlus(Button plus, boolean shift, boolean control) {
        var menu = AutoFill.menu();
        if (menu != null && plus.handler()) {
            return TransferHost.transfer(menu, plus.recipe(), shift, control);
        }
        return AutoFill.fill(plus.recipe(), shift);
    }

    /** The P button: make this recipe the Master Project (again to clear). */
    private static void toggleRecipeProject(BeiRecipe recipe) {
        if (recipe.outputs().isEmpty()) {
            return;
        }
        Item product = recipe.outputs().get(0).getItem();
        if (isProjectRecipe(recipe)) {
            Project.clear();
        } else {
            Project.setRecipe(product, recipe.id());
            Project.refresh();
        }
        Minecraft game = Minecraft.getInstance();
        if (game.player != null) {
            game.gui.hud.setOverlayMessage(Project.item() == null
                    ? Component.translatable("bei.project.cleared")
                    : Component.translatable("bei.project.set", product.getDefaultInstance().getHoverName()), false);
        }
    }

    public static boolean mouseScrolled(double deltaY) {
        if (!isOpen()) {
            return false;
        }
        CustomArea over = customAreaAt(frameMouseX, frameMouseY);
        if (over != null && over.recipe().category().painter() != null) {
            try {
                if (over.recipe().category().painter().mouseScrolled(over.recipe().custom(), frameMouseX - over.x(), frameMouseY - over.y(), deltaY)) {
                    return true;
                }
            } catch (RuntimeException e) {
                // A broken painter only loses its scrolling.
            }
        }
        if (BeiConfig.usePages()) {
            if (totalPages > 1) {
                page = Math.max(0, Math.min(page + (deltaY < 0 ? 1 : -1), totalPages - 1));
            }
        } else {
            scroll -= (int) Math.signum(deltaY) * 20;
        }
        return true;
    }

    public static boolean keyPressed(KeyEvent event, double mx, double my) {
        if (!isOpen()) {
            return false;
        }
        if (event.key() == InputConstants.KEY_ESCAPE) {
            close();
            return true;
        }
        if (ClientInit.matches(ClientInit.RECIPE_BACK, event)) {
            if (HISTORY.size() > 1) {
                back();
            }
            return true;
        }
        if (ClientInit.matches(ClientInit.RECIPE_FORWARD, event)) {
            forward();
            return true;
        }
        if (ClientInit.matches(ClientInit.PREV_PAGE, event)) {
            if (BeiConfig.usePages()) {
                if (totalPages > 1) {
                    page = Math.max(0, page - 1);
                }
            } else {
                scroll = Math.max(0, scroll - Math.max(20, bodyBottom - bodyTop));
            }
            return true;
        }
        if (ClientInit.matches(ClientInit.NEXT_PAGE, event)) {
            if (BeiConfig.usePages()) {
                if (totalPages > 1) {
                    page = Math.min(totalPages - 1, page + 1);
                }
            } else {
                scroll += Math.max(20, bodyBottom - bodyTop);
            }
            return true;
        }
        ItemStack stack = hovered(mx, my);
        if (stack != null) {
            if (ClientInit.matches(ClientInit.BOOKMARK, event)) {
                Bookmarks.toggle(Bookmarks.keyOf(stack));
            } else if (ClientInit.matches(ClientInit.SHOW_RECIPES, event)) {
                open(stack, false);
            } else if (ClientInit.matches(ClientInit.SHOW_USES, event)) {
                open(stack, true);
            } else if (ClientInit.matches(ClientInit.SET_PROJECT, event)) {
                toggleProject(stack.getItem());
            }
            return true;
        }
        return false;
    }

    static void toggleProject(Item item) {
        Project.toggle(item);
        Project.refresh();
        Minecraft game = Minecraft.getInstance();
        if (game.player != null) {
            game.gui.hud.setOverlayMessage(Project.item() == null
                    ? Component.translatable("bei.project.cleared")
                    : Component.translatable("bei.project.set", item.getDefaultInstance().getHoverName()), false);
        }
    }
}
