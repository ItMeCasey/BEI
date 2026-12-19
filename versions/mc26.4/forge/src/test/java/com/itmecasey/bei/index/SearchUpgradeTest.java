package com.itmecasey.bei.index;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Tests JEI-parity search syntax: OR pipes, quoted phrases, prefixed quotes, and negated quotes. */
class SearchUpgradeTest {
    private static ItemEntry entry(String id, String mod, String name, Set<String> tags, String tabs, String colors) {
        ItemEntry e = new ItemEntry(null, null, id, mod, name, tags);
        e.tabsLower = tabs;
        e.colorsLower = colors;
        return e;
    }

    private final ItemEntry ironIngot = entry("minecraft:iron_ingot", "minecraft", "iron ingot", Set.of("c:ingots/iron"), "ingredients", "white");
    private final ItemEntry ironBlock = entry("minecraft:iron_block", "minecraft", "block of iron", Set.of("c:storage_blocks/iron"), "building blocks", "white");
    private final ItemEntry goldIngot = entry("minecraft:gold_ingot", "minecraft", "gold ingot", Set.of("c:ingots/gold"), "ingredients", "yellow");
    private final ItemEntry copperIngot = entry("minecraft:copper_ingot", "minecraft", "copper ingot", Set.of("c:ingots/copper"), "ingredients", "orange");
    private final ItemEntry farmerKnife = entry("farmersdelight:iron_knife", "farmersdelight", "iron knife", Set.of("c:tools/knife"), "farmers delight", "white");

    @Test
    void pipeSplitsIntoOrBranches() {
        List<ItemEntry> all = List.of(ironIngot, ironBlock, goldIngot, copperIngot, farmerKnife);
        assertEquals(List.of(ironIngot, goldIngot), Search.filter(all, "iron ingot | gold ingot", null));
        assertEquals(List.of(ironIngot, goldIngot), Search.filter(all, "iron ingot|gold ingot", null));
        assertEquals(List.of(goldIngot, copperIngot), Search.filter(all, "^orange | ^yellow", null));
    }

    @Test
    void emptyPipeBranchIsIgnored() {
        List<ItemEntry> all = List.of(ironIngot, goldIngot);
        assertEquals(List.of(ironIngot), Search.filter(all, "| iron ingot |", null));
    }

    @Test
    void quotedPhraseMatchesExactSubstring() {
        assertTrue(Search.parse("\"iron ingot\"").test(ironIngot));
        assertFalse(Search.parse("\"iron ingot\"").test(ironBlock));
        assertFalse(Search.parse("\"ingot iron\"").test(ironIngot));
    }

    @Test
    void prefixedAndNegatedQuotesWork() {
        assertTrue(Search.parse("%\"farmers delight\"").test(farmerKnife));
        assertFalse(Search.parse("%\"farmers delight\"").test(ironIngot));

        assertTrue(Search.parse("-\"block of iron\"").test(ironIngot));
        assertFalse(Search.parse("-\"block of iron\"").test(ironBlock));

        assertTrue(Search.parse("iron -\"iron block\" -\"block of iron\" -\"iron knife\"").test(ironIngot));
        assertFalse(Search.parse("iron -\"iron block\" -\"block of iron\" -\"iron knife\"").test(ironBlock));
        assertFalse(Search.parse("iron -\"iron block\" -\"block of iron\" -\"iron knife\"").test(farmerKnife));
    }

    @Test
    void orCombinesWithNegationAndPrefixes() {
        List<ItemEntry> all = List.of(ironIngot, ironBlock, goldIngot, copperIngot, farmerKnife);
        assertEquals(List.of(ironIngot, goldIngot), Search.filter(all, "iron -block -knife | gold", null));
    }
}
