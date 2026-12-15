package com.example.shoulderdragon.mixin;

import com.example.shoulderdragon.DragonConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** NoRender: прячет наэкранные картинки (огонь, вода, «в стене»). Ничего не меняет в игре. */
@Mixin(InGameOverlayRenderer.class)
public class NoRenderMixin {
    @Inject(method = "renderFireOverlay(Lnet/minecraft/client/util/math/MatrixStack;"
            + "Lnet/minecraft/client/render/VertexConsumerProvider;Lnet/minecraft/client/texture/Sprite;)V",
            at = @At("HEAD"), cancellable = true)
    private static void shoulderdragon$fire(MatrixStack matrices, VertexConsumerProvider consumers, Sprite sprite,
                                            CallbackInfo info) {
        DragonConfig c = DragonConfig.get();
        if (c.noRender && c.nrFire) info.cancel();
    }

    @Inject(method = "renderUnderwaterOverlay(Lnet/minecraft/client/MinecraftClient;"
            + "Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;)V",
            at = @At("HEAD"), cancellable = true)
    private static void shoulderdragon$water(MinecraftClient client, MatrixStack matrices,
                                             VertexConsumerProvider consumers, CallbackInfo info) {
        DragonConfig c = DragonConfig.get();
        if (c.noRender && c.nrWater) info.cancel();
    }

    @Inject(method = "renderInWallOverlay(Lnet/minecraft/client/texture/Sprite;"
            + "Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;)V",
            at = @At("HEAD"), cancellable = true)
    private static void shoulderdragon$wall(Sprite sprite, MatrixStack matrices, VertexConsumerProvider consumers,
                                            CallbackInfo info) {
        DragonConfig c = DragonConfig.get();
        if (c.noRender && c.nrWall) info.cancel();
    }
}
