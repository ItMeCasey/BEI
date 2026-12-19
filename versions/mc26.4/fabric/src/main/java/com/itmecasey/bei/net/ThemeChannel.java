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
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;

/** Sends datapack themes to joining clients on Fabric. */
public final class ThemeChannel {
    private static final String FOLDER = "bei_themes";
    private static final int MAX_FILES = 256;
    private static final int MAX_FILE_BYTES = 32 * 1024;
    private static final int MAX_TOTAL_BYTES = 600 * 1024;

    private record Themes(List<String> ids, List<String> json) implements CustomPacketPayload {
        static final CustomPacketPayload.Type<Themes> TYPE = new CustomPacketPayload.Type<>(Bei.id("themes"));
        static final StreamCodec<FriendlyByteBuf, Themes> CODEC = StreamCodec.of(ThemeChannel::write, ThemeChannel::read);

        @Override
        public CustomPacketPayload.Type<Themes> type() {
            return TYPE;
        }
    }

    private ThemeChannel() {
    }

    public static void registerPayload(PayloadTypeRegistry<RegistryFriendlyByteBuf> registry) {
        registry.register(Themes.TYPE, Themes.CODEC);
    }

    public static void registerClient() {
        ClientPlayNetworking.registerGlobalReceiver(Themes.TYPE, (message, context) -> {
            Map<String, String> map = new LinkedHashMap<>();
            for (int i = 0; i < message.ids().size(); i++) {
                map.put(message.ids().get(i), message.json().get(i));
            }
            com.itmecasey.bei.client.Themes.setCustom(map);
            Bei.LOGGER.info("Received {} datapack theme(s)", map.size());
        });
    }

    private static void write(FriendlyByteBuf buf, Themes message) {
        buf.writeVarInt(message.ids().size());
        for (int i = 0; i < message.ids().size(); i++) {
            buf.writeUtf(message.ids().get(i));
            buf.writeUtf(message.json().get(i), 1 << 20);
        }
    }

    private static Themes read(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_FILES) {
            throw new IllegalArgumentException("Too many themes: " + size);
        }
        List<String> ids = new ArrayList<>(Math.min(size, 16));
        List<String> json = new ArrayList<>(Math.min(size, 16));
        for (int i = 0; i < size; i++) {
            ids.add(buf.readUtf(256));
            json.add(buf.readUtf(1 << 20));
        }
        return new Themes(ids, json);
    }

    public static void sendAll(ServerPlayer player) {
        if (!ServerPlayNetworking.canSend(player, Themes.TYPE)) {
            return;
        }
        MinecraftServer server = player.level().getServer();
        List<String> ids = new ArrayList<>();
        List<String> json = new ArrayList<>();
        int total = 0;
        Map<Identifier, Resource> found = server.getResourceManager().listResources(FOLDER, id -> id.getPath().endsWith(".json"));
        for (Map.Entry<Identifier, Resource> entry : found.entrySet()) {
            String path = entry.getKey().getPath();
            String name = path.substring(FOLDER.length() + 1, path.length() - ".json".length());
            if (ids.size() >= MAX_FILES) {
                break;
            }
            try (InputStream in = entry.getValue().open()) {
                byte[] bytes = in.readAllBytes();
                if (bytes.length > MAX_FILE_BYTES || total + bytes.length > MAX_TOTAL_BYTES) {
                    Bei.LOGGER.warn("Skipping theme {}: too large to send", entry.getKey());
                    continue;
                }
                total += bytes.length;
                json.add(new String(bytes, StandardCharsets.UTF_8));
                ids.add(entry.getKey().getNamespace() + ":" + name);
            } catch (IOException | RuntimeException e) {
                Bei.LOGGER.warn("Could not read theme {}", entry.getKey(), e);
            }
        }
        ServerPlayNetworking.send(player, new Themes(ids, json));
    }
}
