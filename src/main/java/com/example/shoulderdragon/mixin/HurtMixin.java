package com.example.shoulderdragon.mixin;

import com.example.shoulderdragon.DragonConfig;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** NoRender: убирает тряску камеры при ударе. */
@Mixin(GameRenderer.class)
public class HurtMixin {
    @Inject(method = "tiltViewWhenHurt(Lnet/minecraft/client/util/math/MatrixStack;F)V", at = @At("HEAD"),
            cancellable = true)
    private void shoulderdragon$hurt(MatrixStack matrices, float tickProgress, CallbackInfo info) {
        DragonConfig c = DragonConfig.get();
        if (c.noRender && c.nrHurt) info.cancel();
    }
}
