package com.itmecasey.bei.net;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

/** Sends data-driven themes and groups to players on Fabric 1.21.1. */
public final class ServerEvents {
    private static boolean registered;

    private ServerEvents() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS.register((player, joined) -> {
            ThemeChannel.sendAll(player);
            GroupChannel.sendAll(player);
        });
    }
}
