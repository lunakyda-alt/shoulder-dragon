package com.example.shoulderdragon;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Где дракончик находится: на игроке (пиксели модели) и в мире (блоки). */
public final class DragonPositions {
    /** Второй дракончик не помещается на голове и садится на плечо. */
    public static DragonConfig.Place perch(int index) {
        DragonConfig.Place place = DragonConfig.get().place;
        return index == 1 && place == DragonConfig.Place.HEAD ? DragonConfig.Place.SHOULDER : place;
    }

    /** +1: левое плечо, -1: правое. */
    public static int side(int index) {
        int first = DragonConfig.get().leftShoulder ? 1 : -1;
        // при дракончике на голове второй занимает выбранное плечо
        return index == 0 || DragonConfig.get().place == DragonConfig.Place.HEAD ? first : -first;
    }

    public static float orbitAngle(float time, int index) {
        return time * 0.06f + index * MathHelper.PI;
    }

    public static Vec3d orbit(ClientPlayerEntity player, int index, float tickDelta) {
        float time = player.age + tickDelta;
        float angle = orbitAngle(time, index);
        double radius = 1.1 + 0.3 * DragonConfig.get().size;
        return player.getLerpedPos(tickDelta).add(
                MathHelper.cos(angle) * radius,
                player.getHeight() + 0.1 + MathHelper.sin(time * 0.12f + index * 2f) * 0.2,
                MathHelper.sin(angle) * radius);
    }

    /** Примерное место на игроке в координатах мира: для имени, частиц и плавного взлёта. */
    public static Vec3d seat(ClientPlayerEntity player, int index, float tickDelta) {
        DragonConfig config = DragonConfig.get();
        float yaw = MathHelper.lerpAngleDegrees(tickDelta, player.lastBodyYaw, player.bodyYaw)
                * MathHelper.RADIANS_PER_DEGREE;
        double pixel = 0.9375 / 16.0;
        boolean onHead = perch(index) == DragonConfig.Place.HEAD;
        double left = ((onHead ? 0 : side(index) * 6) + side(index) * config.offsetOut) * pixel;
        double forward = config.offsetForward * pixel;
        double up = ((onHead ? 32 : 24) + config.offsetUp) * pixel - (player.isSneaking() ? 0.25 : 0);
        double sin = MathHelper.sin(yaw);
        double cos = MathHelper.cos(yaw);
        return player.getLerpedPos(tickDelta).add(cos * left - sin * forward, up, sin * left + cos * forward);
    }

    public static Vec3d current(ClientPlayerEntity player, int index, float tickDelta) {
        float flight = DragonState.flight(tickDelta);
        if (flight >= 1f) return orbit(player, index, tickDelta);
        Vec3d seat = seat(player, index, tickDelta);
        if (flight <= 0f) return seat;
        float smooth = flight * flight * (3 - 2 * flight);
        return seat.lerp(orbit(player, index, tickDelta), smooth);
    }

    public static Vec3d mouth(ClientPlayerEntity player, int index, float tickDelta) {
        float size = DragonConfig.get().size;
        float heading = DragonState.flight(tickDelta) > 0.5f
                ? orbitAngle(player.age + tickDelta, index)
                : player.bodyYaw * MathHelper.RADIANS_PER_DEGREE;
        double reach = 0.55 * size;
        return current(player, index, tickDelta).add(
                -MathHelper.sin(heading) * reach, 0.4 * size, MathHelper.cos(heading) * reach);
    }
}
