package com.itmecasey.bei.net;

import com.itmecasey.bei.Bei;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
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
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.jetbrains.annotations.Nullable;

/**
 * Cheat mode's request to the server: put this item in my inventory, or in this slot of the open
 * screen. Nothing is ever spawned in the world. The server only agrees for players in creative
 * mode, with game master permission, or alone in their own singleplayer world, so cheat mode needs
 * no commands but cannot be used by someone who is not allowed to cheat.
 */
public final class GiveChannel {
    /** Client to server: {@code amount} of the item, into a slot of the open menu ({@code slot} -1 means anywhere in the inventory). */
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

    /** Client to server: like {@link Give}, plus the clicked stack with its data as a capped block of bytes (see {@link StackData}). */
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

    private record DeleteCarried() implements CustomPacketPayload {
        static final CustomPacketPayload.Type<DeleteCarried> TYPE = new CustomPacketPayload.Type<>(Bei.id("delete_carried"));
        static final StreamCodec<FriendlyByteBuf, DeleteCarried> CODEC = StreamCodec.unit(new DeleteCarried());

        @Override
        public CustomPacketPayload.Type<DeleteCarried> type() {
            return TYPE;
        }
    }

    private GiveChannel() {
    }

    /** Registers the message with the mod's (optional) payload registrar. */
    public static void register(PayloadRegistrar registrar) {
        registrar.playToServer(Give.TYPE, Give.CODEC, GiveChannel::onGive);
        registrar.playToServer(GiveStack.TYPE, GiveStack.CODEC, GiveChannel::onGiveStack);
        registrar.playToServer(DeleteCarried.TYPE, DeleteCarried.CODEC, GiveChannel::onDeleteCarried);
    }

    private static void onDeleteCarried(DeleteCarried msg, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player && allowed(player)) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
            player.containerMenu.broadcastChanges();
        }
    }

    public static void deleteCarried() {
        ClientPacketDistributor.sendToServer(new DeleteCarried());
    }

    public static boolean hasDeleteChannel(net.minecraft.network.Connection connection) {
        return Channels.isRemotePresent(connection, DeleteCarried.TYPE.id());
    }

    private static void onGive(Give give, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            handle(player, give);
        }
    }

    private static void onGiveStack(GiveStack give, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player && allowed(player)) {
            handle(player, give.item(), give.amount(), give.containerId(), give.slot(), StackData.decode(give.data(), player.level().registryAccess()));
        }
    }

    /** Whether the server on the other end of this connection has BEI's give channel. */
    public static boolean isRemotePresent(net.minecraft.network.Connection connection) {
        return Channels.isRemotePresent(connection, Give.TYPE.id());
    }

    /** Asks for items in the inventory (called by the client). */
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
        byte[] data = !ItemStack.isSameItemSameComponents(stack, stack.getItem().getDefaultInstance()) && ClientAccess.hasStackChannel()
                ? StackData.encode(stack, ClientAccess.registries()) : null;
        if (data != null) {
            ClientPacketDistributor.sendToServer(new GiveStack(id, amount, containerId, slot, data));
            return;
        }
        ClientPacketDistributor.sendToServer(new Give(id, amount, containerId, slot));
    }

    /** Kept apart so a dedicated server never loads the client class. */
    private static final class ClientAccess {
        static net.minecraft.core.RegistryAccess registries() {
            return net.minecraft.client.Minecraft.getInstance().level.registryAccess();
        }

        /** The server announced the give-with-data message (a singleplayer world always has it). */
        static boolean hasStackChannel() {
            net.minecraft.client.Minecraft game = net.minecraft.client.Minecraft.getInstance();
            return game.getSingleplayerServer() != null
                    || (game.getConnection() != null && Channels.isRemotePresent(game.getConnection().getConnection(), GiveStack.TYPE.id()));
        }
    }

    /** Creative players, game masters, and the owner of a private singleplayer world (cheat mode is their own switch). */
    private static boolean allowed(ServerPlayer player) {
        var server = player.level().getServer();
        return player.isCreative() || player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)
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
