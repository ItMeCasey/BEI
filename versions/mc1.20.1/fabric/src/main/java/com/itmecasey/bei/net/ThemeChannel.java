package com.itmecasey.bei.net;

import com.itmecasey.bei.Bei;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;

/** Sends datapack themes to joining clients on Fabric 1.20.1. */
public final class ThemeChannel {
    private static final ResourceLocation CHANNEL = Bei.id("themes");
    private static final String FOLDER = "bei_themes";
    private static final int MAX_FILES = 256;
    private static final int MAX_FILE_BYTES = 32 * 1024;
    private static final int MAX_TOTAL_BYTES = 600 * 1024;

    private ThemeChannel() {}

    public static void registerServer() {}

    public static void registerClient() {
        ClientPlayNetworking.registerGlobalReceiver(CHANNEL, (client, handler, buf, responseSender) -> {
            int size = buf.readVarInt();
            if (size < 0 || size > MAX_FILES) return;
            Map<String, String> map = new LinkedHashMap<>();
            for (int i = 0; i < size; i++) {
                map.put(buf.readUtf(256), buf.readUtf(1 << 20));
            }
            client.execute(() -> {
                com.itmecasey.bei.client.Themes.setCustom(map);
                Bei.LOGGER.info("Received {} datapack theme(s)", map.size());
            });
        });
    }

    public static void sendAll(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null || !ServerPlayNetworking.canSend(player, CHANNEL)) return;
        List<String> ids = new ArrayList<>();
        List<String> json = new ArrayList<>();
        int total = 0;
        Map<ResourceLocation, Resource> found = server.getResourceManager().listResources(FOLDER, id -> id.getPath().endsWith(".json"));
        for (Map.Entry<ResourceLocation, Resource> entry : found.entrySet()) {
            if (ids.size() >= MAX_FILES) break;
            String path = entry.getKey().getPath();
            String name = path.substring(FOLDER.length() + 1, path.length() - ".json".length());
            try (InputStream in = entry.getValue().open()) {
                byte[] bytes = in.readAllBytes();
                if (bytes.length > MAX_FILE_BYTES || total + bytes.length > MAX_TOTAL_BYTES) continue;
                total += bytes.length;
                json.add(new String(bytes, StandardCharsets.UTF_8));
                ids.add(entry.getKey().getNamespace() + ":" + name);
            } catch (IOException | RuntimeException e) {
                Bei.LOGGER.warn("Could not read theme {}", entry.getKey(), e);
            }
        }
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(ids.size());
        for (int i = 0; i < ids.size(); i++) {
            buf.writeUtf(ids.get(i));
            buf.writeUtf(json.get(i), 1 << 20);
        }
        ServerPlayNetworking.send(player, CHANNEL, buf);
    }
}
