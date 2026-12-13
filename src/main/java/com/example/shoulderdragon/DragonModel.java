package com.example.shoulderdragon;

import net.minecraft.client.model.Dilation;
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

import java.util.EnumMap;
import java.util.Map;

/**
 * Дракончик и его слои (тело, глаза, аксессуары). У всех слоёв один скелет, поэтому они двигаются вместе.
 * Ноги стоят на y=0, нос смотрит в сторону -z, ось y направлена вниз.
 */
public class DragonModel extends Model<DragonModel.Pose> {
    public record Pose(float time, boolean flying, boolean sleeping, boolean happy, float lookYaw, float lookPitch) {}

    public enum Kind {
        BODY("dragon"), EYES("eyes"), CAP("accessories"), CROWN("accessories"), SANTA("accessories"),
        COLLAR("accessories"), SCARF("accessories"), GLASSES("accessories");

        final Identifier texture;

        Kind(String file) {
            texture = Identifier.of(ShoulderDragonClient.MOD_ID, "textures/entity/" + file + ".png");
        }
    }

    private static final Map<Kind, DragonModel> CACHE = new EnumMap<>(Kind.class);

    private final Kind kind;
    private final ModelPart head;
    private final ModelPart leftWing;
    private final ModelPart rightWing;
    private final ModelPart tail;
    private final ModelPart tailTip;
    private final ModelPart legs;

    public static DragonModel get(Kind kind) {
        return CACHE.computeIfAbsent(kind, k -> new DragonModel(k, build(k)));
    }

    private DragonModel(Kind kind, ModelPart root) {
        super(root, RenderLayers::entityCutoutNoCull);
        this.kind = kind;
        head = root.getChild("head");
        tail = root.getChild("tail");
        tailTip = tail.getChild("tip");
        leftWing = root.getChild("left_wing");
        rightWing = root.getChild("right_wing");
        legs = root.getChild("legs");
    }

    private static ModelPartBuilder empty() {
        return ModelPartBuilder.create();
    }

    /** Кубик аксессуара. u, v: клетка нужного цвета в accessories.png. */
    private static void box(ModelPartBuilder b, int u, int v, float x, float y, float z, float w, float h, float d) {
        b.uv(u, v).cuboid(x, y, z, w, h, d);
    }

