package dev.emi.emi.input;

import net.minecraft.client.gui.screens.Screen;

public final class EmiInput {
    private EmiInput() {}
    public static boolean isShiftDown() { return Screen.hasShiftDown(); }
}
