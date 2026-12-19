package com.itmecasey.bei.net;

import com.itmecasey.bei.Bei;
import com.itmecasey.bei.client.BrowserPanel;
import com.itmecasey.bei.client.Groups;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;

/** Sends datapack groups and hidden lists to joining clients on Fabric 1.20.1. */
public final class GroupChannel {
    private static final ResourceLocation CHANNEL = Bei.id("groups");
    private static final String GROUPS = "bei_groups";
    private static final String HIDDEN = "bei_hidden";
    private static final int MAX_FILES = 512;
    private static final int MAX_FILE_BYTES = 64 * 1024;
    private static final int MAX_TOTAL_BYTES = 700 * 1024;

    private GroupChannel() {}

    public static void registerServer() {}

    public static void registerClient() {
        ClientPlayNetworking.registerGlobalReceiver(CHANNEL, (client, handler, buf, responseSender) -> {
            int groupCount = buf.readVarInt();
            if (groupCount < 0 || groupCount > MAX_FILES) return;
            Map<String, String> groups = new LinkedHashMap<>();
            for (int i = 0; i < groupCount; i++) {
                groups.put(buf.readUtf(256), buf.readUtf(1 << 20));
            }
            int hiddenCount = buf.readVarInt();
            if (hiddenCount < 0 || hiddenCount > MAX_FILES) return;
            List<String> hidden = new ArrayList<>(Math.min(hiddenCount, 16));
            for (int i = 0; i < hiddenCount; i++) {
                hidden.add(buf.readUtf(1 << 20));
            }
            client.execute(() -> {
                Groups.set(groups, hidden);
                Bei.LOGGER.info("Received {} datapack group file(s) and {} hidden list(s)", groups.size(), hidden.size());
                BrowserPanel.invalidate();
            });
        });
    }

    public static void sendAll(ServerPlayer player) {
        if (player.getServer() == null || !ServerPlayNetworking.canSend(player, CHANNEL)) return;
        var resources = player.getServer().getResourceManager();
        List<String> ids = new ArrayList<>();
        List<String> json = new ArrayList<>();
        int[] total = {0};
        for (Map.Entry<ResourceLocation, Resource> entry : resources.listResources(GROUPS, id -> id.getPath().endsWith(".json")).entrySet()) {
            String path = entry.getKey().getPath();
            String text = ids.size() < MAX_FILES ? read(entry.getValue(), total) : null;
            if (text != null) {
                ids.add(entry.getKey().getNamespace() + ":" + path.substring(GROUPS.length() + 1, path.length() - ".json".length()));
                json.add(text);
            }
        }
        List<String> hidden = new ArrayList<>();
        for (Map.Entry<ResourceLocation, Resource> entry : resources.listResources(HIDDEN, id -> id.getPath().endsWith(".json")).entrySet()) {
            String text = hidden.size() < MAX_FILES ? read(entry.getValue(), total) : null;
            if (text != null) hidden.add(text);
        }
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(ids.size());
        for (int i = 0; i < ids.size(); i++) {
            buf.writeUtf(ids.get(i));
            buf.writeUtf(json.get(i), 1 << 20);
        }
        buf.writeVarInt(hidden.size());
        for (String h : hidden) buf.writeUtf(h, 1 << 20);
        ServerPlayNetworking.send(player, CHANNEL, buf);
    }

    private static String read(Resource resource, int[] total) {
        try (InputStream in = resource.open()) {
            byte[] bytes = in.readAllBytes();
            if (bytes.length > MAX_FILE_BYTES || total[0] + bytes.length > MAX_TOTAL_BYTES) return null;
            total[0] += bytes.length;
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