    private static ModelPart build(Kind kind) {
        ModelPartBuilder body = empty(), head = empty(), horns = empty(), tail = empty(), tip = empty(),
                left = empty(), right = empty(), legs = empty();

        switch (kind) {
            case BODY -> {
                body.uv(0, 0).cuboid(-2, -6, -3, 4, 4, 6);
                head.uv(0, 12).cuboid(-2, -3, -4, 4, 4, 4).uv(20, 12).cuboid(-1.5f, -1, -6, 3, 2, 2);
                horns.uv(32, 12).cuboid(-2, -5, -2, 1, 2, 1).uv(32, 12).cuboid(1, -5, -2, 1, 2, 1);
                tail.uv(40, 0).cuboid(-1, -1, 0, 2, 2, 4);
                tip.uv(40, 8).cuboid(-0.5f, -0.5f, 0, 1, 1, 4);
                left.uv(0, 24).cuboid(0, 0, -1, 9, 0, 6);
                right.uv(0, 32).cuboid(-9, 0, -1, 9, 0, 6);
                legs.uv(48, 14).cuboid(-2.5f, -2, -2.5f, 1, 2, 2).uv(48, 14).cuboid(1.5f, -2, -2.5f, 1, 2, 2)
                        .uv(48, 14).cuboid(-2.5f, -2, 1, 1, 2, 2).uv(48, 14).cuboid(1.5f, -2, 1, 1, 2, 2);
            }
            // та же голова, чуть раздутая: в текстуре закрашены только глаза
            case EYES -> head.uv(0, 12).cuboid(-2, -3, -4, 4, 4, 4, new Dilation(0.03f));
            case CAP -> {
                box(head, 48, 0, -2.25f, -4, -3.75f, 4.5f, 1, 3.75f);
                box(head, 48, 0, -1.5f, -3.5f, -5.75f, 3, 0.5f, 2);
                box(head, 16, 0, -0.5f, -4.5f, -2.25f, 1, 0.5f, 1);
            }
            case CROWN -> {
                box(head, 32, 0, -1.75f, -4, -3.75f, 3.5f, 1, 0.5f);
                box(head, 32, 0, -1.75f, -4, -0.75f, 3.5f, 1, 0.5f);
                box(head, 32, 0, -1.75f, -4, -3.25f, 0.5f, 1, 2.5f);
                box(head, 32, 0, 1.25f, -4, -3.25f, 0.5f, 1, 2.5f);
                for (float x : new float[] {-1.75f, -0.25f, 1.25f}) box(head, 32, 0, x, -5, -3.75f, 0.5f, 1, 0.5f);
                box(head, 0, 0, -0.25f, -3.75f, -4, 0.5f, 0.5f, 0.25f);
            }
            case SANTA -> {
                box(head, 16, 0, -2.25f, -4, -4, 4.5f, 1, 4);
                box(head, 0, 0, -1.5f, -5.5f, -3.25f, 3, 1.5f, 3);
                box(head, 0, 0, -1, -6.75f, -2, 2, 1.25f, 2.5f);
                box(head, 16, 0, -0.75f, -7, 0.25f, 1.5f, 1.5f, 1.5f);
            }
            case COLLAR -> {
                box(body, 0, 0, -2.25f, -6.25f, -2.75f, 4.5f, 4.5f, 1);
                box(body, 32, 0, -0.5f, -1.75f, -2.75f, 1, 1, 0.5f);
            }
            case SCARF -> {
                box(body, 32, 16, -2.5f, -6.5f, -3, 5, 5, 1.5f);
                box(body, 32, 16, 2.5f, -4, -2.75f, 0.5f, 3.5f, 1);
            }
            case GLASSES -> {
                for (float x : new float[] {-2.25f, 0.75f}) {
                    box(head, 0, 16, x, -2.5f, -4.4f, 1.5f, 0.25f, 0.25f);
                    box(head, 0, 16, x, -0.75f, -4.4f, 1.5f, 0.25f, 0.25f);
                    box(head, 0, 16, x, -2.25f, -4.4f, 0.25f, 1.5f, 0.25f);
                    box(head, 0, 16, x + 1.25f, -2.25f, -4.4f, 0.25f, 1.5f, 0.25f);
                }
                box(head, 0, 16, -0.75f, -1.75f, -4.4f, 1.5f, 0.25f, 0.25f);
            }
        }

        ModelData data = new ModelData();
        ModelPartData r = data.getRoot();
        r.addChild("body", body, ModelTransform.NONE);
        ModelPartData h = r.addChild("head", head, ModelTransform.origin(0, -6, -3));
        h.addChild("horns", horns, ModelTransform.NONE);
        ModelPartData t = r.addChild("tail", tail, ModelTransform.origin(0, -4, 3));
        t.addChild("tip", tip, ModelTransform.origin(0, 0, 4));
        r.addChild("left_wing", left, ModelTransform.origin(2, -6, -1));
        r.addChild("right_wing", right, ModelTransform.origin(-2, -6, -1));
        r.addChild("legs", legs, ModelTransform.NONE);
        return TexturedModelData.of(data, 64, 64).createModel();
    }

    @Override
    public void setAngles(Pose pose) {
        super.setAngles(pose);
        float time = pose.time();
        legs.visible = !pose.flying() && !pose.sleeping();

        if (pose.flying() || pose.happy()) {
            float flap = MathHelper.sin(time * (pose.happy() ? 1.4f : 0.7f)) * 0.7f;
            leftWing.roll = -flap;
            rightWing.roll = flap;
            leftWing.yaw = 0;
            rightWing.yaw = 0;
        } else if (pose.sleeping()) {
            float breathe = MathHelper.sin(time * 0.05f) * 0.05f;
            leftWing.roll = -0.15f - breathe;
            rightWing.roll = 0.15f + breathe;
            leftWing.yaw = -1.3f;
            rightWing.yaw = 1.3f;
        } else {
            float breathe = MathHelper.sin(time * 0.08f) * 0.08f;
            leftWing.roll = -0.9f - breathe;
            rightWing.roll = 0.9f + breathe;
            leftWing.yaw = -0.6f;
            rightWing.yaw = 0.6f;
        }

        if (pose.sleeping()) {
            // свернулся клубочком
            head.yaw = 0.7f;
            head.pitch = 0.45f;
            tail.pitch = 0.15f;
            tail.yaw = 1.2f;
            tailTip.yaw = 1.2f;
        } else {
            head.yaw = pose.lookYaw() + MathHelper.sin(time * 0.045f) * 0.08f;
            head.pitch = pose.lookPitch() + MathHelper.sin(time * 0.07f) * 0.05f;
            tail.pitch = pose.flying() ? 0 : -0.25f;
            tail.yaw = MathHelper.sin(time * 0.1f) * 0.3f;
            tailTip.yaw = MathHelper.sin(time * 0.1f - 1.0f) * 0.4f;
        }
    }

    public RenderLayer layer() {
        return getLayer(kind.texture);
    }
}
