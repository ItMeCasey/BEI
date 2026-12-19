package com.itmecasey.bei.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Accessor for protected container layout fields on Fabric 1.21.1. */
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

    @Accessor("hoveredSlot")
    Slot bei$hoveredSlot();
}
