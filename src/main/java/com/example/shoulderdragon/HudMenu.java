package com.example.shoulderdragon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/** Окошко настроек панели: открывается правым кликом по ней. Ползунки тянутся мышкой. */
public final class HudMenu {
    private static final int W = 170;
    private static final int PANEL = 0xF00D0F14;
    private static final int TRACK = 0xFF262932;
    private static final int TEXT = 0xFFF1F2F5;
    private static final int DIM = 0xFF8B8E97;

    /** slider != null: ползунок; on != null: переключатель; иначе кнопка. */
    private record Row(String key, IntSupplier value, IntConsumer set, int min, int max, String unit,
                       BooleanSupplier on, Runnable click) {
        int height() {
            return value != null ? 27 : 19;
        }
    }

    private static Hud.Element element;
    private static int x;
    private static int y;
    private static Row active;
    private static int activeX;
    private static int activeW;

    public static void open(Hud.Element target, double mouseX, double mouseY) {
        element = target;
        active = null;
        x = (int) mouseX + 4;
        y = (int) mouseY + 4;
    }

    public static boolean isOpen() {
        return element != null;
    }

    public static void close() {
        if (element != null) DragonConfig.save();
        element = null;
        active = null;
    }

    private static Row slider(String key, java.util.Map<String, Integer> map, String name, int fallback, int min,
                              int max, String unit) {
        return new Row(key, () -> map.getOrDefault(name, fallback), v -> map.put(name, v), min, max, unit, null, null);
    }

    private static List<Row> rows() {
        DragonConfig c = DragonConfig.get();
        String name = element.name();
        List<Row> rows = new ArrayList<>();
        rows.add(slider("scale", c.hudScale, name, 100, 60, 180, "%"));
        rows.add(slider("opacity", c.hudOpacity, name, 100, 0, 100, "%"));
        rows.add(slider("background", c.hudBack, name, 100, 0, 100, "%"));
        rows.add(slider("rounding", c.hudRadius, name, 10, 0, 16, ""));
        if (element == Hud.Element.TARGET) {
            rows.add(flag("head", () -> c.targetHead, () -> c.targetHead = !c.targetHead));
            rows.add(flag("armor", () -> c.targetArmor, () -> c.targetArmor = !c.targetArmor));
            rows.add(flag("hands", () -> c.targetHands, () -> c.targetHands = !c.targetHands));
        }
        return rows;
    }

    private static Row flag(String key, BooleanSupplier on, Runnable click) {
        return new Row(key, null, null, 0, 0, "", on, click);
    }

    private static int height(List<Row> rows) {
        int h = 28 + 6;
        for (Row r : rows) h += r.height();
        return h + 26;
    }

    /** Если ползунок зажат, двигаем его вслед за мышью. */
    private static void follow() {
        if (active == null) return;
        MinecraftClient client = MinecraftClient.getInstance();
        boolean down = GLFW.glfwGetMouseButton(client.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT)
                == GLFW.GLFW_PRESS;
        if (!down) {
            active = null;
            DragonConfig.save();
            return;
        }
        set(active, client.mouse.getScaledX(client.getWindow()));
    }

    private static void set(Row r, double mouseX) {
        double part = Math.max(0, Math.min(1, (mouseX - activeX) / activeW));
        r.set().accept((int) Math.round(r.min() + part * (r.max() - r.min())));
    }

    public static void render(DrawContext context) {
        if (element == null) return;
        follow();
        List<Row> rows = rows();
        int h = height(rows);
        x = Math.max(2, Math.min(x, context.getScaledWindowWidth() - W - 2));
        y = Math.max(2, Math.min(y, context.getScaledWindowHeight() - h - 2));
        int accent = DragonConfig.get().accentColor();
        int light = DragonMesh.mix(accent, 0xFFFFFFFF, 0.3f);

        Ui.round(context, x - 1, y - 1, W + 2, h + 2, 12, 0x28FFFFFF);
        Ui.round(context, x, y, W, h, 11, PANEL);
        Ui.icon(context, Ui.GEAR, x + 10, y + 8, 11, 1.4f, TEXT);
        Fonts.drawBold(context, Fonts.tr("hud." + element.name().toLowerCase(Locale.ROOT)), x + 26, y + 10, TEXT);
        for (int i = 0; i < 3; i++) Ui.circle(context, x + W - 22 + i * 4, y + 14, 1f, 0xFF6D7078);

        int row = y + 28;
        for (Row r : rows) {
            if (r.value() != null) {
                String value = r.value().getAsInt() + r.unit();
                Fonts.draw(context, Fonts.tr("hud.option." + r.key()), x + 12, row + 2, DIM);
                Fonts.drawBold(context, value, x + W - 12 - Fonts.boldWidth(value), row + 2, TEXT);
                int tx = x + 12, tw = W - 24;
                float part = (r.value().getAsInt() - r.min()) / (float) (r.max() - r.min());
                Ui.round(context, tx, row + 16, tw, 4, 2, TRACK);
                int filled = Math.max(4, Math.round(tw * part));
                Ui.gradient(context, tx, row + 16, filled, 4, 2, light, accent);
                Ui.circle(context, tx + filled, row + 18, 5f, 0xFFFFFFFF);
            } else if (r.on() != null) {
                boolean on = r.on().getAsBoolean();
                Fonts.draw(context, Fonts.tr("hud.option." + r.key()), x + 12, row + 4, TEXT);
                Ui.round(context, x + W - 38, row + 3, 26, 13, 6, on ? accent : TRACK);
                Ui.circle(context, on ? x + W - 18 : x + W - 32, row + 9, 5f, 0xFFFFFFFF);
            }
            row += r.height();
        }

        // две кнопки внизу
        int by = y + h - 24, bw = (W - 30) / 2;
        Ui.round(context, x + 12, by, bw, 17, 8, 0xFF16181F);
        String reset = Fonts.tr("hud.option.reset"), hide = Fonts.tr("hud.option.hide");
        Fonts.draw(context, reset, x + 12 + (bw - Fonts.width(reset)) / 2, by + 5, TEXT);
        Ui.round(context, x + 18 + bw, by, bw, 17, 8, 0xFF16181F);
        Fonts.draw(context, hide, x + 18 + bw + (bw - Fonts.width(hide)) / 2, by + 5, 0xFFFF6B77);
    }

    /** Левый клик. Возвращает true, если он попал в окошко. */
    public static boolean click(double mouseX, double mouseY) {
        if (element == null) return false;
        List<Row> rows = rows();
        int h = height(rows);
        if (mouseX < x || mouseY < y || mouseX >= x + W || mouseY >= y + h) {
            close();
            return false;
        }
        int by = y + h - 24, bw = (W - 30) / 2;
        if (mouseY >= by && mouseY < by + 17) {
            DragonConfig c = DragonConfig.get();
            String name = element.name();
            if (mouseX >= x + 12 && mouseX < x + 12 + bw) {
                c.hudScale.remove(name);
                c.hudOpacity.remove(name);
                c.hudBack.remove(name);
                c.hudRadius.remove(name);
                c.hudPos.remove(name);
            } else if (mouseX >= x + 18 + bw && mouseX < x + 18 + bw * 2) {
                element.setEnabled(false);
                close();
            }
            return true;
        }
        int row = y + 28;
        for (Row r : rows) {
            if (mouseY >= row && mouseY < row + r.height()) {
                if (r.value() != null) {
                    active = r;
                    activeX = x + 12;
                    activeW = W - 24;
                    set(r, mouseX);
                } else if (r.click() != null) {
                    r.click().run();
                }
                break;
            }
            row += r.height();
        }
        return true;
    }
}
