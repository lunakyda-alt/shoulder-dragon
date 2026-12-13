package com.example.shoulderdragon.mixin;

import com.example.shoulderdragon.DragonConfig;
import com.example.shoulderdragon.Nametags;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Заменяет обычный ник над игроком своей табличкой. */
@Mixin(PlayerEntityRenderer.class)
public class PlayerLabelMixin {
    @Inject(method = "renderLabelIfPresent(Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;"
            + "Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;"
            + "Lnet/minecraft/client/render/state/CameraRenderState;)V", at = @At("HEAD"), cancellable = true)
    private void shoulderdragon$label(PlayerEntityRenderState state, MatrixStack matrices,
                                      OrderedRenderCommandQueue queue, CameraRenderState camera, CallbackInfo info) {
        if (DragonConfig.get().nametags && state.displayName != null) {
            Nametags.add(state.id, state.displayName);
            info.cancel();
        }
    }
}
