package com.itmecasey.bei.client;

import com.itmecasey.bei.api.FluidStacks;
import com.itmecasey.bei.index.BeiRecipe;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

/** Items, variants, fluids, and recipes the player bookmarked, shown in the left panel and saved per profile. */
public final class Bookmarks {
    private static final IdList LIST = new IdList("bookmarks");
    private static final String RECIPE_PREFIX = "recipe:";

    public record BookmarkItem(String key, ItemStack stack, @Nullable BeiRecipe recipe, @Nullable ItemEntry entry) {
        public boolean isRecipe() {
            return recipe != null;
        }
    }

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

    public static boolean containsRecipe(String recipeId) {
        return recipeId != null && LIST.contains(RECIPE_PREFIX + recipeId);
    }

    public static boolean toggle(String id) {
        return LIST.toggle(id);
    }

    public static boolean toggleRecipe(BeiRecipe recipe) {
        if (recipe == null || recipe.id() == null) {
            return false;
        }
        return LIST.toggle(RECIPE_PREFIX + recipe.id());
    }

    public static void move(int from, int to) {
        LIST.move(from, to);
        shownKeys = List.of();
    }

    public static String recipeKey(String recipeId) {
        return RECIPE_PREFIX + recipeId;
    }

    private static boolean ready() {
        return net.minecraft.client.Minecraft.getInstance().level != null;
    }

    private static byte[] encode(ItemStack one) {
        return StackData.encode(one, net.minecraft.client.Minecraft.getInstance().level.registryAccess());
    }

    private static ItemStack decode(byte[] data) {
        return StackData.decode(data, net.minecraft.client.Minecraft.getInstance().level.registryAccess());
    }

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

    /** Returns every currently resolvable bookmark (items, variants, fluids, and recipes) in saved order. */
    public static synchronized List<BookmarkItem> items() {
        List<ItemEntry> source = ItemIndex.entries();
        List<String> keys = LIST.all();
        boolean ready = ready();
        List<BookmarkItem> out = new ArrayList<>();
        for (String key : keys) {
            if (key.startsWith(RECIPE_PREFIX)) {
                String recipeId = key.substring(RECIPE_PREFIX.length());
                BeiRecipe recipe = RecipeIndex.byId(recipeId);
                if (recipe != null) {
                    ItemStack icon = !recipe.outputs().isEmpty() ? recipe.outputs().get(0)
                            : !recipe.inputs().isEmpty() && !recipe.inputs().get(0).isEmpty() ? recipe.inputs().get(0).get(0)
                            : !recipe.stations().isEmpty() ? recipe.stations().get(0)
                            : Items.BOOK.getDefaultInstance();
                    out.add(new BookmarkItem(key, icon, recipe, null));
                }
                continue;
            }
            ItemEntry found = resolveEntry(key, source, ready);
            if (found != null) {
                out.add(new BookmarkItem(key, found.stack, null, found));
            }
        }
        return out;
    }

    private static @Nullable ItemEntry resolveEntry(String key, List<ItemEntry> source, boolean ready) {
        if (key.startsWith("fluid:")) {
            String fluidId = key.substring(6);
            for (ItemEntry entry : source) {
                if (entry.fluid && entry.id.equals(fluidId)) {
                    return entry;
                }
            }
            for (ItemEntry entry : FluidIndex.entries()) {
                if (entry.id.equals(fluidId)) {
                    return entry;
                }
            }
            return null;
        }
        int hash = key.indexOf('#');
        ItemStack wanted = hash < 0 ? null : (ready ? stackOf(key) : null);
        String id = hash < 0 ? key : key.substring(0, hash);
        ItemEntry plain = null;
        ItemEntry any = null;
        for (ItemEntry entry : source) {
            if (entry.fluid || !entry.id.equals(id)) {
                continue;
            }
            if (wanted != null && ItemStack.isSameItemSameComponents(entry.stack, wanted)) {
                return entry;
            }
            if (any == null) {
                any = entry;
            }
            if (plain == null && !RecipeIndex.isVariant(entry.stack)) {
                plain = entry;
            }
        }
        return plain != null ? plain : any;
    }

    /** The bookmarked items and variants that exist in the item list (compatibility helper). */
    public static synchronized List<ItemEntry> entries() {
        List<ItemEntry> source = ItemIndex.entries();
        List<String> keys = LIST.all();
        boolean ready = ready();
        if (source != shownFrom || ready != shownReady || !keys.equals(shownKeys)) {
            List<ItemEntry> out = new ArrayList<>();
            for (String key : keys) {
                if (key.startsWith(RECIPE_PREFIX)) {
                    continue;
                }
                ItemEntry found = resolveEntry(key, source, ready);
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
