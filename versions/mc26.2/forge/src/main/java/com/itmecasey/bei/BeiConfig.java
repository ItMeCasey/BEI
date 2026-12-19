package com.itmecasey.bei;

import net.minecraftforge.common.ForgeConfigSpec;

/** Client settings, stored in {@code bei-client.toml}: what is shown and the current Master Project. */
public final class BeiConfig {
    /** Which screen corner the project HUD hangs from. */
    public enum Corner {
        TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT
    }

    /** Where cheat-mode items go. */
    public enum CheatTarget {
        CURSOR, INVENTORY
    }

    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    private static final ForgeConfigSpec.BooleanValue SHOW_BROWSER = BUILDER
            .comment("Show the item browser along the right edge of inventory screens.")
            .define("showBrowser", true);
    private static final ForgeConfigSpec.BooleanValue TAG_TRAY = BUILDER
            .comment("Show the strip of category icons that apply a filter with one click.")
            .define("tagTray", false);
    private static final ForgeConfigSpec.EnumValue<Corner> HUD_CORNER = BUILDER
            .comment("Which corner of the screen the Master Project HUD is pinned to.")
            .defineEnum("hudCorner", Corner.TOP_RIGHT);
    private static final ForgeConfigSpec.BooleanValue HUD_VISIBLE = BUILDER
            .comment("Show the Master Project HUD while a project is set.")
            .define("hudVisible", true);
    private static final ForgeConfigSpec.BooleanValue ENDER_CHEST = BUILDER
            .comment("Count items in your ender chest as already owned when tracking a project.")
            .define("countEnderChest", false);
    private static final ForgeConfigSpec.BooleanValue ITEM_VARIANTS = BUILDER
            .comment("List variants of an item (potions, enchanted books, goat horns) as separate entries in the item browser.")
            .define("itemVariants", true);
    private static final ForgeConfigSpec.EnumValue<CheatTarget> CHEAT_TARGET = BUILDER
            .comment("Where cheat mode puts clicked items: on the cursor or in the inventory.")
            .defineEnum("cheatTarget", CheatTarget.CURSOR);
    private static final ForgeConfigSpec.ConfigValue<String> THEME = BUILDER
            .comment("Color theme: bei:dark, bei:light, or the id of a datapack theme such as mypack:neon.")
            .define("theme", "bei:dark");
    private static final ForgeConfigSpec.DoubleValue LIST_OPACITY = BUILDER
            .comment("How solid the backdrop of the item browser and bookmarks panels is, from 0 (clear) to 1.")
            .defineInRange("listOpacity", 0.95, 0.0, 1.0);
    private static final ForgeConfigSpec.DoubleValue VIEWER_OPACITY = BUILDER
            .comment("How solid the backdrop of viewers and popups (recipes, settings, project) is, from 0 (clear) to 1.")
            .defineInRange("viewerOpacity", 0.95, 0.0, 1.0);
    private static final ForgeConfigSpec.BooleanValue USE_PAGES = BUILDER
            .comment("Use page buttons and page scrolling instead of continuous scrolling.")
            .define("usePages", false);
    private static final ForgeConfigSpec.BooleanValue SLOT_BACKGROUND = BUILDER
            .comment("Draw a dark box behind each item slot in the recipe popup.")
            .define("slotBackground", true);
    private static final ForgeConfigSpec.BooleanValue CARD_BACKGROUND = BUILDER
            .comment("Draw a panel behind each recipe in the recipe popup.")
            .define("cardBackground", true);
    private static final ForgeConfigSpec.BooleanValue CUSTOM_GRID = BUILDER
            .comment("Use the columns and rows below for the item browser grid and recipe ingredients.")
            .define("customIngredientGrid", false);
    private static final ForgeConfigSpec.IntValue INGREDIENT_COLUMNS = BUILDER
            .comment("Columns of ingredient slots when the custom grid is on.")
            .defineInRange("ingredientColumns", 3, 1, 30);
    private static final ForgeConfigSpec.IntValue INGREDIENT_ROWS = BUILDER
            .comment("Rows of ingredient slots when the custom grid is on (columns widen if the recipe needs more room).")
            .defineInRange("ingredientRows", 3, 1, 30);
    private static final ForgeConfigSpec.IntValue RECIPE_X = BUILDER.comment("Left edge of the recipe popup; -1 centers it.")
            .defineInRange("recipePopupX", -1, -1, 10000);
    private static final ForgeConfigSpec.IntValue RECIPE_Y = BUILDER.comment("Top edge of the recipe popup; -1 centers it.")
            .defineInRange("recipePopupY", -1, -1, 10000);
    private static final ForgeConfigSpec.IntValue SETTINGS_X = BUILDER.comment("Left edge of the settings popup; -1 centers it.")
            .defineInRange("settingsPopupX", -1, -1, 10000);
    private static final ForgeConfigSpec.IntValue SETTINGS_Y = BUILDER.comment("Top edge of the settings popup; -1 centers it.")
            .defineInRange("settingsPopupY", -1, -1, 10000);
    private static final ForgeConfigSpec.ConfigValue<String> SORT_ORDER = BUILDER
            .comment("How the item grid is ordered: creative (by creative tab), name, or mod. Allowed values: creative, name, mod.")
            .define("sortOrder", "creative", value -> value instanceof String text && java.util.List.of("creative", "name", "mod").contains(text));
    private static final ForgeConfigSpec.ConfigValue<String> PROJECT_ITEM = BUILDER
            .comment("Item id of the Master Project (empty for none).")
            .define("projectItem", "");
    private static final ForgeConfigSpec.ConfigValue<String> PROJECT_RECIPE = BUILDER
            .comment("Recipe id the Master Project must use for its own item (empty for the best choice).")
            .define("projectRecipe", "");
    private static final ForgeConfigSpec.IntValue PROJECT_COUNT = BUILDER
            .comment("How many of the project item to make.")
            .defineInRange("projectCount", 1, 1, 9999);

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    private BeiConfig() {
    }

