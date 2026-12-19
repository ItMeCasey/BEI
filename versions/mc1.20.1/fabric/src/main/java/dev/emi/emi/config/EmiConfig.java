package dev.emi.emi.config;

import dev.emi.emi.input.EmiBind;

public final class EmiConfig {
    public static boolean appendModId = true;
    public static CheatMode cheatMode = CheatMode.FALSE;
    public static EmiBind defaultStack = new EmiBind();
    public static EmiBind favorite = new EmiBind();
    public static HelpLevel helpLevel = HelpLevel.NORMAL;
    public static boolean showCostPerBatch = false;
    public static boolean showHoverOverlay = true;
    public static boolean showRecipeIds = false;
    public static EmiBind viewRecipes = new EmiBind();
    private EmiConfig() {}
}
