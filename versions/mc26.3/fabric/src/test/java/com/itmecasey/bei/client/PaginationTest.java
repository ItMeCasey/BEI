package com.itmecasey.bei.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.itmecasey.bei.index.BeiRecipe;
import java.util.List;
import org.junit.jupiter.api.Test;

class PaginationTest {
    private static BeiRecipe dummy(String id) {
        return new BeiRecipe(id, "test", 0, List.of(), List.of(), List.of());
    }

    @Test
    void emptyListProducesNoPages() {
        assertTrue(RecipePopup.paginate(List.of(), 100, 4, r -> 50).isEmpty());
    }

    @Test
    void packsMultipleCardsAndKeepsOversizedCardOnItsOwnPage() {
        List<BeiRecipe> recipes = List.of(dummy("a"), dummy("b"), dummy("c"), dummy("d"), dummy("e"));
        List<List<BeiRecipe>> pages = RecipePopup.paginate(recipes, 100, 4, r -> switch (r.id()) {
            case "a" -> 40;
            case "b" -> 50;
            case "c" -> 120;
            case "d" -> 60;
            default -> 30;
        });
        assertEquals(3, pages.size());
        assertEquals(List.of("a", "b"), pages.get(0).stream().map(BeiRecipe::id).toList());
        assertEquals(List.of("c"), pages.get(1).stream().map(BeiRecipe::id).toList());
        assertEquals(List.of("d", "e"), pages.get(2).stream().map(BeiRecipe::id).toList());
    }

    @Test
    void gapIsNotAddedAfterLastCardOnPage() {
        List<BeiRecipe> recipes = List.of(dummy("a"), dummy("b"), dummy("c"));
        List<List<BeiRecipe>> pages = RecipePopup.paginate(recipes, 150, 4, r -> 73);
        assertEquals(2, pages.size());
        assertEquals(List.of("a", "b"), pages.get(0).stream().map(BeiRecipe::id).toList());
        assertEquals(List.of("c"), pages.get(1).stream().map(BeiRecipe::id).toList());
    }
}
