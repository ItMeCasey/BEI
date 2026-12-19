package com.itmecasey.bei.index;

import com.itmecasey.bei.api.CustomRecipe;
import com.itmecasey.bei.api.RecipeCategory;
import com.itmecasey.bei.client.Ui;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Repairable;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.entity.FuelValues;
import org.jetbrains.annotations.Nullable;

/**
 * Generates JEI-parity vanilla recipe categories for MC 26.1.2 / 26.2:
 * Furnace Fuel (FuelValues), Brewing Stand (PotionBrewing), Anvil, Composter, and Grindstone.
 */
public final class VanillaRecipes {
    public record BrewingData(String id, List<ItemStack> inputs, List<ItemStack> reagents, ItemStack output) {}
    public record AnvilData(String id, List<ItemStack> left, List<ItemStack> right, List<ItemStack> outputs, int xpCost) {}

    private static volatile List<BrewingData> serverBrewing = List.of();
    private static volatile List<BrewingData> pluginBrewing = List.of();
    private static volatile List<AnvilData> pluginAnvil = List.of();

    private static @Nullable RecipeCategory fuelCategory;
    private static @Nullable RecipeCategory compostCategory;
    private static @Nullable RecipeCategory brewCategory;
    private static @Nullable RecipeCategory anvilCategory;
    private static @Nullable RecipeCategory grindCategory;

    private static final int MAX_ENCHANT_RECIPES_PER_ITEM = 6;
    private static final int MAX_ANVIL_TOTAL = 600;

    private VanillaRecipes() {}

    public static void setServerBrewing(List<BrewingData> list) {
        serverBrewing = list == null ? List.of() : List.copyOf(list);
    }

    public static void setPluginBrewing(List<BrewingData> list) {
        pluginBrewing = list == null ? List.of() : List.copyOf(list);
    }

    public static void setPluginAnvil(List<AnvilData> list) {
        pluginAnvil = list == null ? List.of() : List.copyOf(list);
    }

    public static void clearPlugins() {
        pluginBrewing = List.of();
        pluginAnvil = List.of();
    }

    public static List<BeiRecipe> contribute() {
        List<BeiRecipe> out = new ArrayList<>();
        out.addAll(fuelRecipes());
        out.addAll(composterRecipes());
        out.addAll(brewingRecipes());
        out.addAll(anvilRecipes());
        out.addAll(grindstoneRecipes());
        return out;
    }

    // ---- Furnace Fuel ---------------------------------------------------------------------------

    private static RecipeCategory fuelCat() {
        if (fuelCategory == null) {
            fuelCategory = RecipeCategory.builder(Identifier.fromNamespaceAndPath("bei", "fuel"))
                    .title(Component.translatable("bei.category.fuel_recipes"))
                    .station(Items.FURNACE.getDefaultInstance())
                    .size(150, 28)
                    .input(8, 5)
                    .painter((g, recipe, mouseX, mouseY) -> {
                        if (!(recipe.data() instanceof Integer ticks)) {
                            return;
                        }
                        var font = Minecraft.getInstance().font;
                        String items = String.format(Locale.ROOT, "%.2g", ticks / 200.0);
                        g.text(font, ticks + " ticks (" + items + " items)", 34, 9, Ui.text(), false);
                    })
                    .build();
        }
        return fuelCategory;
    }

    static List<BeiRecipe> fuelRecipes() {
        List<BeiRecipe> out = new ArrayList<>();
        var game = Minecraft.getInstance();
        if (game == null || game.level == null) {
            return out;
        }
        FuelValues values = game.level.fuelValues();
        RecipeCategory cat = fuelCat();
        List<ItemStack> stations = List.of(
                Items.FURNACE.getDefaultInstance(),
                Items.BLAST_FURNACE.getDefaultInstance(),
                Items.SMOKER.getDefaultInstance());
        for (Item item : values.fuelItems()) {
            ItemStack stack = item.getDefaultInstance();
            if (stack.isEmpty()) {
                continue;
            }
            int ticks = values.burnDuration(stack);
            if (ticks <= 0) {
                continue;
            }
            String id = "bei:fuel/" + BuiltInRegistries.ITEM.getKey(item).toString().replace(':', '_');
            CustomRecipe custom = CustomRecipe.builder().id(id).input(stack).data(ticks).build();
            out.add(new BeiRecipe(id, cat.id().toString(), 1, List.of(List.of(stack)), List.of(), stations, cat, custom));
        }
        return out;
    }

