package com.itmecasey.bei.compat;

import com.itmecasey.bei.api.CardPainter;
import com.itmecasey.bei.api.CustomRecipe;
import com.itmecasey.bei.api.FluidStacks;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import me.shedaniel.math.Point;
import me.shedaniel.math.Rectangle;
import me.shedaniel.rei.api.client.gui.DrawableConsumer;
import me.shedaniel.rei.api.client.gui.Renderer;
import me.shedaniel.rei.api.client.gui.compat.GuiGraphics;
import me.shedaniel.rei.api.client.gui.widgets.Arrow;
import me.shedaniel.rei.api.client.gui.widgets.BurningFire;
import me.shedaniel.rei.api.client.gui.widgets.Button;
import me.shedaniel.rei.api.client.gui.widgets.Label;
import me.shedaniel.rei.api.client.gui.widgets.Panel;
import me.shedaniel.rei.api.client.gui.widgets.Slot;
import me.shedaniel.rei.api.client.gui.widgets.Widget;
import me.shedaniel.rei.api.client.gui.widgets.WidgetWithBounds;
import me.shedaniel.rei.api.common.entry.EntryStack;
import me.shedaniel.rei.impl.ClientInternals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2f;

/**
 * Concrete lightweight REI widget implementations for {@link ClientInternals.WidgetsProvider} and a
 * BEI {@link CardPainter} bridge so REI category layouts render cleanly inside BEI's recipe popup.
 */
final class ReiWidgets {
    private ReiWidgets() {
    }

