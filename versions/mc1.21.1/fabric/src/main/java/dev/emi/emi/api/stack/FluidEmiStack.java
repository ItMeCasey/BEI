package dev.emi.emi.api.stack;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** Minimal fluid stack implementation compatible with EMI's API jar. */
public class FluidEmiStack extends EmiStack {
    private final Fluid fluid;
    private final DataComponentPatch componentChanges;

    public FluidEmiStack(Fluid fluid) {
        this(fluid, DataComponentPatch.EMPTY);
    }

    public FluidEmiStack(Fluid fluid, DataComponentPatch componentChanges) {
        this(fluid, componentChanges, 0);
    }

    public FluidEmiStack(Fluid fluid, DataComponentPatch componentChanges, long amount) {
        this.fluid = fluid == null ? Fluids.EMPTY : fluid;
        this.componentChanges = componentChanges == null ? DataComponentPatch.EMPTY : componentChanges;
        this.amount = amount;
    }

    @Override
    public EmiStack copy() {
        FluidEmiStack e = new FluidEmiStack(fluid, componentChanges, amount);
        e.setChance(chance);
        e.setRemainder(getRemainder().copy());
        e.comparison = comparison;
        return e;
    }

    @Override public boolean isEmpty() { return fluid == Fluids.EMPTY; }
    @Override public DataComponentPatch getComponentChanges() { return componentChanges; }
    @Override public Object getKey() { return fluid; }
    @Override public ResourceLocation getId() { return BuiltInRegistries.FLUID.getKey(fluid); }
    @Override public void render(GuiGraphics draw, int x, int y, float delta, int flags) {}

    @Override
    public List<Component> getTooltipText() {
        return List.of(getName());
    }

    @Override
    public List<ClientTooltipComponent> getTooltip() {
        return List.of(ClientTooltipComponent.create(getName().getVisualOrderText()));
    }

    @Override
    public Component getName() {
        ResourceLocation id = getId();
        return id == null ? Component.empty() : Component.literal(id.getPath());
    }
}
