package com.example.shoulderdragon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.NarratorMode;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

import java.util.Random;

/** Танцы для твоего персонажа. Видны только тебе, на сервер ничего не отправляется. */
public final class Emotes {
    /** Восемь мест в колесе. Пустые будут заполнены позже. */
    public static final String[] SLOTS = {"switchway", null, null, null, null, null, null, null};

    private static final Random RANDOM = new Random();
    private static int active = -1;
    private static long started;
    private static int ticks;
    private static Perspective before;
    private static String pending;
    private static int pendingDelay;

    public static boolean playing() {
        return active >= 0;
    }

    public static void play(int slot) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || slot < 0 || slot >= SLOTS.length || SLOTS[slot] == null) return;
        active = slot;
        started = System.currentTimeMillis();
        ticks = 0;
        // танец видно только со стороны, поэтому камера отходит назад
        if (client.options.getPerspective().isFirstPerson()) {
            before = client.options.getPerspective();
            client.options.setPerspective(Perspective.values()[1]);
        }
        DragonState.speak(Fonts.tr("phrase." + SLOTS[slot] + "." + RANDOM.nextInt(3)), true);
    }

    public static void stop() {
        if (active < 0) return;
        active = -1;
        MinecraftClient client = MinecraftClient.getInstance();
        if (before != null) client.options.setPerspective(before);
        before = null;
    }

    public static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            active = -1;
            before = null;
            return;
        }
        if (pending != null && --pendingDelay <= 0) {
            client.getNarratorManager().narrateSystemImmediately(Text.literal(pending));
            pending = null;
        }
        if (active < 0) return;
        ticks++;
        boolean moving = player.getVelocity().horizontalLengthSquared() > 0.004 || !player.isOnGround()
                || player.isSneaking() || player.handSwinging || player.hurtTime > 0;
        // первые тики не считаем: в них ещё догоняет скорость
        if (ticks > 4 && (moving || client.currentScreen instanceof DragonScreen)) stop();
    }

    /** Озвучка встроенным диктором игры (голос берётся из системы). */
    public static void voice(String text) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!client.getNarratorManager().isActive()) {
            // диктор выключен: включаем режим «всё», один раз, и ждём, пока он запустится
            for (NarratorMode mode : NarratorMode.values()) {
                if (mode.getId() == 1) client.options.getNarrator().setValue(mode);
            }
            pendingDelay = 12;
        } else {
            pendingDelay = 1;
        }
        pending = text;
    }

    /** Меняет позу модели игрока. Вызывается из миксина после обычной анимации. */
    public static void pose(BipedEntityModel<?> model) {
        if (active < 0) return;
        long elapsed = System.currentTimeMillis() - started;
        float blend = MathHelper.clamp(elapsed / 280f, 0f, 1f);
        float beat = elapsed / 1000f * 7.4f;
        float s = MathHelper.sin(beat), c = MathHelper.cos(beat);
        float hop = Math.abs(MathHelper.sin(beat));

        set(model.body, blend, 0.08f * hop, s * 0.5f, s * 0.12f);
        set(model.head, blend, 0.12f + 0.1f * hop, -s * 0.45f, -s * 0.14f);
        set(model.rightArm, blend, -1.05f + s * 0.85f, -0.55f + c * 0.45f, 0.3f);
        set(model.leftArm, blend, -1.05f - s * 0.85f, 0.55f - c * 0.45f, -0.3f);
        set(model.rightLeg, blend, -0.3f + s * 0.5f, s * 0.2f, 0.09f);
        set(model.leftLeg, blend, -0.3f - s * 0.5f, s * 0.2f, -0.09f);
        // пританцовывает на носочках: тело чуть подпрыгивает
        model.body.originY += -hop * 0.6f * blend;
        model.head.originY += -hop * 0.6f * blend;
        model.rightArm.originY += -hop * 0.6f * blend;
        model.leftArm.originY += -hop * 0.6f * blend;
    }

    private static void set(ModelPart part, float blend, float pitch, float yaw, float roll) {
        part.pitch = MathHelper.lerp(blend, part.pitch, pitch);
        part.yaw = MathHelper.lerp(blend, part.yaw, yaw);
        part.roll = MathHelper.lerp(blend, part.roll, roll);
    }
}
