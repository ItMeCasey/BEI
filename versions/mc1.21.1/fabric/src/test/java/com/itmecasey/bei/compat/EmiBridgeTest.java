package com.itmecasey.bei.compat;

import com.itmecasey.bei.index.BeiRecipe;
import dev.emi.emi.api.EmiDragDropHandler;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EmiBridgeTest {
    private static final class DummyScreen extends Screen {
        DummyScreen() { super(Component.empty()); }
    }

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Screen allocateDummyScreen() throws Exception {
        java.lang.reflect.Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) f.get(null);
        return (Screen) unsafe.allocateInstance(DummyScreen.class);
    }

    @Test
    void loadsCategoryRecipeExclusionDropAndRemoval() throws Exception {
        AtomicBoolean dropped = new AtomicBoolean(false);
        Screen dummy = allocateDummyScreen();
        EmiRecipeCategory cat = new EmiRecipeCategory(
                ResourceLocation.fromNamespaceAndPath("testmod", "grinding"),
                EmiStack.of(Items.PISTON)
        );
        EmiRecipe recipe = new EmiRecipe() {
            @Override public EmiRecipeCategory getCategory() { return cat; }
            @Override public @Nullable ResourceLocation getId() { return ResourceLocation.fromNamespaceAndPath("testmod", "grind_cobble"); }
            @Override public List<EmiIngredient> getInputs() { return List.of(EmiStack.of(Items.COBBLESTONE)); }
            @Override public List<EmiStack> getOutputs() { return List.of(EmiStack.of(Items.GRAVEL)); }
            @Override public int getDisplayWidth() { return 100; }
            @Override public int getDisplayHeight() { return 40; }
            @Override public void addWidgets(WidgetHolder widgets) {
                widgets.addSlot(EmiStack.of(Items.COBBLESTONE), 8, 10);
                widgets.addSlot(EmiStack.of(Items.GRAVEL), 70, 10).recipeContext(this);
            }
        };

        EmiPlugin plugin = reg -> {
            reg.addCategory(cat);
            reg.addWorkstation(cat, EmiStack.of(Items.PISTON));
            reg.addRecipe(recipe);
            reg.addGenericExclusionArea((s, consumer) -> {
                consumer.accept(new Bounds(200, 10, 40, 80));
                consumer.accept(new Bounds(10, 10, 30, 80));
            });
            reg.addGenericDragDropHandler(new EmiDragDropHandler<Screen>() {
                @Override
                public boolean dropStack(Screen screen, EmiIngredient ingredient, int x, int y) {
                    if (x == 50 && y == 60) {
                        dropped.set(true);
                        return true;
                    }
                    return false;
                }
            });
            reg.removeEmiStacks(s -> s.getItemStack().is(Items.BARRIER));
        };

        EmiBridge.loadPlugins(List.of(plugin));

        assertTrue(EmiBridge.handlesRecipeType("testmod:grinding"));
        assertEquals(240, EmiBridge.extraRight(dummy, 200));
        assertEquals(10, EmiBridge.extraLeft(dummy, 40));
        assertTrue(EmiBridge.isRemoved(EmiStack.of(Items.BARRIER)));
        assertFalse(EmiBridge.isRemoved(EmiStack.of(Items.DIAMOND)));

        List<BeiRecipe> recipes = EmiBridge.contribute();
        assertEquals(1, recipes.size());
        BeiRecipe r = recipes.get(0);
        assertEquals("testmod:grinding", r.type());
        assertEquals("testmod:grind_cobble", r.id());
        assertEquals(Items.COBBLESTONE, r.inputs().get(0).get(0).getItem());
        assertEquals(Items.GRAVEL, r.outputs().get(0).getItem());
        assertEquals(Items.PISTON, r.stations().get(0).getItem());

        assertTrue(EmiBridge.dropAt(dummy, new ItemStack(Items.DIAMOND), 50, 60));
        assertTrue(dropped.get());
    }
}
