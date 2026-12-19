package com.itmecasey.bei;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/** Client settings, stored in {@code config/bei-client.toml}: standalone TOML reader/writer for Fabric. */
public final class BeiConfig {
    /** Which screen corner the project HUD hangs from. */
    public enum Corner {
        TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT
    }

    /** Where cheat-mode items go. */
    public enum CheatTarget {
        CURSOR, INVENTORY
    }

    private static volatile boolean loaded;
    private static Path configFile;

    private static boolean showBrowser = true;
    private static boolean tagTray = false;
    private static Corner hudCorner = Corner.TOP_RIGHT;
    private static boolean hudVisible = true;
    private static boolean countEnderChest = false;
    private static boolean itemVariants = true;
    private static CheatTarget cheatTarget = CheatTarget.CURSOR;
    private static String theme = "bei:dark";
    private static double listOpacity = 0.95;
    private static double viewerOpacity = 0.95;
    private static boolean usePages = false;
    private static boolean slotBackground = true;
    private static boolean cardBackground = true;
    private static boolean customGrid = false;
    private static int ingredientColumns = 3;
    private static int ingredientRows = 3;
    private static int recipePopupX = -1;
    private static int recipePopupY = -1;
    private static int settingsPopupX = -1;
    private static int settingsPopupY = -1;
    private static String sortOrder = "creative";
    private static String projectItem = "";
    private static String projectRecipe = "";
    private static int projectCount = 1;

    private BeiConfig() {
    }

    private static Path file() {
        if (configFile == null) {
            configFile = FabricLoader.getInstance().getConfigDir().resolve("bei-client.toml");
        }
        return configFile;
    }

    public static synchronized void load() {
        Path path = file();
        if (Files.exists(path)) {
            try {
                Map<String, String> values = parse(Files.readString(path, StandardCharsets.UTF_8));
                showBrowser = bool(values, "showBrowser", showBrowser);
                tagTray = bool(values, "tagTray", tagTray);
                hudCorner = enumVal(values, "hudCorner", Corner.class, hudCorner);
                hudVisible = bool(values, "hudVisible", hudVisible);
                countEnderChest = bool(values, "countEnderChest", countEnderChest);
                itemVariants = bool(values, "itemVariants", itemVariants);
                cheatTarget = enumVal(values, "cheatTarget", CheatTarget.class, cheatTarget);
                theme = str(values, "theme", theme);
                listOpacity = clamp(dbl(values, "listOpacity", listOpacity), 0.0, 1.0);
                viewerOpacity = clamp(dbl(values, "viewerOpacity", viewerOpacity), 0.0, 1.0);
                usePages = bool(values, "usePages", usePages);
                slotBackground = bool(values, "slotBackground", slotBackground);
                cardBackground = bool(values, "cardBackground", cardBackground);
                customGrid = bool(values, "customIngredientGrid", customGrid);
                ingredientColumns = clamp(integer(values, "ingredientColumns", ingredientColumns), 1, 30);
                ingredientRows = clamp(integer(values, "ingredientRows", ingredientRows), 1, 30);
                recipePopupX = clamp(integer(values, "recipePopupX", recipePopupX), -1, 10000);
                recipePopupY = clamp(integer(values, "recipePopupY", recipePopupY), -1, 10000);
                settingsPopupX = clamp(integer(values, "settingsPopupX", settingsPopupX), -1, 10000);
                settingsPopupY = clamp(integer(values, "settingsPopupY", settingsPopupY), -1, 10000);
                String sort = str(values, "sortOrder", sortOrder);
                sortOrder = List.of("creative", "name", "mod").contains(sort) ? sort : "creative";
                projectItem = str(values, "projectItem", projectItem);
                projectRecipe = str(values, "projectRecipe", projectRecipe);
                projectCount = clamp(integer(values, "projectCount", projectCount), 1, 9999);
            } catch (IOException | RuntimeException e) {
                Bei.LOGGER.warn("Could not read bei-client.toml; using defaults", e);
            }
        }
        loaded = true;
        if (!Files.exists(path)) {
            save();
        }
    }

