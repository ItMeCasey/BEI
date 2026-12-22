package com.itmecasey.bei.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Accessor for protected container layout fields without reflection on Fabric. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessor {
    @Accessor("leftPos")
    int bei$leftPos();

    @Accessor("topPos")
    int bei$topPos();

    @Accessor("imageWidth")
    int bei$imageWidth();

    @Accessor("imageHeight")
    int bei$imageHeight();

    @Invoker("getHoveredSlot")
    SlotWidget bei$hoveredSlot();
}