    public static boolean showBrowser() {
        return !SPEC.isLoaded() || SHOW_BROWSER.get();
    }

    public static void setShowBrowser(boolean value) {
        set(SHOW_BROWSER, value);
    }

    public static boolean tagTray() {
        return SPEC.isLoaded() && TAG_TRAY.get();
    }

    public static void setTagTray(boolean value) {
        set(TAG_TRAY, value);
    }

    public static Corner hudCorner() {
        return SPEC.isLoaded() ? HUD_CORNER.get() : Corner.TOP_RIGHT;
    }

    public static void setHudCorner(Corner value) {
        set(HUD_CORNER, value);
    }

    public static boolean hudVisible() {
        return !SPEC.isLoaded() || HUD_VISIBLE.get();
    }

    public static void setHudVisible(boolean value) {
        set(HUD_VISIBLE, value);
    }

    public static boolean countEnderChest() {
        return SPEC.isLoaded() && ENDER_CHEST.get();
    }

    public static void setCountEnderChest(boolean value) {
        set(ENDER_CHEST, value);
    }

    public static boolean itemVariants() {
        return SPEC.isLoaded() && ITEM_VARIANTS.get();
    }

    public static void setItemVariants(boolean value) {
        set(ITEM_VARIANTS, value);
    }

    public static CheatTarget cheatTarget() {
        return SPEC.isLoaded() ? CHEAT_TARGET.get() : CheatTarget.CURSOR;
    }

    public static void setCheatTarget(CheatTarget value) {
        set(CHEAT_TARGET, value);
    }

    public static String theme() {
        return SPEC.isLoaded() ? THEME.get() : "bei:dark";
    }

    public static void setTheme(String id) {
        set(THEME, id);
    }

    public static double listOpacity() {
        return SPEC.isLoaded() ? LIST_OPACITY.get() : 0.95;
    }

    /** Sets the list opacity without writing the file, so a slider can call it every frame; call {@link #save} after. */
    public static void setListOpacity(double value) {
        if (SPEC.isLoaded()) {
            LIST_OPACITY.set(Math.max(0.0, Math.min(1.0, value)));
        }
    }

