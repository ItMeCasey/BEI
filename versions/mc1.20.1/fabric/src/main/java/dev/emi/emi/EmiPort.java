package dev.emi.emi;

import dev.emi.emi.api.stack.Comparison;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.crafting.Recipe;

public final class EmiPort {
    private EmiPort() {}

    public static Comparison compareStrict() {
        return Comparison.compareNbt();
    }

    public static CompoundTag emptyExtraData() {
        return new CompoundTag();
    }

    public static Recipe<?> getRecipe(ResourceLocation id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || id == null) return null;
        return mc.level.getRecipeManager().byKey(id).orElse(null);
    }

    public static ResourceLocation id(String id) {
        return ResourceLocation.tryParse(id);
    }

    public static ResourceLocation id(String namespace, String path) {
        return new ResourceLocation(namespace, path);
    }

    public static MutableComponent literal(String text, ChatFormatting formatting) {
        return Component.literal(text).withStyle(formatting);
    }

    public static MutableComponent literal(String text, ChatFormatting... formatting) {
        return Component.literal(text).withStyle(formatting);
    }

    public static FormattedCharSequence ordered(Component text) {
        return text == null ? FormattedCharSequence.EMPTY : text.getVisualOrderText();
    }

    public static void setPositionTexShader() {
        // No-op in GuiGraphics shim.
    }

    public static MutableComponent translatable(String key) {
        return Component.translatable(key);
    }

    public static MutableComponent translatable(String key, Object... args) {
        return Component.translatable(key, args);
    }
}
