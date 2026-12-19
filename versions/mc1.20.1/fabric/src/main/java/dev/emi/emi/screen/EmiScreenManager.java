package dev.emi.emi.screen;

import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.EmiStackInteraction;
import dev.emi.emi.screen.widget.EmiSearchWidget;
import java.util.function.Function;

public final class EmiScreenManager {
    public static int lastMouseX;
    public static int lastMouseY;
    public static EmiSearchWidget search;
    private EmiScreenManager() {}
    public static EmiStackInteraction getHoveredStack(int x, int y, boolean notClick) {
        return new EmiStackInteraction(EmiStack.EMPTY, null, false);
    }
    public static boolean stackInteraction(EmiStackInteraction stack, Function<Object, Boolean> fn) { return false; }
}
