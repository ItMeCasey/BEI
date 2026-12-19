package com.itmecasey.bei;

import com.itmecasey.bei.net.Channels;
import com.itmecasey.bei.net.ServerEvents;
import com.mojang.logging.LogUtils;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;

/** Entry point for Barely Enough Items (Fabric 26.1.2). */
public final class Bei implements ModInitializer {
    /** Mod id; must match {@code mod_id} in gradle.properties. */
    public static final String MODID = "bei";

    public static final Logger LOGGER = LogUtils.getLogger();

    @Override
    public void onInitialize() {
        BeiConfig.load();
        com.itmecasey.bei.compat.JeiHooks.initEarly();
        Channels.register();
        ServerEvents.register();
        LOGGER.info("Barely Enough Items loaded (Fabric 26.1.2)");
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }
}
