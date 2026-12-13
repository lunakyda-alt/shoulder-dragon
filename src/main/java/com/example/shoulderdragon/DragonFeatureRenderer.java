package com.example.shoulderdragon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

public class DragonFeatureRenderer
        extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {

    public DragonFeatureRenderer(
            FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> context) {
        super(context);
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider consumers, int light,
                       AbstractClientPlayerEntity player, float limbAngle, float limbDistance,
                       float tickDelta, float animationProgress, float headYaw, float headPitch) {
        DragonConfig config = DragonConfig.get();
        MinecraftClient client = MinecraftClient.getInstance();
        // только свой дракончик
        if (!config.enabled || player != client.player || player.isInvisible()) return;

        // в мире полёт рисует FlyingDragonRenderer, здесь полёт нужен только для превью в меню
        boolean flying = config.place == DragonConfig.Place.FLY;
        if (flying && !(client.currentScreen instanceof DragonScreen)) return;

        float time = player.age + tickDelta;
        matrices.push();
        // единицы ниже: пиксели модели игрока (1/16 блока)
        if (config.place == DragonConfig.Place.SHOULDER) {
            getContextModel().body.rotate(matrices);
            float x = config.leftShoulder ? 6f : -6f;
            boolean armor = !player.getEquippedStack(EquipmentSlot.CHEST).isEmpty();
            matrices.translate(x / 16f, (armor ? -1f : 0f) / 16f, 0);
        } else if (config.place == DragonConfig.Place.HEAD) {
            getContextModel().head.rotate(matrices);
            boolean helmet = !player.getEquippedStack(EquipmentSlot.HEAD).isEmpty();
            matrices.translate(0, (helmet ? -9f : -8f) / 16f, 0);
        } else {
            float angle = time * 0.08f;
            matrices.translate(MathHelper.cos(angle) * 14f / 16f,
                    (-4f + MathHelper.sin(time * 0.15f) * 1.5f) / 16f,
                    MathHelper.sin(angle) * 14f / 16f);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f - angle * MathHelper.DEGREES_PER_RADIAN));
        }
        matrices.scale(config.size, config.size, config.size);
        DragonModel.get().render(matrices, consumers, light, time, flying);
        matrices.pop();
    }
}
