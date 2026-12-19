package com.itmecasey.bei.index;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/**
 * The search language: {@code @mod}, {@code #tag}, {@code $tooltip}, {@code %tab}, {@code ^color},
 * {@code &id}, or plain name/id text. Supports quoted phrases ({@code "iron ingot"},
 * {@code @"farmers delight"}), leading {@code -} negation, and {@code |} OR branches.
 * Words inside a branch are ANDed; branches separated by {@code |} are ORed.
 */
public final class Search {
    private Search() {
    }

    public static Predicate<ItemEntry> parse(String query) {
        String raw = query == null ? "" : query.toLowerCase(Locale.ROOT).trim();
        if (raw.isEmpty()) {
            return entry -> true;
        }
        List<String> branches = splitOr(raw);
        Predicate<ItemEntry> combined = null;
        for (String branch : branches) {
            List<String> tokens = tokenize(branch);
            if (tokens.isEmpty()) {
                continue;
            }
            Predicate<ItemEntry> anded = entry -> true;
            for (String token : tokens) {
                boolean negate = token.length() > 1 && token.startsWith("-");
                String body = negate ? token.substring(1) : token;
                if (body.isEmpty()) {
                    continue;
                }
                Predicate<ItemEntry> one = word(body);
                anded = anded.and(negate ? one.negate() : one);
            }
            combined = combined == null ? anded : combined.or(anded);
        }
        return combined == null ? entry -> true : combined;
    }

    /** Splits top-level {@code |} outside double quotes. */
    private static List<String> splitOr(String input) {
        List<String> parts = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
                cur.append(c);
            } else if (c == '|' && !inQuotes) {
                parts.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        parts.add(cur.toString());
        return parts;
    }

    /** Tokenizes whitespace-separated words while keeping quoted phrases (and prefixes like {@code @"a b"} or {@code -"a b"}) intact. */
    static List<String> tokenize(String input) {
        List<String> tokens = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (Character.isWhitespace(c) && !inQuotes) {
                if (!cur.isEmpty()) {
                    tokens.add(cur.toString());
                    cur.setLength(0);
                }
            } else {
                cur.append(c);
            }
        }
        if (!cur.isEmpty()) {
            tokens.add(cur.toString());
        }
        return tokens;
    }

    private static Predicate<ItemEntry> word(String word) {
        if (word.startsWith("@")) {
            String mod = word.substring(1);
            return entry -> entry.mod.contains(mod) || com.itmecasey.bei.compat.JeiAliases.ofMod(entry.mod).contains(mod);
        }
        if (word.startsWith("#")) {
            String tag = word.substring(1);
            return entry -> entry.tags.stream().anyMatch(t -> t.contains(tag));
        }
        if (word.startsWith("$")) {
            String text = word.substring(1);
            // An item whose tooltip is not read yet is kept, so results shrink as the pass finishes.
            return entry -> entry.tooltipLower == null || entry.tooltipLower.contains(text);
        }
        if (word.startsWith("%")) {
            String tab = word.substring(1);
            return entry -> entry.tabsLower.contains(tab);
        }
        if (word.startsWith("^")) {
            String color = word.substring(1);
            return entry -> entry.colorsLower.contains(color);
        }
        if (word.startsWith("&")) {
            String id = word.substring(1);
            return entry -> entry.id.contains(id);
        }
        // A variant (an enchanted book) is also found by what its tooltip says, once that is read.
        return entry -> entry.nameLower.contains(word) || entry.id.contains(word)
                || com.itmecasey.bei.compat.JeiAliases.ofItem(entry.id).contains(word)
                || com.itmecasey.bei.compat.JeiAliases.hasStorage() && com.itmecasey.bei.compat.JeiAliases.storageMatches(entry, word)
                || entry.variant && entry.tooltipLower != null && entry.tooltipLower.contains(word);
    }

    public static List<ItemEntry> filter(List<ItemEntry> source, String query, Predicate<ItemEntry> category) {
        Predicate<ItemEntry> predicate = parse(query);
        if (category != null) {
            predicate = predicate.and(category);
        }
        List<ItemEntry> out = new ArrayList<>();
        for (ItemEntry entry : source) {
            if (predicate.test(entry)) {
                out.add(entry);
            }
        }
        return out;
    }

    /** Matches a container stack against a parsed search filter using {@link ItemIndex} metadata when available. */
    public static boolean matchesStack(Predicate<ItemEntry> filter, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        String nameLower = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
        for (ItemEntry entry : ItemIndex.entries()) {
            if (!entry.fluid && entry.id.equals(id)) {
                if (ItemStack.isSameItemSameComponents(entry.stack, stack)) {
                    return filter.test(entry);
                }
            }
        }
        for (ItemEntry entry : ItemIndex.entries()) {
            if (!entry.fluid && entry.id.equals(id)) {
                return filter.test(entry);
            }
        }
        String mod = id.contains(":") ? id.substring(0, id.indexOf(':')) : "minecraft";
        ItemEntry synthetic = new ItemEntry(stack.getItem(), stack, id, mod, nameLower, java.util.Set.of());
        return filter.test(synthetic);
    }
}
