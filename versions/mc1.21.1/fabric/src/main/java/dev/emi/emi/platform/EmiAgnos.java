package dev.emi.emi.platform;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.emi.emi.api.stack.FluidEmiStack;

public final class EmiAgnos {
    private EmiAgnos() {}
    public static boolean isFloatyFluid(FluidEmiStack stack) { return false; }
    public static void renderFluid(FluidEmiStack stack, PoseStack matrices, int x, int y, float delta, int xOff, int yOff, int width, int height) {}
}
