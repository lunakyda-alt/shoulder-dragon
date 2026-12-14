package com.example.shoulderdragon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;

/** Кого сейчас подсвечивать: того, кого ударил или на кого смотришь в упор. */
public final class Targets {
    private static LivingEntity target;
    private static int ticks;

    /** hit: ты ударил цель. Невидимых по одному взгляду не отмечаем, только после удара. */
    public static void set(Entity entity, int duration, boolean hit) {
        if (entity instanceof LivingEntity living && (hit || !living.isInvisible())) {
            if (living != target || duration > ticks) ticks = duration;
            target = living;
        }
    }

    public static LivingEntity get() {
        // пока включён тестовый игрок, панель и метка показывают его
        if (target == null) return TestDummy.get();
        return target;
    }

    public static void tick(MinecraftClient client) {
        if (client.player == null || client.world == null) {
            target = null;
            return;
        }
        if (client.targetedEntity != null) set(client.targetedEntity, 20, false);
        if (target == null) return;
        if (--ticks <= 0 || !target.isAlive() || target.distanceTo(client.player) > 16) {
            target = null;
        }
    }
}
