package dev.emi.emi.registry;

import dev.emi.emi.api.stack.Comparison;

public final class EmiComparisonDefaults {
    private EmiComparisonDefaults() {}
    public static Comparison get(Object key) { return Comparison.DEFAULT_COMPARISON; }
}
