package com.itmecasey.bei.net;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Registers BEI's payloads and receivers on Fabric. */
public final class Channels {
    private static boolean registered;
    private static boolean clientRegistered;

    private Channels() {
    }

    /** Registers payload types and server-side receivers during mod initialization. */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        RecipeChannel.registerPayload(PayloadTypeRegistry.clientboundPlay());
        ThemeChannel.registerPayload(PayloadTypeRegistry.clientboundPlay());
        GroupChannel.registerPayload(PayloadTypeRegistry.clientboundPlay());
        BrewingChannel.registerPayload(PayloadTypeRegistry.clientboundPlay());
        GiveChannel.registerPayload(PayloadTypeRegistry.serverboundPlay());
        GiveChannel.registerServer();
    }

    /** Registers client-side receivers during client initialization. */
    public static synchronized void registerClient() {
        if (clientRegistered) {
            return;
        }
        clientRegistered = true;
        RecipeChannel.registerClient();
        ThemeChannel.registerClient();
        GroupChannel.registerClient();
        BrewingChannel.registerClient();
    }

    /** Kept for compatibility with shared callers. */
    static boolean isRemotePresent(Connection connection, CustomPacketPayload.Type<?> payloadType) {
        return ClientAccess.canSend(payloadType);
    }

    private static final class ClientAccess {
        static boolean canSend(CustomPacketPayload.Type<?> type) {
            return ClientPlayNetworking.canSend(type);
        }
    }
}
