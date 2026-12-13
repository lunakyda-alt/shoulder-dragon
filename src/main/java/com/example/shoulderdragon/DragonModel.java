package com.example.shoulderdragon;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/** Модель дракончика. Ноги стоят на y=0, нос смотрит в сторону -z, ось y направлена вниз. */
public class DragonModel extends Model<DragonModel.Pose> {
    /** Поза: время для анимации и летит ли дракончик. */
    public record Pose(float time, boolean flying) {}

    private static final Identifier TEXTURE =
            Identifier.of(ShoulderDragonClient.MOD_ID, "textures/entity/dragon.png");
    private static DragonModel instance;

    private final ModelPart head;
    private final ModelPart leftWing;
    private final ModelPart rightWing;
    private final ModelPart tail;
    private final ModelPart tailTip;
    private final ModelPart legs;

    public static DragonModel get() {
        if (instance == null) instance = new DragonModel(build());
        return instance;
    }

    private DragonModel(ModelPart root) {
        super(root, RenderLayers::entityCutoutNoCull);
        head = root.getChild("head");
        tail = root.getChild("tail");
        tailTip = tail.getChild("tip");
        leftWing = root.getChild("left_wing");
        rightWing = root.getChild("right_wing");
        legs = root.getChild("legs");
    }

    private static ModelPart build() {
        ModelData data = new ModelData();
        ModelPartData r = data.getRoot();

        r.addChild("body", ModelPartBuilder.create().uv(0, 0).cuboid(-2, -6, -3, 4, 4, 6), ModelTransform.NONE);

        ModelPartData h = r.addChild("head", ModelPartBuilder.create()
                .uv(0, 12).cuboid(-2, -3, -4, 4, 4, 4)        // голова
                .uv(20, 12).cuboid(-1.5f, -1, -6, 3, 2, 2),   // морда
                ModelTransform.origin(0, -6, -3));
        h.addChild("horns", ModelPartBuilder.create()
                .uv(32, 12).cuboid(-2, -5, -2, 1, 2, 1)
                .uv(32, 12).cuboid(1, -5, -2, 1, 2, 1), ModelTransform.NONE);

        ModelPartData t = r.addChild("tail", ModelPartBuilder.create()
                .uv(40, 0).cuboid(-1, -1, 0, 2, 2, 4), ModelTransform.origin(0, -4, 3));
        t.addChild("tip", ModelPartBuilder.create()
                .uv(40, 8).cuboid(-0.5f, -0.5f, 0, 1, 1, 4), ModelTransform.origin(0, 0, 4));

        r.addChild("left_wing", ModelPartBuilder.create()
                .uv(0, 24).cuboid(0, 0, -1, 9, 0, 6), ModelTransform.origin(2, -6, -1));
        r.addChild("right_wing", ModelPartBuilder.create()
                .uv(0, 32).cuboid(-9, 0, -1, 9, 0, 6), ModelTransform.origin(-2, -6, -1));

        r.addChild("legs", ModelPartBuilder.create()
                .uv(48, 14).cuboid(-2.5f, -2, -2.5f, 1, 2, 2)
                .uv(48, 14).cuboid(1.5f, -2, -2.5f, 1, 2, 2)
                .uv(48, 14).cuboid(-2.5f, -2, 1, 1, 2, 2)
                .uv(48, 14).cuboid(1.5f, -2, 1, 1, 2, 2), ModelTransform.NONE);

        return TexturedModelData.of(data, 64, 64).createModel();
    }

    @Override
    public void setAngles(Pose pose) {
        super.setAngles(pose);
        float time = pose.time();
        boolean flying = pose.flying();
        if (flying) {
            float flap = MathHelper.sin(time * 0.7f) * 0.7f;
            leftWing.roll = -flap;
            rightWing.roll = flap;
            leftWing.yaw = 0;
            rightWing.yaw = 0;
            legs.visible = false;
        } else {
            // сидит: крылья сложены вдоль спины и иногда чуть шевелятся
            float breathe = MathHelper.sin(time * 0.08f) * 0.08f;
            leftWing.roll = -0.9f - breathe;
            rightWing.roll = 0.9f + breathe;
            leftWing.yaw = -0.6f;
            rightWing.yaw = 0.6f;
            legs.visible = true;
        }
        head.yaw = MathHelper.sin(time * 0.045f) * 0.35f;
        head.pitch = MathHelper.sin(time * 0.07f) * 0.12f;
        tail.pitch = flying ? 0 : -0.25f;
        tail.yaw = MathHelper.sin(time * 0.1f) * 0.3f;
        tailTip.yaw = MathHelper.sin(time * 0.1f - 1.0f) * 0.4f;
    }

    public RenderLayer layer() {
        return getLayer(TEXTURE);
    }
}
