package dev.emi.emi.registry;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.runtime.EmiTagKey;
import dev.emi.emi.util.InheritanceMap;
import java.util.List;

public final class EmiTags {
    public static InheritanceMap<Object> ADAPTERS_BY_CLASS = new InheritanceMap<>();
    private EmiTags() {}
    public static EmiIngredient getIngredient(Class<?> clazz, List<EmiStack> stacks, long amount) {
        return EmiIngredient.of(stacks, amount);
    }
    public static List<Object> getRawValues(EmiTagKey<?> key) {
        return List.of();
    }
}
