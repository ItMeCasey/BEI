package com.itmecasey.bei.client;

import com.itmecasey.bei.Bei;
import com.itmecasey.bei.BeiConfig;
import com.itmecasey.bei.index.ItemEntry;
import com.itmecasey.bei.index.ItemIndex;
import com.itmecasey.bei.index.Search;
import com.itmecasey.bei.project.Project;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * A development-only screen tour for the 26.x builds: joins the quick-play world, walks the item browser,
 * search, variants, recipe popup, planner, tooltips, cheat mode, themes and settings, saves a screenshot of
 * each into {@code run/screenshots} as {@code bei_scr_<name>.png}, logs {@code BEI-SCR} lines, then quits.
 * It does nothing unless the environment variable {@code BEI_SCREENS} is set.
 */
@EventBusSubscriber(modid = Bei.MODID, value = Dist.CLIENT)
final class ScreenTour {
    private static final boolean ENABLED = System.getenv("BEI_SCREENS") != null;
    private static final int SETTLE = 14;

    private record Step(int delay, Runnable action) {
    }

    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static boolean planned;
    private static boolean finished;
    private static int idle;
    private static int ticks;
    private static int wait;

    private ScreenTour() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!ENABLED || finished) {
            return;
        }
        Minecraft game = Minecraft.getInstance();
        if (game.mouseHandler.isMouseGrabbed()) {
            game.mouseHandler.releaseMouse();
        }
        if (!planned) {
            if (++ticks % 200 == 0) {
                Bei.LOGGER.info("BEI-SCR waiting: level={} player={} screen={} ready={} idle={}", game.level != null, game.player != null,
                        game.gui.screen() == null ? "none" : game.gui.screen().getClass().getName(), ItemIndex.ready(), idle);
            }
            if (game.level == null || game.player == null || game.gui.screen() != null || !ItemIndex.ready() || ++idle < 100) {
                return;
            }
            planned = true;
            plan();
            Bei.LOGGER.info("BEI-SCR started");
        }
        if (wait > 0) {
            wait--;
            return;
        }
        Step step = STEPS.poll();
        if (step == null) {
            finished = true;
            Bei.LOGGER.info("BEI-SCR done");
            game.stop();
            return;
        }
        try {
            step.action().run();
        } catch (RuntimeException | LinkageError e) {
            Bei.LOGGER.warn("BEI-SCR step failed", e);
        }
        Step next = STEPS.peek();
        wait = next == null ? 0 : next.delay();
    }

    /** {@code BEI_SCREENS=cheat}: only the cheat and fluid checks (real clicks on the browser grid), not the whole tour. */
    private static final boolean CHEAT_ONLY = "cheat".equals(System.getenv("BEI_SCREENS"));


    private static void realClick(int index) {
        int[] at = BrowserPanel.cellCenter(index);
        Minecraft game = Minecraft.getInstance();
        if (at == null || !(game.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen)) {
            Bei.LOGGER.warn("BEI-SCR no cell {} to click", index);
            return;
        }
        boolean used = BrowserPanel.mouseClicked(screen, new net.minecraft.client.input.MouseButtonEvent(at[0], at[1],
                new net.minecraft.client.input.MouseButtonInfo(0, 0)));
        Bei.LOGGER.info("BEI-SCR clicked cell {} at {},{} used={}", index, at[0], at[1], used);
    }

    private static void logBuckets(String label) {
        var player = Minecraft.getInstance().player;
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var stack = player.getInventory().getItem(i);
            if (!stack.isEmpty()) {
                text.append(stack.getCount()).append("x ").append(stack.getItem()).append(" [").append(stack.getHoverName().getString()).append("] ");
            }
        }
        Bei.LOGGER.info("BEI-SCR inventory {}: {}", label, text);
    }

    private static void planCheat() {
        then(0, () -> {
            server("time set noon", "weather clear", "clear @p");
            Minecraft game = Minecraft.getInstance();
            game.options.guiScale().set(2);
            game.getWindow().setGuiScale(2);
            BeiConfig.setTheme("bei:dark");
            BeiConfig.setShowBrowser(true);
            BeiConfig.setCheatTarget(BeiConfig.CheatTarget.INVENTORY);
            game.gui.setScreen(new InventoryScreen(game.player));
        });
        then(90, () -> BrowserPanel.search("&minecraft:bucket"));
        then(20, () -> {
            Cheats.toggle();
            logBuckets("before");
        });
        then(10, () -> realClick(0));
        then(30, () -> logBuckets("after empty bucket click"));
        shoot("cheat_bucket", SETTLE);
        then(2, () -> BrowserPanel.search("&minecraft:water_bucket"));
        then(20, () -> realClick(0));
        then(30, () -> logBuckets("after water bucket click"));
        then(2, () -> BrowserPanel.search("bucket"));
        shoot("bucket_search", SETTLE);

        // The held way: the click holds the item, a click on a slot places it.
        then(2, () -> {
            server("clear @p");
            BeiConfig.setCheatTarget(BeiConfig.CheatTarget.CURSOR);
            BrowserPanel.search("&minecraft:bucket");
        });
        then(20, () -> realClick(0));
        then(10, () -> {
            var game = Minecraft.getInstance();
            var menu = game.player.containerMenu;
            net.minecraft.world.inventory.Slot slot = menu.slots.get(menu.slots.size() - 1);
            Bei.LOGGER.info("BEI-SCR holding={} slot={}", Cheats.holding(), slot.index);
            Cheats.place(menu.containerId, slot, false);
        });
        then(30, () -> logBuckets("after holding an empty bucket and placing it"));

        // The fluid list.
        then(2, () -> {
            Cheats.toggle();
            BrowserPanel.search("water");
            Bei.LOGGER.info("BEI-SCR fluids listed: {}", com.itmecasey.bei.index.FluidIndex.entries().stream().map(e -> e.id + "=" + e.nameLower).toList());
        });
        then(2, () -> BrowserPanel.search("water"));
        shoot("fluids_water", SETTLE);
        then(2, () -> BrowserPanel.search("lava"));
        shoot("fluids_lava", SETTLE);
    }

    private static final boolean UI_ONLY = "ui".equals(System.getenv("BEI_SCREENS"));

    private static void hoverAt(int[] at) {
        if (at != null) {
            moveMouse(at[0], at[1]);
        } else {
            Bei.LOGGER.warn("BEI-SCR nothing to hover");
        }
    }

    private static void planUi() {
        then(0, () -> {
            Minecraft game = Minecraft.getInstance();
            game.options.guiScale().set(2);
            game.getWindow().setGuiScale(2);
            BeiConfig.setTheme("bei:dark");
            BeiConfig.setShowBrowser(true);
            game.gui.setScreen(new InventoryScreen(game.player));
        });
        then(90, () -> hoverAt(BrowserPanel.searchCenter()));
        shoot("ui_search_hover", 40);
        then(2, () -> RecipePopup.open(Items.CRAFTING_TABLE, false));
        then(30, () -> hoverAt(RecipePopup.firstSlotCenter()));
        shoot("ui_popup_tip_crafting", 30);
        then(2, () -> {
            RecipePopup.close();
            RecipePopup.open(Items.IRON_INGOT, false);
        });
        then(30, () -> hoverAt(RecipePopup.firstSlotCenter()));
        shoot("ui_popup_tip_smelting", 30);
        then(2, () -> {
            RecipePopup.close();
            server("item replace entity @p inventory.0 with minecraft:diamond 3");
            RecipePopup.open(Items.CRAFTING_TABLE, false);
        });
        then(40, () -> moveMouse(408, 279));
        shoot("ui_popup_over_slot", 30);
        then(2, () -> {
            RecipePopup.close();
            RecipePopup.open(Items.BUCKET, false);
        });
        then(30, () -> hoverAt(RecipePopup.firstSlotCenter()));
        shoot("ui_popup_tip_bucket", 30);
    }

    private static final boolean CHECK_ALL = "check".equals(System.getenv("BEI_SCREENS"));

    /**
     * {@code BEI_SCREENS=variantgive}: in cheat mode, a real click on one cell of the browser grid after a search
     * ({@code BEI_VARIANT_SEARCH}, default {@code &minecraft:potion}; {@code BEI_VARIANT_CELL}, default 0), then the
     * inventory is logged with each stack's data, so a variant entry (a part, a potion) can be checked to arrive as itself.
     */
    private static final boolean VARIANT_GIVE = "variantgive".equals(System.getenv("BEI_SCREENS"));

    private static void planVariantGive() {
        String search = System.getenv("BEI_VARIANT_SEARCH") == null ? "&minecraft:potion" : System.getenv("BEI_VARIANT_SEARCH");
        int cell = System.getenv("BEI_VARIANT_CELL") == null ? 0 : Integer.parseInt(System.getenv("BEI_VARIANT_CELL"));
        then(0, () -> {
            server("clear @p");
            Minecraft game = Minecraft.getInstance();
            game.options.guiScale().set(2);
            game.getWindow().setGuiScale(2);
            BeiConfig.setTheme("bei:dark");
            BeiConfig.setShowBrowser(true);
            BeiConfig.setCheatTarget(BeiConfig.CheatTarget.INVENTORY);
            game.gui.setScreen(new InventoryScreen(game.player));
        });
        then(90, () -> {
        });
        then(20, () -> {
            Cheats.toggle();
            logVariants("before");
        });
        for (String one : search.split("\\|")) {
            then(60, () -> BrowserPanel.search(one));
            then(20, () -> realClick(cell));
            then(40, () -> logVariants("after click on " + one));
        }
    }

    private static void logVariants(String label) {
        var player = Minecraft.getInstance().player;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var stack = player.getInventory().getItem(i);
            if (!stack.isEmpty()) {
                Bei.LOGGER.info("BEI-SCR variant {} slot {}: {}x {} [{}] patch={}", label, i, stack.getCount(), stack.getItem(),
                        stack.getHoverName().getString(), stack.getComponentsPatch());
            }
        }
    }

    /**
     * {@code BEI_SCREENS=variantrecipe}: real clicks (cheat mode off) on the cells {@code BEI_VARIANT_CELLS} (comma list) of the
     * grid after the search {@code BEI_VARIANT_SEARCH}; each opens or replaces the recipe popup, whose state is logged. Then Escape.
     */
    private static final boolean VARIANT_RECIPE = "variantrecipe".equals(System.getenv("BEI_SCREENS"));

    private static final java.util.List<Integer> FOUND = new java.util.ArrayList<>();

    private static void planVariantRecipe() {
        String search = System.getenv("BEI_VARIANT_SEARCH") == null ? "&minecraft:potion" : System.getenv("BEI_VARIANT_SEARCH");
        String[] cells = (System.getenv("BEI_VARIANT_CELLS") == null ? "0,1" : System.getenv("BEI_VARIANT_CELLS")).split(",");
        then(0, () -> {
            Minecraft game = Minecraft.getInstance();
            game.options.guiScale().set(2);
            game.getWindow().setGuiScale(2);
            BeiConfig.setTheme("bei:dark");
            BeiConfig.setShowBrowser(true);
            game.gui.setScreen(new InventoryScreen(game.player));
        });
        then(90, () -> BrowserPanel.search(search));
        then(30, () -> {
            FOUND.clear();
            String find = System.getenv("BEI_VARIANT_FIND");
            for (int i = 0; i < 600 && FOUND.size() < 3; i++) {
                var shown = BrowserPanel.debugCell(i);
                if (!shown.isEmpty() && find != null && shown.getItem().toString().contains(find)) {
                    FOUND.add(i);
                    Bei.LOGGER.info("BEI-SCR found cell {}: {} [{}]", i, shown.getItem(), shown.getHoverName().getString());
                }
            }
        });
        // Straight to the index: open the popup on real part stacks taken from recipe outputs of the item BEI_VARIANT_PART.
        String partId = System.getenv("BEI_VARIANT_PART");
        if (partId != null) {
            for (int n = 0; n < 3; n++) {
                int which = n;
                then(30, () -> {
                    var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(partId));
                    var all = com.itmecasey.bei.index.RecipeIndex.producing(item);
                    if (all.isEmpty()) {
                        Bei.LOGGER.info("BEI-SCR part recipes: none for {}", partId);
                        return;
                    }
                    var pick = all.get(Math.min(all.size() - 1, which * (all.size() / 2)));
                    var out = pick.outputs().get(0);
                    Bei.LOGGER.info("BEI-SCR opening part {} from recipe {} (item has {} recipes)", out.getHoverName().getString(), pick.id(), all.size());
                    RecipePopup.open(out, false);
                });
                then(20, () -> Bei.LOGGER.info("BEI-SCR recipe popup for part {}: {}", which, RecipePopup.describe()));
            }
        }
        for (int n = 0; n < 3; n++) {
            int which = n;
            then(40, () -> {
                if (which < FOUND.size()) {
                    realClick(FOUND.get(which));
                }
            });
            then(20, () -> Bei.LOGGER.info("BEI-SCR recipe popup after click {}: {}", which, RecipePopup.describe()));
        }
        then(10, () -> {
            RecipePopup.keyPressed(new net.minecraft.client.input.KeyEvent(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0), 0, 0);
            Bei.LOGGER.info("BEI-SCR recipe popup after Escape: {}", RecipePopup.describe());
        });
    }

    /** {@code BEI_SCREENS=variantmark}: bookmarks two different potions of the search and logs what the bookmark strip holds. */
    private static final boolean VARIANT_MARK = "variantmark".equals(System.getenv("BEI_SCREENS"));

    private static void planVariantMark() {
        then(0, () -> {
            Minecraft game = Minecraft.getInstance();
            BeiConfig.setShowBrowser(true);
            game.gui.setScreen(new InventoryScreen(game.player));
        });
        then(90, () -> BrowserPanel.search("&minecraft:potion"));
        then(30, () -> {
            for (int i = 0; i < 3; i++) {
                var stack = BrowserPanel.debugCell(i);
                if (!stack.isEmpty()) {
                    boolean on = Bookmarks.toggle(Bookmarks.keyOf(stack));
                    Bei.LOGGER.info("BEI-SCR mark cell {} [{}] on={}", i, stack.getHoverName().getString(), on);
                }
            }
            StringBuilder text = new StringBuilder();
            for (var entry : Bookmarks.entries()) {
                text.append('[').append(entry.stack.getHoverName().getString()).append("] ");
            }
            Bei.LOGGER.info("BEI-SCR bookmark strip: {}", text);
            for (int i = 0; i < 3; i++) {
                var stack = BrowserPanel.debugCell(i);
                if (!stack.isEmpty()) {
                    Bookmarks.toggle(Bookmarks.keyOf(stack));
                }
            }
            Bei.LOGGER.info("BEI-SCR bookmarks after removing: {}", Bookmarks.entries().size());
        });
        then(10, () -> {
            // A saved variant whose data matches nothing shows as the plain item instead of vanishing.
            Bookmarks.toggle("minecraft:potion#AAAA");
            StringBuilder text = new StringBuilder();
            for (var entry : Bookmarks.entries()) {
                text.append('[').append(entry.stack.getHoverName().getString()).append("] ");
            }
            Bei.LOGGER.info("BEI-SCR stale bookmark shows: {}", text);
            Bookmarks.toggle("minecraft:potion#AAAA");
            Bei.LOGGER.info("BEI-SCR stale bookmark removed: {}", Bookmarks.entries().size());
        });
        then(20, () -> {
            // Recipe popup open with the search box focused: typed characters and Backspace go to the search box.
            Minecraft game = Minecraft.getInstance();
            int[] at = BrowserPanel.searchCenter();
            BrowserPanel.mouseClicked((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) game.gui.screen(),
                    new net.minecraft.client.input.MouseButtonEvent(at[0], at[1], new net.minecraft.client.input.MouseButtonInfo(0, 0)));
            BrowserPanel.setSearchText("");
            RecipePopup.open(net.minecraft.world.item.Items.POTION, false);
            Bei.LOGGER.info("BEI-SCR popup+search before: popup={} focused={} text='{}'", RecipePopup.isOpen(), BrowserPanel.searchFocused(), BrowserPanel.searchText());
            var screen = game.gui.screen();
            ScreenHooks.onChar(new net.neoforged.neoforge.client.event.ScreenEvent.CharacterTyped.Pre(screen, new net.minecraft.client.input.CharacterEvent('z')));
            Bei.LOGGER.info("BEI-SCR popup+search after char: popup={} text='{}'", RecipePopup.isOpen(), BrowserPanel.searchText());
            ScreenHooks.onKey(new net.neoforged.neoforge.client.event.ScreenEvent.KeyPressed.Pre(screen,
                    new net.minecraft.client.input.KeyEvent(org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE, 0, 0)));
            Bei.LOGGER.info("BEI-SCR popup+search after backspace: popup={} text='{}'", RecipePopup.isOpen(), BrowserPanel.searchText());
            ScreenHooks.onKey(new net.neoforged.neoforge.client.event.ScreenEvent.KeyPressed.Pre(screen,
                    new net.minecraft.client.input.KeyEvent(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0)));
            Bei.LOGGER.info("BEI-SCR popup+search after escape: popup={}", RecipePopup.isOpen());
        });
    }

    /** {@code BEI_SCREENS=hover}: one frame with a slot's long hover text over the item panel. */
    private static final boolean HOVER_ONLY = "hover".equals(System.getenv("BEI_SCREENS"));

    private static void planHover() {
        then(0, () -> {
            server("clear @p", "item replace entity @p hotbar.8 with minecraft:diamond_sword[minecraft:custom_name=\"Hover text over panel\"]");
            Minecraft game = Minecraft.getInstance();
            game.options.guiScale().set(2);
            game.getWindow().setGuiScale(2);
            BeiConfig.setTheme("bei:dark");
            BeiConfig.setShowBrowser(true);
            game.gui.setScreen(new InventoryScreen(game.player));
        });
        then(90, () -> BrowserPanel.search(""));
        then(10, () -> {
            var window = Minecraft.getInstance().getWindow();
            moveMouse(window.getGuiScaledWidth() / 2.0 + 72, window.getGuiScaledHeight() / 2.0 + 67);
        });
        shoot("hover", SETTLE);
    }

    private static void plan() {
        if (HOVER_ONLY) {
            planHover();
            return;
        }
        if (VARIANT_MARK) {
            planVariantMark();
            return;
        }
        if (VARIANT_RECIPE) {
            planVariantRecipe();
            return;
        }
        if (VARIANT_GIVE) {
            planVariantGive();
            return;
        }
        if (CHECK_ALL) {
            // The mod-pack check: the tag tray is off (as in some players' configs); hover the search box and recipe items, then fluids and the bucket.
            then(0, () -> BeiConfig.setTagTray(false));
            planUi();
            then(2, RecipePopup::close);
            planCheat();
            return;
        }
        if (UI_ONLY) {
            planUi();
            return;
        }
        if (CHEAT_ONLY) {
            planCheat();
            return;
        }
        then(0, () -> {
            server("time set noon", "weather clear", "clear @p", "give @p minecraft:oak_planks 8", "give @p minecraft:iron_ingot 12",
                    "give @p minecraft:stick 6", "give @p minecraft:coal 8", "give @p minecraft:diamond 3",
                    "give @p minecraft:cobblestone 24", "give @p minecraft:redstone 6");
            Minecraft game = Minecraft.getInstance();
            game.options.guiScale().set(2);
            game.getWindow().setGuiScale(2);
            BeiConfig.setTheme("bei:dark");
            BeiConfig.setItemVariants(true);
            BeiConfig.setShowBrowser(true);
            BeiConfig.setWindowPos("recipe", -1, -1);
            BeiConfig.setWindowPos("settings", -1, -1);
            game.gui.setScreen(new InventoryScreen(game.player));
        });
        shoot("browser", 90);
        then(2, () -> BrowserPanel.search("iron -nugget"));
        shoot("search", SETTLE);
        then(2, () -> BrowserPanel.search("planks"));
        then(SETTLE, () -> moveMouseToCell(0));
        shoot("group_tooltip", SETTLE);
        then(2, () -> BrowserPanel.search("netherite sword"));
        then(SETTLE, () -> moveMouseToCell(0));
        shoot("item_tooltip", SETTLE);

        // Variants: potions and enchanted books are their own entries, and a book is found by its tooltip text.
        then(2, () -> {
            moveMouse(5, 5);
            long variants = ItemIndex.entries().stream().filter(e -> e.variant).count();
            Bei.LOGGER.info("BEI-SCR variant entries in the index: {}", variants);
            BrowserPanel.search("enchanted book");
        });
        shoot("variants_books", SETTLE);
        then(2, () -> {
            BrowserPanel.search("sharpness");
            List<ItemEntry> found = Search.filter(ItemIndex.entries(), "sharpness", e -> true);
            long books = found.stream().filter(e -> e.variant).count();
            Bei.LOGGER.info("BEI-SCR search 'sharpness': {} entries, {} variants", found.size(), books);
        });
        shoot("variants_sharpness", SETTLE);
        then(2, () -> BrowserPanel.search("potion"));
        shoot("variants_potions", SETTLE);
        then(2, () -> {
            BeiConfig.setItemVariants(false);
            ItemIndex.rebuild();
            BrowserPanel.invalidate();
            BrowserPanel.search("enchanted book");
        });
        shoot("variants_off", 60);
        then(2, () -> {
            BeiConfig.setItemVariants(true);
            ItemIndex.rebuild();
            BrowserPanel.invalidate();
            BrowserPanel.search("");
        });

        then(60, () -> RecipePopup.open(Items.CRAFTING_TABLE, false));
        shoot("recipe_popup", SETTLE);
        then(2, () -> {
            RecipePopup.close();
            RecipePopup.open(Items.IRON_INGOT, false);
        });
        shoot("recipe_stations", SETTLE);
        then(2, () -> {
            RecipePopup.close();
            Bei.LOGGER.info("BEI-SCR vanilla counts: fuel={} composter={} brewing={} anvil={} grindstone={} furnaceUses={}",
                    com.itmecasey.bei.index.RecipeIndex.ofType("bei:fuel").size(),
                    com.itmecasey.bei.index.RecipeIndex.ofType("bei:composting").size(),
                    com.itmecasey.bei.index.RecipeIndex.ofType("bei:brewing").size(),
                    com.itmecasey.bei.index.RecipeIndex.ofType("bei:anvil").size(),
                    com.itmecasey.bei.index.RecipeIndex.ofType("bei:grindstone").size(),
                    com.itmecasey.bei.index.RecipeIndex.using(Items.FURNACE).size());
            RecipePopup.open(Items.STICK, true);
        });
        shoot("uses_popup", SETTLE);
        then(2, () -> {
            RecipePopup.close();
            SettingsPopup.toggle();
        });
        shoot("settings", SETTLE);
        then(2, () -> {
            SettingsPopup.close();
            BeiConfig.setTheme("bei:light");
            RecipePopup.open(Items.STONE_PICKAXE, false);
        });
        shoot("light_theme", SETTLE);
        then(2, () -> {
            RecipePopup.close();
            BeiConfig.setTheme("bei:dark");
            Cheats.toggle();
            Cheats.give(Items.DIAMOND.getDefaultInstance(), false);
            moveMouse(300, 150);
        });
        shoot("cheat_mode", SETTLE);
        then(2, () -> {
            Cheats.toggle();
            server("clear @p", "give @p minecraft:oak_planks 2", "give @p minecraft:iron_ingot 3");
            Project.set(Items.IRON_PICKAXE, 1);
            Minecraft.getInstance().gui.setScreen(new ProjectScreen(null));
        });
        then(30, Project::refresh);
        shoot("planner", SETTLE);
        then(2, () -> Minecraft.getInstance().gui.setScreen(null));
        then(90, Project::refresh);
        shoot("planner_hud", SETTLE);
    }

    private static void moveMouseToCell(int index) {
        int[] at = BrowserPanel.cellCenter(index);
        if (at != null) {
            moveMouse(at[0], at[1]);
        }
    }

    /** Puts the mouse at a scaled-GUI position by writing the position the game last read from the window. */
    private static void moveMouse(double guiX, double guiY) {
        Minecraft game = Minecraft.getInstance();
        double x = guiX * game.getWindow().getScreenWidth() / game.getWindow().getGuiScaledWidth();
        double y = guiY * game.getWindow().getScreenHeight() / game.getWindow().getGuiScaledHeight();
        try {
            Field fx = game.mouseHandler.getClass().getDeclaredField("xpos");
            Field fy = game.mouseHandler.getClass().getDeclaredField("ypos");
            fx.setAccessible(true);
            fy.setAccessible(true);
            fx.setDouble(game.mouseHandler, x);
            fy.setDouble(game.mouseHandler, y);
        } catch (ReflectiveOperationException e) {
            Bei.LOGGER.warn("BEI-SCR could not move the mouse", e);
        }
    }

    private static void shoot(String name, int delay) {
        then(delay, () -> {
            Minecraft game = Minecraft.getInstance();
            game.gui.hud.getChat().clearMessages(false);
            game.gui.toastManager().clear();
        });
        then(2, () -> {
            Minecraft game = Minecraft.getInstance();
            Screenshot.grab(game.gameDirectory, "bei_scr_" + name + ".png", game.gameRenderer.mainRenderTarget(), 1,
                    message -> Bei.LOGGER.info("BEI-SCR saved {}", name));
        });
    }

    private static void then(int delay, Runnable action) {
        STEPS.add(new Step(delay, action));
    }

    private static void server(String... commands) {
        MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server != null) {
            server.execute(() -> {
                for (String command : commands) {
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
                }
            });
        }
    }
}
