package dev.emi.emi;

import com.itmecasey.bei.client.Ui;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

public final class EmiUtil {
    public static final Random RANDOM = new Random();
    private EmiUtil() {}

    public static String getModName(String modId) {
        return Ui.modDisplayName(modId);
    }

    public static boolean showAdvancedTooltips() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.options != null && mc.options.advancedItemTooltips;
    }

    public static String translateId(String prefix, ResourceLocation id) {
        return prefix + id.getNamespace() + "." + id.getPath().replace('/', '.');
    }
}