    public static double viewerOpacity() {
        return SPEC.isLoaded() ? VIEWER_OPACITY.get() : 0.95;
    }

    /** Sets the viewer opacity without writing the file, so a slider can call it every frame; call {@link #save} after. */
    public static void setViewerOpacity(double value) {
        if (SPEC.isLoaded()) {
            VIEWER_OPACITY.set(Math.max(0.0, Math.min(1.0, value)));
        }
    }

    public static boolean usePages() {
        return SPEC.isLoaded() && USE_PAGES.get();
    }

    public static void setUsePages(boolean value) {
        set(USE_PAGES, value);
    }

    public static void save() {
        if (SPEC.isLoaded()) {
            SPEC.save();
        }
    }

    public static boolean slotBackground() {
        return !SPEC.isLoaded() || SLOT_BACKGROUND.get();
    }

    public static void setSlotBackground(boolean value) {
        set(SLOT_BACKGROUND, value);
    }

    public static boolean cardBackground() {
        return !SPEC.isLoaded() || CARD_BACKGROUND.get();
    }

    public static void setCardBackground(boolean value) {
        set(CARD_BACKGROUND, value);
    }

    public static boolean customGrid() {
        return SPEC.isLoaded() && CUSTOM_GRID.get();
    }

    public static void setCustomGrid(boolean value) {
        set(CUSTOM_GRID, value);
    }

    public static int ingredientColumns() {
        return SPEC.isLoaded() ? INGREDIENT_COLUMNS.get() : 3;
    }

    public static void setIngredientColumns(int value) {
        set(INGREDIENT_COLUMNS, Math.max(1, Math.min(30, value)));
    }

    public static int ingredientRows() {
        return SPEC.isLoaded() ? INGREDIENT_ROWS.get() : 3;
    }

    public static void setIngredientRows(int value) {
        set(INGREDIENT_ROWS, Math.max(1, Math.min(30, value)));
    }

    /** Saved top-left of a popup ("recipe" or "settings"), or {-1, -1} for centered. */
    public static int[] windowPos(String name) {
        if (!SPEC.isLoaded()) {
            return new int[] {-1, -1};
        }
        return name.equals("recipe") ? new int[] {RECIPE_X.get(), RECIPE_Y.get()} : new int[] {SETTINGS_X.get(), SETTINGS_Y.get()};
    }

    public static void setWindowPos(String name, int x, int y) {
        if (!SPEC.isLoaded()) {
            return;
        }
        if (name.equals("recipe")) {
            RECIPE_X.set(x);
            RECIPE_Y.set(y);
        } else {
            SETTINGS_X.set(x);
            SETTINGS_Y.set(y);
        }
        SPEC.save();
    }

    public static boolean isLoaded() {
        return SPEC.isLoaded();
    }

    /** How the item grid is ordered: creative, name or mod. */
    public static String sortOrder() {
        return SPEC.isLoaded() ? SORT_ORDER.get() : "creative";
    }

    public static void setSortOrder(String value) {
        set(SORT_ORDER, value);
    }

    public static String projectItem() {
        return SPEC.isLoaded() ? PROJECT_ITEM.get() : "";
    }

    public static int projectCount() {
        return SPEC.isLoaded() ? PROJECT_COUNT.get() : 1;
    }

    public static String projectRecipe() {
        return SPEC.isLoaded() ? PROJECT_RECIPE.get() : "";
    }

    public static void setProject(String itemId, int count, String recipeId) {
        if (SPEC.isLoaded()) {
            PROJECT_ITEM.set(itemId);
            PROJECT_RECIPE.set(recipeId);
            PROJECT_COUNT.set(Math.max(1, Math.min(9999, count)));
            SPEC.save();
        }
    }

    private static <T> void set(ForgeConfigSpec.ConfigValue<T> value, T newValue) {
        if (SPEC.isLoaded()) {
            value.set(newValue);
            SPEC.save();
        }
    }
}
