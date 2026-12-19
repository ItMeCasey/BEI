package dev.emi.emi.runtime;

import net.minecraft.tags.TagKey;

public record EmiTagKey<T>(TagKey<T> key) {
    public static <T> EmiTagKey<T> of(TagKey<T> key) { return new EmiTagKey<>(key); }
}