    // ---- Composter ------------------------------------------------------------------------------

    private static RecipeCategory compostCat() {
        if (compostCategory == null) {
            compostCategory = RecipeCategory.builder(Identifier.fromNamespaceAndPath("bei", "composting"))
                    .title(Component.translatable("bei.category.composting"))
                    .station(Items.COMPOSTER.getDefaultInstance())
                    .size(150, 28)
                    .input(8, 5)
                    .output(62, 5)
                    .painter((g, recipe, mouseX, mouseY) -> {
                        var font = Minecraft.getInstance().font;
                        g.text(font, "→", 36, 9, Ui.accent(), false);
                        if (recipe.data() instanceof String label) {
                            g.text(font, label, 88, 9, Ui.text(), false);
                        }
                    })
                    .build();
        }
        return compostCategory;
    }

    static List<BeiRecipe> composterRecipes() {
        List<BeiRecipe> out = new ArrayList<>();
        RecipeCategory cat = compostCat();
        List<ItemStack> stations = List.of(Items.COMPOSTER.getDefaultInstance());
        ItemStack boneMeal = Items.BONE_MEAL.getDefaultInstance();
        for (var entry : ComposterBlock.COMPOSTABLES.object2FloatEntrySet()) {
            ItemLike like = entry.getKey();
            float chance = entry.getFloatValue();
            if (chance <= 0.0f) {
                continue;
            }
            Item item = like.asItem();
            ItemStack stack = item.getDefaultInstance();
            if (stack.isEmpty()) {
                continue;
            }
            String label = Math.round(chance * 100.0f) + "%";
            String id = "bei:composting/" + BuiltInRegistries.ITEM.getKey(item).toString().replace(':', '_');
            CustomRecipe custom = CustomRecipe.builder().id(id).input(stack).output(boneMeal).data(label).build();
            out.add(new BeiRecipe(id, cat.id().toString(), 1, List.of(List.of(stack)), List.of(boneMeal), stations, cat, custom));
        }
        return out;
    }

    // ---- Brewing Stand --------------------------------------------------------------------------

    private static RecipeCategory brewCat() {
        if (brewCategory == null) {
            brewCategory = RecipeCategory.builder(Identifier.fromNamespaceAndPath("bei", "brewing"))
                    .title(Component.translatable("bei.category.brewing"))
                    .station(Items.BREWING_STAND.getDefaultInstance())
                    .size(150, 42)
                    .input(12, 18)
                    .input(42, 4)
                    .output(98, 18)
                    .painter((g, recipe, mouseX, mouseY) -> {
                        var font = Minecraft.getInstance().font;
                        g.text(font, "+", 32, 22, Ui.dim(), false);
                        g.text(font, "→", 72, 22, Ui.accent(), false);
                    })
                    .build();
        }
        return brewCategory;
    }

