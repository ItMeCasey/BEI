package com.itmecasey.bei.index;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.itmecasey.bei.client.Bookmarks;
import com.itmecasey.bei.client.ClientData;
import com.itmecasey.bei.client.IdList;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Tests bookmark reordering, recipe bookmark keys, byId, and ofType without requiring Minecraft bootstrap. */
class VanillaRecipesAndStationTest {
    @TempDir
    Path dir;

    @BeforeEach
    void resetConfig() {
        ClientData.useFile(dir.resolve("config").resolve("bei_client.json"));
    }

    @Test
    void idListMoveReordersWithoutDroppingItems() {
        IdList list = new IdList("order_test");
        list.toggle("a");
        list.toggle("b");
        list.toggle("c");
        list.toggle("d");

        list.move(3, 1);
        assertEquals(List.of("a", "d", "b", "c"), list.all());

        list.move(0, 2);
        assertEquals(List.of("d", "b", "a", "c"), list.all());

        // Out-of-bounds or no-op moves leave list unchanged.
        list.move(-1, 2);
        list.move(1, 99);
        list.move(2, 2);
        assertEquals(List.of("d", "b", "a", "c"), list.all());
    }

    @Test
    void recipeBookmarkKeyRoundTripsAndToggles() {
        BeiRecipe recipe = new BeiRecipe(
                "minecraft:test_smelt",
                "minecraft:smelting",
                1,
                List.of(),
                List.of(),
                List.of());

        assertEquals("recipe:minecraft:test_smelt", Bookmarks.recipeKey(recipe.id()));
        assertFalse(Bookmarks.containsRecipe(recipe.id()));
        assertTrue(Bookmarks.toggleRecipe(recipe));
        assertTrue(Bookmarks.containsRecipe(recipe.id()));
        assertFalse(Bookmarks.toggleRecipe(recipe));
        assertFalse(Bookmarks.containsRecipe(recipe.id()));
    }

    @Test
    void recipeIndexByIdOfTypeAndRemoveWork() {
        BeiRecipe fuel = new BeiRecipe("bei:fuel/minecraft_coal", "bei:fuel", 1, List.of(), List.of(), List.of());
        BeiRecipe smelt = new BeiRecipe("minecraft:iron_ingot_from_smelting", "minecraft:smelting", 1, List.of(), List.of(), List.of());

        RecipeIndex.useRecipes(List.of(fuel, smelt));
        assertNotNull(RecipeIndex.byId("bei:fuel/minecraft_coal"));
        assertNotNull(RecipeIndex.byId("minecraft:iron_ingot_from_smelting"));
        assertEquals(List.of(fuel), RecipeIndex.ofType("bei:fuel"));
        assertEquals(List.of(smelt), RecipeIndex.ofType("minecraft:smelting"));

        RecipeIndex.removeRecipes(java.util.Set.of("bei:fuel/minecraft_coal"));
        assertNull(RecipeIndex.byId("bei:fuel/minecraft_coal"));
        assertEquals(List.of(), RecipeIndex.ofType("bei:fuel"));
    }
}
