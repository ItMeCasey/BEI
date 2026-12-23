package com.itmecasey.bei.compat;

import com.itmecasey.bei.Bei;
import com.itmecasey.bei.api.CustomRecipe;
import com.itmecasey.bei.api.FluidStacks;
import com.itmecasey.bei.api.RecipeCategory;
import com.itmecasey.bei.client.Ui;
import com.itmecasey.bei.client.ViewerFacade;
import com.itmecasey.bei.index.BeiRecipe;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;
import me.shedaniel.math.Point;
import me.shedaniel.math.Rectangle;
import me.shedaniel.rei.api.client.ClientHelper;
import me.shedaniel.rei.api.client.entry.filtering.base.BasicFilteringRule;
import me.shedaniel.rei.api.client.gui.drag.DraggableStack;
import me.shedaniel.rei.api.client.gui.drag.DraggableStackVisitor;
import me.shedaniel.rei.api.client.gui.drag.DraggingContext;
import me.shedaniel.rei.api.client.gui.widgets.Tooltip;
import me.shedaniel.rei.api.client.gui.widgets.TooltipContext;
import me.shedaniel.rei.api.client.gui.widgets.Widget;
import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.client.registry.category.CategoryRegistry;
import me.shedaniel.rei.api.client.registry.display.DisplayCategory;
import me.shedaniel.rei.api.client.registry.display.DisplayRegistry;
import me.shedaniel.rei.api.client.registry.entry.EntryRegistry;
import me.shedaniel.rei.api.client.registry.screen.ClickArea;
import me.shedaniel.rei.api.client.registry.screen.ExclusionZones;
import me.shedaniel.rei.api.client.registry.screen.ExclusionZonesProvider;
import me.shedaniel.rei.api.client.registry.screen.ScreenRegistry;
import me.shedaniel.rei.api.client.registry.transfer.TransferHandler;
import me.shedaniel.rei.api.client.registry.transfer.TransferHandlerRegistry;
import me.shedaniel.rei.api.common.category.CategoryIdentifier;
import me.shedaniel.rei.api.common.display.Display;
import me.shedaniel.rei.api.common.entry.EntryIngredient;
import me.shedaniel.rei.api.common.entry.EntryStack;
import me.shedaniel.rei.api.common.entry.type.EntryDefinition;
import me.shedaniel.rei.api.common.plugins.REICommonPlugin;
import me.shedaniel.rei.impl.ClientInternals;
import me.shedaniel.rei.impl.Internals;
import me.shedaniel.rei.impl.common.InternalLogger;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

/**
 * Lightweight REI plugin bridge for Fabric: attaches minimal {@link Internals} and
 * {@link ClientInternals} providers, discovers {@code rei_client}/{@code rei_plugins}/{@code rei_common}
 * entrypoints, and exposes categories, displays, workstations, exclusion zones, draggable ghost drop
 * targets, click areas, extra/hidden entries, and transfer handlers to BEI.
 */
public final class ReiBridge {
    private static boolean internalsReady;
    private static boolean loaded;

    private static List<REIClientPlugin> clientPlugins = List.of();
    private static final Map<String, DisplayCategory<?>> CATEGORIES = new LinkedHashMap<>();
    private static final Map<String, List<ItemStack>> WORKSTATIONS = new LinkedHashMap<>();
    private static final List<Display> DISPLAYS = new ArrayList<>();
    private static final List<ExclusionEntry> EXCLUSIONS = new ArrayList<>();
    private static final List<DraggableStackVisitor<Screen>> DRAG_VISITORS = new ArrayList<>();
    private static final List<ClickAreaEntry> CLICK_AREAS = new ArrayList<>();
    private static final List<TransferHandler> TRANSFER_HANDLERS = new ArrayList<>();
    private static final List<ItemStack> EXTRA_ITEMS = new ArrayList<>();

    private record ExclusionEntry(Class<?> screenClass, ExclusionZonesProvider<?> provider) {
    }

    private record ClickAreaEntry(Class<?> screenClass, ClickArea<?> area) {
    }

    private ReiBridge() {
    }

    // ---- public entry points called reflectively by JeiHooks ------------------------------------

    public static synchronized void loadOnce() {
        if (loaded) {
            return;
        }
        loaded = true;
        attachInternalsOnce();
        List<REIClientPlugin> found = discoverClientPlugins();
        loadPlugins(found);
    }

    public static synchronized void reload() {
        if (!loaded) {
            loadOnce();
            return;
        }
        loadPlugins(clientPlugins);
    }