    public static synchronized void save() {
        if (!loaded) {
            return;
        }
        try {
            Path path = file();
            Files.createDirectories(path.getParent());
            StringBuilder out = new StringBuilder();
            out.append("# Show the item browser along the right edge of inventory screens.\n");
            out.append("showBrowser = ").append(showBrowser).append('\n');
            out.append("# Show the strip of category icons that apply a filter with one click.\n");
            out.append("tagTray = ").append(tagTray).append('\n');
            out.append("# Which corner of the screen the Master Project HUD is pinned to.\n");
            out.append("hudCorner = \"").append(hudCorner.name()).append("\"\n");
            out.append("# Show the Master Project HUD while a project is set.\n");
            out.append("hudVisible = ").append(hudVisible).append('\n');
            out.append("# Count items in your ender chest as already owned when tracking a project.\n");
            out.append("countEnderChest = ").append(countEnderChest).append('\n');
            out.append("# List variants of an item as separate entries in the item browser.\n");
            out.append("itemVariants = ").append(itemVariants).append('\n');
            out.append("# Where cheat mode puts clicked items: CURSOR or INVENTORY.\n");
            out.append("cheatTarget = \"").append(cheatTarget.name()).append("\"\n");
            out.append("# Color theme: bei:dark, bei:light, or a datapack theme id.\n");
            out.append("theme = \"").append(escape(theme)).append("\"\n");
            out.append("# How solid the backdrop of the item browser and bookmarks panels is (0 to 1).\n");
            out.append("listOpacity = ").append(listOpacity).append('\n');
            out.append("# How solid the backdrop of viewers and popups is (0 to 1).\n");
            out.append("viewerOpacity = ").append(viewerOpacity).append('\n');
            out.append("# Use page buttons and page scrolling instead of continuous scrolling.\n");
            out.append("usePages = ").append(usePages).append('\n');
            out.append("# Draw a dark box behind each item slot in the recipe popup.\n");
            out.append("slotBackground = ").append(slotBackground).append('\n');
            out.append("# Draw a panel behind each recipe in the recipe popup.\n");
            out.append("cardBackground = ").append(cardBackground).append('\n');
            out.append("# Use custom columns and rows for the item browser grid and recipe ingredients.\n");
            out.append("customIngredientGrid = ").append(customGrid).append('\n');
            out.append("ingredientColumns = ").append(ingredientColumns).append('\n');
            out.append("ingredientRows = ").append(ingredientRows).append('\n');
            out.append("recipePopupX = ").append(recipePopupX).append('\n');
            out.append("recipePopupY = ").append(recipePopupY).append('\n');
            out.append("settingsPopupX = ").append(settingsPopupX).append('\n');
            out.append("settingsPopupY = ").append(settingsPopupY).append('\n');
            out.append("# Allowed values: creative, name, mod.\n");
            out.append("sortOrder = \"").append(escape(sortOrder)).append("\"\n");
            out.append("projectItem = \"").append(escape(projectItem)).append("\"\n");
            out.append("projectRecipe = \"").append(escape(projectRecipe)).append("\"\n");
            out.append("projectCount = ").append(projectCount).append('\n');
            Files.writeString(path, out.toString(), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            Bei.LOGGER.warn("Could not save bei-client.toml", e);
        }
    }

    private static Map<String, String> parse(String text) {
        Map<String, String> map = new LinkedHashMap<>();
        for (String rawLine : text.split("\\r?\\n")) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("[")) {
                continue;
            }
            int eq = line.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String key = line.substring(0, eq).trim();
            String val = line.substring(eq + 1).trim();
            if (val.startsWith("\"") && val.endsWith("\"") && val.length() >= 2) {
                val = val.substring(1, val.length() - 1).replace("\\\"", "\"").replace("\\\\", "\\");
            }
            map.put(key, val);
        }
        return map;
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String str(Map<String, String> map, String key, String fallback) {
        return map.getOrDefault(key, fallback);
    }

    private static boolean bool(Map<String, String> map, String key, boolean fallback) {
        String v = map.get(key);
        return v == null ? fallback : Boolean.parseBoolean(v);
    }

