package dev.emi.emi.registry;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;

public final class EmiIngredientSerializers {
    private EmiIngredientSerializers() {}
    public static EmiIngredient deserialize(JsonElement element) { return EmiStack.EMPTY; }
    public static JsonElement serialize(EmiIngredient ingredient) { return JsonNull.INSTANCE; }
}