    /** Loads a given list of REI client plugins (also called directly by unit tests). */
    static synchronized void loadPlugins(List<REIClientPlugin> plugins) {
        attachInternalsOnce();
        clearState();
        clientPlugins = List.copyOf(plugins);

        CategoryRegistry catReg = categoryRegistry();
        for (REIClientPlugin p : clientPlugins) {
            run(p, "categories", () -> p.registerCategories(catReg));
        }

        DisplayRegistry dispReg = displayRegistry();
        for (REIClientPlugin p : clientPlugins) {
            run(p, "displays", () -> p.registerDisplays(dispReg));
        }

        ExclusionZones zones = exclusionZones();
        for (REIClientPlugin p : clientPlugins) {
            run(p, "exclusion zones", () -> p.registerExclusionZones(zones));
        }

        ScreenRegistry screens = screenRegistry(zones);
        for (REIClientPlugin p : clientPlugins) {
            run(p, "screens", () -> p.registerScreens(screens));
        }

        EntryRegistry entries = entryRegistry();
        for (REIClientPlugin p : clientPlugins) {
            run(p, "entries", () -> p.registerEntries(entries));
        }

        BasicFilteringRule<?> filter = filteringRule();
        for (REIClientPlugin p : clientPlugins) {
            run(p, "filtering", () -> p.registerBasicEntryFiltering(filter));
        }

        TransferHandlerRegistry transfers = transferRegistry();
        for (REIClientPlugin p : clientPlugins) {
            run(p, "transfer handlers", () -> p.registerTransferHandlers(transfers));
        }

        Bei.LOGGER.info("REI bridge loaded {} plugin(s): {} categories, {} displays, {} exclusion zone(s), {} drag visitor(s)",
                clientPlugins.size(), CATEGORIES.size(), DISPLAYS.size(), EXCLUSIONS.size(), DRAG_VISITORS.size());
    }

