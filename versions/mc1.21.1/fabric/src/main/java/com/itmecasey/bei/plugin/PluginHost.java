package com.itmecasey.bei.plugin;

import com.itmecasey.bei.Bei;
import com.itmecasey.bei.api.CustomRecipe;
import com.itmecasey.bei.api.IBeiPlugin;
import com.itmecasey.bei.api.IRecipeRegistration;
import com.itmecasey.bei.api.RecipeCategory;
import com.itmecasey.bei.index.BeiRecipe;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.item.ItemStack;

/**
 * Finds BEI plugins through Fabric's {@code "bei"} entrypoint (plus {@link ExamplePlugin} when
 * {@code -Dbei.examples=true} is set).
 */
public final class PluginHost {
    private static List<IBeiPlugin> plugins = List.of();
    private static final Map<String, RecipeCategory> CATEGORIES = new LinkedHashMap<>();

    private PluginHost() {
    }

    private static boolean loaded;

    public static synchronized void loadOnce() {
        if (!loaded) {
            loaded = true;
            load();
        }
    }

    private static void load() {
        List<IBeiPlugin> found = new ArrayList<>();
        try {
            for (IBeiPlugin plugin : FabricLoader.getInstance().getEntrypoints("bei", IBeiPlugin.class)) {
                found.add(plugin);
            }
        } catch (RuntimeException | LinkageError e) {
            Bei.LOGGER.warn("Could not read BEI Fabric entrypoints", e);
        }
        if (Boolean.getBoolean("bei.examples")) {
            try {
                found.add(new ExamplePlugin());
            } catch (RuntimeException | LinkageError e) {
                Bei.LOGGER.warn("Could not load BEI ExamplePlugin", e);
            }
        }
        plugins = List.copyOf(found);
        for (IBeiPlugin plugin : plugins) {
            try {
                plugin.registerCategories(category -> CATEGORIES.put(category.id().toString(), category));
            } catch (RuntimeException | LinkageError e) {
                Bei.LOGGER.warn("The BEI plugin {} failed to register its categories", plugin.getClass().getName(), e);
            }
        }
        TransferHost.clear();
        for (IBeiPlugin plugin : plugins) {
            try {
                plugin.registerTransfers(TransferHost::register);
            } catch (RuntimeException | LinkageError e) {
                Bei.LOGGER.warn("The BEI plugin {} failed to register its transfer handlers", plugin.getClass().getName(), e);
            }
        }
        com.itmecasey.bei.client.SearchAccess search = new com.itmecasey.bei.client.SearchAccess();
        for (IBeiPlugin plugin : plugins) {
            try {
                plugin.registerSearch(search);
            } catch (RuntimeException | LinkageError e) {
                Bei.LOGGER.warn("The BEI plugin {} failed to take the search access", plugin.getClass().getName(), e);
            }
        }
        for (IBeiPlugin plugin : plugins) {
            try {
                plugin.registerStorageSources(com.itmecasey.bei.project.InventoryScanner::register);
            } catch (RuntimeException | LinkageError e) {
                Bei.LOGGER.warn("The BEI plugin {} failed to register its storage sources", plugin.getClass().getName(), e);
            }
        }
        Bei.LOGGER.info("Loaded {} BEI plugin(s) with {} recipe categories", plugins.size(), CATEGORIES.size());
    }

    public static synchronized List<BeiRecipe> contribute() {
        List<BeiRecipe> out = new ArrayList<>();
        int[] counter = {0};
        IRecipeRegistration registration = (category, recipe) -> {
            try {
                CATEGORIES.putIfAbsent(category.id().toString(), category);
                out.add(convert(category, recipe, counter[0]++));
            } catch (RuntimeException e) {
                Bei.LOGGER.warn("Skipped a bad recipe of {}", category.id(), e);
            }
        };
        for (IBeiPlugin plugin : plugins) {
            try {
                plugin.registerRecipes(registration);
            } catch (RuntimeException | LinkageError e) {
                Bei.LOGGER.warn("The BEI plugin {} failed to register recipes", plugin.getClass().getName(), e);
            }
        }
        out.addAll(com.itmecasey.bei.compat.JeiHooks.contribute());
        return out;
    }

    private static BeiRecipe convert(RecipeCategory category, CustomRecipe recipe, int number) {
        List<List<ItemStack>> inputs = new ArrayList<>();
        for (List<ItemStack> slot : recipe.inputs()) {
            List<ItemStack> usable = new ArrayList<>();
            for (ItemStack stack : slot) {
                if (!stack.isEmpty()) {
                    usable.add(stack);
                }
            }
            inputs.add(usable);
        }
        String id = recipe.id() != null ? recipe.id() : category.id() + "/" + number;
        return new BeiRecipe(id, category.id().toString(), 0, inputs, List.copyOf(recipe.outputs()),
                List.of(category.station()), category, recipe);
    }
}