    @SuppressWarnings("unchecked")
    static List<BeiRecipe> brewingRecipes() {
        List<BeiRecipe> out = new ArrayList<>();
        RecipeCategory cat = brewCat();
        List<ItemStack> stations = List.of(Items.BREWING_STAND.getDefaultInstance());
        List<BrewingData> all = new ArrayList<>(serverBrewing);
        all.addAll(pluginBrewing);
        var game = Minecraft.getInstance();
        if (game != null && game.level != null) {
            PotionBrewing pb = game.level.potionBrewing();
            int idx = 0;
            List<Item> containerItems = List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION);
            try {
                for (Field f : PotionBrewing.class.getDeclaredFields()) {
                    if (!List.class.isAssignableFrom(f.getType())) {
                        continue;
                    }
                    f.setAccessible(true);
                    Object raw = f.get(pb);
                    if (!(raw instanceof List<?> list) || list.isEmpty()) {
                        continue;
                    }
                    Object sample = list.get(0);
                    if (sample instanceof Ingredient) {
                        continue;
                    }
                    Method fromM = sample.getClass().getDeclaredMethod("from");
                    Method ingM = sample.getClass().getDeclaredMethod("ingredient");
                    Method toM = sample.getClass().getDeclaredMethod("to");
                    fromM.setAccessible(true);
                    ingM.setAccessible(true);
                    toM.setAccessible(true);
                    for (Object mix : list) {
                        Holder<?> from = (Holder<?>) fromM.invoke(mix);
                        Ingredient ing = (Ingredient) ingM.invoke(mix);
                        Holder<?> to = (Holder<?>) toM.invoke(mix);
                        List<ItemStack> reagents = new ArrayList<>();
                        for (Holder<Item> h : ing.items().toList()) {
                            reagents.add(new ItemStack(h));
                            if (reagents.size() >= 16) {
                                break;
                            }
                        }
                        if (reagents.isEmpty()) {
                            continue;
                        }
                        if (from.value() instanceof Potion fromP && to.value() instanceof Potion toP) {
                            for (Item bottle : containerItems) {
                                ItemStack in = PotionContents.createItemStack(bottle, (Holder<Potion>) from);
                                ItemStack res = PotionContents.createItemStack(bottle, (Holder<Potion>) to);
                                all.add(new BrewingData("vanilla_p_" + (idx++), List.of(in), reagents, res));
                            }
                        } else if (from.value() instanceof Item fromI && to.value() instanceof Item toI) {
                            all.add(new BrewingData("vanilla_c_" + (idx++), List.of(fromI.getDefaultInstance()), reagents, toI.getDefaultInstance()));
                        }
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }
        for (BrewingData d : all) {
            if (d.inputs().isEmpty() || d.reagents().isEmpty() || d.output().isEmpty()) {
                continue;
            }
            String id = "bei:brewing/" + d.id().replace(':', '_');
            List<List<ItemStack>> ins = List.of(d.inputs(), d.reagents());
            List<ItemStack> outs = List.of(d.output());
            CustomRecipe custom = CustomRecipe.builder()
                    .id(id)
                    .input(d.inputs())
                    .input(d.reagents())
                    .output(d.output())
                    .data(d)
                    .build();
            out.add(new BeiRecipe(id, cat.id().toString(), 2, ins, outs, stations, cat, custom));
        }
        return out;
    }

    // ---- Anvil ----------------------------------------------------------------------------------

    private static RecipeCategory anvilCat() {
        if (anvilCategory == null) {
            anvilCategory = RecipeCategory.builder(Identifier.fromNamespaceAndPath("bei", "anvil"))
                    .title(Component.translatable("bei.category.anvil"))
                    .station(Items.ANVIL.getDefaultInstance())
                    .size(150, 32)
                    .input(8, 7)
                    .input(44, 7)
                    .output(92, 7)
                    .painter((g, recipe, mouseX, mouseY) -> {
                        var font = Minecraft.getInstance().font;
                        g.text(font, "+", 30, 11, Ui.dim(), false);
                        g.text(font, "→", 70, 11, Ui.accent(), false);
                        if (recipe.data() instanceof Integer xp && xp > 0) {
                            g.text(font, xp + " XP", 116, 11, Ui.good(), false);
                        }
                    })
                    .build();
        }
        return anvilCategory;
    }

    static List<BeiRecipe> anvilRecipes() {
        List<BeiRecipe> out = new ArrayList<>();
        RecipeCategory cat = anvilCat();
        List<ItemStack> stations = List.of(Items.ANVIL.getDefaultInstance(), Items.CHIPPED_ANVIL.getDefaultInstance(), Items.DAMAGED_ANVIL.getDefaultInstance());
        for (AnvilData d : pluginAnvil) {
            if (d.left().isEmpty() || d.right().isEmpty() || d.outputs().isEmpty()) {
                continue;
            }
            String id = "bei:anvil/" + d.id().replace(':', '_');
            List<List<ItemStack>> ins = List.of(d.left(), d.right());
            CustomRecipe custom = CustomRecipe.builder()
                    .id(id)
                    .input(d.left())
                    .input(d.right())
                    .output(d.outputs().toArray(ItemStack[]::new))
                    .data(d.xpCost())
                    .build();
            out.add(new BeiRecipe(id, cat.id().toString(), 2, ins, d.outputs(), stations, cat, custom));
        }
        int generated = 0;
        for (Item item : BuiltInRegistries.ITEM) {
            if (generated >= MAX_ANVIL_TOTAL) {
                break;
            }
            ItemStack base = item.getDefaultInstance();
            if (base.isEmpty() || !base.isDamageableItem()) {
                continue;
            }
            Repairable rep = base.get(DataComponents.REPAIRABLE);
            if (rep == null) {
                continue;
            }
            List<ItemStack> materials = new ArrayList<>();
            for (Holder<Item> h : rep.items()) {
                ItemStack m = h.value().getDefaultInstance();
                if (!m.isEmpty()) {
                    materials.add(m);
                }
            }
            if (!materials.isEmpty()) {
                ItemStack damaged = base.copy();
                damaged.setDamageValue(Math.max(1, base.getMaxDamage() / 2));
                String id = "bei:anvil/repair_" + BuiltInRegistries.ITEM.getKey(item).toString().replace(':', '_');
                List<List<ItemStack>> ins = List.of(List.of(damaged), materials);
                CustomRecipe custom = CustomRecipe.builder()
                        .id(id)
                        .input(damaged)
                        .input(materials)
                        .output(base)
                        .data(2)
                        .build();
                out.add(new BeiRecipe(id, cat.id().toString(), 2, ins, List.of(base), stations, cat, custom));
                generated++;
            }
        }
        var game = Minecraft.getInstance();
        if (game != null && game.level != null) {
            var enchRegistry = game.level.registryAccess().lookup(Registries.ENCHANTMENT);
            if (enchRegistry.isPresent()) {
                for (Holder.Reference<Enchantment> holder : enchRegistry.get().listElements().toList()) {
                    if (generated >= MAX_ANVIL_TOTAL) {
                        break;
                    }
                    Enchantment ench = holder.value();
                    int level = ench.getMaxLevel();
                    ItemStack book = EnchantmentHelper.createBook(new EnchantmentInstance(holder, level));
                    int count = 0;
                    for (Holder<Item> targetHolder : ench.getSupportedItems()) {
                        if (count >= MAX_ENCHANT_RECIPES_PER_ITEM || generated >= MAX_ANVIL_TOTAL) {
                            break;
                        }
                        ItemStack target = targetHolder.value().getDefaultInstance();
                        if (target.isEmpty() || target.is(Items.BOOK)) {
                            continue;
                        }
                        ItemStack enchanted = target.copy();
                        enchanted.enchant(holder, level);
                        String id = "bei:anvil/ench_" + holder.key().identifier().toString().replace(':', '_') + "_" + count;
                        List<List<ItemStack>> ins = List.of(List.of(target), List.of(book));
                        int cost = Math.max(1, ench.getAnvilCost() * level);
                        CustomRecipe custom = CustomRecipe.builder()
                                .id(id)
                                .input(target)
                                .input(book)
                                .output(enchanted)
                                .data(cost)
                                .build();
                        out.add(new BeiRecipe(id, cat.id().toString(), 2, ins, List.of(enchanted), stations, cat, custom));
                        count++;
                        generated++;
                    }
                }
            }
        }
        return out;
    }

    // ---- Grindstone -----------------------------------------------------------------------------

    private static RecipeCategory grindCat() {
        if (grindCategory == null) {
            grindCategory = RecipeCategory.builder(Identifier.fromNamespaceAndPath("bei", "grindstone"))
                    .title(Component.translatable("bei.category.grindstone"))
                    .station(Items.GRINDSTONE.getDefaultInstance())
                    .size(150, 32)
                    .input(8, 7)
                    .input(44, 7)
                    .output(92, 7)
                    .painter((g, recipe, mouseX, mouseY) -> {
                        var font = Minecraft.getInstance().font;
                        g.text(font, "+", 30, 11, Ui.dim(), false);
                        g.text(font, "→", 70, 11, Ui.accent(), false);
                    })
                    .build();
        }
        return grindCategory;
    }

    static List<BeiRecipe> grindstoneRecipes() {
        List<BeiRecipe> out = new ArrayList<>();
        RecipeCategory cat = grindCat();
        List<ItemStack> stations = List.of(Items.GRINDSTONE.getDefaultInstance());
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack base = item.getDefaultInstance();
            if (base.isEmpty() || !base.isDamageableItem()) {
                continue;
            }
            ItemStack damaged = base.copy();
            damaged.setDamageValue(Math.max(1, base.getMaxDamage() / 2));
            String id = "bei:grindstone/" + BuiltInRegistries.ITEM.getKey(item).toString().replace(':', '_');
            List<List<ItemStack>> ins = List.of(List.of(damaged), List.of(damaged));
            CustomRecipe custom = CustomRecipe.builder()
                    .id(id)
                    .input(damaged)
                    .input(damaged)
                    .output(base)
                    .build();
            out.add(new BeiRecipe(id, cat.id().toString(), 2, ins, List.of(base), stations, cat, custom));
        }
        return out;
    }
}
