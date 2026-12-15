package com.example.shoulderdragon.mixin;

import com.example.shoulderdragon.DragonConfig;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleType;
import net.minecraft.particle.ParticleTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** NoRender: не создаёт частицы взрывов и дыма. */
@Mixin(ParticleManager.class)
public class ParticleMixin {
    @Inject(method = "addParticle(Lnet/minecraft/particle/ParticleEffect;DDDDDD)Lnet/minecraft/client/particle/Particle;",
            at = @At("HEAD"), cancellable = true)
    private void shoulderdragon$particle(ParticleEffect effect, double x, double y, double z, double vx, double vy,
                                         double vz, CallbackInfoReturnable<Particle> info) {
        DragonConfig c = DragonConfig.get();
        if (!c.noRender) return;
        ParticleType<?> type = effect.getType();
        boolean explosion = type == ParticleTypes.EXPLOSION || type == ParticleTypes.EXPLOSION_EMITTER;
        boolean smoke = type == ParticleTypes.SMOKE || type == ParticleTypes.LARGE_SMOKE
                || type == ParticleTypes.CAMPFIRE_COSY_SMOKE || type == ParticleTypes.CAMPFIRE_SIGNAL_SMOKE;
        if ((explosion && c.nrExplosion) || (smoke && c.nrSmoke)) info.setReturnValue(null);
    }
}
