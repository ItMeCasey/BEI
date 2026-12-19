package com.itmecasey.bei.index;

import com.itmecasey.bei.Bei;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.FurnaceRecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.item.crafting.display.SmithingRecipeDisplay;
import net.minecraft.world.item.crafting.display.StonecutterRecipeDisplay;

/**
 * Recipes the server sent, converted on a background thread into lookups by output and by input.
 * The server sends vanilla {@link RecipeDisplay}s, so any mod's recipe type that supplies a display
 * shows up; types BEI does not know the layout of still list what they make.
 */
public final class RecipeIndex {
    /** A display together with the recipe id it came from, as received. */
    public record Raw(String id, RecipeDisplay display, String typeId) {
    }

    /** Most recipes kept from one server, so a hostile server cannot fill memory. */
    private static final int MAX_RECIPES = 300_000;
    private static final List<Raw> pending = new ArrayList<>();
    private static volatile Map<Item, List<BeiRecipe>> byOutput = Map.of();
    private static volatile Map<Item, List<BeiRecipe>> byInput = Map.of();
    private static volatile Map<Item, List<BeiRecipe>> byStation = Map.of();
    private static volatile Map<String, BeiRecipe> byId = Map.of();
    private static volatile Map<net.minecraft.world.level.material.Fluid, List<BeiRecipe>> byFluidOutput = Map.of();
    private static volatile Map<net.minecraft.world.level.material.Fluid, List<BeiRecipe>> byFluidInput = Map.of();
    private static volatile int count;
    private static volatile List<Raw> lastSnapshot = List.of();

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
        if (asStation.isEmpty()) {
            return asInput;
        }
        if (asInput.isEmpty()) {
            return asStation;
        }
        java.util.LinkedHashMap<String, BeiRecipe> merged = new java.util.LinkedHashMap<>();
        for (BeiRecipe r : asStation) {
            merged.putIfAbsent(r.id(), r);
        }
        for (BeiRecipe r : asInput) {
            merged.putIfAbsent(r.id(), r);
        }
        return new ArrayList<>(merged.values());
    }

    public static @org.jetbrains.annotations.Nullable BeiRecipe byId(String id) {
        return id == null ? null : byId.get(id);
    }

    /** Re-runs conversion using the last received recipe snapshot (e.g., when BrewingChannel arrives). */
    public static void refreshVanilla() {
        Minecraft game = Minecraft.getInstance();
        if (game.level == null) {
            return;
        }
        List<Raw> snap = lastSnapshot;
        ContextMap context = SlotDisplayContext.fromLevel(game.level);
        Thread thread = new Thread(() -> convert(snap, context), "BEI-recipes-vanilla");
        thread.setDaemon(true);
        thread.start();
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
        Item bucket = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(fluid.getBucket());
        if (bucket == net.minecraft.world.item.Items.AIR) {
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
            indexRecipe(out, in, stations, ids, fout, fin, recipe);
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
            indexRecipe(out, in, stations, ids, fout, fin, recipe);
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

    /** Builds the index from plugin recipes alone, for joining a server that sends none; real recipes replace it when they arrive. */
    public static void buildLocal() {
        Thread thread = new Thread(() -> convert(List.of(), null), "BEI-recipes-local");
        thread.setDaemon(true);
        thread.start();
    }

    /** Called on the main thread as batches arrive; {@code done} converts everything received. */
    public static void receive(boolean first, List<Raw> batch, boolean done) {
        List<Raw> snapshot;
        synchronized (pending) {
            if (first) {
                pending.clear();
            }
            int room = MAX_RECIPES - pending.size();
            pending.addAll(room >= batch.size() ? batch : batch.subList(0, Math.max(0, room)));
            if (!done) {
                return;
            }
            snapshot = new ArrayList<>(pending);
        }
        Minecraft game = Minecraft.getInstance();
        if (game.level == null) {
            return;
        }
        com.itmecasey.bei.compat.JeiHooks.reload();
        lastSnapshot = snapshot;
        ContextMap context = SlotDisplayContext.fromLevel(game.level);
        Thread thread = new Thread(() -> convert(snapshot, context), "BEI-recipes");
        thread.setDaemon(true);
        thread.start();
    }

    private static void convert(List<Raw> raws, ContextMap context) {
        long start = System.nanoTime();
        Map<Item, List<BeiRecipe>> out = new HashMap<>();
        Map<Item, List<BeiRecipe>> in = new HashMap<>();
        Map<Item, List<BeiRecipe>> st = new HashMap<>();
        Map<String, BeiRecipe> ids = new HashMap<>();
        Map<net.minecraft.world.level.material.Fluid, List<BeiRecipe>> fout = new HashMap<>();
        Map<net.minecraft.world.level.material.Fluid, List<BeiRecipe>> fin = new HashMap<>();
        int total = 0;
        for (Raw raw : raws) {
            try {
                BeiRecipe recipe = convert(raw, context);
                if (recipe == null) {
                    continue;
                }
                recipe = recipe.withRecipeType(raw.typeId());
                BeiRecipe extended = com.itmecasey.bei.compat.JeiHooks.extendedById(raw.id(), recipe);
                if (extended != null) {
                    recipe = extended.withRecipeType(raw.typeId());
                }
                if (com.itmecasey.bei.compat.ModJsCompat.hiddenCategory(recipe)) {
                    continue;
                }
                if (recipe.recipeType() != null
                        && com.itmecasey.bei.compat.JeiHooks.handlesRecipeType(recipe.recipeType())) {
                    continue;
                }
                total++;
                indexRecipe(out, in, st, ids, fout, fin, recipe);
            } catch (RuntimeException e) {
                Bei.LOGGER.debug("Could not read recipe {}", raw.id(), e);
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
            indexRecipe(out, in, st, ids, fout, fin, recipe);
        }
        byOutput = out;
        byInput = in;
        byStation = st;
        byId = ids;
        byFluidOutput = fout;
        byFluidInput = fin;
        count = total;
        Bei.LOGGER.info("Indexed {} recipes in {} ms", total, (System.nanoTime() - start) / 1_000_000);
    }

    static void indexRecipe(Map<Item, List<BeiRecipe>> out, Map<Item, List<BeiRecipe>> in,
                            Map<Item, List<BeiRecipe>> st, Map<String, BeiRecipe> ids,
                            Map<net.minecraft.world.level.material.Fluid, List<BeiRecipe>> fout,
                            Map<net.minecraft.world.level.material.Fluid, List<BeiRecipe>> fin,
                            BeiRecipe recipe) {
        ids.putIfAbsent(recipe.id(), recipe);
        for (ItemStack station : recipe.stations()) {
            if (!station.isEmpty()) {
                add(st, station.getItem(), recipe);
            }
        }
        if (recipe.stations().isEmpty() && recipe.category() != null && !recipe.category().station().isEmpty()) {
            add(st, recipe.category().station().getItem(), recipe);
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

    private static List<ItemStack> stacks(SlotDisplay display, ContextMap context) {
        List<ItemStack> list = new ArrayList<>();
        for (ItemStack stack : display.resolveForStacks(context)) {
            if (!stack.isEmpty()) {
                list.add(stack);
            }
        }
        return list;
    }

    private static BeiRecipe convert(Raw raw, ContextMap context) {
        RecipeDisplay display = raw.display();
        List<ItemStack> outputs = stacks(display.result(), context);
        if (outputs.isEmpty()) {
            return null;
        }
        List<ItemStack> stations = stacks(display.craftingStation(), context);
        List<List<ItemStack>> inputs = new ArrayList<>();
        int width = 0;
        String type;
        switch (display) {
            case ShapedCraftingRecipeDisplay shaped -> {
                type = "ShapedCrafting";
                width = shaped.width();
                for (SlotDisplay slot : shaped.ingredients()) {
                    inputs.add(stacks(slot, context));
                }
            }
            case ShapelessCraftingRecipeDisplay shapeless -> {
                type = "ShapelessCrafting";
                for (SlotDisplay slot : shapeless.ingredients()) {
                    inputs.add(stacks(slot, context));
                }
            }
            case FurnaceRecipeDisplay furnace -> {
                type = "Furnace";
                inputs.add(stacks(furnace.ingredient(), context));
            }
            case StonecutterRecipeDisplay cutter -> {
                type = "Stonecutter";
                inputs.add(stacks(cutter.input(), context));
            }
            case SmithingRecipeDisplay smithing -> {
                type = "Smithing";
                inputs.add(stacks(smithing.template(), context));
                inputs.add(stacks(smithing.base(), context));
                inputs.add(stacks(smithing.addition(), context));
            }
            default -> type = display.getClass().getSimpleName().replace("RecipeDisplay", "");
        }
        return new BeiRecipe(raw.id(), type, width, inputs, outputs, stations);
    }
}
