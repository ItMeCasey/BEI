package com.itmecasey.bei.compat;

import com.itmecasey.bei.Bei;
import com.itmecasey.bei.api.CardPainter;
import com.itmecasey.bei.api.CustomRecipe;
import com.itmecasey.bei.api.FluidStacks;
import com.itmecasey.bei.api.RecipeCategory;
import com.itmecasey.bei.client.Draw;
import com.itmecasey.bei.index.BeiRecipe;
import dev.emi.emi.api.EmiDragDropHandler;
import dev.emi.emi.api.EmiExclusionArea;
import dev.emi.emi.api.EmiInitRegistry;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.EmiRecipeManager;
import dev.emi.emi.api.recipe.EmiRecipeSorting;
import dev.emi.emi.api.recipe.handler.EmiRecipeHandler;
import dev.emi.emi.api.stack.Comparison;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.serializer.EmiIngredientSerializer;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.material.Fluid;

/**
 * Lightweight EMI plugin bridge for Fabric 1.21.1: discovers {@code "emi"} Fabric entrypoints,
 * collects categories, workstations, recipes (with WidgetHolder card rendering), exclusion areas,
 * drag-and-drop ghost targets, extra stacks, and hidden stack predicates.
 */
public final class EmiBridge {
    private static boolean loaded;
    private static List<EmiPlugin> plugins = List.of();
    private static final Map<String, EmiRecipeCategory> CATEGORIES = new LinkedHashMap<>();
    private static final Map<String, List<ItemStack>> WORKSTATIONS = new LinkedHashMap<>();
    private static final List<EmiRecipe> RECIPES = new ArrayList<>();
    private static final List<ExclusionEntry> EXCLUSIONS = new ArrayList<>();
    private static final List<DragEntry> DRAG_HANDLERS = new ArrayList<>();
    private static final List<ItemStack> EXTRA_ITEMS = new ArrayList<>();
    private static final List<Predicate<EmiStack>> REMOVED_PREDICATES = new ArrayList<>();

    private record ExclusionEntry(Class<?> screenClass, EmiExclusionArea<Screen> area) {}
    private record DragEntry(Class<?> screenClass, EmiDragDropHandler<Screen> handler) {}

    private EmiBridge() {}

    public static synchronized void loadOnce() {
        if (loaded) return;
        loaded = true;
        loadPlugins(discoverPlugins());
    }

    public static synchronized void reload() {
        if (!loaded) { loadOnce(); return; }
        loadPlugins(plugins);
    }

    static synchronized void loadPlugins(List<EmiPlugin> found) {
        CATEGORIES.clear();
        WORKSTATIONS.clear();
        RECIPES.clear();
        EXCLUSIONS.clear();
        DRAG_HANDLERS.clear();
        EXTRA_ITEMS.clear();
        REMOVED_PREDICATES.clear();
        plugins = List.copyOf(found);

        EmiInitRegistry initReg = proxy(EmiInitRegistry.class, (self, method, args) -> null);
        for (EmiPlugin plugin : plugins) {
            try {
                plugin.initialize(initReg);
            } catch (RuntimeException | LinkageError e) {
                Bei.LOGGER.warn("EMI plugin {} failed during initialize", plugin.getClass().getName(), e);
            }
        }

        EmiRegistry reg = registry();
        for (EmiPlugin plugin : plugins) {
            try {
                plugin.register(reg);
            } catch (RuntimeException | LinkageError e) {
                Bei.LOGGER.warn("EMI plugin {} failed during register", plugin.getClass().getName(), e);
            }
        }

        Bei.LOGGER.info("EMI bridge loaded {} plugin(s): {} categories, {} recipes, {} exclusion area(s), {} drag handler(s)",
                plugins.size(), CATEGORIES.size(), RECIPES.size(), EXCLUSIONS.size(), DRAG_HANDLERS.size());
    }

