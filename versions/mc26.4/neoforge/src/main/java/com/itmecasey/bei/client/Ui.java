package com.itmecasey.bei.client;

import com.itmecasey.bei.BeiConfig;
import com.mojang.datafixers.util.Either;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.neoforged.neoforge.client.ClientHooks;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

/** The look shared by every BEI surface; every color comes from the current {@link Theme}. */
public final class Ui {
    private Ui() {
    }

    private static Theme theme() {
        return Themes.current();
    }

    private static int opaque(int rgb) {
        return 0xFF000000 | rgb;
    }

    /** A color with its alpha scaled by the given opacity, so inner boxes fade with the backdrop. */
    private static int faded(int rgb, float floor, double alpha) {
        float opacity = Math.max(floor, (float) alpha);
        return (Math.round(255 * opacity) << 24) | rgb;
    }

    /** The backdrop color, with the viewer opacity setting as its alpha. */
    public static int bg() {
        return bg(BeiConfig.viewerOpacity());
    }

    public static int bg(double opacity) {
        return faded(theme().bg(), 0F, opacity);
    }

    public static int card() {
        return card(BeiConfig.viewerOpacity());
    }

    public static int card(double opacity) {
        return faded(theme().card(), 0F, opacity);
    }

    public static int cardHover() {
        return cardHover(BeiConfig.viewerOpacity());
    }

    public static int cardHover(double opacity) {
        return faded(theme().cardHover(), 0F, opacity);
    }

    public static int field() {
        return field(BeiConfig.viewerOpacity());
    }

    public static int field(double opacity) {
        return faded(theme().field(), 0F, opacity);
    }

    public static int accent() {
        return opaque(theme().accent());
    }

    /** A very light wash of the accent color, for cells that belong to an expanded group. */
    public static int accentFaint() {
        return 0x26000000 | theme().accent();
    }

    /** A tooltip frame: backdrop and outline, with the corners drawn twice as thick when asked. */
    public static void tipFrame(GuiGraphicsExtractor g, int x, int y, int w, int h, int border, boolean doubleCorners) {
        round(g, x, y, w, h, faded(theme().tooltip(), 0.9F, BeiConfig.viewerOpacity()));
        g.outline(x, y, w, h, border);
        if (doubleCorners) {
            // A second line just outside each corner, so the corner is two pixels thick.
            int arm = 5;
            g.fill(x - 1, y - 1, x + arm, y, border);
            g.fill(x - 1, y - 1, x, y + arm, border);
            g.fill(x + w - arm, y - 1, x + w + 1, y, border);
            g.fill(x + w, y - 1, x + w + 1, y + arm, border);
            g.fill(x - 1, y + h, x + arm, y + h + 1, border);
            g.fill(x - 1, y + h - arm, x, y + h + 1, border);
            g.fill(x + w - arm, y + h, x + w + 1, y + h + 1, border);
            g.fill(x + w, y + h - arm, x + w + 1, y + h + 1, border);
        }
    }

    public static int accentSoft() {
        return 0x50000000 | theme().accent();
    }

    public static int text() {
        return opaque(theme().text());
    }

    public static int dim() {
        return opaque(theme().dim());
    }

    public static int good() {
        return opaque(theme().good());
    }

    public static int bad() {
        return opaque(theme().bad());
    }

    public static int warn() {
        return opaque(theme().warn());
    }

    public static int border() {
        return opaque(theme().border());
    }

    /** Text shadow is only for dark backdrops; on a light one it smears the letters. */
    public static boolean shadow() {
        return !light();
    }

    /** Whether the theme's backdrop is light. */
    public static boolean light() {
        int bg = theme().bg();
        return ((bg >> 16 & 0xFF) + (bg >> 8 & 0xFF) + (bg & 0xFF)) / 3 > 140;
    }

    /** White on the accent color, or black when the accent is pale. */
    public static int onAccent() {
        int c = theme().accent();
        return ((c >> 16 & 0xFF) * 3 + (c >> 8 & 0xFF) * 6 + (c & 0xFF)) / 10 > 150 ? 0xFF000000 : 0xFFFFFFFF;
    }

    /** Whether the left mouse button is down right now, read straight from the window. */
    private static java.lang.reflect.Field ACTIVE_BUTTON;

