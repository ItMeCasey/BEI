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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * A development-only screen tour for the 26.x builds: joins the quick-play world, walks the item browser,
 * search, variants, recipe popup, planner, tooltips, cheat mode, themes and settings, saves a screenshot of
 * each into {@code run/screenshots} as {@code bei_scr_<name>.png}, logs {@code BEI-SCR} lines, then quits.
 * It does nothing unless the environment variable {@code BEI_SCREENS} is set.
 */
@Mod.EventBusSubscriber(modid = Bei.MODID, value = Dist.CLIENT)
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
    private static net.minecraft.client.multiplayer.ServerData joinData;
    private static long joinAt;
    private static boolean joinStarted;

    private ScreenTour() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !ENABLED || finished) {
            return;
        }
        Minecraft game = Minecraft.getInstance();
        if (game.player != null && game.player.isDeadOrDying()) {
            game.player.respawn();
            return;
        }
        if (game.mouseHandler.isMouseGrabbed()) {
            game.mouseHandler.releaseMouse();
        }
        String join = System.getenv("BEI_JOIN");
        if (join != null && game.level == null && game.screen instanceof net.minecraft.client.gui.screens.TitleScreen) {
            // Joins a dev server the way the multiplayer list does: ping it first (Forge learns it is modded), then connect.
            if (joinData == null) {
                joinData = new net.minecraft.client.multiplayer.ServerData("BEI test", join, false);
                try {
                    new net.minecraft.client.multiplayer.ServerStatusPinger().pingServer(joinData, () -> { });
                } catch (java.net.UnknownHostException e) {
                    Bei.LOGGER.warn("BEI-SCR ping failed", e);
                }
                joinAt = System.currentTimeMillis() + 4000;
            } else if (!joinStarted && System.currentTimeMillis() > joinAt) {
                joinStarted = true;
                net.minecraft.client.gui.screens.ConnectScreen.startConnecting(game.screen, game,
                        net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(join), joinData, false);
            }
            return;
        }
        if (!planned) {
            if (++ticks % 200 == 0) {
                Bei.LOGGER.info("BEI-SCR waiting: level={} player={} screen={} ready={} idle={}", game.level != null, game.player != null,
                        game.screen == null ? "none" : game.screen.getClass().getName(), ItemIndex.ready(), idle);
            }
            if (game.screen instanceof net.minecraft.client.gui.screens.DisconnectedScreen && ticks % 200 == 0) {
                for (Field field : net.minecraft.client.gui.screens.DisconnectedScreen.class.getDeclaredFields()) {
                    if (net.minecraft.network.chat.Component.class.isAssignableFrom(field.getType())) {
                        try {
                            field.setAccessible(true);
                            Bei.LOGGER.info("BEI-SCR disconnected {}: {}", field.getName(), ((net.minecraft.network.chat.Component) field.get(game.screen)).getString());
                        } catch (ReflectiveOperationException | RuntimeException e) {
                            Bei.LOGGER.info("BEI-SCR disconnected, reason not readable");
                        }
                    }
                }
            }
            if (game.level == null || game.player == null || game.screen != null || !ItemIndex.ready() || ++idle < 100) {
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

    /**
     * {@code BEI_SCREENS=variantgive}: in cheat mode, a real click on one cell of the browser grid after a search
     * ({@code BEI_VARIANT_SEARCH}, default {@code &minecraft:potion}; {@code BEI_VARIANT_CELL}, default 0), then the
     * inventory is logged with each stack's data, so a variant entry (a potion, an enchanted book) can be checked to arrive as itself.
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
            game.setScreen(new InventoryScreen(game.player));
        });
        then(90, () -> {
        });
        then(20, () -> {
            Cheats.toggle();
            logVariants("before");
        });
        for (String one : search.split("[|]")) {
            then(60, () -> BrowserPanel.setSearchText(one));
            then(20, () -> realClick(cell));
            then(40, () -> logVariants("after click on " + one));
        }
    }

    private static void realClick(int index) {
        int[] at = BrowserPanel.cellCenter(index);
        Minecraft game = Minecraft.getInstance();
        if (at == null || !(game.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen)) {
            Bei.LOGGER.warn("BEI-SCR no cell {} to click", index);
            return;
        }
        boolean used = BrowserPanel.mouseClicked(screen, new com.itmecasey.bei.client.input.MouseButtonEvent(at[0], at[1], 0, 0));
        Bei.LOGGER.info("BEI-SCR clicked cell {} at {},{} used={}", index, at[0], at[1], used);
    }

    private static void logVariants(String label) {
        var player = Minecraft.getInstance().player;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var stack = player.getInventory().getItem(i);
            if (!stack.isEmpty()) {
                Bei.LOGGER.info("BEI-SCR variant {} slot {}: {}x {} [{}] tag={}", label, i, stack.getCount(), stack.getItem(),
                        stack.getHoverName().getString(), stack.getTag());
            }
        }
    }

    private static void plan() {
        if (VARIANT_GIVE) {
            planVariantGive();
            return;
        }
        then(0, () -> {
            server("difficulty peaceful", "kill @e[type=!player]", "time set noon", "weather clear", "clear @p", "give @p minecraft:oak_planks 8", "give @p minecraft:iron_ingot 12",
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
            game.setScreen(new InventoryScreen(game.player));
        });
        shoot("browser", 90);
        then(2, () -> BrowserPanel.setSearchText("iron -nugget"));
        shoot("search", SETTLE);
        then(2, () -> BrowserPanel.setSearchText("planks"));
        then(SETTLE, () -> moveMouseToCell(0));
        shoot("group_tooltip", SETTLE);
        then(2, () -> BrowserPanel.setSearchText("netherite sword"));
        then(SETTLE, () -> moveMouseToCell(0));
        shoot("item_tooltip", SETTLE);

        // Variants: potions and enchanted books are their own entries, and a book is found by its tooltip text.
        then(2, () -> {
            moveMouse(5, 5);
            long variants = ItemIndex.entries().stream().filter(e -> e.variant).count();
            Bei.LOGGER.info("BEI-SCR variant entries in the index: {}", variants);
            BrowserPanel.setSearchText("enchanted book");
        });
        shoot("variants_books", SETTLE);
        then(2, () -> {
            BrowserPanel.setSearchText("sharpness");
            List<ItemEntry> found = Search.filter(ItemIndex.entries(), "sharpness", e -> true);
            long books = found.stream().filter(e -> e.variant).count();
            Bei.LOGGER.info("BEI-SCR search 'sharpness': {} entries, {} variants", found.size(), books);
        });
        shoot("variants_sharpness", SETTLE);
        then(2, () -> BrowserPanel.setSearchText("potion"));
        shoot("variants_potions", SETTLE);
        then(2, () -> {
            BeiConfig.setItemVariants(false);
            ItemIndex.rebuild();
            BrowserPanel.invalidate();
            BrowserPanel.setSearchText("enchanted book");
        });
        shoot("variants_off", 60);
        then(2, () -> {
            BeiConfig.setItemVariants(true);
            ItemIndex.rebuild();
            BrowserPanel.invalidate();
            BrowserPanel.setSearchText("");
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
            Minecraft.getInstance().setScreen(new ProjectScreen(null));
        });
        then(30, Project::refresh);
        shoot("planner", SETTLE);
        then(2, () -> Minecraft.getInstance().setScreen(null));
        then(90, Project::refresh);
        shoot("planner_hud", SETTLE);
    }

    private static void moveMouseToCell(int index) {
        moveMouse(Minecraft.getInstance().getWindow().getGuiScaledWidth() - 95, 33);
    }

    /** Puts the mouse at a scaled-GUI position by writing the position the game last read from the window. */
    private static void moveMouse(double guiX, double guiY) {
        Minecraft game = Minecraft.getInstance();
        double x = guiX * game.getWindow().getScreenWidth() / game.getWindow().getGuiScaledWidth();
        double y = guiY * game.getWindow().getScreenHeight() / game.getWindow().getGuiScaledHeight();
        try {
            java.util.List<Field> doubles = new java.util.ArrayList<>();
            for (Field f : game.mouseHandler.getClass().getDeclaredFields()) {
                if (f.getType() == double.class && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                    doubles.add(f);
                }
            }
            Field fx = doubles.get(0);
            Field fy = doubles.get(1);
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
            game.gui.getChat().clearMessages(false);
            game.getToasts().clear();
        });
        then(2, () -> {
            Minecraft game = Minecraft.getInstance();
            Screenshot.grab(game.gameDirectory, "bei_scr_" + name + ".png", game.getMainRenderTarget(),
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
