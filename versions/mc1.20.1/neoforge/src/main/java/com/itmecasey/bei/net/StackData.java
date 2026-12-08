package com.itmecasey.bei.net;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * An item stack, with its tag, as a block of bytes for cheat mode's give request. The block is
 * capped, and anything that cannot be read gives {@code null}: the caller then falls back to the
 * plain item.
 */
public final class StackData {
    /** Largest block the server accepts; real stacks (potions, books with several enchantments) are a few hundred bytes. */
    public static final int MAX_BYTES = 8192;

    private StackData() {
    }

    /** The stack as bytes, or null when it is empty, too large or cannot be written. */
    public static byte @Nullable [] encode(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            NbtIo.write(stack.save(new CompoundTag()), new DataOutputStream(out));
            return out.size() > MAX_BYTES ? null : out.toByteArray();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** The stack from bytes, or null when the block is empty, too large or malformed. */
    public static @Nullable ItemStack decode(byte @Nullable [] data) {
        if (data == null || data.length == 0 || data.length > MAX_BYTES) {
            return null;
        }
        try {
            CompoundTag tag = NbtIo.read(new DataInputStream(new ByteArrayInputStream(data)), new NbtAccounter(MAX_BYTES * 4L));
            ItemStack stack = ItemStack.of(tag);
            return stack.isEmpty() ? null : stack;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