    private static List<EmiPlugin> discoverPlugins() {
        List<EmiPlugin> out = new ArrayList<>();
        try {
            for (var container : FabricLoader.getInstance().getEntrypointContainers("emi", Object.class)) {
                try {
                    Object inst = container.getEntrypoint();
                    if (inst instanceof EmiPlugin plugin && !plugin.getClass().getName().startsWith("dev.emi.emi.")) {
                        out.add(plugin);
                    }
                } catch (RuntimeException | LinkageError e) {
                    Bei.LOGGER.warn("Could not load EMI plugin from {}", container.getProvider().getMetadata().getId(), e);
                }
            }
        } catch (RuntimeException | LinkageError ignored) {}
        return out;
    }

    private static List<Bounds> evalExclusions(Object screen) {
        if (!(screen instanceof Screen s) || EXCLUSIONS.isEmpty()) return List.of();
        List<Bounds> out = new ArrayList<>();
        for (ExclusionEntry entry : EXCLUSIONS) {
            if (!entry.screenClass().isInstance(s)) continue;
            try {
                entry.area().addExclusionArea(s, b -> {
                    if (b != null) out.add(b);
                });
            } catch (RuntimeException | LinkageError e) {
                Bei.LOGGER.debug("An EMI exclusion area handler failed", e);
            }
        }
        return out;
    }

    public static synchronized int extraRight(Object screen, int guiRight) {
        int right = guiRight;
        for (Bounds b : evalExclusions(screen)) {
            if (b.x() >= guiRight - 4) right = Math.max(right, b.x() + b.width());
        }
        return right;
    }

    public static synchronized int extraLeft(Object screen, int guiLeft) {
        int left = guiLeft;
        for (Bounds b : evalExclusions(screen)) {
            if (b.x() + b.width() <= guiLeft + 4) left = Math.min(left, b.x());
        }
        return left;
    }

    public static synchronized boolean clickAreas(Object screen, int guiLeft, int guiTop, double mouseX, double mouseY) {
        return false;
    }

    public static synchronized List<GhostTarget> ghostTargets(Object screen, ItemStack stack) {
        if (!(screen instanceof Screen s) || stack == null || stack.isEmpty() || DRAG_HANDLERS.isEmpty()) {
            return List.of();
        }
        EmiStack emiStack = EmiStack.of(stack);
        List<GhostTarget> out = new ArrayList<>();
        // Offer a full-screen drop delegator for generic/screen drag-drop handlers that inspect dropStack(screen, ing, x, y).
        for (DragEntry entry : DRAG_HANDLERS) {
            if (!entry.screenClass().isInstance(s)) continue;
            out.add(new GhostTarget(0, 0, s.width > 0 ? s.width : 10000, s.height > 0 ? s.height : 10000, dropped -> {
                try {
                    entry.handler().dropStack(s, EmiStack.of(dropped), 0, 0);
                } catch (RuntimeException | LinkageError ignored) {}
            }, () -> {}));
        }
        return out;
    }

    /** Direct screen-coordinate drop dispatch for tests and callers that have the exact drop point. */
    static synchronized boolean dropAt(Screen screen, ItemStack stack, int x, int y) {
        EmiStack emiStack = EmiStack.of(stack);
        for (DragEntry entry : DRAG_HANDLERS) {
            if (!entry.screenClass().isInstance(screen)) continue;
            try {
                if (entry.handler().dropStack(screen, emiStack, x, y)) return true;
            } catch (RuntimeException | LinkageError ignored) {}
        }
        return false;
    }

    static synchronized boolean isRemoved(EmiStack stack) {
        for (Predicate<EmiStack> pred : REMOVED_PREDICATES) {
            try {
                if (pred.test(stack)) return true;
            } catch (RuntimeException | LinkageError ignored) {}
        }
        return false;
    }

