package dev.emi.emi.runtime;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

public class EmiDrawContext {
    private final GuiGraphics raw;
    private EmiDrawContext(GuiGraphics raw) { this.raw = raw; }
    public static EmiDrawContext wrap(GuiGraphics raw) { return new EmiDrawContext(raw); }
    public GuiGraphics raw() { return raw; }
    public PoseStack matrices() { return raw.pose(); }
    public void push() { raw.pose().pushPose(); }
    public void pop() { raw.pose().popPose(); }
    public void enableDepthTest() { RenderSystem.enableDepthTest(); }
    public void disableDepthTest() { RenderSystem.disableDepthTest(); }
    public void setColor(float r, float g, float b, float a) { raw.setColor(r, g, b, a); }
    public void resetColor() { raw.setColor(1F, 1F, 1F, 1F); }
    public void fill(int x, int y, int width, int height, int color) { raw.fill(x, y, x + width, y + height, color); }
    public void drawText(FormattedCharSequence text, int x, int y, int color) {
        raw.drawString(Minecraft.getInstance().font, text, x, y, color, false);
    }
    public void drawTextWithShadow(FormattedCharSequence text, int x, int y, int color) {
        raw.drawString(Minecraft.getInstance().font, text, x, y, color, true);
    }
    public void drawTexture(ResourceLocation texture, int x, int y, int width, int height, float u, float v, int regionW, int regionH, int texW, int texH) {
        raw.blit(texture, x, y, width, height, u, v, regionW, regionH, texW, texH);
    }
    public void drawTexture(ResourceLocation texture, int x, int y, int u, int v, int width, int height) {
        raw.blit(texture, x, y, u, v, width, height);
    }
}
