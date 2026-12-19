package com.itmecasey.bei.client;

import com.itmecasey.bei.api.FluidStacks;
import com.itmecasey.bei.index.FluidIndex;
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
import net.minecraft.world.level.material.Fluid;

/** Items the player bookmarked (key A on an item), shown as a strip under the item grid and saved per profile. */
public final class Bookmarks {
    private static final IdList LIST = new IdList("bookmarks");

    /** Stored variant keys already read back into stacks (a key that cannot be read is kept as absent). */
    private static final Map<String, ItemStack> DECODED = new HashMap<>();
    private static List<ItemEntry> shownFrom;
    private static List<String> shownKeys = List.of();
    private static boolean shownReady;
    private static List<ItemEntry> shown = List.of();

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

    /** Whether stacks can be written and read now (they need the world's registries). */
    private static boolean ready() {
        return net.minecraft.client.Minecraft.getInstance().level != null;
    }

    private static byte[] encode(ItemStack one) {
        return StackData.encode(one, net.minecraft.client.Minecraft.getInstance().level.registryAccess());
    }

    private static ItemStack decode(byte[] data) {
        return StackData.decode(data, net.minecraft.client.Minecraft.getInstance().level.registryAccess());
    }

    /** The stack a stored variant key holds, or null when it cannot be read; read once per key. */
    private static synchronized ItemStack stackOf(String key) {
        int hash = key.indexOf('#');
        if (hash < 0) {
            return null;
        }
        if (DECODED.containsKey(key)) {
            return DECODED.get(key);
        }
        ItemStack stack = null;
        try {
            stack = decode(Base64.getDecoder().decode(key.substring(hash + 1)));
        } catch (IllegalArgumentException e) {
            // A key from a damaged file stays unread.
        }
        DECODED.put(key, stack);
        return stack;
    }

    /**
     * What a bookmark stores for a stack: the item id, and for a variant (a part with its material, a potion, an enchanted
     * book) the id and the stack's data, so two variants of one item are two bookmarks. A plain stack keeps the old plain id.
     * A variant that equals one already bookmarked gets that stored key back, so the same stack always toggles the same bookmark
     * however its data was put together.
     */
    public static synchronized String keyOf(ItemStack stack) {
        Fluid fluid = FluidStacks.fluidOf(stack);
        if (fluid != null) {
            return "fluid:" + BuiltInRegistries.FLUID.getKey(fluid);
        }
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        if (!RecipeIndex.isVariant(stack) || !ready()) {
            return id;
        }
        ItemStack one = stack.copy();
        one.setCount(1);
        String prefix = id + "#";
        for (String stored : LIST.all()) {
            if (stored.startsWith(prefix)) {
                ItemStack have = stackOf(stored);
                if (have != null && ItemStack.isSameItemSameComponents(have, one)) {
                    return stored;
                }
            }
        }
        byte[] data = encode(one);
        return data == null ? id : prefix + Base64.getEncoder().withoutPadding().encodeToString(data);
    }

    /** The bookmarked items and variants that exist in the item list, in the order they were added. */
    public static synchronized List<ItemEntry> entries() {
        List<ItemEntry> source = ItemIndex.entries();
        List<String> keys = LIST.all();
        boolean ready = ready();
        if (source != shownFrom || ready != shownReady || !keys.equals(shownKeys)) {
            List<ItemEntry> out = new ArrayList<>();
            for (String key : keys) {
                if (key.startsWith("fluid:")) {
                    String fluidId = key.substring(6);
                    ItemEntry foundFluid = null;
                    for (ItemEntry entry : source) {
                        if (entry.fluid && entry.id.equals(fluidId)) {
                            foundFluid = entry;
                            break;
                        }
                    }
                    if (foundFluid == null) {
                        for (ItemEntry entry : FluidIndex.entries()) {
                            if (entry.id.equals(fluidId)) {
                                foundFluid = entry;
                                break;
                            }
                        }
                    }
                    if (foundFluid != null) {
                        out.add(foundFluid);
                    }
                    continue;
                }
                int hash = key.indexOf('#');
                ItemStack wanted = hash < 0 ? null : (ready ? stackOf(key) : null);
                String id = hash < 0 ? key : key.substring(0, hash);
                ItemEntry found = null;
                ItemEntry plain = null;
                ItemEntry any = null;
                for (ItemEntry entry : source) {
                    if (entry.fluid || !entry.id.equals(id)) {
                        continue;
                    }
                    if (wanted != null && ItemStack.isSameItemSameComponents(entry.stack, wanted)) {
                        found = entry;
                        break;
                    }
                    if (any == null) {
                        any = entry;
                    }
                    if (plain == null && !RecipeIndex.isVariant(entry.stack)) {
                        plain = entry;
                    }
                }
                // A variant whose data no longer matches any entry (a mod changed it) shows as the plain item (or the item's first entry) instead of vanishing.
                if (found == null) {
                    found = plain != null ? plain : any;
                }
                if (found != null) {
                    out.add(found);
                }
            }
            shown = out;
            shownFrom = source;
            shownKeys = keys;
            shownReady = ready;
        }
        return new ArrayList<>(shown);
    }
}
