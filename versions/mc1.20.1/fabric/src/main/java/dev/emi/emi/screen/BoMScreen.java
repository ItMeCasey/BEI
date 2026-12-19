package dev.emi.emi.screen;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;

public class BoMScreen extends Screen {
    public AbstractContainerScreen<?> old;
    public BoMScreen(AbstractContainerScreen<?> old) { super(Component.empty()); this.old = old; }
}
