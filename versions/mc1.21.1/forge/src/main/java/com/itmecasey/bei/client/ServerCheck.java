package com.itmecasey.bei.client;

import com.itmecasey.bei.net.GiveChannel;
import net.minecraft.client.Minecraft;

final class ServerCheck {
    private ServerCheck() {}

    static boolean hasBei() { return true; }

    static boolean hasGiveChannel() {
        Minecraft game = Minecraft.getInstance();
        return game.getSingleplayerServer() != null
                || (game.getConnection() != null && GiveChannel.isRemotePresent(game.getConnection().getConnection()));
    }

    static boolean canGive() {
        Minecraft game = Minecraft.getInstance();
        if (hasGiveChannel()) return true;
        return game.player != null && (game.player.isCreative() || game.player.hasPermissions(2));
    }
}