    public static boolean leftDown() {
        var game = Minecraft.getInstance();
        // The game only tracks its left-button flag while no screen is open, so with a screen up it stays false.
        // The button it is dragging with (set on every press, cleared on release) tells the truth.
        try {
            if (ACTIVE_BUTTON == null) {
                ACTIVE_BUTTON = game.mouseHandler.getClass().getDeclaredField("activeButton");
                ACTIVE_BUTTON.setAccessible(true);
            }
            Object active = ACTIVE_BUTTON.get(game.mouseHandler);
            return active instanceof net.minecraft.client.input.MouseButtonInfo info && MouseButtons.isLeft(info.button());
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    public static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** A plain filled rectangle with square corners. */
    public static void round(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + h, color);
    }

    /** A square-cornered panel with a thin accent line along its top edge. */
    public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        panel(g, x, y, w, h, BeiConfig.viewerOpacity());
    }

    /** A square-cornered panel drawn with an explicit opacity (0 draws nothing). */
    public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, double opacity) {
        if (opacity <= 0.001) {
            return;
        }
        int shadowAlpha = Math.round((light() ? 0x40 : 0x60) * (float) opacity);
        int accentAlpha = Math.round(255 * (float) opacity);
        round(g, x - 1, y - 1, w + 2, h + 2, shadowAlpha << 24);
        round(g, x, y, w, h, bg(opacity));
        g.fill(x, y, x + w, y + 1, (accentAlpha << 24) | theme().accent());
    }

    /** A flat button; the caller handles clicks with {@link #in}. */
    public static void button(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, String label,
                              boolean hover, boolean active) {
        round(g, x, y, w, h, active ? accent() : hover ? cardHover() : card());
        g.text(font, label, x + (w - font.width(label)) / 2, y + (h - 8) / 2, active ? onAccent() : text(), false);
    }

    /** A pill switch, 24 wide and 12 tall. */
    public static void toggle(GuiGraphicsExtractor g, int x, int y, boolean on) {
        round(g, x, y, 24, 12, on ? accent() : border());
        round(g, on ? x + 13 : x + 1, y + 1, 10, 10, 0xFFFFFFFF);
    }

    /** A square checkbox with a tick when on. */
    public static void checkbox(GuiGraphicsExtractor g, int x, int y, boolean on) {
        round(g, x, y, 11, 11, on ? accent() : border());
        round(g, x + 1, y + 1, 9, 9, on ? accent() : field());
        if (on) {
            int[][] tick = {{2, 5}, {3, 6}, {4, 7}, {5, 6}, {6, 5}, {7, 4}, {8, 3}};
            for (int[] p : tick) {
                g.fill(x + p[0], y + p[1], x + p[0] + 1, y + p[1] + 2, onAccent());
            }
        }
    }

    /** A small gear drawn from pixels, so it does not depend on a font glyph. */
    public static void gear(GuiGraphicsExtractor g, int x, int y, int color) {
        for (int dy = -5; dy <= 5; dy++) {
            for (int dx = -5; dx <= 5; dx++) {
                int d2 = dx * dx + dy * dy;
                boolean ring = d2 >= 7 && d2 <= 16;
                boolean tooth = (dx == 0 || dy == 0 || Math.abs(dx) == Math.abs(dy)) && d2 >= 17 && d2 <= 28;
                if (ring || tooth) {
                    g.fill(x + 5 + dx, y + 5 + dy, x + 6 + dx, y + 6 + dy, color);
                }
            }
        }
    }

    /** A crisp 6x8 pixel ribbon bookmark glyph (solid when filled, 1px outline when hollow). */
    public static void bookmarkGlyph(GuiGraphicsExtractor g, int x, int y, boolean filled, int color) {
        if (filled) {
            g.fill(x, y, x + 6, y + 6, color);
            g.fill(x, y + 6, x + 2, y + 7, color);
            g.fill(x + 4, y + 6, x + 6, y + 7, color);
            g.fill(x, y + 7, x + 1, y + 8, color);
            g.fill(x + 5, y + 7, x + 6, y + 8, color);
        } else {
            g.fill(x, y, x + 6, y + 1, color);
            g.fill(x, y + 1, x + 1, y + 8, color);
            g.fill(x + 5, y + 1, x + 6, y + 8, color);
            g.fill(x + 1, y + 6, x + 2, y + 7, color);
            g.fill(x + 4, y + 6, x + 5, y + 7, color);
            g.fill(x + 2, y + 5, x + 4, y + 6, color);
        }
    }

    // ---- tooltips -------------------------------------------------------------------------------

    /** A one-line tooltip. */
    public static void tip(GuiGraphicsExtractor g, Font font, Component text, int mx, int my) {
        tip(g, font, List.of(text), mx, my);
    }

    /** A tooltip of plain lines, in the theme's colors. */
    public static void tip(GuiGraphicsExtractor g, Font font, List<Component> lines, int mx, int my) {
        box(g, font, lines, List.of(), null, border(), text(), mx, my);
    }

    /**
     * An item's tooltip: its icon beside the name, then every line the game would show (so attack
     * damage, armor and the other attribute lines are there), durability, and with F3+H on the
     * item's mod. The border takes the item's rarity color.
     */
    public static void tip(GuiGraphicsExtractor g, Font font, ItemStack stack, int mx, int my) {
        Minecraft game = Minecraft.getInstance();
        if (game.level == null || game.player == null || stack.isEmpty()) {
            return;
        }
        boolean advanced = game.options.advancedItemTooltips;
        List<Component> lines = new ArrayList<>(stack.getTooltipLines(Item.TooltipContext.of(game.level), game.player,
                advanced ? TooltipFlag.ADVANCED : TooltipFlag.NORMAL));
        List<ClientTooltipComponent> extras = extras(g, font, stack, lines);
        // The game puts a blank line after the name; with the divider under the name it only looks like a gap.
        while (lines.size() > 1 && lines.get(1).getString().isEmpty()) {
            lines.remove(1);
        }
        if (!advanced && stack.isDamageableItem()) {
            int max = stack.getMaxDamage();
            lines.add(Component.translatable("item.durability", max - stack.getDamageValue(), max));
        }
        if (advanced) {
            lines.add(Component.literal(modName(stack)).withStyle(ChatFormatting.BLUE, ChatFormatting.ITALIC));
        }
        Integer rarity = stack.getRarity() == Rarity.COMMON ? null : net.minecraft.network.chat.Style.EMPTY.applyFormat(stack.getRarity().color()).getColor().getValue();
        if (rarity != null && !lines.isEmpty()) {
            lines.set(0, lines.get(0).copy().withStyle(stack.getRarity().color()));
        }
        int rarityColor = rarity != null ? 0xFF000000 | rarity : border();
        box(g, font, lines, extras, stack, rarityColor, rarity != null ? rarityColor : text(), mx, my);
    }

    /**
     * The graphical parts of an item's tooltip: the image the item supplies (a bundle's contents, a
     * map) and any component a mod adds while the game gathers the tooltip. The text components
     * are left out, because BEI draws the lines itself.
     */
    private static List<ClientTooltipComponent> extras(GuiGraphicsExtractor g, Font font, ItemStack stack, List<Component> lines) {
        List<Either<FormattedText, TooltipComponent>> elements = TooltipLines.elements(lines, stack.getTooltipImage());
        List<ClientTooltipComponent> extras = new ArrayList<>();
        try {
            for (ClientTooltipComponent component : ClientHooks.gatherTooltipComponentsFromElements(stack, elements, 0,
                    g.guiWidth(), g.guiHeight(), font)) {
                if (!(component instanceof ClientTextTooltip)) {
                    extras.add(component);
                }
            }
        } catch (RuntimeException e) {
            // a mod's tooltip code must not break the browser; show the text alone
            return List.of();
        }
        // a mod may have removed lines its component repeats (a food bar replacing the hunger text); keep them removed
        List<Component> kept = TooltipLines.keptLines(elements);
        if (!kept.isEmpty()) {
            lines.clear();
            lines.addAll(kept);
        }
        return extras;
    }

    private static final java.util.Map<String, String> MOD_NAMES = new java.util.concurrent.ConcurrentHashMap<>();

    /** Display name of a mod id, cached so the chapter rail never allocates or queries ModList repeatedly. */
    public static String modDisplayName(String namespace) {
        if (namespace == null || namespace.isEmpty()) {
            return "";
        }
        return MOD_NAMES.computeIfAbsent(namespace, ns -> {
            if (ns.equals("minecraft")) {
                return "Minecraft";
            }
            return ModList.get().getModContainerById(ns).map(container -> container.getModInfo().getDisplayName())
                    .orElse(ns.substring(0, 1).toUpperCase(Locale.ROOT) + ns.substring(1));
        });
    }

    private static String modName(ItemStack stack) {
        return modDisplayName(BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace());
    }

    /**
     * Draws a tooltip box next to the mouse. BEI draws its own because the game's deferred tooltip
     * is collected before mod render events run, so one queued from here would never appear.
     */
    private static void box(GuiGraphicsExtractor g, Font font, List<Component> lines, List<ClientTooltipComponent> extras,
                            @Nullable ItemStack icon, int borderColor, int nameColor, int mx, int my) {
        if (lines.isEmpty()) {
            return;
        }
        int width = 0;
        for (int i = 0; i < lines.size(); i++) {
            width = Math.max(width, font.width(lines.get(i)) + (icon != null && i == 0 ? 22 : 0));
        }
        int extraHeight = 0;
        for (ClientTooltipComponent component : extras) {
            width = Math.max(width, component.getWidth(font));
            extraHeight += component.getHeight(font);
        }
        int height;
        if (icon != null) {
            height = 16 + (lines.size() > 1 ? 6 + (lines.size() - 1) * 10 - 1 : 0) - (lines.size() > 1 ? 2 : 0);
            if (extraHeight > 0) {
                height += extraHeight + (lines.size() > 1 ? 0 : 6);
            }
        } else {
            height = lines.size() * 10 - 1 + extraHeight;
        }
        int x = mx + 12;
        int y = my - 12;
        if (x + width + 8 > g.guiWidth()) {
            x = Math.max(2, mx - width - 16);
        }
        y = Math.max(4, Math.min(y, g.guiHeight() - height - 8));
        g.nextStratum();
        round(g, x - 4, y - 4, width + 8, height + 8, faded(theme().tooltip(), 0.9F, BeiConfig.viewerOpacity()));
        g.outline(x - 4, y - 4, width + 8, height + 8, borderColor);
        int textY = y;
        if (icon != null) {
            stack(g, icon, x, y);
            g.text(font, lines.get(0), x + 22, y + 4, nameColor, shadow());
            if (lines.size() > 1 || extraHeight > 0) {
                g.fill(x, y + 19, x + width, y + 20, borderColor);
            }
            textY = y + 23;
        }
        for (ClientTooltipComponent component : extras) {
            component.extractText(g, font, x, textY);
            component.extractImage(font, x, textY, width, component.getHeight(font), g);
            textY += component.getHeight(font);
        }
        for (int i = icon != null ? 1 : 0; i < lines.size(); i++) {
            g.text(font, lines.get(i), x, textY, text(), shadow());
            textY += 10;
        }
    }

    private static java.lang.reflect.Field field(String name) {
        try {
            var f = net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("AbstractContainerScreen." + name + " is missing", e);
        }
    }

    private static final java.lang.reflect.Field LEFT_POS = field("leftPos");
    private static final java.lang.reflect.Field TOP_POS = field("topPos");
    private static final java.lang.reflect.Field IMAGE_WIDTH = field("imageWidth");
    /** 26.4 keeps the hovered slot as a protected {@code getHoveredSlot()} that returns the slot's widget. */
    private static final java.lang.reflect.Method HOVERED_SLOT = hoveredMethod();

    private static java.lang.reflect.Method hoveredMethod() {
        try {
            var m = net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class.getDeclaredMethod("getHoveredSlot");
            m.setAccessible(true);
            return m;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("AbstractContainerScreen.getHoveredSlot is missing", e);
        }
    }

    /** Left edge of the open container screen's background (NeoForge 26.3 has no public getter for it). */
    public static int guiLeft(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
        try {
            return LEFT_POS.getInt(screen);
        } catch (IllegalAccessException e) {
            return 0;
        }
    }

    /** Top edge of the open container screen's background. */
    public static int guiTop(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
        try {
            return TOP_POS.getInt(screen);
        } catch (IllegalAccessException e) {
            return 0;
        }
    }

    /** Width of the open container screen's background. */
    public static int xSize(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
        try {
            return IMAGE_WIDTH.getInt(screen);
        } catch (IllegalAccessException e) {
            return 176;
        }
    }

    /** The slot under the mouse in the open container screen, or null. */
    public static net.minecraft.world.inventory.Slot hoveredSlot(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
        try {
            var widget = (net.minecraft.client.gui.components.inventory.SlotWidget) HOVERED_SLOT.invoke(screen);
            return widget == null ? null : widget.slot();
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    /** An item stack in a slot, or the fluid's texture when the stack stands for a fluid. */
    static void stack(GuiGraphicsExtractor g, net.minecraft.world.item.ItemStack stack, int x, int y) {
        if (!FluidArt.draw(g, stack, x, y)) {
            g.item(stack, x, y);
        }
    }
}
