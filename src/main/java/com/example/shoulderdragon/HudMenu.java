package com.example.shoulderdragon;

import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/** Окошко настроек панели: открывается правым кликом по ней. */
public final class HudMenu {
    private static final int W = 138;

    /** Число с кнопками «−» и «+» (step > 0) или переключатель / кнопка. */
    private record Row(String key, IntSupplier value, IntConsumer set, int min, int max, int step,
                       BooleanSupplier on, Runnable click) {}

    private static Hud.Element element;
    private static int x;
    private static int y;

    public static void open(Hud.Element target, double mouseX, double mouseY) {
        element = target;
        x = (int) mouseX + 4;
        y = (int) mouseY + 4;
    }

    public static void close() {
        if (element != null) DragonConfig.save();
        element = null;
    }

    private static List<Row> rows() {
        DragonConfig c = DragonConfig.get();
        String name = element.name();
        List<Row> rows = new ArrayList<>();
        rows.add(new Row("scale", () -> c.hudScale.getOrDefault(name, 100), v -> c.hudScale.put(name, v),
                60, 180, 10, null, null));
        rows.add(new Row("opacity", () -> c.hudOpacity.getOrDefault(name, 100), v -> c.hudOpacity.put(name, v),
                0, 100, 10, null, null));
        if (element == Hud.Element.TARGET) {
            rows.add(flag("head", () -> c.targetHead, () -> c.targetHead = !c.targetHead));
            rows.add(flag("armor", () -> c.targetArmor, () -> c.targetArmor = !c.targetArmor));
            rows.add(flag("hands", () -> c.targetHands, () -> c.targetHands = !c.targetHands));
        }
        rows.add(flag("reset", null, () -> {
            c.hudScale.remove(name);
            c.hudOpacity.remove(name);
            c.hudPos.remove(name);
        }));
        rows.add(flag("hide", null, () -> {
            element.setEnabled(false);
            close();
        }));
        return rows;
    }

    private static Row flag(String key, BooleanSupplier on, Runnable click) {
        return new Row(key, null, null, 0, 0, 0, on, click);
    }

    private static int height(int rows) {
        return 20 + rows * 15 + 4;
    }

    public static void render(DrawContext context) {
        if (element == null) return;
        List<Row> rows = rows();
        int h = height(rows.size());
        x = Math.max(2, Math.min(x, context.getScaledWindowWidth() - W - 2));
        y = Math.max(2, Math.min(y, context.getScaledWindowHeight() - h - 2));
        int accent = DragonConfig.get().accentColor();
        Ui.round(context, x - 1, y - 1, W + 2, h + 2, 8, Shapes.alpha(accent, 0.6f));
        Ui.round(context, x, y, W, h, 7, 0xF80B0E17);
        Fonts.drawBold(context, Fonts.tr("hud." + element.name().toLowerCase(java.util.Locale.ROOT)),
                x + 8, y + 6, accent);
        int row = y + 20;
        for (Row r : rows) {
            Fonts.draw(context, Fonts.tr("hud.option." + r.key()), x + 8, row + 3, 0xFFF2F4FF);
            if (r.step() > 0) {
                Ui.round(context, x + W - 62, row + 1, 13, 12, 4, 0xFF222A3E);
                Fonts.drawBold(context, "-", x + W - 58, row + 3, 0xFFF2F4FF);
                String value = String.valueOf(r.value().getAsInt());
                Fonts.drawBold(context, value, x + W - 35 - Fonts.boldWidth(value) / 2, row + 3, accent);
                Ui.round(context, x + W - 21, row + 1, 13, 12, 4, 0xFF222A3E);
                Fonts.drawBold(context, "+", x + W - 18, row + 3, 0xFFF2F4FF);
            } else if (r.on() != null) {
                boolean on = r.on().getAsBoolean();
                Ui.round(context, x + W - 30, row + 2, 22, 11, 5, on ? accent : 0xFF222A3E);
                Ui.circle(context, on ? x + W - 14 : x + W - 24, row + 7, 4, 0xFFFFFFFF);
            }
            row += 15;
        }
    }

    /** Левый клик. Возвращает true, если он попал в окошко. */
    public static boolean click(double mouseX, double mouseY) {
        if (element == null) return false;
        List<Row> rows = rows();
        if (mouseX < x || mouseY < y || mouseX >= x + W || mouseY >= y + height(rows.size())) {
            close();
            return false;
        }
        int index = (int) (mouseY - y - 20) / 15;
        if (mouseY >= y + 20 && index < rows.size()) {
            Row r = rows.get(index);
            if (r.step() > 0) {
                int change = mouseX >= x + W - 23 ? r.step() : mouseX >= x + W - 64 && mouseX < x + W - 47
                        ? -r.step() : 0;
                r.set().accept(Math.max(r.min(), Math.min(r.max(), r.value().getAsInt() + change)));
            } else {
                r.click().run();
            }
        }
        return true;
    }
}