    public static synchronized List<BeiRecipe> contribute() {
        List<BeiRecipe> out = new ArrayList<>();
        int index = 0;
        for (EmiRecipe recipe : RECIPES) {
            try {
                EmiRecipeCategory cat = recipe.getCategory();
                ResourceLocation catId = cat != null && cat.getId() != null ? cat.getId() : Bei.id("emi_" + index);
                String catKey = catId.toString();
                List<List<ItemStack>> inputs = new ArrayList<>();
                for (EmiIngredient ing : recipe.getInputs()) {
                    List<ItemStack> slot = new ArrayList<>();
                    if (ing != null) {
                        for (EmiStack s : ing.getEmiStacks()) {
                            ItemStack st = itemOf(s);
                            if (!st.isEmpty()) slot.add(st);
                        }
                    }
                    inputs.add(slot);
                }
                List<ItemStack> outputs = new ArrayList<>();
                for (EmiStack s : recipe.getOutputs()) {
                    ItemStack st = itemOf(s);
                    if (!st.isEmpty()) outputs.add(st);
                }
                List<ItemStack> stations = WORKSTATIONS.getOrDefault(catKey, List.of());
                int w = Math.max(80, recipe.getDisplayWidth());
                int h = Math.max(36, recipe.getDisplayHeight());
                List<Widget> widgets = new ArrayList<>();
                WidgetHolder holder = new WidgetHolder() {
                    @Override public int getWidth() { return w; }
                    @Override public int getHeight() { return h; }
                    @Override public <T extends Widget> T add(T widget) {
                        if (widget != null) widgets.add(widget);
                        return widget;
                    }
                };
                try {
                    recipe.addWidgets(holder);
                } catch (RuntimeException | LinkageError ignored) {}

                ItemStack icon = !stations.isEmpty() ? stations.get(0) : new ItemStack(Items.CRAFTING_TABLE);
                RecipeCategory.Builder catBuilder = RecipeCategory.builder(catId)
                        .title(cat != null ? cat.getName() : Component.literal(catId.getPath()))
                        .station(icon)
                        .size(w, h)
                        .painter(widgets.isEmpty() ? null : widgetPainter());
                for (Widget widget : widgets) {
                    if (widget instanceof SlotWidget sw) {
                        Bounds b = sw.getBounds();
                        if (sw.getRecipe() != null) catBuilder.output(b.x() + 1, b.y() + 1);
                        else catBuilder.input(b.x() + 1, b.y() + 1);
                    }
                }
                CustomRecipe custom = null;
                if (!widgets.isEmpty() && !outputs.isEmpty()) {
                    CustomRecipe.Builder cb = CustomRecipe.builder().id("emi:" + catKey + "/" + index);
                    for (List<ItemStack> slot : inputs) if (!slot.isEmpty()) cb.input(slot);
                    for (ItemStack o : outputs) if (!o.isEmpty()) cb.output(o);
                    cb.data(List.copyOf(widgets));
                    custom = cb.build();
                }
                String id = recipe.getId() != null ? recipe.getId().toString() : "emi:" + catKey + "/" + index;
                out.add(new BeiRecipe(id, catKey, 0, inputs, outputs, stations, catBuilder.build(), custom));
                index++;
            } catch (RuntimeException | LinkageError e) {
                Bei.LOGGER.debug("Skipped an EMI recipe", e);
            }
        }
        return out;
    }

    public static BeiRecipe extended(Object holder, BeiRecipe current) { return null; }
    public static BeiRecipe extendedById(String id, BeiRecipe current) { return null; }
    public static synchronized boolean handlesRecipeType(String recipeType) { return CATEGORIES.containsKey(recipeType); }

    private static CardPainter widgetPainter() {
        return (g, recipe, mouseX, mouseY) -> {
            if (g == null || !(recipe.data() instanceof List<?> rawList)) return;
            for (Object obj : rawList) {
                if (obj instanceof Widget w) {
                    try {
                        w.render(g, mouseX, mouseY, 0F);
                    } catch (RuntimeException | LinkageError ignored) {}
                }
            }
        };
    }

