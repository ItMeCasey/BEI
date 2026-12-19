package com.itmecasey.bei.net;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;

/** Sends datapack themes, groups and hidden lists when a player joins or reloads datapacks on Fabric 1.20.1. */
public final class ServerEvents {
    private ServerEvents() {}

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ThemeChannel.sendAll(handler.getPlayer());
            GroupChannel.sendAll(handler.getPlayer());
        });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> {
            if (!success) return;
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                ThemeChannel.sendAll(player);
                GroupChannel.sendAll(player);
            }
        });
    }
}
