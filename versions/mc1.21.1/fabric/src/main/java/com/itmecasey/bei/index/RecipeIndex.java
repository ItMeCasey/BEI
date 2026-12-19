package com.itmecasey.bei.index;

import com.itmecasey.bei.Bei;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
import org.jetbrains.annotations.Nullable;

/**
 * Every recipe, indexed by what it makes and by what it uses. In 1.21.1 the client already has the
 * game's whole recipe list, so there is nothing to ask the server for: each recipe is read through
 * its ingredients and result, which also covers modded recipe types that implement the standard
 * recipe interface. The index is built on a background thread when the recipes arrive.
 */
public final class RecipeIndex {
    private static volatile Map<Item, List<BeiRecipe>> byOutput = Map.of();
    private static volatile Map<Item, List<BeiRecipe>> byInput = Map.of();
    private static volatile Map<Item, List<BeiRecipe>> byStation = Map.of();
    private static volatile Map<String, BeiRecipe> byId = Map.of();
    private static volatile Map<net.minecraft.world.level.material.Fluid, List<BeiRecipe>> byFluidOutput = Map.of();
    private static volatile Map<net.minecraft.world.level.material.Fluid, List<BeiRecipe>> byFluidInput = Map.of();
    private static volatile int count;

    private RecipeIndex() {
    }

    public static int count() {
        return count;
    }

    public static List<BeiRecipe> producing(Item item) {
        return byOutput.getOrDefault(item, List.of());
    }

    public static List<BeiRecipe> using(Item item) {
        List<BeiRecipe> asStation = byStation.getOrDefault(item, List.of());
        List<BeiRecipe> asInput = byInput.getOrDefault(item, List.of());
        if (asStation.isEmpty()) return asInput;
        if (asInput.isEmpty()) return asStation;
        java.util.LinkedHashMap<String, BeiRecipe> merged = new java.util.LinkedHashMap<>();
        for (BeiRecipe r : asStation) merged.putIfAbsent(r.id(), r);
        for (BeiRecipe r : asInput) merged.putIfAbsent(r.id(), r);
        return new ArrayList<>(merged.values());
    }

    public static @Nullable BeiRecipe byId(String id) {
        return id == null ? null : byId.get(id);
    }

    /**
     * Whether a browser entry is a variant: the same item as its default stack but with other data (a part and its
     * material, a potion, an enchanted book). Fluid entries are marked buckets and count as plain.
     */
    public static boolean isVariant(ItemStack stack) {
        return !stack.isEmpty() && com.itmecasey.bei.api.FluidStacks.fluidOf(stack) == null
                && !ItemStack.isSameItemSameComponents(stack, stack.getItem().getDefaultInstance());
    }

    /** The recipes that make exactly this stack (item and data); a fluid gets its fluid recipes plus bucket recipes if it has a bucket. */
    public static List<BeiRecipe> producing(ItemStack stack) {
        net.minecraft.world.level.material.Fluid fluid = com.itmecasey.bei.api.FluidStacks.fluidOf(stack);
        if (fluid != null) {
            return forFluid(byFluidOutput.getOrDefault(fluid, List.of()), fluid, false);
        }
        List<BeiRecipe> all = producing(stack.getItem());
        if (!isVariant(stack)) {
            return all;
        }
        return forVariant(all, r -> anyMatch(r.outputs(), stack), r -> anyPatched(r.outputs(), stack.getItem()));
    }

    /** The recipes that use exactly this stack (item and data); a fluid gets its fluid recipes plus bucket recipes if it has a bucket. */
    public static List<BeiRecipe> using(ItemStack stack) {
        net.minecraft.world.level.material.Fluid fluid = com.itmecasey.bei.api.FluidStacks.fluidOf(stack);
        if (fluid != null) {
            return forFluid(byFluidInput.getOrDefault(fluid, List.of()), fluid, true);
        }
        List<BeiRecipe> all = using(stack.getItem());
        if (!isVariant(stack)) {
            return all;
        }
        return forVariant(all, r -> r.inputs().stream().anyMatch(slot -> anyMatch(slot, stack)),
                r -> r.inputs().stream().anyMatch(slot -> anyPatched(slot, stack.getItem())));
    }

    private static List<BeiRecipe> forFluid(List<BeiRecipe> fluidRecipes, net.minecraft.world.level.material.Fluid fluid, boolean uses) {
        Item bucket = fluid.getBucket();
        if (bucket == Items.AIR) {
            return fluidRecipes;
        }
        List<BeiRecipe> bucketRecipes = uses ? using(bucket) : producing(bucket);
        if (bucketRecipes.isEmpty()) {
            return fluidRecipes;
        }
        if (fluidRecipes.isEmpty()) {
            return bucketRecipes;
        }
        java.util.LinkedHashMap<String, BeiRecipe> merged = new java.util.LinkedHashMap<>();
        for (BeiRecipe r : fluidRecipes) {
            merged.putIfAbsent(r.id(), r);
        }
        for (BeiRecipe r : bucketRecipes) {
            merged.putIfAbsent(r.id(), r);
        }
        return new ArrayList<>(merged.values());
    }