    private static ItemStack itemOf(EmiStack stack) {
        if (stack == null || stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack is = stack.getItemStack();
        if (is != null && !is.isEmpty()) return is.copy();
        if (stack.getKey() instanceof Fluid fluid) {
            return FluidStacks.of(fluid, stack.getAmount());
        }
        return ItemStack.EMPTY;
    }

    @SuppressWarnings("unchecked")
    private static EmiRegistry registry() {
        return new EmiRegistry() {
            @Override public RecipeManager getRecipeManager() {
                try {
                    Minecraft mc = Minecraft.getInstance();
                    return mc != null && mc.level != null ? mc.level.getRecipeManager() : null;
                } catch (RuntimeException | LinkageError e) {
                    return null;
                }
            }
            @Override public void addCategory(EmiRecipeCategory category) {
                if (category != null && category.getId() != null) CATEGORIES.put(category.getId().toString(), category);
            }
            @Override public void addWorkstation(EmiRecipeCategory category, EmiIngredient workstation) {
                if (category == null || category.getId() == null || workstation == null) return;
                List<ItemStack> ws = WORKSTATIONS.computeIfAbsent(category.getId().toString(), k -> new ArrayList<>());
                for (EmiStack s : workstation.getEmiStacks()) {
                    ItemStack st = itemOf(s);
                    if (!st.isEmpty()) ws.add(st);
                }
            }
            @Override public void addRecipe(EmiRecipe recipe) {
                if (recipe != null) RECIPES.add(recipe);
            }
            @Override public void removeRecipes(Predicate<EmiRecipe> predicate) {
                if (predicate != null) RECIPES.removeIf(predicate);
            }
            @Override public void addDeferredRecipes(java.util.function.Consumer<java.util.function.Consumer<EmiRecipe>> consumer) {
                if (consumer != null) consumer.accept(this::addRecipe);
            }
            @Override public void addEmiStack(EmiStack stack) {
                ItemStack st = itemOf(stack);
                if (!st.isEmpty()) EXTRA_ITEMS.add(st);
            }
            @Override public void addEmiStackAfter(EmiStack stack, Predicate<EmiStack> predicate) { addEmiStack(stack); }
            @Override public void removeEmiStacks(Predicate<EmiStack> predicate) {
                if (predicate != null) REMOVED_PREDICATES.add(predicate);
            }
            @Override public <T extends Screen> void addExclusionArea(Class<T> clazz, EmiExclusionArea<T> area) {
                if (clazz != null && area != null) EXCLUSIONS.add(new ExclusionEntry(clazz, (EmiExclusionArea<Screen>) area));
            }
            @Override public void addGenericExclusionArea(EmiExclusionArea<Screen> area) {
                if (area != null) EXCLUSIONS.add(new ExclusionEntry(Screen.class, area));
            }
            @Override public <T extends Screen> void addDragDropHandler(Class<T> clazz, EmiDragDropHandler<T> handler) {
                if (clazz != null && handler != null) DRAG_HANDLERS.add(new DragEntry(clazz, (EmiDragDropHandler<Screen>) handler));
            }
            @Override public void addGenericDragDropHandler(EmiDragDropHandler<Screen> handler) {
                if (handler != null) DRAG_HANDLERS.add(new DragEntry(Screen.class, handler));
            }
            @Override public <T extends net.minecraft.world.inventory.AbstractContainerMenu> void addRecipeHandler(
                    net.minecraft.world.inventory.MenuType<T> type, EmiRecipeHandler<T> handler) {}
            @Override public void setDefaultComparison(Object key, java.util.function.Function<Comparison, Comparison> comparison) {}
            @Override public void addAlias(EmiIngredient stack, Component text) {}
            @Override public <T extends Screen> void addScreenBoundsProvider(Class<T> clazz, dev.emi.emi.api.EmiScreenBoundsProvider<T> provider) {}
            @Override public void addGenericScreenBoundsProvider(dev.emi.emi.api.EmiScreenBoundsProvider<Screen> provider) {}
            @Override public boolean isStackDisabled(EmiIngredient stack) { return false; }
            @Override public <T extends EmiIngredient> void addIngredientSerializer(Class<T> clazz, EmiIngredientSerializer<T> serializer) {}
            @Override public <T extends Screen> void addStackProvider(Class<T> clazz, dev.emi.emi.api.EmiStackProvider<T> provider) {}
            @Override public void addGenericStackProvider(dev.emi.emi.api.EmiStackProvider<Screen> provider) {}
            @Override public void addRecipeDecorator(dev.emi.emi.api.recipe.EmiRecipeDecorator decorator) {}
        };
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> iface, java.lang.reflect.InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(EmiBridge.class.getClassLoader(), new Class<?>[] {iface}, handler);
    }
}
