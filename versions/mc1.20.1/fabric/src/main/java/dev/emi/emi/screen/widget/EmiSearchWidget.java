package dev.emi.emi.screen.widget;

import com.itmecasey.bei.client.ViewerFacade;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

public class EmiSearchWidget extends EditBox {
    public EmiSearchWidget() { super(Minecraft.getInstance().font, 0, 0, 0, 0, Component.empty()); }
    @Override public void setValue(String value) { ViewerFacade.setSearchText(value == null ? "" : value); }
    @Override public String getValue() { return ViewerFacade.searchText(); }
    @Override public boolean isFocused() { return ViewerFacade.searchFocused(); }
}
