package me.shedaniel.rei.impl;

import com.mojang.serialization.DataResult;
import dev.architectury.utils.value.BooleanValue;
import java.lang.reflect.Field;
import java.util.Collection;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import me.shedaniel.math.Point;
import me.shedaniel.math.Rectangle;
import me.shedaniel.rei.api.client.ClientHelper;
import me.shedaniel.rei.api.client.entry.filtering.FilteringRuleTypeRegistry;
import me.shedaniel.rei.api.client.entry.renderer.EntryRenderer;
import me.shedaniel.rei.api.client.favorites.FavoriteEntry;
import me.shedaniel.rei.api.client.favorites.FavoriteMenuEntry;
import me.shedaniel.rei.api.client.gui.DrawableConsumer;
import me.shedaniel.rei.api.client.gui.Renderer;
import me.shedaniel.rei.api.client.gui.widgets.Arrow;
import me.shedaniel.rei.api.client.gui.widgets.BurningFire;
import me.shedaniel.rei.api.client.gui.widgets.Button;
import me.shedaniel.rei.api.client.gui.widgets.Label;
import me.shedaniel.rei.api.client.gui.widgets.Panel;
import me.shedaniel.rei.api.client.gui.widgets.Slot;
import me.shedaniel.rei.api.client.gui.widgets.Tooltip;
import me.shedaniel.rei.api.client.gui.widgets.TooltipContext;
import me.shedaniel.rei.api.client.gui.widgets.Widget;
import me.shedaniel.rei.api.client.gui.widgets.WidgetWithBounds;
import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.client.registry.screen.ClickArea;
import me.shedaniel.rei.api.client.registry.transfer.TransferHandler;
import me.shedaniel.rei.api.client.view.ViewSearchBuilder;
import me.shedaniel.rei.api.common.entry.EntryIngredient;
import me.shedaniel.rei.api.common.entry.InputIngredient;
import me.shedaniel.rei.api.common.plugins.PluginManager;
import me.shedaniel.rei.api.common.transfer.info.stack.SlotAccessor;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.apache.commons.lang3.function.TriFunction;
import org.joml.Matrix4f;

/**
 * Clean MIT-compatible ClientInternals replacement for BEI's Fabric 1.21.1 REI bridge.
 * Avoids loading Architectury types (like BooleanValue) during static init.
 */
public final class ClientInternals {
    private static Supplier<ClientHelper> clientHelper;
    private static Supplier<WidgetsProvider> widgetsProvider;
    private static Supplier<ViewSearchBuilder> viewSearchBuilder;
    private static Supplier<PluginManager<REIClientPlugin>> clientPluginManager;
    private static Supplier<EntryRenderer<?>> emptyEntryRenderer;
    private static Supplier<FilteringRuleTypeRegistry> filteringRuleTypeRegistry;
    private static Supplier<SimpleTransferHandler> simpleTransferHandler;
    private static Function<Boolean, ClickArea.Result> clickAreaHandlerResult;
    private static BiConsumer<List<ClientTooltipComponent>, TooltipComponent> clientTooltipComponentProvider;
    private static BiFunction<Point, Collection<Tooltip.Entry>, Tooltip> tooltipProvider;
    private static net.minecraft.client.gui.screens.Screen tooltipContextMarker;
    private static QuadFunction<Point, TooltipFlag, Boolean, Item.TooltipContext, TooltipContext> tooltipContextProvider;
    private static Function<Object, Tooltip.Entry> tooltipEntryProvider;
    private static Supplier<List<String>> jeiCompatMods;
    private static Supplier<Object> builtinClientPlugin;
    private static Function<List<EntryIngredient>, TooltipComponent> missingTooltip;

    private ClientInternals() {
    }

    public static <T> void attachInstance(T instance, Class<T> clazz) {
        attachInstanceSupplier(instance, clazz.getSimpleName());
    }

    public static <T> void attachInstanceSupplier(T instance, String name) {
        Supplier<T> supplier = () -> instance;
        attachInstance(supplier, name);
    }

    public static <T> void attachInstance(T instance, String name) {
        try {
            Field f = ClientInternals.class.getDeclaredField(name);
            f.setAccessible(true);
            f.set(null, instance);
        } catch (ReflectiveOperationException ignored) {
            // Optional unused hook.
        }
    }

    public static ClientHelper getClientHelper() {
        return clientHelper == null ? null : clientHelper.get();
    }

    public static WidgetsProvider getWidgetsProvider() {
        return widgetsProvider == null ? null : widgetsProvider.get();
    }

    public static ViewSearchBuilder createViewSearchBuilder() {
        return viewSearchBuilder == null ? null : viewSearchBuilder.get();
    }

    public static Object getBuiltinPlugin() {
        return builtinClientPlugin == null ? null : builtinClientPlugin.get();
    }

