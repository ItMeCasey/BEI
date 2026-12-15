package com.itmecasey.bei.index;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The recipes of an item narrowed to one variant of it (a part, a potion). Recipes are plain strings here: "id:data". */
class RecipeVariantFilterTest {
    private static List<String> filter(List<String> recipes, String wanted) {
        return RecipeIndex.forVariant(recipes, r -> r.endsWith(":" + wanted), r -> !r.endsWith(":plain"));
    }

    @Test
    void onlyTheExactVariantsRecipesRemain() {
        List<String> all = List.of("a:steel_head", "b:iron_head", "c:steel_head", "d:wood_handle");
        assertEquals(List.of("a:steel_head", "c:steel_head"), filter(all, "steel_head"));
    }

    @Test
    void aVariantWithNoRecipeShowsNothingWhenTheItemsRecipesAreAboutData() {
        assertEquals(List.of(), filter(List.of("a:iron_head", "b:wood_handle"), "gold_head"));
    }

    @Test
    void anItemWhoseRecipesAreOnlyDefaultStacksKeepsThemAll() {
        List<String> all = List.of("a:plain", "b:plain");
        assertEquals(all, filter(all, "steel_head"));
    }

    @Test
    void noRecipesStaysEmpty() {
        assertEquals(List.of(), filter(List.of(), "steel_head"));
    }
}