    static ClientInternals.WidgetsProvider provider() {
        return new ClientInternals.WidgetsProvider() {
            @Override
            public Widget wrapVanillaWidget(GuiEventListener element) {
                return new EmptyWidget(new Rectangle(0, 0, 0, 0));
            }

            @Override
            public WidgetWithBounds wrapRenderer(Supplier<Rectangle> bounds, Renderer renderer) {
                return new RendererWidget(bounds, renderer);
            }

            @Override
            public WidgetWithBounds withTranslate(WidgetWithBounds widget, Supplier<Matrix3x2f> translate) {
                return new TranslatedWidget(widget, translate);
            }

            @Override
            public Widget createDrawableWidget(DrawableConsumer drawable) {
                return new DrawableWidget(drawable);
            }

            @Override
            public Slot createSlot(Point point) {
                return new BeiSlot(new Rectangle(point.x - 1, point.y - 1, 18, 18));
            }

            @Override
            public Slot createSlot(Rectangle bounds) {
                return new BeiSlot(new Rectangle(bounds));
            }

            @Override
            public Button createButton(Rectangle bounds, Component text) {
                return new BeiButton(new Rectangle(bounds), text);
            }

            @Override
            public Panel createPanelWidget(Rectangle bounds) {
                return new BeiPanel(new Rectangle(bounds));
            }

            @Override
            public Label createLabel(Point point, FormattedText text) {
                return new BeiLabel(point, text);
            }

            @Override
            public Arrow createArrow(Rectangle bounds) {
                return new BeiArrow(new Rectangle(bounds));
            }

            @Override
            public BurningFire createBurningFire(Rectangle bounds) {
                return new BeiBurningFire(new Rectangle(bounds));
            }

            @Override
            public DrawableConsumer createTexturedConsumer(Identifier texture, int x, int y, int w, int h,
                    float u, float v, int regionW, int regionH, int texW, int texH) {
                return (graphics, mx, my, delta) -> {
                    GuiGraphicsExtractor g = raw(graphics);
                    if (g != null && texture != null) {
                        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, w, h, regionW, regionH, texW, texH);
                    }
                };
            }

            @Override
            public DrawableConsumer createFillRectangleConsumer(Rectangle bounds, int color) {
                return (graphics, mx, my, delta) -> {
                    GuiGraphicsExtractor g = raw(graphics);
                    if (g != null && bounds != null) {
                        g.fill(bounds.x, bounds.y, bounds.getMaxX(), bounds.getMaxY(), color);
                    }
                };
            }

            @Override
            public Widget createShapelessIcon(Point point) {
                return new LabelWidgetSimple(point, Component.literal("?"));
            }

            @Override
            public Widget concatWidgets(List<Widget> widgets) {
                return new GroupWidget(() -> new Rectangle(0, 0, 0, 0), widgets);
            }

            @Override
            public WidgetWithBounds concatWidgetsWithBounds(Supplier<Rectangle> bounds, List<Widget> widgets) {
                return new GroupWidget(bounds, widgets);
            }

            @Override
            public WidgetWithBounds noOp() {
                return new EmptyWidget(new Rectangle(0, 0, 0, 0));
            }

            @Override
            public WidgetWithBounds wrapOverflow(Rectangle bounds, WidgetWithBounds widget) {
                return new GroupWidget(() -> bounds, List.of(widget));
            }

            @Override
            public WidgetWithBounds wrapScissored(Rectangle bounds, Widget widget) {
                return new GroupWidget(() -> bounds, List.of(widget));
            }

            @Override
            public WidgetWithBounds wrapScissored(WidgetWithBounds widget) {
                return widget;
            }

            @Override
            public WidgetWithBounds wrapPadded(int top, int bottom, int left, int right, WidgetWithBounds widget) {
                return new GroupWidget(() -> {
                    Rectangle b = widget.getBounds();
                    return new Rectangle(b.x - left, b.y - top, b.width + left + right, b.height + top + bottom);
                }, List.of(widget));
            }
        };
    }

    static @Nullable GuiGraphicsExtractor raw(@Nullable GuiGraphics graphics) {
        if (graphics == null) {
            return null;
        }
        try {
            var method = graphics.getClass().getMethod("raw");
            if (method.invoke(graphics) instanceof GuiGraphicsExtractor g) {
                return g;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            // Ignored.
        }
        return null;
    }

    static ItemStack stackOfEntry(EntryStack<?> entry) {
        if (entry == null || entry.isEmpty()) {
            return ItemStack.EMPTY;
        }
        Object value = entry.getValue();
        if (value instanceof ItemStack s) {
            return s.copy();
        }
        if (value != null && value.getClass().getSimpleName().equals("FluidStack")) {
            return ReiBridge.convertFluidObject(value);
        }
        return ItemStack.EMPTY;
    }

    /** Painter that draws REI widgets stored in {@link CustomRecipe#data()}. */
    static CardPainter widgetPainter() {
        return (graphicsObj, recipe, mouseX, mouseY) -> {
            if (!(graphicsObj instanceof GuiGraphicsExtractor g) || !(recipe.data() instanceof List<?> rawList)) {
                return;
            }
            for (Object obj : rawList) {
                if (obj instanceof Widget w) {
                    try {
                        drawWidget(w, g, mouseX, mouseY);
                    } catch (RuntimeException | LinkageError e) {
                        // Skip broken widget without breaking the rest of the card.
                    }
                }
            }
        };
    }

    private static void collectSlots(List<Widget> widgets, List<BeiSlot> out) {
        for (Widget w : widgets) {
            if (w instanceof BeiSlot slot) {
                out.add(slot);
            } else if (w instanceof GroupWidget group) {
                collectSlots(group.children, out);
            } else if (w instanceof TranslatedWidget tr && tr.delegate instanceof BeiSlot slot) {
                out.add(slot);
            }
        }
    }

    static void drawWidget(Widget w, GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (w instanceof BeiSlot slot) {
            slot.draw(g, mouseX, mouseY);
        } else if (w instanceof BeiPanel panel) {
            panel.draw(g);
        } else if (w instanceof BeiArrow arrow) {
            arrow.draw(g);
        } else if (w instanceof BeiBurningFire fire) {
            fire.draw(g);
        } else if (w instanceof BeiLabel label) {
            label.draw(g, mouseX, mouseY);
        } else if (w instanceof BeiButton button) {
            button.draw(g, mouseX, mouseY);
        } else if (w instanceof LabelWidgetSimple lbl) {
            lbl.draw(g);
        } else if (w instanceof GroupWidget group) {
            for (Widget child : group.children) {
                drawWidget(child, g, mouseX, mouseY);
            }
        } else if (w instanceof TranslatedWidget tr) {
            Matrix3x2f m = tr.translate.get();
            g.pose().pushMatrix();
            if (m != null) {
                g.pose().translate(m.m20, m.m21);
            }
            drawWidget(tr.delegate, g, mouseX, mouseY);
            g.pose().popMatrix();
        }
    }

    // ---- concrete widgets -----------------------------------------------------------------------

    static final class EmptyWidget extends WidgetWithBounds {
        private final Rectangle bounds;

        EmptyWidget(Rectangle bounds) {
            this.bounds = bounds;
        }

        @Override
        public Rectangle getBounds() {
            return bounds;
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return Collections.emptyList();
        }
    }

    static final class DrawableWidget extends Widget {
        final DrawableConsumer consumer;

        DrawableWidget(DrawableConsumer consumer) {
            this.consumer = consumer;
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return Collections.emptyList();
        }
    }

    static final class RendererWidget extends WidgetWithBounds {
        private final Supplier<Rectangle> bounds;
        private final Renderer renderer;

        RendererWidget(Supplier<Rectangle> bounds, Renderer renderer) {
            this.bounds = bounds;
            this.renderer = renderer;
        }

        @Override
        public Rectangle getBounds() {
            return bounds.get();
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return Collections.emptyList();
        }
    }

    static final class TranslatedWidget extends WidgetWithBounds {
        final WidgetWithBounds delegate;
        final Supplier<Matrix3x2f> translate;

        TranslatedWidget(WidgetWithBounds delegate, Supplier<Matrix3x2f> translate) {
            this.delegate = delegate;
            this.translate = translate;
        }

        @Override
        public Rectangle getBounds() {
            Rectangle b = delegate.getBounds();
            Matrix3x2f m = translate.get();
            if (m == null) {
                return b;
            }
            return new Rectangle(Math.round(b.x + m.m20), Math.round(b.y + m.m21), b.width, b.height);
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
            drawWidget(this, g, mx, my);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(delegate);
        }
    }

    static final class GroupWidget extends WidgetWithBounds {
        private final Supplier<Rectangle> bounds;
        final List<Widget> children;

        GroupWidget(Supplier<Rectangle> bounds, List<Widget> children) {
            this.bounds = bounds;
            this.children = List.copyOf(children);
        }

        @Override
        public Rectangle getBounds() {
            return bounds.get();
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
            for (Widget c : children) {
                drawWidget(c, g, mx, my);
            }
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return children;
        }
    }

    static final class LabelWidgetSimple extends Widget {
        private final Point point;
        private final Component text;

        LabelWidgetSimple(Point point, Component text) {
            this.point = point;
            this.text = text;
        }

        void draw(GuiGraphicsExtractor g) {
            g.text(Minecraft.getInstance().font, text, point.x, point.y, 0xFFBBBBBB, false);
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
            draw(g);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return Collections.emptyList();
        }
    }

    static final class BeiSlot extends Slot {
        private final Rectangle bounds;
        private byte noticeMark = UN_MARKED;
        private boolean interactable = true;
        private boolean interactableFavorites = true;
        private boolean highlight = true;
        private boolean tooltips = true;
        private boolean background = true;
        private final List<EntryStack<?>> entries = new ArrayList<>();
        private Consumer<Slot> entriesListener;

        BeiSlot(Rectangle bounds) {
            this.bounds = bounds;
        }

        @Override
        public Rectangle getBounds() {
            return bounds;
        }

        @Override
        public Rectangle getInnerBounds() {
            return new Rectangle(bounds.x + 1, bounds.y + 1, Math.max(0, bounds.width - 2), Math.max(0, bounds.height - 2));
        }

        @Override
        public void setNoticeMark(byte mark) {
            this.noticeMark = mark;
        }

        @Override
        public byte getNoticeMark() {
            return noticeMark;
        }

        @Override
        public void setInteractable(boolean interactable) {
            this.interactable = interactable;
        }

        @Override
        public boolean isInteractable() {
            return interactable;
        }

        @Override
        public void setInteractableFavorites(boolean interactableFavorites) {
            this.interactableFavorites = interactableFavorites;
        }

        @Override
        public boolean isInteractableFavorites() {
            return interactableFavorites;
        }

        @Override
        public void setHighlightEnabled(boolean highlight) {
            this.highlight = highlight;
        }

        @Override
        public boolean isHighlightEnabled() {
            return highlight;
        }

        @Override
        public void setTooltipsEnabled(boolean tooltips) {
            this.tooltips = tooltips;
        }

        @Override
        public boolean isTooltipsEnabled() {
            return tooltips;
        }

        @Override
        public void setBackgroundEnabled(boolean background) {
            this.background = background;
        }

        @Override
        public boolean isBackgroundEnabled() {
            return background;
        }

        @Override
        public Slot clearEntries() {
            entries.clear();
            if (entriesListener != null) {
                entriesListener.accept(this);
            }
            return this;
        }

        @Override
        public Slot entry(EntryStack<?> stack) {
            if (stack != null && !stack.isEmpty()) {
                entries.add(stack);
                if (entriesListener != null) {
                    entriesListener.accept(this);
                }
            }
            return this;
        }

        @Override
        public Slot entries(Collection<? extends EntryStack<?>> stacks) {
            if (stacks != null) {
                for (EntryStack<?> s : stacks) {
                    if (s != null && !s.isEmpty()) {
                        entries.add(s);
                    }
                }
                if (entriesListener != null) {
                    entriesListener.accept(this);
                }
            }
            return this;
        }

        @Override
        public Slot withEntriesListener(Consumer<Slot> listener) {
            this.entriesListener = listener;
            return this;
        }

        @Override
        public EntryStack<?> getCurrentEntry() {
            if (entries.isEmpty()) {
                return ReiBridge.emptyEntry();
            }
            int idx = (int) ((System.currentTimeMillis() / 1000L) % entries.size());
            return entries.get(idx);
        }

        @Override
        public List<EntryStack<?>> getEntries() {
            return List.copyOf(entries);
        }

        void draw(GuiGraphicsExtractor g, int mx, int my) {
            if (background) {
                g.fill(bounds.x, bounds.y, bounds.getMaxX(), bounds.getMaxY(), 0x44000000);
                g.outline(bounds.x, bounds.y, bounds.width, bounds.height, 0x66FFFFFF);
            }
            ItemStack stack = stackOfEntry(getCurrentEntry());
            if (!stack.isEmpty()) {
                int ix = bounds.x + (bounds.width - 16) / 2;
                int iy = bounds.y + (bounds.height - 16) / 2;
                if (!com.itmecasey.bei.client.FluidArt.draw(g, stack, ix, iy)) {
                    g.item(stack, ix, iy);
                }
            }
            if (highlight && bounds.contains(mx, my)) {
                g.fill(bounds.x + 1, bounds.y + 1, bounds.getMaxX() - 1, bounds.getMaxY() - 1, 0x40FFFFFF);
            }
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
            draw(g, mx, my);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return Collections.emptyList();
        }
    }

    static final class BeiArrow extends Arrow {
        private final Rectangle bounds;
        private double duration = -1;

        BeiArrow(Rectangle bounds) {
            this.bounds = bounds;
        }

        @Override
        public Rectangle getBounds() {
            return bounds;
        }

        @Override
        public double getAnimationDuration() {
            return duration;
        }

        @Override
        public void setAnimationDuration(double duration) {
            this.duration = duration;
        }

        void draw(GuiGraphicsExtractor g) {
            int cy = bounds.y + bounds.height / 2;
            int x1 = bounds.x + 2;
            int x2 = bounds.getMaxX() - 4;
            if (x2 > x1) {
                g.fill(x1, cy - 1, x2, cy + 2, 0xFFAAAAAA);
            }
            g.fill(x2, cy - 3, x2 + 2, cy + 4, 0xFFCCCCCC);
            g.fill(x2 + 2, cy - 1, x2 + 4, cy + 2, 0xFFCCCCCC);
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
            draw(g);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return Collections.emptyList();
        }
    }

    static final class BeiBurningFire extends BurningFire {
        private final Rectangle bounds;
        private double duration = -1;

        BeiBurningFire(Rectangle bounds) {
            this.bounds = bounds;
        }

        @Override
        public Rectangle getBounds() {
            return bounds;
        }

        @Override
        public double getAnimationDuration() {
            return duration;
        }

        @Override
        public void setAnimationDuration(double duration) {
            this.duration = duration;
        }

        void draw(GuiGraphicsExtractor g) {
            g.fill(bounds.x + 2, bounds.y + 4, bounds.getMaxX() - 2, bounds.getMaxY() - 2, 0xFFFF8822);
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
            draw(g);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return Collections.emptyList();
        }
    }

    static final class BeiPanel extends Panel {
        private final Rectangle bounds;
        private int color = 0x00000000;
        private Predicate<Panel> rendering = p -> true;

        BeiPanel(Rectangle bounds) {
            this.bounds = bounds;
        }

        @Override
        public Rectangle getBounds() {
            return bounds;
        }

        @Override
        public void setTexture(Identifier base, Identifier dark) {
        }

        @Override
        public int getColor() {
            return color;
        }

        @Override
        public void setColor(int color) {
            this.color = color;
        }

        @Override
        public Predicate<Panel> getRendering() {
            return rendering;
        }

        @Override
        public void setRendering(Predicate<Panel> rendering) {
            this.rendering = rendering;
        }

        void draw(GuiGraphicsExtractor g) {
            if (rendering != null && !rendering.test(this)) {
                return;
            }
            if ((color >>> 24) != 0) {
                g.fill(bounds.x, bounds.y, bounds.getMaxX(), bounds.getMaxY(), color);
            }
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
            draw(g);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return Collections.emptyList();
        }
    }

    static final class BeiLabel extends Label {
        private Point point;
        private FormattedText message;
        private boolean clickable;
        private Consumer<Label> onClick;
        private BiConsumer<GuiGraphics, Label> onRender;
        private boolean focusable;
        private Function<Label, Component[]> tooltipFn;
        private int align = CENTER;
        private boolean shadow = true;
        private int color = 0xFF404040;
        private int hoveredColor = 0xFFFFFFFF;

        BeiLabel(Point point, FormattedText message) {
            this.point = point;
            this.message = message;
        }

        @Override
        public Rectangle getBounds() {
            int w = Minecraft.getInstance().font != null && message != null ? Minecraft.getInstance().font.width(message) : 20;
            int x = switch (align) {
                case CENTER -> point.x - w / 2;
                case RIGHT_ALIGNED -> point.x - w;
                default -> point.x;
            };
            return new Rectangle(x, point.y, w, 9);
        }

        @Override
        public boolean isClickable() {
            return clickable;
        }

        @Override
        public void setClickable(boolean clickable) {
            this.clickable = clickable;
        }

        @Override
        public Consumer<Label> getOnClick() {
            return onClick;
        }

        @Override
        public void setOnClick(Consumer<Label> onClick) {
            this.onClick = onClick;
        }

        @Override
        public BiConsumer<GuiGraphics, Label> getOnRender() {
            return onRender;
        }

        @Override
        public void setOnRender(BiConsumer<GuiGraphics, Label> onRender) {
            this.onRender = onRender;
        }

        @Override
        public boolean isFocusable() {
            return focusable;
        }

        @Override
        public void setFocusable(boolean focusable) {
            this.focusable = focusable;
        }

        @Override
        public Component[] getTooltipLines() {
            return tooltipFn == null ? null : tooltipFn.apply(this);
        }

        @Override
        public void setTooltipFunction(Function<Label, Component[]> fn) {
            this.tooltipFn = fn;
        }

        @Override
        public int getHorizontalAlignment() {
            return align;
        }

        @Override
        public void setHorizontalAlignment(int align) {
            this.align = align;
        }

        @Override
        public boolean hasShadow() {
            return shadow;
        }

        @Override
        public void setShadow(boolean shadow) {
            this.shadow = shadow;
        }

        @Override
        public int getColor() {
            return color;
        }

        @Override
        public void setColor(int color) {
            this.color = color;
        }

        @Override
        public int getHoveredColor() {
            return hoveredColor;
        }

        @Override
        public void setHoveredColor(int hoveredColor) {
            this.hoveredColor = hoveredColor;
        }

        @Override
        public Point getPoint() {
            return point;
        }

        @Override
        public void setPoint(Point point) {
            this.point = point;
        }

        @Override
        public FormattedText getMessage() {
            return message;
        }

        @Override
        public void setMessage(FormattedText message) {
            this.message = message;
        }

        @Override
        public void setRainbow(boolean rainbow) {
        }

        void draw(GuiGraphicsExtractor g, int mx, int my) {
            if (message == null) {
                return;
            }
            Rectangle b = getBounds();
            int c = clickable && b.contains(mx, my) ? hoveredColor : color;
            g.text(Minecraft.getInstance().font, message.getString(), b.x, b.y, c, shadow);
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
            draw(g, mx, my);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return Collections.emptyList();
        }
    }

    static final class BeiButton extends Button {
        private final Rectangle bounds;
        private Component text;
        private boolean enabled = true;
        private OptionalInt tint = OptionalInt.empty();
        private Consumer<Button> onClick;
        private BiConsumer<GuiGraphics, Button> onRender;
        private boolean focusable;
        private Function<Button, Component[]> tooltipFn;
        private BiFunctionColor textColor = (b, p) -> 0xFFFFFFFF;

        @FunctionalInterface
        private interface BiFunctionColor extends java.util.function.BiFunction<Button, Point, Integer> {
        }

        BeiButton(Rectangle bounds, Component text) {
            this.bounds = bounds;
            this.text = text;
        }

        @Override
        public Rectangle getBounds() {
            return bounds;
        }

        @Override
        public void setTextColor(java.util.function.BiFunction<Button, Point, Integer> fn) {
            if (fn != null) {
                this.textColor = (b, p) -> fn.apply(b, p);
            }
        }

        @Override
        public int getTextColor(Point mouse) {
            return textColor.apply(this, mouse);
        }

        @Override
        public void onClick() {
            if (enabled && onClick != null) {
                onClick.accept(this);
            }
        }

        @Override
        public boolean isEnabled() {
            return enabled;
        }

        @Override
        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        @Override
        public OptionalInt getTint() {
            return tint;
        }

        @Override
        public void setTint(int tint) {
            this.tint = OptionalInt.of(tint);
        }

        @Override
        public void removeTint() {
            this.tint = OptionalInt.empty();
        }

        @Override
        public Component getText() {
            return text;
        }

        @Override
        public void setText(Component text) {
            this.text = text;
        }

        @Override
        public Consumer<Button> getOnClick() {
            return onClick;
        }

        @Override
        public void setOnClick(Consumer<Button> onClick) {
            this.onClick = onClick;
        }

        @Override
        public BiConsumer<GuiGraphics, Button> getOnRender() {
            return onRender;
        }

        @Override
        public void setOnRender(BiConsumer<GuiGraphics, Button> onRender) {
            this.onRender = onRender;
        }

        @Override
        public boolean isFocusable() {
            return focusable;
        }

        @Override
        public void setFocusable(boolean focusable) {
            this.focusable = focusable;
        }

        @Override
        public Component[] getTooltip() {
            return tooltipFn == null ? null : tooltipFn.apply(this);
        }

        @Override
        public void setTooltip(Function<Button, Component[]> fn) {
            this.tooltipFn = fn;
        }

        @Override
        public boolean isFocused() {
            return false;
        }

        void draw(GuiGraphicsExtractor g, int mx, int my) {
            g.fill(bounds.x, bounds.y, bounds.getMaxX(), bounds.getMaxY(), enabled ? 0xAA333333 : 0x66222222);
            if (text != null) {
                var font = Minecraft.getInstance().font;
                int tx = bounds.x + (bounds.width - font.width(text)) / 2;
                int ty = bounds.y + (bounds.height - 8) / 2;
                g.text(font, text, tx, ty, getTextColor(new Point(mx, my)), false);
            }
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
            draw(g, mx, my);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return Collections.emptyList();
        }
    }
}
