package com.example.shoulderdragon;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;

import java.util.EnumMap;
import java.util.Map;

/** Перетаскивание элементов экрана. */
public class HudEditScreen extends Screen {
    private final Map<Hud.Element, Hud.Bounds> bounds = new EnumMap<>(Hud.Element.class);
    private Hud.Element dragging;
    private double grabX;
    private double grabY;

    public HudEditScreen() {
        super(Fonts.regular("HUD"));
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (client == null || client.player == null) return;
        bounds.clear();
        for (Hud.Element element : Hud.Element.values()) {
            if (!element.enabled()) continue;
            Hud.Bounds b = Hud.draw(context, element, true);
            if (b == null) continue;
            bounds.put(element, b);
            context.drawStrokedRectangle(b.x() - 2, b.y() - 2, b.w() + 4, b.h() + 4,
                    element == dragging ? 0xFFFFFFFF : 0x60FFFFFF);
        }
        HudMenu.render(context);
        String hint = Fonts.tr("hud_hint");
        int w = Fonts.width(hint) + 20;
        Ui.round(context, (width - w) / 2, height / 2 - 10, w, 20, 8, 0xE0231619);
        Fonts.draw(context, hint, (width - w) / 2 + 10, height / 2 - 4, 0xFFF1E9EC);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() == 0 && HudMenu.click(click.x(), click.y())) return true;
        for (Map.Entry<Hud.Element, Hud.Bounds> entry : bounds.entrySet()) {
            Hud.Bounds b = entry.getValue();
            if (click.x() >= b.x() && click.y() >= b.y() && click.x() < b.x() + b.w() && click.y() < b.y() + b.h()) {
                dragging = entry.getKey();
                grabX = click.x() - b.x();
                grabY = click.y() - b.y();
                // правая кнопка открывает настройки панели
                if (click.button() == 1) {
                    HudMenu.open(dragging, click.x(), click.y());
                    dragging = null;
                }
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        if (dragging == null) return super.mouseDragged(click, offsetX, offsetY);
        Hud.Bounds b = bounds.get(dragging);
        if (b != null) {
            float x = (float) ((click.x() - grabX) / Math.max(1, width - b.w()));
            float y = (float) ((click.y() - grabY) / Math.max(1, height - b.h()));
            DragonConfig.get().hudPos.put(dragging.name(),
                    new float[] {Math.max(0, Math.min(1, x)), Math.max(0, Math.min(1, y))});
        }
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        dragging = null;
        return super.mouseReleased(click);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void removed() {
        HudMenu.close();
        DragonConfig.save();
    }

    @Override
    public void close() {
        if (client != null) client.setScreen(new DragonScreen());
    }
}
