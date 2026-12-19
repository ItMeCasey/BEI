package com.itmecasey.bei.net;

import com.itmecasey.bei.Bei;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/** Cheat mode's request to the server on Fabric. */
public final class GiveChannel {
    private record Give(String item, int amount, int containerId, int slot) implements CustomPacketPayload {
        static final CustomPacketPayload.Type<Give> TYPE = new CustomPacketPayload.Type<>(Bei.id("give"));
        static final StreamCodec<FriendlyByteBuf, Give> CODEC = StreamCodec.of(
                (buf, give) -> {
                    buf.writeUtf(give.item());
                    buf.writeVarInt(give.amount());
                    buf.writeVarInt(give.containerId());
                    buf.writeVarInt(give.slot() + 1);
                },
                buf -> new Give(buf.readUtf(256), buf.readVarInt(), buf.readVarInt(), buf.readVarInt() - 1));

        @Override
        public CustomPacketPayload.Type<Give> type() {
            return TYPE;
        }
    }

    private record DeleteCarried() implements CustomPacketPayload {
        static final CustomPacketPayload.Type<DeleteCarried> TYPE = new CustomPacketPayload.Type<>(Bei.id("delete_carried"));
        static final StreamCodec<FriendlyByteBuf, DeleteCarried> CODEC = StreamCodec.unit(new DeleteCarried());

        @Override
        public CustomPacketPayload.Type<DeleteCarried> type() {
            return TYPE;
        }
    }

    private record GiveStack(String item, int amount, int containerId, int slot, byte[] data) implements CustomPacketPayload {
        static final CustomPacketPayload.Type<GiveStack> TYPE = new CustomPacketPayload.Type<>(Bei.id("give_stack"));
        static final StreamCodec<FriendlyByteBuf, GiveStack> CODEC = StreamCodec.of(
                (buf, give) -> {
                    buf.writeUtf(give.item());
                    buf.writeVarInt(give.amount());
                    buf.writeVarInt(give.containerId());
                    buf.writeVarInt(give.slot() + 1);
                    buf.writeByteArray(give.data());
                },
                buf -> new GiveStack(buf.readUtf(256), buf.readVarInt(), buf.readVarInt(), buf.readVarInt() - 1,
                        buf.readByteArray(StackData.MAX_BYTES)));

        @Override
        public CustomPacketPayload.Type<GiveStack> type() {
            return TYPE;
        }
    }

    private GiveChannel() {
    }

    public static void registerPayload(PayloadTypeRegistry<RegistryFriendlyByteBuf> registry) {
        registry.register(Give.TYPE, Give.CODEC);
        registry.register(GiveStack.TYPE, GiveStack.CODEC);
        registry.register(DeleteCarried.TYPE, DeleteCarried.CODEC);
    }

    public static void registerServer() {
        ServerPlayNetworking.registerGlobalReceiver(Give.TYPE, (give, context) -> handle(context.player(), give));
        ServerPlayNetworking.registerGlobalReceiver(DeleteCarried.TYPE, (msg, context) -> {
            ServerPlayer player = context.player();
            if (allowed(player)) {
                player.containerMenu.setCarried(ItemStack.EMPTY);
                player.containerMenu.broadcastChanges();
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(GiveStack.TYPE, (give, context) -> {
            ServerPlayer player = context.player();
            if (allowed(player)) {
                handle(player, give.item(), give.amount(), give.containerId(), give.slot(),
                        StackData.decode(give.data(), player.level().registryAccess()));
            }
        });
    }

    public static boolean isRemotePresent(net.minecraft.network.Connection connection) {
        return Channels.isRemotePresent(connection, Give.TYPE);
    }

    public static boolean hasDeleteChannel(net.minecraft.network.Connection connection) {
        return Channels.isRemotePresent(connection, DeleteCarried.TYPE);
    }

    public static void deleteCarried() {
        ClientAccess.send(new DeleteCarried());
    }

    public static void toInventory(ItemStack stack, int amount) {
        send(stack, amount, 0, -1);
    }

    public static void toSlot(ItemStack stack, int amount, int containerId, int slot) {
        send(stack, amount, containerId, slot);
    }

    private static void send(ItemStack stack, int amount, int containerId, int slot) {
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        byte[] data = !ItemStack.isSameItemSameComponents(stack, stack.getItem().getDefaultInstance()) && ClientAccess.hasStackChannel()
                ? StackData.encode(stack, ClientAccess.registries()) : null;
        if (data != null) {
            ClientAccess.send(new GiveStack(id, amount, containerId, slot, data));
            return;
        }
        ClientAccess.send(new Give(id, amount, containerId, slot));
    }

    private static final class ClientAccess {
        static net.minecraft.core.RegistryAccess registries() {
            return net.minecraft.client.Minecraft.getInstance().level.registryAccess();
        }

        static boolean hasDeleteChannel() {
            net.minecraft.client.Minecraft game = net.minecraft.client.Minecraft.getInstance();
            return game.getSingleplayerServer() != null || ClientPlayNetworking.canSend(DeleteCarried.TYPE);
        }

        static boolean hasStackChannel() {
            net.minecraft.client.Minecraft game = net.minecraft.client.Minecraft.getInstance();
            return game.getSingleplayerServer() != null || ClientPlayNetworking.canSend(GiveStack.TYPE);
        }

        static void send(CustomPacketPayload payload) {
            ClientPlayNetworking.send(payload);
        }
    }

    private static boolean allowed(ServerPlayer player) {
        var server = player.level().getServer();
        return player.isCreative() || player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)
                || (server.isSingleplayer() && !server.isPublished());
    }

    private static void handle(ServerPlayer player, Give give) {
        handle(player, give.item(), give.amount(), give.containerId(), give.slot(), null);
    }

    private static void handle(ServerPlayer player, String itemId, int wanted, int containerId, int slotIndex, @Nullable ItemStack template) {
        if (player == null || !allowed(player)) {
            return;
        }
        Identifier id = Identifier.tryParse(itemId);
        Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        if (item == null || item == Items.AIR) {
            return;
        }
        ItemStack stack = template != null && template.getItem() == item ? template.copy() : item.getDefaultInstance();
        int max = stack.getMaxStackSize();
        int amount = Math.max(1, Math.min(wanted, max));
        AbstractContainerMenu menu = player.containerMenu;
        stack.setCount(amount);
        if (slotIndex < 0) {
            if (!player.getInventory().add(stack) || !stack.isEmpty()) {
                player.sendSystemMessage(Component.translatable("bei.cheat.full"), true);
            }
        } else {
            if (menu.containerId != containerId || slotIndex >= menu.slots.size()) {
                return;
            }
            Slot slot = menu.getSlot(slotIndex);
            if (!slot.mayPlace(stack)) {
                return;
            }
            int limit = Math.min(max, slot.getMaxStackSize(stack));
            ItemStack existing = slot.getItem();
            if (existing.isEmpty()) {
                stack.setCount(Math.min(amount, limit));
                slot.set(stack);
            } else if (ItemStack.isSameItemSameComponents(existing, stack)) {
                ItemStack grown = existing.copy();
                grown.setCount(Math.min(limit, existing.getCount() + amount));
                slot.set(grown);
            } else {
                return;
            }
        }
        menu.broadcastChanges();
    }
}
