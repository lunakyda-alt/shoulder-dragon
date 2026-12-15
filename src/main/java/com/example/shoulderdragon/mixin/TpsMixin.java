package com.example.shoulderdragon.mixin;

import com.example.shoulderdragon.Tps;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.WorldTimeUpdateS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Только читает время из пакета сервера, ничего не меняет и не отправляет. */
@Mixin(ClientPlayNetworkHandler.class)
public class TpsMixin {
    @Inject(method = "onWorldTimeUpdate(Lnet/minecraft/network/packet/s2c/play/WorldTimeUpdateS2CPacket;)V",
            at = @At("TAIL"))
    private void shoulderdragon$tps(WorldTimeUpdateS2CPacket packet, CallbackInfo info) {
        Tps.onTime(packet.time());
    }
}