    private static void clearState() {
        CATEGORIES.clear();
        WORKSTATIONS.clear();
        DISPLAYS.clear();
        EXCLUSIONS.clear();
        DRAG_VISITORS.clear();
        CLICK_AREAS.clear();
        TRANSFER_HANDLERS.clear();
        EXTRA_ITEMS.clear();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static List<Rectangle> evalExclusions(Object screen) {
        if (screen == null || EXCLUSIONS.isEmpty()) {
            return List.of();
        }
        List<Rectangle> out = new ArrayList<>();
        for (ExclusionEntry entry : EXCLUSIONS) {
            if (!entry.screenClass().isInstance(screen)) {
                continue;
            }
            try {
                Collection<Rectangle> rects = ((ExclusionZonesProvider) entry.provider()).provide(screen);
                if (rects != null) {
                    for (Rectangle r : rects) {
                        if (r != null) {
                            out.add(r);
                        }
                    }
                }
            } catch (RuntimeException | LinkageError e) {
                Bei.LOGGER.debug("A REI exclusion zone provider failed", e);
            }
        }
        return out;
    }

    public static synchronized int extraRight(Object screen, int guiRight) {
        int right = guiRight;
        for (Rectangle r : evalExclusions(screen)) {
            if (r.x >= guiRight - 4) {
                right = Math.max(right, r.x + r.width);
            }
        }
        return right;
    }

    public static synchronized int extraLeft(Object screen, int guiLeft) {
        int left = guiLeft;
        for (Rectangle r : evalExclusions(screen)) {
            if (r.x + r.width <= guiLeft + 4) {
                left = Math.min(left, r.x);
            }
        }
        return left;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static synchronized boolean clickAreas(Object screen, int guiLeft, int guiTop, double mouseX, double mouseY) {
        if (!(screen instanceof Screen s) || CLICK_AREAS.isEmpty()) {
            return false;
        }
        ClickArea.ClickAreaContext ctx = proxy(ClickArea.ClickAreaContext.class, (self, method, args) -> switch (method.getName()) {
            case "getScreen" -> s;
            case "getMousePosition" -> new Point(mouseX, mouseY);
            default -> fallback(method.getReturnType());
        });
        for (ClickAreaEntry entry : CLICK_AREAS) {
            if (!entry.screenClass().isInstance(screen)) {
                continue;
            }
            try {
                ClickArea.Result res = ((ClickArea) entry.area()).handle(ctx);
                if (res != null && res.isSuccessful()) {
                    List<String> ids = new ArrayList<>();
                    res.getCategories().forEach(id -> ids.add(String.valueOf(id)));
                    if (!ids.isEmpty()) {
                        ViewerFacade.showCategories(ids);
                        return true;
                    }
                }
            } catch (RuntimeException | LinkageError e) {
                Bei.LOGGER.debug("A REI click area handler failed", e);
            }
        }
        return false;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static synchronized List<GhostTarget> ghostTargets(Object screen, ItemStack stack) {
        if (!(screen instanceof Screen s) || stack == null || stack.isEmpty() || DRAG_VISITORS.isEmpty()) {
            return List.of();
        }
        EntryStack<ItemStack> entryStack = itemEntry(stack);
        DraggableStack draggable = proxy(DraggableStack.class, (self, method, args) -> switch (method.getName()) {
            case "getStack" -> entryStack;
            case "getOrigin" -> new Rectangle(0, 0, 16, 16);
            default -> fallback(method.getReturnType());
        });
        DraggingContext<Screen> ctx = proxy(DraggingContext.class, (self, method, args) -> switch (method.getName()) {
            case "getScreen" -> s;
            case "getCurrentPosition" -> new Point(0, 0);
            default -> fallback(method.getReturnType());
        });
        List<GhostTarget> out = new ArrayList<>();
        for (DraggableStackVisitor<Screen> visitor : DRAG_VISITORS) {
            try {
                if (!visitor.isHandingScreen(s)) {
                    continue;
                }
                Stream<DraggableStackVisitor.BoundsProvider> stream = visitor.getDraggableAcceptingBounds(ctx, draggable);
                if (stream == null) {
                    continue;
                }
                for (DraggableStackVisitor.BoundsProvider bp : stream.toList()) {
                    Rectangle r = extractRect(bp);
                    if (r == null) {
                        continue;
                    }
                    int cx = r.x + r.width / 2;
                    int cy = r.y + r.height / 2;
                    DraggableStackVisitor<Screen> vRef = visitor;
                    out.add(new GhostTarget(r.x, r.y, r.width, r.height, droppedStack -> {
                        EntryStack<ItemStack> es = itemEntry(droppedStack);
                        DraggableStack ds = proxy(DraggableStack.class, (self, method, args) -> switch (method.getName()) {
                            case "getStack" -> es;
                            case "getOrigin" -> new Rectangle(0, 0, 16, 16);
                            default -> fallback(method.getReturnType());
                        });
                        DraggingContext<Screen> dropCtx = proxy(DraggingContext.class, (self, method, args) -> switch (method.getName()) {
                            case "getScreen" -> s;
                            case "getCurrentPosition" -> new Point(cx, cy);
                            default -> fallback(method.getReturnType());
                        });
                        vRef.acceptDraggedStack(dropCtx, ds);
                    }, () -> {}));
                }
            } catch (RuntimeException | LinkageError e) {
                Bei.LOGGER.debug("A REI draggable stack visitor failed", e);
            }
        }
        return out;
    }

    private static @Nullable Rectangle extractRect(@Nullable DraggableStackVisitor.BoundsProvider boundsProvider) {
        if (boundsProvider == null) {
            return null;
        }
        net.minecraft.world.phys.shapes.VoxelShape vs = boundsProvider.bounds();
        if (vs == null || vs.isEmpty()) {
            return null;
        }
        net.minecraft.world.phys.AABB b = vs.bounds();
        return new Rectangle((int) Math.floor(b.minX), (int) Math.floor(b.minY),
                (int) Math.ceil(b.maxX - b.minX), (int) Math.ceil(b.maxY - b.minY));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static synchronized List<BeiRecipe> contribute() {
        List<BeiRecipe> out = new ArrayList<>();
        int index = 0;
        for (Display display : DISPLAYS) {
            try {
                String catId = String.valueOf(display.getCategoryIdentifier());
                DisplayCategory category = CATEGORIES.get(catId);
                List<List<ItemStack>> inputs = convertIngredients(display.getInputEntries());
                List<ItemStack> outputs = firstItems(display.getOutputEntries());
                List<ItemStack> stations = WORKSTATIONS.getOrDefault(catId, List.of());
                Identifier id = Identifier.tryParse(catId);
                if (id == null) {
                    id = Bei.id("rei_" + index);
                }
                Component title = category != null && category.getTitle() != null
                        ? category.getTitle() : Component.literal(id.getPath());
                ItemStack icon = !stations.isEmpty() ? stations.get(0) : new ItemStack(Items.CRAFTING_TABLE);
                int w = category != null ? Math.max(80, category.getDisplayWidth(display)) : 120;
                int h = category != null ? Math.max(40, category.getDisplayHeight()) : 40;
                List<Widget> widgets = category != null ? category.setupDisplay(display, new Rectangle(0, 0, w, h)) : null;
                boolean hasWidgets = widgets != null && !widgets.isEmpty();
                RecipeCategory.Builder catBuilder = RecipeCategory.builder(id)
                        .title(title)
                        .station(icon)
                        .size(w, h)
                        .painter(hasWidgets ? ReiWidgets.widgetPainter() : null);
                if (hasWidgets) {
                    List<ReiWidgets.BeiSlot> foundSlots = new ArrayList<>();
                    collectSlots(widgets, foundSlots);
                    for (ReiWidgets.BeiSlot slot : foundSlots) {
                        Rectangle ib = slot.getInnerBounds();
                        if (slot.getNoticeMark() == me.shedaniel.rei.api.client.gui.widgets.Slot.OUTPUT) {
                            catBuilder.output(ib.x, ib.y);
                        } else {
                            catBuilder.input(ib.x, ib.y);
                        }
                    }
                }
                RecipeCategory beiCat = catBuilder.build();
                CustomRecipe custom = null;
                if (hasWidgets && !outputs.isEmpty()) {
                    CustomRecipe.Builder cb = CustomRecipe.builder().id("rei:" + catId + "/" + index);
                    for (List<ItemStack> slot : inputs) {
                        if (!slot.isEmpty()) {
                            cb.input(slot);
                        }
                    }
                    for (ItemStack o : outputs) {
                        if (!o.isEmpty()) {
                            cb.output(o);
                        }
                    }
                    cb.data(List.copyOf(widgets));
                    custom = cb.build();
                }
                String recipeId = display.getDisplayLocation()
                        .map(Identifier::toString)
                        .orElse("rei:" + catId + "/" + index);
                out.add(new BeiRecipe(recipeId, catId, 0, inputs, outputs, stations, beiCat, custom));
                index++;
            } catch (RuntimeException | LinkageError e) {
                Bei.LOGGER.debug("Skipped a REI display", e);
            }
        }
        return out;
    }

    public static BeiRecipe extended(Object holder, BeiRecipe current) {
        return null;
    }

    public static BeiRecipe extendedById(String id, BeiRecipe current) {
        return null;
    }

    public static synchronized boolean handlesRecipeType(String recipeType) {
        return CATEGORIES.containsKey(recipeType);
    }

    // ---- discovery ------------------------------------------------------------------------------

    private static List<REIClientPlugin> discoverClientPlugins() {
        List<REIClientPlugin> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String key : new String[] {"rei_client", "rei_plugins"}) {
            try {
                for (var container : FabricLoader.getInstance().getEntrypointContainers(key, Object.class)) {
                    try {
                        Object instance = container.getEntrypoint();
                        if (instance instanceof REIClientPlugin plugin) {
                            String cn = plugin.getClass().getName();
                            if (!cn.startsWith("me.shedaniel.rei.") && seen.add(cn)) {
                                out.add(plugin);
                            }
                        }
                    } catch (RuntimeException | LinkageError e) {
                        Bei.LOGGER.warn("Could not load REI plugin from {}", container.getProvider().getMetadata().getId(), e);
                    }
                }
            } catch (RuntimeException | LinkageError e) {
                Bei.LOGGER.debug("Could not read REI entrypoint '{}'", key, e);
            }
        }
        // Also let rei_common plugins register anything common if needed.
        try {
            for (var container : FabricLoader.getInstance().getEntrypointContainers("rei_common", REICommonPlugin.class)) {
                try {
                    Object p = container.getEntrypoint();
                    if (p instanceof REIClientPlugin cp && !cp.getClass().getName().startsWith("me.shedaniel.rei.")
                            && seen.add(cp.getClass().getName())) {
                        out.add(cp);
                    }
                } catch (RuntimeException | LinkageError e) {
                    Bei.LOGGER.debug("Skipped rei_common plugin from {}", container.getProvider().getMetadata().getId(), e);
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // No common entrypoints.
        }
        return out;
    }

    private static void run(REIClientPlugin plugin, String phase, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException | LinkageError e) {
            Bei.LOGGER.warn("REI plugin {} failed while registering {} with BEI", plugin.getClass().getName(), phase, e);
        }
    }

    private static void collectSlots(List<Widget> widgets, List<ReiWidgets.BeiSlot> out) {
        for (Widget w : widgets) {
            if (w instanceof ReiWidgets.BeiSlot slot) {
                out.add(slot);
            } else if (w instanceof ReiWidgets.GroupWidget group) {
                collectSlots(group.children, out);
            } else if (w instanceof ReiWidgets.TranslatedWidget tr && tr.delegate instanceof ReiWidgets.BeiSlot slot) {
                out.add(slot);
            }
        }
    }

    // ---- REI Internals SPI bootstrap ------------------------------------------------------------

    private static boolean onDedicatedServer() {
        try {
            return net.fabricmc.loader.api.FabricLoader.getInstance().getEnvironmentType() == net.fabricmc.api.EnvType.SERVER;
        } catch (RuntimeException | LinkageError e) {
            return false; // Unit tests run without a Fabric launcher.
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static synchronized void attachInternalsOnce() {
        if (internalsReady) {
            return;
        }
        internalsReady = true;

        Internals.EntryStackProvider stackProvider = new Internals.EntryStackProvider() {
            @Override
            public EntryStack<Unit> empty() {
                return emptyEntry();
            }

            @Override
            public <T> EntryStack<T> of(EntryDefinition<T> definition, T value) {
                return makeEntry(definition, value);
            }
        };
        Internals.attachInstanceSupplier(stackProvider, "entryStackProvider");

        Internals.EntryIngredientProvider ingProvider = new Internals.EntryIngredientProvider() {
            @Override
            public EntryIngredient empty() {
                return ingredient(List.of());
            }

            @Override
            public EntryIngredient of(EntryStack<?> stack) {
                return ingredient(stack == null || stack.isEmpty() ? List.of() : List.of(stack));
            }

            @Override
            public EntryIngredient of(EntryStack<?>... stacks) {
                return ingredient(stacks == null ? List.of() : List.of(stacks));
            }

            @Override
            public EntryIngredient of(Iterable<EntryStack<?>> stacks) {
                List<EntryStack<?>> list = new ArrayList<>();
                if (stacks != null) {
                    stacks.forEach(list::add);
                }
                return ingredient(list);
            }

            @Override
            public EntryIngredient.Builder builder() {
                return ingredientBuilder(new ArrayList<>());
            }

            @Override
            public EntryIngredient.Builder builder(int initialCapacity) {
                return ingredientBuilder(new ArrayList<>(Math.max(0, initialCapacity)));
            }
        };
        Internals.attachInstanceSupplier(ingProvider, "entryIngredientProvider");

        Function<Identifier, me.shedaniel.rei.api.common.entry.type.EntryType<?>> entryTypeFn = id -> {
            Identifier key = id != null ? id : Identifier.fromNamespaceAndPath("minecraft", "item");
            return proxy(me.shedaniel.rei.api.common.entry.type.EntryType.class, (self, method, args) -> switch (method.getName()) {
                case "getId", "getIdentifier" -> key;
                case "cast" -> self;
                case "getDefinition" -> proxy(EntryDefinition.class, (dSelf, dMethod, dArgs) -> switch (dMethod.getName()) {
                    case "getType" -> self;
                    case "getIdentifier" -> key;
                    case "isEmpty" -> dArgs.length == 2 && (dArgs[1] == null || (dArgs[1] instanceof ItemStack s && s.isEmpty()));
                    default -> fallback(dMethod.getReturnType());
                });
                case "toString" -> key.toString();
                case "equals" -> args.length == 1 && args[0] != null && String.valueOf(args[0]).equals(key.toString());
                case "hashCode" -> key.hashCode();
                default -> fallback(method.getReturnType());
            });
        };
        Internals.attachInstance(entryTypeFn, "entryTypeDeferred");

        Function<String, CategoryIdentifier<?>> catIdFn = name -> {
            Identifier id = Identifier.tryParse(name);
            return proxy(CategoryIdentifier.class, (self, method, args) -> switch (method.getName()) {
                case "getIdentifier" -> id != null ? id : Identifier.fromNamespaceAndPath("minecraft", "empty");
                case "getNamespace" -> id != null ? id.getNamespace() : "minecraft";
                case "getPath" -> id != null ? id.getPath() : "empty";
                case "toString" -> id != null ? id.toString() : name;
                case "equals" -> args.length == 1 && args[0] != null && String.valueOf(args[0]).equals(String.valueOf(id != null ? id : name));
                case "hashCode" -> (id != null ? id.toString() : name).hashCode();
                default -> fallback(method.getReturnType());
            });
        };
        Internals.attachInstance(catIdFn, "categoryIdentifier");

        InternalLogger logger = new InternalLogger() {
            @Override
            public void throwException(Throwable t) {
                Bei.LOGGER.warn("REI bridge error", t);
            }

            @Override
            public void log(org.apache.logging.log4j.Level level, String message) {
                Bei.LOGGER.info("[REI] {}", message);
            }

            @Override
            public void log(org.apache.logging.log4j.Level level, String message, Throwable t) {
                Bei.LOGGER.warn("[REI] " + message, t);
            }
        };
        Internals.attachInstanceSupplier(logger, "logger");

        Function<Ingredient, EntryIngredient> ingConvertFn = ing -> {
            List<EntryStack<?>> stacks = new ArrayList<>();
            if (ing != null) {
                for (ItemStack s : JeiBridge.stacksOf(ing)) {
                    stacks.add(itemEntry(s));
                }
            }
            return ingredient(stacks);
        };
        Internals.attachInstance(ingConvertFn, "ingredientToEntryIngredient");

        java.util.function.Supplier<net.minecraft.core.RegistryAccess> regSupplier = () -> {
            try {
                Minecraft mc = Minecraft.getInstance();
                if (mc != null && mc.level != null) {
                    return mc.level.registryAccess();
                }
            } catch (RuntimeException | LinkageError e) {
                // Headless / test environment.
            }
            return net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        };
        Internals.attachInstance(regSupplier, "registryAccess");

        if (onDedicatedServer()) {
            return; // The rest is REI's client API, which a server cannot load.
        }
        ClientInternals.attachInstanceSupplier(ReiWidgets.provider(), "widgetsProvider");
        // Widgets ask REI's runtime for things like the dark theme. Without REI, answer with empty defaults.
        ClientInternals.attachInstanceSupplier(proxy(me.shedaniel.rei.api.common.plugins.PluginManager.class,
                (self, method, args) -> method.getName().equals("get") && args[0] instanceof Class<?> type && type.isInterface()
                        ? proxy(type, (s, m, a) -> fallback(m.getReturnType()))
                        : fallback(method.getReturnType())), "clientPluginManager");

        ClientHelper clientHelper = proxy(ClientHelper.class, (self, method, args) -> switch (method.getName()) {
            case "getModFromModId" -> args.length == 1 && args[0] != null ? Ui.modDisplayName(args[0].toString()) : "";
            case "getFormattedModFromModId" -> Component.literal(args.length == 1 && args[0] != null ? Ui.modDisplayName(args[0].toString()) : "");
            case "isCheating" -> false;
            case "tryCheatingEntry" -> false;
            case "openView" -> true;
            default -> fallback(method.getReturnType());
        });
        ClientInternals.attachInstanceSupplier(clientHelper, "clientHelper");

        ClientInternals.attachInstance((Function<Boolean, ClickArea.Result>) ok -> clickAreaResult(ok, new ArrayList<>()),
                "clickAreaHandlerResult");

        ClientInternals.attachInstance((Function<Object, Tooltip.Entry>) obj -> proxy(Tooltip.Entry.class,
                (self, method, args) -> switch (method.getName()) {
                    case "getAsText" -> obj instanceof Component c ? c : Component.literal(String.valueOf(obj));
                    case "isText" -> !(obj instanceof net.minecraft.world.inventory.tooltip.TooltipComponent);
                    case "getAsTooltipComponent" -> obj instanceof net.minecraft.world.inventory.tooltip.TooltipComponent tc ? tc : null;
                    default -> fallback(method.getReturnType());
                }), "tooltipEntryProvider");

        ClientInternals.attachInstance((java.util.function.BiFunction<Point, Collection<Tooltip.Entry>, Tooltip>) (p, entries) ->
                proxy(Tooltip.class, (self, method, args) -> switch (method.getName()) {
                    case "getX" -> p != null ? p.x : 0;
                    case "getY" -> p != null ? p.y : 0;
                    case "entries" -> entries == null ? List.of() : List.copyOf(entries);
                    case "getContext" -> null;
                    default -> fallback(method.getReturnType());
                }), "tooltipProvider");

        ClientInternals.attachInstance((ClientInternals.QuadFunction<Point, net.minecraft.world.item.TooltipFlag, Boolean, net.minecraft.world.item.Item.TooltipContext, TooltipContext>)
                (p, flag, mod, ctx) -> proxy(TooltipContext.class, (self, method, args) -> switch (method.getName()) {
                    case "getPoint" -> p;
                    case "getFlag" -> flag;
                    case "isSearch" -> Boolean.TRUE.equals(mod);
                    case "vanillaContext" -> ctx;
                    default -> fallback(method.getReturnType());
                }), "tooltipContextProvider");

        me.shedaniel.rei.api.client.entry.renderer.EntryRenderer<?> emptyRenderer =
                proxy(me.shedaniel.rei.api.client.entry.renderer.EntryRenderer.class, (self, method, args) -> fallback(method.getReturnType()));
        ClientInternals.attachInstanceSupplier(emptyRenderer, "emptyEntryRenderer");
    }

    private static ClickArea.Result clickAreaResult(boolean success, List<CategoryIdentifier<?>> categories) {
        return proxy(ClickArea.Result.class, (self, method, args) -> switch (method.getName()) {
            case "isSuccessful" -> success;
            case "category" -> {
                if (args.length == 1 && args[0] instanceof CategoryIdentifier<?> cid) {
                    categories.add(cid);
                }
                yield self;
            }
            case "categories" -> {
                if (args.length == 1 && args[0] instanceof Collection<?> c) {
                    for (Object o : c) {
                        if (o instanceof CategoryIdentifier<?> cid) {
                            categories.add(cid);
                        }
                    }
                }
                yield self;
            }
            case "getCategories" -> Stream.of(categories.toArray(new CategoryIdentifier[0]));
            default -> fallback(method.getReturnType());
        });
    }

    // ---- Entry / Ingredient helpers -------------------------------------------------------------

    @SuppressWarnings("unchecked")
    static EntryStack<Unit> emptyEntry() {
        return proxy(EntryStack.class, (self, method, args) -> switch (method.getName()) {
            case "isEmpty" -> true;
            case "getValue" -> Unit.INSTANCE;
            case "castValue" -> Unit.INSTANCE;
            case "getCheatingStack" -> self;
            case "copy", "normalize", "cast" -> self;
            case "asFormattedText" -> Component.empty();
            default -> fallback(method.getReturnType());
        });
    }

    @SuppressWarnings("unchecked")
    static EntryStack<ItemStack> itemEntry(ItemStack stack) {
        ItemStack copy = stack == null ? ItemStack.EMPTY : stack.copy();
        return proxy(EntryStack.class, (self, method, args) -> switch (method.getName()) {
            case "isEmpty" -> copy.isEmpty();
            case "getValue", "castValue" -> copy;
            case "getType" -> me.shedaniel.rei.api.common.entry.type.VanillaEntryTypes.ITEM;
            case "copy", "normalize", "cast", "getCheatingStack" -> self;
            case "asFormattedText" -> copy.getHoverName();
            case "equals" -> args.length == 1 && args[0] instanceof EntryStack<?> other
                    && other.getValue() instanceof ItemStack o && ItemStack.isSameItemSameComponents(copy, o);
            case "hashCode" -> copy.getItem().hashCode();
            default -> fallback(method.getReturnType());
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> EntryStack<T> makeEntry(EntryDefinition<T> definition, T value) {
        if (value == null) {
            return (EntryStack<T>) emptyEntry();
        }
        return proxy(EntryStack.class, (self, method, args) -> switch (method.getName()) {
            case "isEmpty" -> value instanceof ItemStack s ? s.isEmpty() : definition != null && definition.isEmpty((EntryStack<T>) self, value);
            case "getValue", "castValue" -> value;
            case "getDefinition" -> definition;
            case "getType" -> definition != null ? definition.getType() : null;
            case "copy", "normalize", "cast", "getCheatingStack" -> self;
            case "asFormattedText" -> value instanceof ItemStack s ? s.getHoverName() : Component.literal(String.valueOf(value));
            case "equals" -> args.length == 1 && args[0] instanceof EntryStack<?> other && value.equals(other.getValue());
            case "hashCode" -> value.hashCode();
            default -> fallback(method.getReturnType());
        });
    }

    private static EntryIngredient ingredient(List<EntryStack<?>> items) {
        List<EntryStack<?>> list = List.copyOf(items);
        return proxy(EntryIngredient.class, (self, method, args) -> {
            try {
                Method listMethod = List.class.getMethod(method.getName(), method.getParameterTypes());
                return listMethod.invoke(list, args);
            } catch (NoSuchMethodException e) {
                return switch (method.getName()) {
                    case "isEmpty" -> list.isEmpty();
                    case "castAsList" -> list;
                    case "filter" -> self;
                    case "map" -> self;
                    case "saveIngredient" -> null;
                    default -> fallback(method.getReturnType());
                };
            } catch (ReflectiveOperationException e) {
                return fallback(method.getReturnType());
            }
        });
    }

    private static EntryIngredient.Builder ingredientBuilder(List<EntryStack<?>> list) {
        return proxy(EntryIngredient.Builder.class, (self, method, args) -> switch (method.getName()) {
            case "add" -> {
                if (args.length == 1) {
                    if (args[0] instanceof EntryStack<?> s) {
                        list.add(s);
                    } else if (args[0] instanceof EntryStack<?>[] arr) {
                        for (EntryStack<?> s : arr) {
                            list.add(s);
                        }
                    } else if (args[0] instanceof Collection<?> c) {
                        for (Object o : c) {
                            if (o instanceof EntryStack<?> s) {
                                list.add(s);
                            }
                        }
                    }
                }
                yield self;
            }
            case "build" -> ingredient(list);
            default -> fallback(method.getReturnType());
        });
    }

    static ItemStack convertFluidObject(Object value) {
        try {
            Object fluid = value.getClass().getMethod("getFluid").invoke(value);
            long amount = ((Number) value.getClass().getMethod("getAmount").invoke(value)).longValue();
            if (fluid instanceof Fluid f) {
                return FluidStacks.of(f, amount);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            // Not a fluid stack.
        }
        return ItemStack.EMPTY;
    }

    private static List<List<ItemStack>> convertIngredients(List<EntryIngredient> entries) {
        List<List<ItemStack>> out = new ArrayList<>();
        if (entries == null) {
            return out;
        }
        for (EntryIngredient ing : entries) {
            List<ItemStack> slot = new ArrayList<>();
            if (ing != null) {
                for (EntryStack<?> s : ing) {
                    ItemStack item = ReiWidgets.stackOfEntry(s);
                    if (!item.isEmpty()) {
                        slot.add(item);
                    }
                }
            }
            out.add(slot);
        }
        return out;
    }

    private static List<ItemStack> firstItems(List<EntryIngredient> entries) {
        List<ItemStack> out = new ArrayList<>();
        if (entries == null) {
            return out;
        }
        for (EntryIngredient ing : entries) {
            if (ing != null && !ing.isEmpty()) {
                ItemStack item = ReiWidgets.stackOfEntry(ing.get(0));
                if (!item.isEmpty()) {
                    out.add(item);
                }
            }
        }
        return out;
    }

    // ---- Registry proxies -----------------------------------------------------------------------

    private static CategoryRegistry categoryRegistry() {
        return proxy(CategoryRegistry.class, (self, method, args) -> switch (method.getName()) {
            case "add" -> {
                if (args.length >= 1 && args[0] instanceof DisplayCategory<?> cat) {
                    String id = String.valueOf(cat.getCategoryIdentifier());
                    CATEGORIES.put(id, cat);
                    if (args.length >= 2 && args[1] instanceof Consumer<?> c) {
                        @SuppressWarnings("unchecked")
                        Consumer<CategoryRegistry.CategoryConfiguration<?>> cfg =
                                (Consumer<CategoryRegistry.CategoryConfiguration<?>>) c;
                        cfg.accept(categoryConfig(id));
                    }
                }
                yield null;
            }
            case "addWorkstations" -> {
                if (args.length == 2 && args[0] != null && args[1] instanceof EntryIngredient[] arr) {
                    String id = String.valueOf(args[0]);
                    List<ItemStack> ws = WORKSTATIONS.computeIfAbsent(id, k -> new ArrayList<>());
                    for (EntryIngredient ing : arr) {
                        for (EntryStack<?> s : ing) {
                            ItemStack st = ReiWidgets.stackOfEntry(s);
                            if (!st.isEmpty()) {
                                ws.add(st);
                            }
                        }
                    }
                }
                yield null;
            }
            case "configure" -> {
                if (args.length == 2 && args[0] != null && args[1] instanceof Consumer<?> c) {
                    @SuppressWarnings("unchecked")
                    Consumer<CategoryRegistry.CategoryConfiguration<?>> cfg =
                            (Consumer<CategoryRegistry.CategoryConfiguration<?>>) c;
                    cfg.accept(categoryConfig(String.valueOf(args[0])));
                }
                yield null;
            }
            case "size" -> CATEGORIES.size();
            default -> fallback(method.getReturnType());
        });
    }

    private static CategoryRegistry.CategoryConfiguration<?> categoryConfig(String id) {
        return proxy(CategoryRegistry.CategoryConfiguration.class, (self, method, args) -> switch (method.getName()) {
            case "addWorkstations" -> {
                List<ItemStack> ws = WORKSTATIONS.computeIfAbsent(id, k -> new ArrayList<>());
                if (args.length == 1 && args[0] instanceof EntryIngredient[] arr) {
                    for (EntryIngredient ing : arr) {
                        for (EntryStack<?> s : ing) {
                            ItemStack st = ReiWidgets.stackOfEntry(s);
                            if (!st.isEmpty()) {
                                ws.add(st);
                            }
                        }
                    }
                }
                yield self;
            }
            default -> self;
        });
    }

    private static DisplayRegistry displayRegistry() {
        return proxy(DisplayRegistry.class, (self, method, args) -> switch (method.getName()) {
            case "add" -> {
                if (args.length >= 1 && args[0] instanceof Display d) {
                    DISPLAYS.add(d);
                }
                yield null;
            }
            case "getAll" -> Map.of();
            case "size" -> DISPLAYS.size();
            default -> fallback(method.getReturnType());
        });
    }

    private static ExclusionZones exclusionZones() {
        return proxy(ExclusionZones.class, (self, method, args) -> {
            if (method.getName().equals("register") && args.length == 2
                    && args[0] instanceof Class<?> screenClass
                    && args[1] instanceof ExclusionZonesProvider<?> provider) {
                EXCLUSIONS.add(new ExclusionEntry(screenClass, provider));
            }
            return null;
        });
    }

    @SuppressWarnings("unchecked")
    private static ScreenRegistry screenRegistry(ExclusionZones zones) {
        return proxy(ScreenRegistry.class, (self, method, args) -> switch (method.getName()) {
            case "exclusionZones" -> zones;
            case "registerDraggableStackVisitor" -> {
                if (args.length == 1 && args[0] instanceof DraggableStackVisitor<?> v) {
                    DRAG_VISITORS.add((DraggableStackVisitor<Screen>) v);
                }
                yield null;
            }
            case "registerClickArea" -> {
                if (args.length == 2 && args[0] instanceof Class<?> cls && args[1] instanceof ClickArea<?> area) {
                    CLICK_AREAS.add(new ClickAreaEntry(cls, area));
                }
                yield null;
            }
            case "registerContainerClickArea" -> {
                if (args.length >= 2 && args[0] != null && args[1] instanceof Class<?> cls) {
                    Object simple = args[0];
                    CategoryIdentifier<?>[] cats = args.length >= 3 && args[2] instanceof CategoryIdentifier<?>[] c ? c : new CategoryIdentifier[0];
                    CLICK_AREAS.add(new ClickAreaEntry(cls, (ClickArea<Screen>) ctx -> {
                        try {
                            Object rect = simple.getClass().getMethod("provide", Screen.class).invoke(simple, ctx.getScreen());
                            if (rect instanceof Rectangle r && r.contains(ctx.getMousePosition())) {
                                return clickAreaResult(true, List.of(cats));
                            }
                        } catch (ReflectiveOperationException | RuntimeException e) {
                            // Ignore.
                        }
                        return clickAreaResult(false, List.of());
                    }));
                }
                yield null;
            }
            default -> fallback(method.getReturnType());
        });
    }

    private static EntryRegistry entryRegistry() {
        return proxy(EntryRegistry.class, (self, method, args) -> switch (method.getName()) {
            case "addEntry", "addEntryAfter", "addEntryBefore" -> {
                for (Object a : args) {
                    if (a instanceof EntryStack<?> s) {
                        ItemStack st = ReiWidgets.stackOfEntry(s);
                        if (!st.isEmpty()) {
                            EXTRA_ITEMS.add(st);
                        }
                    }
                }
                yield null;
            }
            case "removeEntry" -> {
                if (args.length == 1 && args[0] instanceof EntryStack<?> s) {
                    ItemStack st = ReiWidgets.stackOfEntry(s);
                    if (!st.isEmpty()) {
                        JeiHidden.hideItem(BuiltInRegistries.ITEM.getKey(st.getItem()).toString());
                    }
                }
                yield true;
            }
            case "getEntryStacks" -> Stream.empty();
            default -> fallback(method.getReturnType());
        });
    }

    private static BasicFilteringRule<?> filteringRule() {
        return proxy(BasicFilteringRule.class, (self, method, args) -> switch (method.getName()) {
            case "hide" -> {
                if (args.length == 1) {
                    hideObj(args[0]);
                }
                yield self;
            }
            case "show" -> self;
            default -> fallback(method.getReturnType());
        });
    }

    private static void hideObj(Object obj) {
        if (obj instanceof EntryStack<?> s) {
            ItemStack st = ReiWidgets.stackOfEntry(s);
            if (!st.isEmpty()) {
                JeiHidden.hideItem(BuiltInRegistries.ITEM.getKey(st.getItem()).toString());
            }
        } else if (obj instanceof Collection<?> c) {
            c.forEach(ReiBridge::hideObj);
        }
    }

    private static TransferHandlerRegistry transferRegistry() {
        return proxy(TransferHandlerRegistry.class, (self, method, args) -> {
            if (method.getName().equals("register") && args.length == 1 && args[0] instanceof TransferHandler handler) {
                TRANSFER_HANDLERS.add(handler);
            }
            return fallback(method.getReturnType());
        });
    }

    // ---- proxy helpers --------------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> iface, java.lang.reflect.InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(ReiBridge.class.getClassLoader(), new Class<?>[] {iface}, handler);
    }

    private static Object fallback(Class<?> ret) {
        if (ret == void.class) {
            return null;
        }
        if (ret == boolean.class) {
            return false;
        }
        if (ret == int.class) {
            return 0;
        }
        if (ret == long.class) {
            return 0L;
        }
        if (ret == float.class) {
            return 0F;
        }
        if (ret == double.class) {
            return 0D;
        }
        if (ret == Optional.class) {
            return Optional.empty();
        }
        if (ret == List.class) {
            return List.of();
        }
        if (ret == Set.class) {
            return Set.of();
        }
        if (ret == Map.class) {
            return Map.of();
        }
        if (ret == Stream.class) {
            return Stream.empty();
        }
        return null;
    }
}
