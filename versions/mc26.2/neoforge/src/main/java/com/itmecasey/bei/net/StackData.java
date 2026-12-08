package com.itmecasey.bei.net;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * An item stack, with its data components, as a block of bytes for cheat mode's give request. The
 * game's own stack codec writes it, so a mod's components travel the way they do on any server.
 * The block is capped, and anything that cannot be read gives {@code null}: the caller then falls
 * back to the plain item.
 */
public final class StackData {
    /** Largest block the server accepts; real stacks (parts, potions, books with several enchantments) are a few hundred bytes. */
    public static final int MAX_BYTES = 8192;

    private StackData() {
    }

    /** The stack as bytes, or null when it is empty, too large or cannot be written. */
    public static byte @Nullable [] encode(ItemStack stack, RegistryAccess access) {
        if (stack.isEmpty()) {
            return null;
        }
        try {
            ByteBuf raw = Unpooled.buffer();
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(raw, access);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, stack);
            if (raw.readableBytes() > MAX_BYTES) {
                return null;
            }
            byte[] bytes = new byte[raw.readableBytes()];
            raw.readBytes(bytes);
            return bytes;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The stack from bytes, or null when the block is empty, too large, malformed or has bytes left over. */
    public static @Nullable ItemStack decode(byte @Nullable [] data, RegistryAccess access) {
        if (data == null || data.length == 0 || data.length > MAX_BYTES) {
            return null;
        }
        try {
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(data), access);
            ItemStack stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
            return buf.readableBytes() == 0 && !stack.isEmpty() ? stack : null;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
