package com.itmecasey.bei.index;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The fluid list entries and the browser's search over them. */
class FluidIndexTest {
    private final ItemEntry water = FluidIndex.entry("minecraft:water", "Water", null, null, Set.of());
    private final ItemEntry lava = FluidIndex.entry("minecraft:lava", "Lava", null, null, Set.of());
    private final ItemEntry oil = FluidIndex.entry("oilmod:crude_oil", "Crude Oil", null, null, Set.of());

    @Test
    void entryKeepsTheRegistryIdAndNamespace() {
        assertEquals("minecraft:water", water.id);
        assertEquals("minecraft", water.mod);
        assertEquals("oilmod", oil.mod);
        assertEquals("crude oil", oil.nameLower);
    }

    @Test
    void searchFindsFluidsByNameIdAndMod() {
        List<ItemEntry> all = List.of(water, lava, oil);
        assertEquals(List.of(water), Search.filter(all, "water", null));
        assertEquals(List.of(oil), Search.filter(all, "crude", null));
        assertEquals(List.of(oil), Search.filter(all, "@oilmod", null));
        assertEquals(List.of(water, lava), Search.filter(all, "@minecraft", null));
        assertEquals(List.of(lava, oil), Search.filter(all, "-water", null));
    }

    @Test
    void fluidEntriesAreVariantsWithTheirTooltipAlreadyRead() {
        assertTrue(water.variant);
        assertTrue(water.fluid);
        assertFalse(Search.parse("$bucket").test(water));
    }
}
