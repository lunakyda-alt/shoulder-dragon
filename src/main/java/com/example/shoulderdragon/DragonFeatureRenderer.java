package com.example.shoulderdragon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

public class DragonFeatureRenderer extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {

    public DragonFeatureRenderer(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
        super(context);
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                       PlayerEntityRenderState state, float limbAngle, float limbDistance) {
        DragonConfig config = DragonConfig.get();
        MinecraftClient client = MinecraftClient.getInstance();
        // только свой дракончик
        if (!config.enabled || client.player == null || state.id != client.player.getId() || state.invisible) return;

        // в мире полёт рисует FlyingDragonRenderer, здесь полёт нужен только для меню
        boolean flying = config.place == DragonConfig.Place.FLY;
        if (flying && !(client.currentScreen instanceof DragonScreen)) return;

        float time = state.age;
        matrices.push();
        // единицы ниже: пиксели модели игрока (1/16 блока)
        if (config.place == DragonConfig.Place.SHOULDER) {
            getContextModel().body.applyTransform(matrices);
            float x = config.leftShoulder ? 6f : -6f;
            boolean armor = !state.equippedChestStack.isEmpty();
            matrices.translate(x / 16f, (armor ? -1f : 0f) / 16f, 0f);
        } else if (config.place == DragonConfig.Place.HEAD) {
            getContextModel().head.applyTransform(matrices);
            boolean helmet = !state.equippedHeadStack.isEmpty();
            matrices.translate(0f, (helmet ? -9f : -8f) / 16f, 0f);
        } else {
            float angle = time * 0.08f;
            matrices.translate(MathHelper.cos(angle) * 14f / 16f,
                    (-4f + MathHelper.sin(time * 0.15f) * 1.5f) / 16f,
                    MathHelper.sin(angle) * 14f / 16f);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f - angle * MathHelper.DEGREES_PER_RADIAN));
        }
        matrices.scale(config.size, config.size, config.size);
        DragonModel model = DragonModel.get();
        queue.submitModel(model, new DragonModel.Pose(time, flying), matrices, model.layer(),
                light, OverlayTexture.DEFAULT_UV, state.outlineColor, null);
        matrices.pop();
    }
}
