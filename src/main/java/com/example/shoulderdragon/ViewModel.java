package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.util.math.MatrixStack;

/** ViewModel: рука и предмет в руке двигаются мышкой при открытом чате, колесо меняет размер. */
public final class ViewModel {
    private static boolean grab;
    private static double lastX;
    private static double lastY;

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof ChatScreen)) return;
            ScreenMouseEvents.allowMouseScroll(screen).register((s, mouseX, mouseY, horizontal, vertical) -> {
                DragonConfig c = DragonConfig.get();
                if (!c.viewModel || !inHand(mouseX, mouseY, width, height)) return true;
                c.vmScale = Math.max(20, Math.min(300, c.vmScale + (int) Math.signum(vertical) * 5));
                return false;
            });
        });
    }

    /** Область справа внизу, где в первом лице находится рука. */
    private static boolean inHand(double x, double y, int width, int height) {
        return x >= width * 0.45 && y >= height * 0.35;
    }

    /** Каждый кадр при открытом чате. busy: мышь сейчас занята панелью HUD. */
    public static void update(DrawContext context, double mouseX, double mouseY, boolean pressedNow, boolean down,
                              boolean busy) {
        DragonConfig c = DragonConfig.get();
        if (!c.viewModel) {
            grab = false;
            return;
        }
        int w = context.getScaledWindowWidth(), h = context.getScaledWindowHeight();
        context.drawStrokedRectangle((int) (w * 0.45), (int) (h * 0.35), w - (int) (w * 0.45) - 2,
                h - (int) (h * 0.35) - 2, grab ? 0xA0FFFFFF : 0x30FFFFFF);
        String hint = Fonts.tr("viewmodel.hint");
        Fonts.draw(context, hint, w - 8 - Fonts.width(hint), h - 40, 0x90FFFFFF);
        if (pressedNow && !busy && inHand(mouseX, mouseY, w, h)) {
            grab = true;
            lastX = mouseX;
            lastY = mouseY;
        }
        if (grab && down) {
            c.vmX = (int) Math.max(-150, Math.min(150, c.vmX + (mouseX - lastX) * 0.8));
            c.vmY = (int) Math.max(-150, Math.min(150, c.vmY - (mouseY - lastY) * 0.8));
            lastX = mouseX;
            lastY = mouseY;
        }
        if (!down && grab) {
            grab = false;
            DragonConfig.save();
        }
    }

    /** Вызывается из миксина перед рисованием руки или предмета. */
    public static void apply(MatrixStack matrices) {
        DragonConfig c = DragonConfig.get();
        if (!c.viewModel) return;
        float s = c.vmScale / 100f;
        matrices.translate(c.vmX / 100f, c.vmY / 100f, 0f);
        // увеличиваем вокруг того места, где обычно лежит рука
        matrices.translate(0.4f, -0.35f, -0.7f);
        matrices.scale(s, s, s);
        matrices.translate(-0.4f, 0.35f, 0.7f);
    }
}