    public static ClickArea.Result createClickAreaHandlerResult(boolean successful) {
        return clickAreaHandlerResult == null ? null : clickAreaHandlerResult.apply(successful);
    }

    public static void getClientTooltipComponent(List<ClientTooltipComponent> list, TooltipComponent component) {
        if (clientTooltipComponentProvider != null) {
            clientTooltipComponentProvider.accept(list, component);
        } else if (component != null) {
            list.add(ClientTooltipComponent.create(component));
        }
    }

    public static Tooltip createTooltip(Point point, Collection<Tooltip.Entry> entries) {
        return tooltipProvider == null ? null : tooltipProvider.apply(point, entries);
    }

    public static TooltipContext createTooltipContext(Point point, TooltipFlag flag, boolean isSearch, Item.TooltipContext ctx) {
        return tooltipContextProvider == null ? null : tooltipContextProvider.apply(point, flag, isSearch, ctx);
    }

    public static Tooltip.Entry createTooltipEntry(Object obj) {
        return tooltipEntryProvider == null ? null : tooltipEntryProvider.apply(obj);
    }

    public static FavoriteEntry delegateFavoriteEntry(Supplier<DataResult<FavoriteEntry>> supplier, Supplier<CompoundTag> tag) {
        return null;
    }

    public static FavoriteMenuEntry createSubMenuEntry(Component text, List<FavoriteMenuEntry> entries) {
        return null;
    }

    public static FavoriteMenuEntry createToggleEntry(Component text, BooleanValue value) {
        return null;
    }

    public static DataResult<FavoriteEntry> favoriteEntryFromJson(CompoundTag tag) {
        return DataResult.error(() -> "Favorites not supported by BEI REI bridge");
    }

    @SuppressWarnings("unchecked")
    public static <T> EntryRenderer<T> getEmptyEntryRenderer() {
        return emptyEntryRenderer == null ? null : (EntryRenderer<T>) emptyEntryRenderer.get();
    }

    public static List<String> getJeiCompatMods() {
        return jeiCompatMods == null ? List.of() : jeiCompatMods.get();
    }

    public static PluginManager<REIClientPlugin> getPluginManager() {
        return clientPluginManager == null ? null : clientPluginManager.get();
    }

    public static TooltipComponent createMissingTooltip(List<EntryIngredient> stacks) {
        return missingTooltip == null ? null : missingTooltip.apply(stacks);
    }

    public static FilteringRuleTypeRegistry getFilteringRuleTypeRegistry() {
        return filteringRuleTypeRegistry == null ? null : filteringRuleTypeRegistry.get();
    }

    public static SimpleTransferHandler getSimpleTransferHandler() {
        return simpleTransferHandler == null ? null : simpleTransferHandler.get();
    }

    public interface QuadFunction<T, U, V, W, R> {
        R apply(T t, U u, V v, W w);
    }

    public interface SimpleTransferHandler {
        TransferHandler.Result handle(TransferHandler.Context context,
                me.shedaniel.rei.api.client.registry.transfer.simple.SimpleTransferHandler.MissingInputRenderer missing,
                List<InputIngredient<ItemStack>> inputs,
                Iterable<SlotAccessor> inputSlots,
                Iterable<SlotAccessor> inventorySlots);
    }

    public interface WidgetsProvider {
        boolean isRenderingPanel(Panel panel);
        Widget wrapVanillaWidget(GuiEventListener element);
        WidgetWithBounds wrapRenderer(Supplier<Rectangle> bounds, Renderer renderer);
        WidgetWithBounds withTranslate(WidgetWithBounds widget, Supplier<Matrix4f> translate);
        Widget createDrawableWidget(DrawableConsumer drawable);
        Slot createSlot(Point point);
        Slot createSlot(Rectangle bounds);
        Button createButton(Rectangle bounds, Component text);
        Panel createPanelWidget(Rectangle bounds);
        Label createLabel(Point point, FormattedText text);
        Arrow createArrow(Rectangle bounds);
        BurningFire createBurningFire(Rectangle bounds);
        DrawableConsumer createTexturedConsumer(ResourceLocation texture, int x, int y, int w, int h,
                float u, float v, int regionW, int regionH, int texW, int texH);
        DrawableConsumer createFillRectangleConsumer(Rectangle bounds, int color);
        Widget createShapelessIcon(Point point);
        Widget concatWidgets(List<Widget> widgets);
        WidgetWithBounds concatWidgetsWithBounds(Supplier<Rectangle> bounds, List<Widget> widgets);
        WidgetWithBounds noOp();
        WidgetWithBounds wrapOverflow(Rectangle bounds, WidgetWithBounds widget);
        WidgetWithBounds wrapScissored(Rectangle bounds, Widget widget);
        WidgetWithBounds wrapScissored(WidgetWithBounds widget);
        WidgetWithBounds wrapPadded(int top, int bottom, int left, int right, WidgetWithBounds widget);
    }
}
