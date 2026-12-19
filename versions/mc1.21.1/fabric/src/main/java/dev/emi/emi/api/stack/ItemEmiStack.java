package dev.emi.emi.api.stack;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

/** Minimal item stack implementation compatible with EMI's API jar. */
public class ItemEmiStack extends EmiStack {
    private final Item item;
    private final DataComponentPatch componentChanges;

    public ItemEmiStack(ItemStack stack) {
        this(stack, stack.getCount());
    }

    public ItemEmiStack(ItemStack stack, long amount) {
        this(stack.getItem(), stack.getComponentsPatch(), amount);
    }

    public ItemEmiStack(Item item, DataComponentPatch components, long amount) {
        this.item = item;
        this.componentChanges = components == null ? DataComponentPatch.EMPTY : components;
        this.amount = amount;
    }

    @Override
    public ItemStack getItemStack() {
        int count = (int) Math.max(0, Math.min(Integer.MAX_VALUE, this.amount));
        return new ItemStack(BuiltInRegistries.ITEM.wrapAsHolder(this.item), count, componentChanges);
    }

    @Override
    public EmiStack copy() {
        ItemEmiStack e = new ItemEmiStack(item, componentChanges, amount);
        e.setChance(chance);
        e.setRemainder(getRemainder().copy());
        e.comparison = comparison;
        return e;
    }

    @Override public boolean isEmpty() { return amount == 0 || item == Items.AIR; }
    @Override public DataComponentPatch getComponentChanges() { return componentChanges; }

    @Override
    public <T> @Nullable T get(DataComponentType<? extends T> type) {
        var changed = componentChanges.get(type);
        if (changed != null) {
            return changed.orElse(null);
        }
        return item.components().get(type);
    }

    @Override public Object getKey() { return item; }
    @Override public ResourceLocation getId() { return BuiltInRegistries.ITEM.getKey(item); }

    @Override
    public void render(GuiGraphics draw, int x, int y, float delta, int flags) {
        if ((flags & RENDER_ICON) != 0) {
            ItemStack stack = getItemStack();
            draw.renderItem(stack, x, y);
        }
    }

    @Override
    public List<Component> getTooltipText() {
        Minecraft mc = Minecraft.getInstance();
        Item.TooltipContext ctx = mc.level != null ? Item.TooltipContext.of(mc.level) : Item.TooltipContext.EMPTY;
        return getItemStack().getTooltipLines(ctx, mc.player, TooltipFlag.NORMAL);
    }

    @Override
    public List<ClientTooltipComponent> getTooltip() {
        if (isEmpty()) return List.of();
        return getTooltipText().stream()
                .map(c -> ClientTooltipComponent.create(c.getVisualOrderText()))
                .toList();
    }

    @Override
    public Component getName() {
        return isEmpty() ? Component.empty() : getItemStack().getHoverName();
    }
}