    private static int integer(Map<String, String> map, String key, int fallback) {
        String v = map.get(key);
        if (v == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static double dbl(Map<String, String> map, String key, double fallback) {
        String v = map.get(key);
        if (v == null) {
            return fallback;
        }
        try {
            return Double.parseDouble(v);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static <E extends Enum<E>> E enumVal(Map<String, String> map, String key, Class<E> type, E fallback) {
        String v = map.get(key);
        if (v == null) {
            return fallback;
        }
        try {
            return Enum.valueOf(type, v.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    public static boolean showBrowser() {
        return !loaded || showBrowser;
    }

    public static void setShowBrowser(boolean value) {
        showBrowser = value;
        save();
    }

    public static boolean tagTray() {
        return loaded && tagTray;
    }

    public static void setTagTray(boolean value) {
        tagTray = value;
        save();
    }

    public static Corner hudCorner() {
        return loaded ? hudCorner : Corner.TOP_RIGHT;
    }

    public static void setHudCorner(Corner value) {
        hudCorner = value == null ? Corner.TOP_RIGHT : value;
        save();
    }

    public static boolean hudVisible() {
        return !loaded || hudVisible;
    }

    public static void setHudVisible(boolean value) {
        hudVisible = value;
        save();
    }

    public static boolean countEnderChest() {
        return loaded && countEnderChest;
    }

    public static void setCountEnderChest(boolean value) {
        countEnderChest = value;
        save();
    }

    public static boolean itemVariants() {
        return loaded && itemVariants;
    }

    public static void setItemVariants(boolean value) {
        itemVariants = value;
        save();
    }

    public static CheatTarget cheatTarget() {
        return loaded ? cheatTarget : CheatTarget.CURSOR;
    }

    public static void setCheatTarget(CheatTarget value) {
        cheatTarget = value == null ? CheatTarget.CURSOR : value;
        save();
    }

    public static String theme() {
        return loaded ? theme : "bei:dark";
    }

    public static void setTheme(String id) {
        theme = id == null ? "bei:dark" : id;
        save();
    }

    public static double listOpacity() {
        return loaded ? listOpacity : 0.95;
    }

    public static void setListOpacity(double value) {
        if (loaded) {
            listOpacity = clamp(value, 0.0, 1.0);
        }
    }

    public static double viewerOpacity() {
        return loaded ? viewerOpacity : 0.95;
    }

    public static void setViewerOpacity(double value) {
        if (loaded) {
            viewerOpacity = clamp(value, 0.0, 1.0);
        }
    }

    public static boolean usePages() {
        return loaded && usePages;
    }

    public static void setUsePages(boolean value) {
        usePages = value;
        save();
    }

    public static boolean slotBackground() {
        return !loaded || slotBackground;
    }

    public static void setSlotBackground(boolean value) {
        slotBackground = value;
        save();
    }

    public static boolean cardBackground() {
        return !loaded || cardBackground;
    }

    public static void setCardBackground(boolean value) {
        cardBackground = value;
        save();
    }

    public static boolean customGrid() {
        return loaded && customGrid;
    }

    public static void setCustomGrid(boolean value) {
        customGrid = value;
        save();
    }

    public static int ingredientColumns() {
        return loaded ? ingredientColumns : 3;
    }

    public static void setIngredientColumns(int value) {
        ingredientColumns = clamp(value, 1, 30);
        save();
    }

    public static int ingredientRows() {
        return loaded ? ingredientRows : 3;
    }

    public static void setIngredientRows(int value) {
        ingredientRows = clamp(value, 1, 30);
        save();
    }

    public static int[] windowPos(String name) {
        if (!loaded) {
            return new int[] {-1, -1};
        }
        return name.equals("recipe") ? new int[] {recipePopupX, recipePopupY} : new int[] {settingsPopupX, settingsPopupY};
    }

    public static void setWindowPos(String name, int x, int y) {
        if (!loaded) {
            return;
        }
        if (name.equals("recipe")) {
            recipePopupX = x;
            recipePopupY = y;
        } else {
            settingsPopupX = x;
            settingsPopupY = y;
        }
        save();
    }

    public static boolean isLoaded() {
        return loaded;
    }

    public static String sortOrder() {
        return loaded ? sortOrder : "creative";
    }

    public static void setSortOrder(String value) {
        if (value != null && List.of("creative", "name", "mod").contains(value)) {
            sortOrder = value;
            save();
        }
    }

    public static String projectItem() {
        return loaded ? projectItem : "";
    }

    public static int projectCount() {
        return loaded ? projectCount : 1;
    }

    public static String projectRecipe() {
        return loaded ? projectRecipe : "";
    }

    public static void setProject(String itemId, int count, String recipeId) {
        if (loaded) {
            projectItem = itemId == null ? "" : itemId;
            projectRecipe = recipeId == null ? "" : recipeId;
            projectCount = clamp(count, 1, 9999);
            save();
        }
    }
}