    /**
     * The recipes of an item narrowed to one variant: those that match it exactly. When none does and no recipe of the item
     * is about specific data at all (its recipes only exist as default stacks), the whole list stays.
     */
    static <R> List<R> forVariant(List<R> recipes, java.util.function.Predicate<R> exact, java.util.function.Predicate<R> aboutData) {
        List<R> matching = new ArrayList<>();
        for (R recipe : recipes) {
            if (exact.test(recipe)) {
                matching.add(recipe);
            }
        }
        if (!matching.isEmpty()) {
            return matching;
        }
        for (R recipe : recipes) {
            if (aboutData.test(recipe)) {
                return List.of();
            }
        }
        return recipes;
    }

    private static boolean anyMatch(List<ItemStack> stacks, ItemStack wanted) {
        for (ItemStack stack : stacks) {
            if (ItemStack.isSameItemSameComponents(stack, wanted)) {
                return true;
            }
        }
        return false;
    }

    private static boolean anyPatched(List<ItemStack> stacks, Item item) {
        for (ItemStack stack : stacks) {
            if (stack.getItem() == item && !stack.getComponentsPatch().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Every recipe of one recipe type or card category (by id), each once. */
    public static List<BeiRecipe> ofType(String typeUid) {
        java.util.Map<String, BeiRecipe> found = new java.util.LinkedHashMap<>();
        for (BeiRecipe recipe : byId.values()) {
            if (typeUid.equals(recipe.recipeType()) || typeUid.equals(recipe.type())
                    || recipe.category() != null && typeUid.equals(recipe.category().id().toString())) {
                found.putIfAbsent(recipe.id(), recipe);
            }
        }
        return new java.util.ArrayList<>(found.values());
    }

    /** Replaces the index with these recipes, for tests and tools that have no recipe manager. */
    public static void useRecipes(List<BeiRecipe> recipes) {
        Map<Item, List<BeiRecipe>> out = new HashMap<>();
        Map<Item, List<BeiRecipe>> in = new HashMap<>();
        Map<Item, List<BeiRecipe>> stations = new HashMap<>();
        Map<String, BeiRecipe> ids = new HashMap<>();
        Map<net.minecraft.world.level.material.Fluid, List<BeiRecipe>> fout = new HashMap<>();
        Map<net.minecraft.world.level.material.Fluid, List<BeiRecipe>> fin = new HashMap<>();
        for (BeiRecipe recipe : recipes) {
            index(recipe, out, in, stations, ids, fout, fin);
        }
        byOutput = out;
        byInput = in;
        byStation = stations;
        byId = ids;
        byFluidOutput = fout;
        byFluidInput = fin;
        count = recipes.size();
    }

    /** Adds recipes after the index was built (a plugin registered them late); readers keep the maps they hold. */
    public static synchronized void addRecipes(List<BeiRecipe> recipes) {
        Map<Item, List<BeiRecipe>> out = copyOf(byOutput);
        Map<Item, List<BeiRecipe>> in = copyOf(byInput);
        Map<Item, List<BeiRecipe>> stations = copyOf(byStation);
        Map<String, BeiRecipe> ids = new HashMap<>(byId);
        Map<net.minecraft.world.level.material.Fluid, List<BeiRecipe>> fout = copyOf(byFluidOutput);
        Map<net.minecraft.world.level.material.Fluid, List<BeiRecipe>> fin = copyOf(byFluidInput);
        for (BeiRecipe recipe : recipes) {
            index(recipe, out, in, stations, ids, fout, fin);
        }
        byOutput = out;
        byInput = in;
        byStation = stations;
        byId = ids;
        byFluidOutput = fout;
        byFluidInput = fin;
        count = count + recipes.size();
    }

    /** Takes recipes out of the index by id (a plugin hid them late). */
    public static synchronized void removeRecipes(java.util.Set<String> ids) {
        if (ids.isEmpty()) {
            return;
        }
        byOutput = withoutIds(byOutput, ids);
        byInput = withoutIds(byInput, ids);
        byStation = withoutIds(byStation, ids);
        Map<String, BeiRecipe> nextIds = new HashMap<>(byId);
        nextIds.keySet().removeAll(ids);
        byId = nextIds;
        byFluidOutput = withoutIds(byFluidOutput, ids);
        byFluidInput = withoutIds(byFluidInput, ids);
        count = Math.max(0, count - ids.size());
    }

    private static <K> Map<K, List<BeiRecipe>> withoutIds(Map<K, List<BeiRecipe>> source, java.util.Set<String> ids) {
        Map<K, List<BeiRecipe>> filtered = new HashMap<>();
        for (Map.Entry<K, List<BeiRecipe>> entry : source.entrySet()) {
            for (BeiRecipe recipe : entry.getValue()) {
                if (!ids.contains(recipe.id())) {
                    add(filtered, entry.getKey(), recipe);
                }
            }
        }
        return filtered;
    }

    private static <K> Map<K, List<BeiRecipe>> copyOf(Map<K, List<BeiRecipe>> source) {
        Map<K, List<BeiRecipe>> copy = new HashMap<>();
        for (Map.Entry<K, List<BeiRecipe>> entry : source.entrySet()) {
            copy.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        return copy;
    }

    /** Builds the index from plugin recipes alone, before the game's recipes have arrived. */
    public static void buildLocal() {
        start(null, null);
    }

    /** Builds the index from the game's recipes; called when the client receives them. */
    public static void rebuild(RecipeManager manager) {
        Minecraft game = Minecraft.getInstance();
        if (game.getConnection() == null) {
            return;
        }
        start(manager, game.getConnection().registryAccess());
    }

    private static void start(@Nullable RecipeManager manager, @Nullable HolderLookup.Provider access) {
        List<RecipeHolder<?>> holders = manager == null ? List.of() : new ArrayList<>(manager.getRecipes());
        Thread thread = new Thread(() -> convert(holders, access), "BEI-recipes");
        thread.setDaemon(true);
        thread.start();
    }

    private static void convert(List<RecipeHolder<?>> holders, @Nullable HolderLookup.Provider access) {
        long start = System.nanoTime();
        Map<Item, List<BeiRecipe>> out = new HashMap<>();
        Map<Item, List<BeiRecipe>> in = new HashMap<>();
        Map<Item, List<BeiRecipe>> stations = new HashMap<>();
        Map<String, BeiRecipe> ids = new HashMap<>();
        Map<net.minecraft.world.level.material.Fluid, List<BeiRecipe>> fout = new HashMap<>();
        Map<net.minecraft.world.level.material.Fluid, List<BeiRecipe>> fin = new HashMap<>();
        int total = 0;
        for (RecipeHolder<?> holder : holders) {
            try {
                BeiRecipe recipe = convert(holder, access);
                BeiRecipe extended = com.itmecasey.bei.compat.JeiHooks.extended(holder, recipe);
                if (extended != null) {
                    recipe = extended;
                }
                if (recipe == null || com.itmecasey.bei.compat.ModJsCompat.hiddenCategory(recipe)) {
                    continue;
                }
                if (recipe.recipeType() != null
                        && com.itmecasey.bei.compat.JeiHooks.handlesRecipeType(recipe.recipeType())) {
                    continue;
                }
                total++;
                index(recipe, out, in, stations, ids, fout, fin);
            } catch (RuntimeException e) {
                Bei.LOGGER.debug("Could not read recipe {}", holder.id(), e);
            }
        }
        List<BeiRecipe> extra = new ArrayList<>(com.itmecasey.bei.plugin.PluginHost.contribute());
        extra.addAll(com.itmecasey.bei.compat.ModJsCompat.infoRecipes());
        extra.addAll(VanillaRecipes.contribute());
        for (BeiRecipe recipe : extra) {
            if (com.itmecasey.bei.compat.ModJsCompat.hiddenCategory(recipe)) {
                continue;
            }
            total++;
            index(recipe, out, in, stations, ids, fout, fin);
        }
        byOutput = out;
        byInput = in;
        byStation = stations;
        byId = ids;
        byFluidOutput = fout;
        byFluidInput = fin;
        count = total;
        Bei.LOGGER.info("Indexed {} recipes in {} ms", total, (System.nanoTime() - start) / 1_000_000);
    }

    private static void index(BeiRecipe recipe, Map<Item, List<BeiRecipe>> out, Map<Item, List<BeiRecipe>> in,
                              Map<Item, List<BeiRecipe>> stations, Map<String, BeiRecipe> ids,
                              Map<net.minecraft.world.level.material.Fluid, List<BeiRecipe>> fout,
                              Map<net.minecraft.world.level.material.Fluid, List<BeiRecipe>> fin) {
        if (recipe.id() != null) {
            ids.put(recipe.id(), recipe);
        }
        for (ItemStack st : recipe.stations()) {
            if (!st.isEmpty()) {
                add(stations, st.getItem(), recipe);
            }
        }
        for (ItemStack stack : recipe.outputs()) {
            add(out, stack.getItem(), recipe);
            net.minecraft.world.level.material.Fluid fluid = com.itmecasey.bei.api.FluidStacks.fluidOf(stack);
            if (fluid != null) {
                add(fout, fluid, recipe);
            }
        }
        for (List<ItemStack> slot : recipe.inputs()) {
            for (ItemStack stack : slot) {
                add(in, stack.getItem(), recipe);
                net.minecraft.world.level.material.Fluid fluid = com.itmecasey.bei.api.FluidStacks.fluidOf(stack);
                if (fluid != null) {
                    add(fin, fluid, recipe);
                }
            }
        }
    }

    private static <K> void add(Map<K, List<BeiRecipe>> map, K key, BeiRecipe recipe) {
        List<BeiRecipe> list = map.computeIfAbsent(key, k -> new ArrayList<>());
        if (list.isEmpty() || list.get(list.size() - 1) != recipe) {
            list.add(recipe);
        }
    }

    /** The station a vanilla recipe type is made in. */
    private static @Nullable Item stationOf(String typePath) {
        return switch (typePath) {
            case "crafting", "crafting_shaped", "crafting_shapeless", "crafting_transmute" -> Items.CRAFTING_TABLE;
            case "smelting" -> Items.FURNACE;
            case "blasting" -> Items.BLAST_FURNACE;
            case "smoking" -> Items.SMOKER;
            case "campfire_cooking" -> Items.CAMPFIRE;
            case "stonecutting" -> Items.STONECUTTER;
            case "smithing" -> Items.SMITHING_TABLE;
            default -> null;
        };
    }

    /**
     * Smithing recipes do not list their ingredients the standard way in 1.21.1, so they are read
     * from the recipe's own template, base and addition fields (found by type, in declaration order).
     */
    private static List<List<ItemStack>> smithingInputs(Recipe<?> recipe) {
        List<List<ItemStack>> inputs = new ArrayList<>();
        for (java.lang.reflect.Field field : recipe.getClass().getDeclaredFields()) {
            if (field.getType() != Ingredient.class) {
                continue;
            }
            try {
                field.setAccessible(true);
                Ingredient ingredient = (Ingredient) field.get(recipe);
                List<ItemStack> options = new ArrayList<>();
                if (ingredient != null && !ingredient.isEmpty()) {
                    for (ItemStack stack : ingredient.getItems()) {
                        if (!stack.isEmpty()) {
                            options.add(stack);
                        }
                    }
                }
                inputs.add(options);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return List.of();
            }
        }
        return inputs;
    }

    private static @Nullable BeiRecipe convert(RecipeHolder<?> holder, @Nullable HolderLookup.Provider access) {
        Recipe<?> recipe = holder.value();
        if (access == null) {
            return null;
        }
        ItemStack result = recipe.getResultItem(access);
        if (result.isEmpty()) {
            return null;
        }
        ResourceLocation typeId = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
        String path = typeId == null ? "unknown" : typeId.getPath();
        boolean vanilla = typeId != null && typeId.getNamespace().equals("minecraft");
        String type;
        int width = 0;
        // In 1.21.1 shaped and shapeless recipes share the one "crafting" type; the class tells them apart.
        if (vanilla && path.startsWith("crafting") && recipe instanceof ShapedRecipe shaped) {
            type = "ShapedCrafting";
            width = shaped.getWidth();
        } else if (vanilla && path.startsWith("crafting")) {
            type = "ShapelessCrafting";
        } else if (vanilla && (path.equals("smelting") || path.equals("blasting") || path.equals("smoking") || path.equals("campfire_cooking"))) {
            type = "Furnace";
        } else if (vanilla && path.equals("stonecutting")) {
            type = "Stonecutter";
        } else if (vanilla && path.equals("smithing")) {
            type = "Smithing";
        } else {
            type = path;
        }
        List<List<ItemStack>> inputs = new ArrayList<>();
        for (Ingredient ingredient : recipe.getIngredients()) {
            List<ItemStack> options = new ArrayList<>();
            if (!ingredient.isEmpty()) {
                for (ItemStack stack : ingredient.getItems()) {
                    if (!stack.isEmpty()) {
                        options.add(stack);
                    }
                }
            }
            inputs.add(options);
        }
        if (type.equals("Smithing") && inputs.stream().allMatch(List::isEmpty)) {
            inputs = smithingInputs(recipe);
        }
        Item station = vanilla ? stationOf(path) : null;
        List<ItemStack> stations = station == null ? List.of() : List.of(new ItemStack(station));
        return new BeiRecipe(holder.id().toString(), type, width, inputs, List.of(result), stations, null, null,
                typeId == null ? null : typeId.toString());
    }
}
