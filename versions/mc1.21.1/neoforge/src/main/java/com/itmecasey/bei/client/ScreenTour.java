package com.itmecasey.bei.client;

import com.itmecasey.bei.Bei;
import com.itmecasey.bei.BeiConfig;
import com.itmecasey.bei.index.ItemIndex;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.server.MinecraftServer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * A development-only check for the 1.21.1 NeoForge build: joins the quick-play world and runs the {@code variantgive}
 * test (see the Forge build's screen tour for the full tour), then logs {@code BEI-SCR} lines and quits.
 * It does nothing unless the environment variable {@code BEI_SCREENS} is {@code variantgive}.
 */
@EventBusSubscriber(modid = Bei.MODID, value = Dist.CLIENT)
final class ScreenTour {
    private static final boolean ENABLED = "variantgive".equals(System.getenv("BEI_SCREENS"));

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
        if (game.player != null && game.player.isDeadOrDying()) {
            game.player.respawn();
            return;
        }
        if (game.mouseHandler.isMouseGrabbed()) {
            game.mouseHandler.releaseMouse();
        }
        if (!planned) {
            if (++ticks % 200 == 0) {
                Bei.LOGGER.info("BEI-SCR waiting: level={} player={} screen={} ready={} idle={}", game.level != null, game.player != null,
                        game.screen == null ? "none" : game.screen.getClass().getName(), ItemIndex.ready(), idle);
            }
            if (game.level == null || game.player == null || game.screen != null || !ItemIndex.ready() || ++idle < 100) {
                return;
            }
            planned = true;
            planVariantGive();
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

    /**
     * {@code BEI_SCREENS=variantgive}: in cheat mode, a real click on one cell of the browser grid after a search
     * ({@code BEI_VARIANT_SEARCH}, default {@code &minecraft:potion}; {@code BEI_VARIANT_CELL}, default 0), then the
     * inventory is logged with each stack's data, so a variant entry (a potion, an enchanted book) can be checked to arrive as itself.
     */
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
                Bei.LOGGER.info("BEI-SCR variant {} slot {}: {}x {} [{}] patch={}", label, i, stack.getCount(), stack.getItem(),
                        stack.getHoverName().getString(), stack.getComponentsPatch());
            }
        }
    }

}
