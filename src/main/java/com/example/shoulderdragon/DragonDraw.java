package com.example.shoulderdragon;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/** Общая отрисовка одного дракончика со всеми слоями. */
public final class DragonDraw {
    private static final int FULL_BRIGHT = 0xF000F0;

    @FunctionalInterface
    public interface Sink {
        void draw(DragonModel model, DragonModel.Pose pose, MatrixStack matrices, int light, int color);
    }

    public static void draw(MatrixStack matrices, Sink sink, int index, DragonModel.Pose pose, int light) {
        DragonConfig config = DragonConfig.get();
        matrices.push();
        matrices.scale(config.size, config.size, config.size);
        if (pose.happy()) {
            // радуется: подпрыгивает и крутится
            float t = DragonState.happyProgress(pose.time());
            matrices.translate(0f, -MathHelper.sin(t * MathHelper.PI) * 4f / 16f, 0f);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(t * 720f));
        }
        if (pose.sleeping()) matrices.translate(0f, 2f / 16f, 0f);

        DragonConfig.BodyColor body = index == 0 ? config.color : config.secondColor;
        int color = body == DragonConfig.BodyColor.RAINBOW
                ? 0xFF000000 | MathHelper.hsvToRgb((pose.time() * 0.01f + index * 0.5f) % 1f, 0.65f, 1f)
                : body.argb;
        layer(sink, DragonModel.Kind.BODY, pose, matrices, light, color);
        if (!pose.sleeping()) {
            layer(sink, DragonModel.Kind.EYES, pose, matrices, FULL_BRIGHT, config.eyes.argb);
        }
        switch (config.hat) {
            case CAP -> layer(sink, DragonModel.Kind.CAP, pose, matrices, light, -1);
            case CROWN -> layer(sink, DragonModel.Kind.CROWN, pose, matrices, light, -1);
            case SANTA -> layer(sink, DragonModel.Kind.SANTA, pose, matrices, light, -1);
            case NONE -> { }
        }
        switch (config.neck) {
            case COLLAR -> layer(sink, DragonModel.Kind.COLLAR, pose, matrices, light, -1);
            case SCARF -> layer(sink, DragonModel.Kind.SCARF, pose, matrices, light, -1);
            case NONE -> { }
        }
        if (config.glasses) layer(sink, DragonModel.Kind.GLASSES, pose, matrices, light, -1);
        matrices.pop();
    }

    private static void layer(Sink sink, DragonModel.Kind kind, DragonModel.Pose pose,
                              MatrixStack matrices, int light, int color) {
        sink.draw(DragonModel.get(kind), pose, matrices, light, color);
    }
}
