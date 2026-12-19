package com.itmecasey.bei.net;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Registers BEI's three messages (themes, groups, give) on Fabric 1.21.1. */
public final class Channels {
    private static boolean registered;
    private static boolean clientRegistered;

    private Channels() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ThemeChannel.registerPayload(PayloadTypeRegistry.playS2C());
        GroupChannel.registerPayload(PayloadTypeRegistry.playS2C());
        GiveChannel.registerPayload(PayloadTypeRegistry.playC2S());
        GiveChannel.registerServer();
    }

    public static synchronized void registerClient() {
        if (clientRegistered) {
            return;
        }
        clientRegistered = true;
        ThemeChannel.registerClient();
        GroupChannel.registerClient();
    }

    static boolean isRemotePresent(Connection connection, CustomPacketPayload.Type<?> payloadType) {
        return ClientAccess.canSend(payloadType);
    }

    private static final class ClientAccess {
        static boolean canSend(CustomPacketPayload.Type<?> type) {
            return ClientPlayNetworking.canSend(type);
        }
    }
}
