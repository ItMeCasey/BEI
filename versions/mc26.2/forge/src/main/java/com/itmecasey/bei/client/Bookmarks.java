package com.itmecasey.bei.client;

import com.itmecasey.bei.index.ItemEntry;
import com.itmecasey.bei.index.ItemIndex;
import com.itmecasey.bei.index.RecipeIndex;
import com.itmecasey.bei.net.StackData;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/** Items the player bookmarked (key A on an item), shown as a strip under the item grid and saved per profile. */
public final class Bookmarks {
    private static final IdList LIST = new IdList("bookmarks");

    private Bookmarks() {
    }

    public static boolean has() {
        return !LIST.isEmpty();
    }

    public static boolean contains(String id) {
        return LIST.contains(id);
    }

    /** Adds or removes a bookmark; returns whether the item is bookmarked now. */
    public static boolean toggle(String id) {
        return LIST.toggle(id);
    }

    private static List<ItemEntry> keyedFrom;
    private static Map<String, ItemEntry> keyed = Map.of();

    /**
     * What a bookmark stores for a stack: the item id, and for a variant (a part with its material, a potion, an enchanted
     * book) the id and the stack's data, so two variants of one item are two bookmarks. A plain stack keeps the old plain id.
     */
    public static String keyOf(ItemStack stack) {
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        if (!RecipeIndex.isVariant(stack)) {
            return id;
        }
        if (net.minecraft.client.Minecraft.getInstance().level == null) {
            return id;
        }
        ItemStack one = stack.copy();
        one.setCount(1);
        byte[] data = StackData.encode(one, net.minecraft.client.Minecraft.getInstance().level.registryAccess());
        return data == null ? id : id + "#" + Base64.getEncoder().withoutPadding().encodeToString(data);
    }

    /** The index's entries by bookmark key; redone only when the item index was rebuilt. */
    private static synchronized Map<String, ItemEntry> keyedEntries() {
        List<ItemEntry> source = ItemIndex.entries();
        if (source != keyedFrom) {
            Map<String, ItemEntry> map = new HashMap<>();
            for (ItemEntry entry : source) {
                map.putIfAbsent(keyOf(entry.stack), entry);
            }
            keyed = map;
            keyedFrom = source;
        }
        return keyed;
    }

    /** The bookmarked items and variants that exist in the item list, in the order they were added. */
    public static List<ItemEntry> entries() {
        Map<String, ItemEntry> byKey = keyedEntries();
        List<ItemEntry> out = new ArrayList<>();
        for (String key : LIST.all()) {
            ItemEntry entry = byKey.get(key);
            if (entry != null) {
                out.add(entry);
            }
        }
        return out;
    }
}
