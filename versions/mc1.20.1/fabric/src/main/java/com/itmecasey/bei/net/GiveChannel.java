package com.itmecasey.bei.net;

import com.itmecasey.bei.Bei;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/** Cheat mode's request to the server on Fabric 1.20.1. */
public final class GiveChannel {
    private static final ResourceLocation GIVE = Bei.id("give");
    private static final ResourceLocation GIVE_STACK = Bei.id("give_stack");
    private static final ResourceLocation DELETE_CARRIED = Bei.id("delete_carried");

    private GiveChannel() {}

    public static void registerServer() {
        ServerPlayNetworking.registerGlobalReceiver(GIVE, (server, player, handler, buf, responseSender) -> {
            String item = buf.readUtf(256);
            int amount = buf.readVarInt();
            int containerId = buf.readVarInt();
            int slot = buf.readVarInt() - 1;
            server.execute(() -> handle(player, item, amount, containerId, slot, null));
        });
        ServerPlayNetworking.registerGlobalReceiver(DELETE_CARRIED, (server, player, handler, buf, responseSender) ->
            server.execute(() -> { if (allowed(player)) { player.containerMenu.setCarried(ItemStack.EMPTY); player.containerMenu.broadcastChanges(); } }));
        ServerPlayNetworking.registerGlobalReceiver(GIVE_STACK, (server, player, handler, buf, responseSender) -> {
            String item = buf.readUtf(256);
            int amount = buf.readVarInt();
            int containerId = buf.readVarInt();
            int slot = buf.readVarInt() - 1;
            byte[] data = buf.readByteArray(StackData.MAX_BYTES);
            server.execute(() -> {
                if (allowed(player)) handle(player, item, amount, containerId, slot, StackData.decode(data));
            });
        });
    }

    public static boolean isRemotePresent(net.minecraft.network.Connection connection) {
        return ClientAccess.canSendGive();
    }

    public static boolean hasDeleteChannel(net.minecraft.network.Connection connection) {
        var game = net.minecraft.client.Minecraft.getInstance();
        return game.getSingleplayerServer() != null || ClientPlayNetworking.canSend(DELETE_CARRIED);
    }
    public static void deleteCarried() { ClientAccess.send(DELETE_CARRIED, PacketByteBufs.empty()); }
    public static void toInventory(ItemStack stack, int amount) { send(stack, amount, 0, -1); }
    public static void toSlot(ItemStack stack, int amount, int containerId, int slot) { send(stack, amount, containerId, slot); }

    private static void send(ItemStack stack, int amount, int containerId, int slot) {
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        byte[] data = !ItemStack.isSameItemSameTags(stack, stack.getItem().getDefaultInstance()) && ClientAccess.hasStackChannel()
                ? StackData.encode(stack) : null;
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeUtf(id);
        buf.writeVarInt(amount);
        buf.writeVarInt(containerId);
        buf.writeVarInt(slot + 1);
        if (data != null) {
            buf.writeByteArray(data);
            ClientAccess.send(GIVE_STACK, buf);
            return;
        }
        ClientAccess.send(GIVE, buf);
    }

    private static final class ClientAccess {
        static boolean canSendGive() {
            var game = net.minecraft.client.Minecraft.getInstance();
            return game.getSingleplayerServer() != null || ClientPlayNetworking.canSend(GIVE);
        }
        static boolean hasStackChannel() {
            var game = net.minecraft.client.Minecraft.getInstance();
            return game.getSingleplayerServer() != null || ClientPlayNetworking.canSend(GIVE_STACK);
        }
        static void send(ResourceLocation ch, FriendlyByteBuf buf) { ClientPlayNetworking.send(ch, buf); }
    }

    private static boolean allowed(ServerPlayer player) {
        var server = player.getServer();
        return server != null && (player.isCreative() || player.hasPermissions(2)
                || (server.isSingleplayer() && !server.isPublished()));
    }

    private static void handle(ServerPlayer player, String itemId, int wanted, int containerId, int slotIndex, @Nullable ItemStack template) {
        if (player == null || !allowed(player)) return;
        ResourceLocation id = ResourceLocation.tryParse(itemId);
        Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        if (item == null || item == Items.AIR) return;
        ItemStack stack = template != null && template.getItem() == item ? template.copy() : item.getDefaultInstance();
        int max = stack.getMaxStackSize();
        int amount = Math.max(1, Math.min(wanted, max));
        AbstractContainerMenu menu = player.containerMenu;
        stack.setCount(amount);
        if (slotIndex < 0) {
            if (!player.getInventory().add(stack) || !stack.isEmpty()) {
                player.displayClientMessage(Component.translatable("bei.cheat.full"), true);
            }
        } else {
            if (menu.containerId != containerId || slotIndex >= menu.slots.size()) return;
            Slot slot = menu.getSlot(slotIndex);
            if (!slot.mayPlace(stack)) return;
            int limit = Math.min(max, slot.getMaxStackSize(stack));
            ItemStack existing = slot.getItem();
            if (existing.isEmpty()) {
                stack.setCount(Math.min(amount, limit));
                slot.set(stack);
            } else if (ItemStack.isSameItemSameTags(existing, stack)) {
                ItemStack grown = existing.copy();
                grown.setCount(Math.min(limit, existing.getCount() + amount));
                slot.set(grown);
            } else return;
        }
        menu.broadcastChanges();
    }
}
