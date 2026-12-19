package com.itmecasey.bei.index;

import com.itmecasey.bei.Bei;
import com.itmecasey.bei.api.FluidStacks;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * Every fluid the game has (source fluids only, the flowing forms are the same fluid), as browser entries for the
 * fluid list. They are kept apart from {@link ItemIndex} because an entry here stands for a fluid, not for the bucket
 * that carries it: hiding, grouping and bookmarks work on items and must not touch buckets through a fluid.
 */
public final class FluidIndex {
    private static volatile List<ItemEntry> entries = List.of();

    private FluidIndex() {
    }

    public static List<ItemEntry> entries() {
        return entries;
    }

    /** One fluid as a browser entry; the id is the fluid's registry id, the mod its namespace. Free of game types so a test can run it. */
    public static ItemEntry entry(String id, String name, Item bucket, ItemStack stack, Set<String> tags) {
        ItemEntry made = new ItemEntry(bucket, stack, id, id.substring(0, Math.max(0, id.indexOf(':'))), name.toLowerCase(Locale.ROOT), tags, true, true);
        made.tooltipLower = "";
        return made;
    }

    /** Lists the registry's fluids again (called with the item index build). */
    static void rebuild() {
        List<ItemEntry> built = new ArrayList<>();
        for (Fluid fluid : BuiltInRegistries.FLUID) {
            if (fluid == Fluids.EMPTY || !fluid.isSource(fluid.defaultFluidState())) {
                continue;
            }
            try {
                ResourceLocation key = BuiltInRegistries.FLUID.getKey(fluid);
                Set<String> tags = new HashSet<>();
                fluid.builtInRegistryHolder().tags().forEach(tag -> tags.add(tag.location().toString()));
                ItemStack stack = FluidStacks.of(fluid, 0);
                built.add(entry(key.toString(), FluidStacks.displayName(fluid), stack.getItem(), stack, tags));
            } catch (RuntimeException e) {
                Bei.LOGGER.warn("Skipping {} in the fluid list", fluid, e);
            }
        }
        entries = List.copyOf(built);
        Bei.LOGGER.info("Listed {} fluids", built.size());
    }
}
