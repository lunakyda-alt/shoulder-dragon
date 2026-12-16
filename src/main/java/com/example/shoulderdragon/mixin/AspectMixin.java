package com.example.shoulderdragon.mixin;

import com.example.shoulderdragon.DragonConfig;
import net.minecraft.client.render.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Аспект ратио: меняет только ширину картинки мира, интерфейс остаётся как был. */
@Mixin(GameRenderer.class)
public class AspectMixin {
    @Inject(method = "getBasicProjectionMatrix(F)Lorg/joml/Matrix4f;", at = @At("RETURN"))
    private void shoulderdragon$basic(float fov, CallbackInfoReturnable<Matrix4f> info) {
        stretch(info.getReturnValue());
    }

    @Inject(method = "getProjectionMatrix(F)Lorg/joml/Matrix4f;", at = @At("RETURN"))
    private void shoulderdragon$projection(float fov, CallbackInfoReturnable<Matrix4f> info) {
        stretch(info.getReturnValue());
    }

    /** m00 = m11 / соотношение. Считается заново от m11, поэтому повторный вызов ничего не портит. */
    private static void stretch(Matrix4f matrix) {
        DragonConfig c = DragonConfig.get();
        if (!c.aspectRatio || matrix == null || matrix.m11() == 0f) return;
        matrix.m00(matrix.m11() / (Math.max(30, c.aspectValue) / 100f));
    }
}
