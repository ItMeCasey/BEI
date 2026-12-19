package com.itmecasey.bei.net;

import com.itmecasey.bei.Bei;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import org.jetbrains.annotations.Nullable;

/**
 * Cheat mode's request to the server: put this item in my inventory, or in this slot of the open
 * screen. Nothing is ever spawned in the world. The server only agrees for players in creative
 * mode, with game master permission, or alone in their own singleplayer world, so cheat mode needs
 * no commands but cannot be used by someone who is not allowed to cheat.
 */
public final class GiveChannel {
    private static SimpleChannel channel;
    private static SimpleChannel stackChannel;
    private static SimpleChannel deleteChannel;

    /** Client to server: {@code amount} of the item, into a slot of the open menu ({@code slot} -1 means anywhere in the inventory). */
    private record Give(String item, int amount, int containerId, int slot) {
    }

    /** Client to server: like {@link Give}, plus the clicked stack with its data as a capped block of bytes (see {@link StackData}). */
    private record DeleteCarried() {}

    private record GiveStack(String item, int amount, int containerId, int slot, byte[] data) {
    }

    private GiveChannel() {
    }

    public static void register() {
        String protocol = "2";
        channel = NetworkRegistry.newSimpleChannel(Bei.id("give"), () -> protocol,
                NetworkRegistry.acceptMissingOr(protocol), NetworkRegistry.acceptMissingOr(protocol));
        channel.messageBuilder(Give.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((give, buf) -> {
                    buf.writeUtf(give.item());
                    buf.writeVarInt(give.amount());
                    buf.writeVarInt(give.containerId());
                    buf.writeVarInt(give.slot() + 1);
                })
                .decoder(buf -> new Give(buf.readUtf(256), buf.readVarInt(), buf.readVarInt(), buf.readVarInt() - 1))
                .consumerMainThread((give, context) -> {
                    handle(context.get().getSender(), give);
                    context.get().setPacketHandled(true);
                })
                .add();

        String stackProtocol = "1";
        stackChannel = NetworkRegistry.newSimpleChannel(Bei.id("give_stack"), () -> stackProtocol,
                NetworkRegistry.acceptMissingOr(stackProtocol), NetworkRegistry.acceptMissingOr(stackProtocol));
        stackChannel.messageBuilder(GiveStack.class, 1, NetworkDirection.PLAY_TO_SERVER)
                .encoder((give, buf) -> {
                    buf.writeUtf(give.item());
                    buf.writeVarInt(give.amount());
                    buf.writeVarInt(give.containerId());
                    buf.writeVarInt(give.slot() + 1);
                    buf.writeByteArray(give.data());
                })
                .decoder(buf -> new GiveStack(buf.readUtf(256), buf.readVarInt(), buf.readVarInt(), buf.readVarInt() - 1, buf.readByteArray(StackData.MAX_BYTES)))
                .consumerMainThread((give, context) -> {
                    onGiveStack(context.get().getSender(), give);
                    context.get().setPacketHandled(true);
                })
                .add();

        String delProtocol = "1";
        deleteChannel = NetworkRegistry.newSimpleChannel(Bei.id("delete_carried"), () -> delProtocol,
                NetworkRegistry.acceptMissingOr(delProtocol), NetworkRegistry.acceptMissingOr(delProtocol));
        deleteChannel.messageBuilder(DeleteCarried.class, 2, NetworkDirection.PLAY_TO_SERVER)
                .encoder((msg, buf) -> {})
                .decoder(buf -> new DeleteCarried())
                .consumerMainThread((msg, context) -> {
                    ServerPlayer player = context.get().getSender();
                    if (player != null && allowed(player)) {
                        player.containerMenu.setCarried(ItemStack.EMPTY);
                        player.containerMenu.broadcastChanges();
                    }
                    context.get().setPacketHandled(true);
                })
                .add();
    }

    private static void onGiveStack(ServerPlayer player, GiveStack give) {
        if (player != null && allowed(player)) {
            handle(player, give.item(), give.amount(), give.containerId(), give.slot(), StackData.decode(give.data()));
        }
    }

    /** Whether the server on the other end of this connection has BEI's give channel. */
    public static boolean isRemotePresent(net.minecraft.network.Connection connection) {
        return channel != null && channel.isRemotePresent(connection);
    }

    /** Asks for items in the inventory (called by the client). */
    public static boolean hasDeleteChannel(net.minecraft.network.Connection connection) {
        return deleteChannel != null && deleteChannel.isRemotePresent(connection);
    }

    public static void deleteCarried() {
        if (deleteChannel != null) deleteChannel.sendToServer(new DeleteCarried());
    }

    public static void toInventory(ItemStack stack, int amount) {
        send(stack, amount, 0, -1);
    }

    /** Asks for items in one slot of the open menu (called by the client). */
    public static void toSlot(ItemStack stack, int amount, int containerId, int slot) {
        send(stack, amount, containerId, slot);
    }

    private static void send(ItemStack stack, int amount, int containerId, int slot) {
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        // An entry that is just the item's default stack goes the old way, and so does one the server cannot take.
        byte[] data = !ItemStack.isSameItemSameTags(stack, stack.getItem().getDefaultInstance()) && stackChannel != null && ClientAccess.hasStackChannel()
                ? StackData.encode(stack) : null;
        if (data != null) {
            stackChannel.send(PacketDistributor.SERVER.noArg(), new GiveStack(id, amount, containerId, slot, data));
            return;
        }
        if (channel != null) {
            channel.send(PacketDistributor.SERVER.noArg(), new Give(id, amount, containerId, slot));
        }
    }

    /** Kept apart so a dedicated server never loads the client class. */
    private static final class ClientAccess {
        /** The server announced the give-with-data message (a singleplayer world always has it). */
        static boolean hasStackChannel() {
            return net.minecraft.client.Minecraft.getInstance().getSingleplayerServer() != null
                    || (net.minecraft.client.Minecraft.getInstance().getConnection() != null
                    && stackChannel.isRemotePresent(net.minecraft.client.Minecraft.getInstance().getConnection().getConnection()));
        }
    }

    /** Creative players, game masters, and the owner of a private singleplayer world (cheat mode is their own switch). */
    private static boolean allowed(ServerPlayer player) {
        var server = player.getServer();
        return player.isCreative() || player.hasPermissions(2)
                || (server.isSingleplayer() && !server.isPublished());
    }

    private static void handle(ServerPlayer player, Give give) {
        handle(player, give.item(), give.amount(), give.containerId(), give.slot(), null);
    }

    /** {@code template} is the clicked entry's stack (with its data) when the client sent it; null gives the plain item. */
    private static void handle(ServerPlayer player, String itemId, int wanted, int containerId, int slotIndex, @Nullable ItemStack template) {
        if (player == null || !allowed(player)) {
            return;
        }
        ResourceLocation id = ResourceLocation.tryParse(itemId);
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
                player.displayClientMessage(Component.translatable("bei.cheat.full"), true);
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
            } else if (ItemStack.isSameItemSameTags(existing, stack)) {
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
