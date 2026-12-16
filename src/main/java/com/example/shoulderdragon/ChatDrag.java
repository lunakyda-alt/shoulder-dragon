package com.example.shoulderdragon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import org.lwjgl.glfw.GLFW;

import java.util.EnumMap;
import java.util.Map;

/** Пока открыт чат, элементы экрана можно перетаскивать мышью. */
public final class ChatDrag {
    private static final Map<Hud.Element, Hud.Bounds> BOUNDS = new EnumMap<>(Hud.Element.class);
    private static Hud.Element dragging;
    private static double grabX;
    private static double grabY;
    private static boolean wasDown;
    private static boolean wasRight;

    /** Вызывается каждый кадр при открытом чате: рисует элементы (и пустые тоже) и двигает их. */
    public static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        double mx = client.mouse.getScaledX(client.getWindow());
        double my = client.mouse.getScaledY(client.getWindow());
        long window = client.getWindow().getHandle();
        boolean down = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;

        boolean right = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        // правый клик по панели открывает её настройки
        if (right && !wasRight) {
            for (Map.Entry<Hud.Element, Hud.Bounds> entry : BOUNDS.entrySet()) {
                Hud.Bounds b = entry.getValue();
                if (mx >= b.x() && my >= b.y() && mx < b.x() + b.w() && my < b.y() + b.h()) {
                    HudMenu.open(entry.getKey(), mx, my);
                }
            }
        }
        wasRight = right;

        if (down && !wasDown && !HudMenu.click(mx, my)) {
            // берём то, что нарисовано сверху
            for (Map.Entry<Hud.Element, Hud.Bounds> entry : BOUNDS.entrySet()) {
                Hud.Bounds b = entry.getValue();
                if (mx >= b.x() && my >= b.y() && mx < b.x() + b.w() && my < b.y() + b.h()) {
                    dragging = entry.getKey();
                    grabX = mx - b.x();
                    grabY = my - b.y();
                }
            }
        }
        ViewModel.update(context, mx, my, down && !wasDown, down, dragging != null || HudMenu.isOpen());
        wasDown = down;
        if (!down) drop();

        Hud.Bounds held = dragging == null ? null : BOUNDS.get(dragging);
        if (held != null) {
            float x = (float) ((mx - grabX) / Math.max(1, context.getScaledWindowWidth() - held.w()));
            float y = (float) ((my - grabY) / Math.max(1, context.getScaledWindowHeight() - held.h()));
            DragonConfig.get().hudPos.put(dragging.name(),
                    new float[] {Math.max(0, Math.min(1, x)), Math.max(0, Math.min(1, y))});
        }

        BOUNDS.clear();
        for (Hud.Element element : Hud.Element.values()) {
            if (!element.enabled()) continue;
            Hud.Bounds b = Hud.draw(context, element, true);
            if (b == null) continue;
            BOUNDS.put(element, b);
            context.drawStrokedRectangle(b.x() - 2, b.y() - 2, b.w() + 4, b.h() + 4,
                    element == dragging ? 0xFFFFFFFF : 0x60FFFFFF);
        }
        HudMenu.render(context);
    }

    /** Отпустили кнопку или закрыли чат: запоминаем место. */
    public static void stop() {
        drop();
        HudMenu.close();
    }

    private static void drop() {
        if (dragging != null) DragonConfig.save();
        dragging = null;
    }
}
