package com.itmecasey.bei.api;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

/**
 * Fluids in BEI's item based recipe model. A fluid is carried by a stack of its bucket (an empty bucket for a fluid
 * without one) that is named with the fluid and marked with the fluid's id and amount; BEI draws a marked stack as the
 * fluid's own texture instead of the bucket. A mod using {@code bei-api} puts {@link #of} stacks in a
 * {@link CustomRecipe}'s inputs and outputs to show fluids with their name and texture.
 */
public final class FluidStacks {
    private static final String FLUID = "bei_fluid";
    private static final String AMOUNT = "bei_fluid_amount";

    private FluidStacks() {
    }

    /** A fluid as a stack for a recipe slot or list: its bucket, named with the fluid (and the amount when above zero), marked as that fluid. */
    public static ItemStack of(Fluid fluid, long amount) {
        Item bucket = BuiltInRegistries.ITEM.getValue(fluid.getBucket());
        ItemStack stack = new ItemStack(bucket == Items.AIR ? Items.BUCKET : bucket);
        String name = displayName(fluid);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(amount > 0 ? name + " (" + amount + " mB)" : name));
        CompoundTag tag = new CompoundTag();
        tag.putString(FLUID, BuiltInRegistries.FLUID.getKey(fluid).toString());
        tag.putLong(AMOUNT, Math.max(0, amount));
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    /** The fluid a stack stands for, or null when it is an ordinary item (an empty or filled bucket included). */
    public static @Nullable Fluid fluidOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return null;
        }
        CompoundTag tag = data.copyTag();
        String id = tag.getStringOr(FLUID, "");
        if (id.isEmpty()) {
            return null;
        }
        Identifier key = Identifier.tryParse(id);
        Fluid fluid = key == null ? null : BuiltInRegistries.FLUID.getOptional(key).orElse(null);
        return fluid == null || fluid == Fluids.EMPTY ? null : fluid;
    }

    /** The amount in millibuckets a fluid stack carries, 0 for a stack without one. */
    public static long amountOf(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0L : data.copyTag().getLongOr(AMOUNT, 0L);
    }

    /** The fluid's own display name (its fluid type's), or its registry path when it has none. */
    public static String displayName(Fluid fluid) {
        String name = BuiltInRegistries.FLUID.getKey(fluid).getPath();
        try {
            String key = net.minecraft.util.Util.makeDescriptionId("fluid", BuiltInRegistries.FLUID.getKey(fluid));
            if (net.minecraft.locale.Language.getInstance().has(key)) {
                name = net.minecraft.locale.Language.getInstance().getOrDefault(key);
            }
        } catch (RuntimeException e) {
            // The fluid keeps its registry name.
        }
        return name;
    }
}
