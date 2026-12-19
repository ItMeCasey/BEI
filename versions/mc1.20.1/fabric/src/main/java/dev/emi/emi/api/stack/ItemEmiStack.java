package dev.emi.emi.api.stack;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;

/** Minimal item stack implementation compatible with EMI 1.1.22 API jar. */
public class ItemEmiStack extends EmiStack {
    private final Item item;
    private final CompoundTag nbt;

    public ItemEmiStack(ItemStack stack) {
        this(stack, stack.getCount());
    }

    public ItemEmiStack(ItemStack stack, long amount) {
        this(stack.getItem(), stack.getTag(), amount);
    }

    public ItemEmiStack(Item item, CompoundTag nbt, long amount) {
        this.item = item;
        this.nbt = nbt == null ? null : nbt.copy();
        this.amount = amount;
    }

    @Override
    public ItemStack getItemStack() {
        int count = (int) Math.max(0, Math.min(Integer.MAX_VALUE, this.amount));
        ItemStack stack = new ItemStack(this.item, count);
        if (this.nbt != null) stack.setTag(this.nbt.copy());
        return stack;
    }

    @Override
    public EmiStack copy() {
        ItemEmiStack e = new ItemEmiStack(item, nbt, amount);
        e.setChance(chance);
        e.setRemainder(getRemainder().copy());
        e.comparison = comparison;
        return e;
    }

    @Override public boolean isEmpty() { return amount == 0 || item == Items.AIR; }
    @Override public CompoundTag getNbt() { return nbt; }
    @Override public Object getKey() { return item; }
    @Override public ResourceLocation getId() { return BuiltInRegistries.ITEM.getKey(item); }

    @Override
    public void render(GuiGraphics draw, int x, int y, float delta, int flags) {
        if ((flags & RENDER_ICON) != 0) draw.renderItem(getItemStack(), x, y);
    }

    @Override
    public List<Component> getTooltipText() {
        Minecraft mc = Minecraft.getInstance();
        return getItemStack().getTooltipLines(mc.player, TooltipFlag.NORMAL);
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
