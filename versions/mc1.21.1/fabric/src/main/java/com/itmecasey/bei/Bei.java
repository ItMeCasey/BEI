package com.itmecasey.bei;

import com.itmecasey.bei.net.Channels;
import com.itmecasey.bei.net.ServerEvents;
import com.mojang.logging.LogUtils;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

/** Entry point for Barely Enough Items (Fabric 1.21.1). */
public final class Bei implements ModInitializer {
    public static final String MODID = "bei";
    public static final Logger LOGGER = LogUtils.getLogger();

    @Override
    public void onInitialize() {
        BeiConfig.load();
        com.itmecasey.bei.compat.JeiHooks.initEarly();
        Channels.register();
        ServerEvents.register();
        LOGGER.info("Barely Enough Items loaded (Fabric 1.21.1)");
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
