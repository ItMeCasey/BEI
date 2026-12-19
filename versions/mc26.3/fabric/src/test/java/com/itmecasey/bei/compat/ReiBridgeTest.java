package com.itmecasey.bei.compat;

import com.itmecasey.bei.index.BeiRecipe;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import me.shedaniel.math.Point;
import me.shedaniel.math.Rectangle;
import me.shedaniel.rei.api.client.gui.Renderer;
import me.shedaniel.rei.api.client.gui.drag.DraggableStack;
import me.shedaniel.rei.api.client.gui.drag.DraggableStackVisitor;
import me.shedaniel.rei.api.client.gui.drag.DraggedAcceptorResult;
import me.shedaniel.rei.api.client.gui.drag.DraggingContext;
import me.shedaniel.rei.api.client.gui.widgets.Widget;
import me.shedaniel.rei.api.client.gui.widgets.Widgets;
import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.client.registry.category.CategoryRegistry;
import me.shedaniel.rei.api.client.registry.display.DisplayCategory;
import me.shedaniel.rei.api.client.registry.display.DisplayRegistry;
import me.shedaniel.rei.api.client.registry.screen.ExclusionZones;
import me.shedaniel.rei.api.client.registry.screen.ScreenRegistry;
import me.shedaniel.rei.api.common.category.CategoryIdentifier;
import me.shedaniel.rei.api.common.display.Display;
import me.shedaniel.rei.api.common.display.DisplaySerializer;
import me.shedaniel.rei.api.common.entry.EntryIngredient;
import me.shedaniel.rei.api.common.util.EntryIngredients;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ReiBridgeTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        bindEmpty(Items.COBBLESTONE, Items.GRAVEL, Items.PISTON, Items.DIAMOND, Items.CRAFTING_TABLE);
        ReiBridge.attachInternalsOnce();
    }

    private static void bindEmpty(net.minecraft.world.item.Item... items) throws Exception {
        java.lang.reflect.Method bind = net.minecraft.core.Holder.Reference.class
                .getDeclaredMethod("bindComponents", net.minecraft.core.component.DataComponentMap.class);
        bind.setAccessible(true);
        for (net.minecraft.world.item.Item item : items) {
            bind.invoke(item.builtInRegistryHolder(), net.minecraft.core.component.DataComponentMap.EMPTY);
        }
    }

    private static final class DummyScreen extends Screen {
        DummyScreen() {
            super(Component.empty());
        }
    }

    private static Screen allocateDummyScreen() throws Exception {
        java.lang.reflect.Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) f.get(null);
        return (Screen) unsafe.allocateInstance(DummyScreen.class);
    }

    @Test
    void loadsCategoryDisplayExclusionZoneAndGhostDrop() throws Exception {
        AtomicBoolean dropped = new AtomicBoolean(false);
        CategoryIdentifier<Display> catId = CategoryIdentifier.of(Identifier.fromNamespaceAndPath("testmod", "crushing"));

        Display testDisplay = new Display() {
            @Override
            public List<EntryIngredient> getInputEntries() {
                return List.of(EntryIngredients.of(Items.COBBLESTONE));
            }

            @Override
            public List<EntryIngredient> getOutputEntries() {
                return List.of(EntryIngredients.of(Items.GRAVEL));
            }

            @Override
            public CategoryIdentifier<?> getCategoryIdentifier() {
                return catId;
            }

            @Override
            public Optional<Identifier> getDisplayLocation() {
                return Optional.of(Identifier.fromNamespaceAndPath("testmod", "cobble_to_gravel"));
            }

            @Override
            public DisplaySerializer<? extends Display> getSerializer() {
                return null;
            }
        };

        DisplayCategory<Display> cat = new DisplayCategory<>() {
            @Override
            public CategoryIdentifier<? extends Display> getCategoryIdentifier() {
                return catId;
            }

            @Override
            public Component getTitle() {
                return Component.literal("Crushing");
            }

            @Override
            public Renderer getIcon() {
                return (g, b, mx, my, d) -> {};
            }

            @Override
            public List<Widget> setupDisplay(Display display, Rectangle bounds) {
                return List.of();
            }
        };

        Screen dummyScreen = allocateDummyScreen();

        REIClientPlugin plugin = new REIClientPlugin() {
            @Override
            public void registerCategories(CategoryRegistry registry) {
                registry.add(cat);
                registry.addWorkstations(catId, EntryIngredients.of(Items.PISTON));
            }

            @Override
            public void registerDisplays(DisplayRegistry registry) {
                registry.add(testDisplay);
            }

            @Override
            public void registerExclusionZones(ExclusionZones zones) {
                zones.register(Screen.class, s -> List.of(new Rectangle(200, 10, 40, 80), new Rectangle(10, 10, 30, 80)));
            }

            @Override
            public void registerScreens(ScreenRegistry registry) {
                registry.registerDraggableStackVisitor(new DraggableStackVisitor<Screen>() {
                    @Override
                    public <R extends Screen> boolean isHandingScreen(R screen) {
                        return screen == dummyScreen;
                    }

                    @Override
                    public DraggedAcceptorResult acceptDraggedStack(DraggingContext<Screen> context, DraggableStack stack) {
                        dropped.set(true);
                        return DraggedAcceptorResult.ACCEPTED;
                    }

                    @Override
                    public Stream<BoundsProvider> getDraggableAcceptingBounds(DraggingContext<Screen> context, DraggableStack stack) {
                        return Stream.of(BoundsProvider.ofRectangle(new Rectangle(50, 60, 18, 18)));
                    }
                });
            }
        };

        ReiBridge.loadPlugins(List.of(plugin));

        assertTrue(ReiBridge.handlesRecipeType("testmod:crushing"));
        assertEquals(240, ReiBridge.extraRight(dummyScreen, 200));
        assertEquals(10, ReiBridge.extraLeft(dummyScreen, 40));

        List<BeiRecipe> recipes = ReiBridge.contribute();
        assertEquals(1, recipes.size());
        BeiRecipe r = recipes.get(0);
        assertEquals("testmod:crushing", r.type());
        assertEquals("testmod:cobble_to_gravel", r.id());
        assertEquals(1, r.inputs().size());
        assertEquals(Items.COBBLESTONE, r.inputs().get(0).get(0).getItem());
        assertEquals(Items.GRAVEL, r.outputs().get(0).getItem());
        assertEquals(Items.PISTON, r.stations().get(0).getItem());
        assertNotNull(r.category());

        List<GhostTarget> targets = ReiBridge.ghostTargets(dummyScreen, new ItemStack(Items.DIAMOND));
        assertEquals(1, targets.size());
        targets.get(0).accept().accept(new ItemStack(Items.DIAMOND));
        targets.get(0).complete().run();
        assertTrue(dropped.get());
    }
}
