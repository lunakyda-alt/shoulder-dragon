package com.example.shoulderdragon.mixin;

import com.example.shoulderdragon.Emotes;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Только меняет позу твоей модели, когда идёт танец. */
@Mixin(BipedEntityModel.class)
public class EmoteMixin {
    @Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/BipedEntityRenderState;)V",
            at = @At("TAIL"))
    private void shoulderdragon$dance(BipedEntityRenderState state, CallbackInfo info) {
        if (Emotes.playing() && state instanceof PlayerEntityRenderState player
                && MinecraftClient.getInstance().player != null
                && player.id == MinecraftClient.getInstance().player.getId()) {
            Emotes.pose((BipedEntityModel<?>) (Object) this);
        }
    }
}
