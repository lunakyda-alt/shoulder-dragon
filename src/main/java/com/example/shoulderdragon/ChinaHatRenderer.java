package com.example.shoulderdragon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;

/** Конусная шляпа над головой своего персонажа. */
public class ChinaHatRenderer extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {

    public ChinaHatRenderer(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
        super(context);
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                       PlayerEntityRenderState state, float limbAngle, float limbDistance) {
        DragonConfig config = DragonConfig.get();
        MinecraftClient client = MinecraftClient.getInstance();
        if (!config.chinaHat || client.player == null || state.id != client.player.getId() || state.invisible) return;

        matrices.push();
        getContextModel().head.applyTransform(matrices);
        float lift = state.equippedHeadStack.isEmpty() ? 0f : 1f;
        float apex = -(12.5f + lift) / 16f;
        float rim = -(7.6f + lift) / 16f;
        float radius = 8.5f / 16f;
        int color = config.accentColor();
        queue.submitCustom(matrices, Shapes.layer(), (entry, buffer) -> {
            int parts = 40;
            for (int i = 0; i < parts; i++) {
                float a = (float) (Math.PI * 2 * i / parts);
                float b = (float) (Math.PI * 2 * (i + 1) / parts);
                int shade = Shapes.alpha(color, i % 2 == 0 ? 0.62f : 0.5f);
                Shapes.vertex(buffer, entry, 0, apex, 0, Shapes.alpha(color, 0.9f));
                Shapes.vertex(buffer, entry, 0, apex, 0, Shapes.alpha(color, 0.9f));
                Shapes.vertex(buffer, entry, (float) Math.cos(a) * radius, rim, (float) Math.sin(a) * radius, shade);
                Shapes.vertex(buffer, entry, (float) Math.cos(b) * radius, rim, (float) Math.sin(b) * radius, shade);
            }
        });
        matrices.pop();
    }
}
