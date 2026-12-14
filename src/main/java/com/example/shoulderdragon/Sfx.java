package com.example.shoulderdragon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/** Свои звуки мода: слышишь только ты. */
public final class Sfx {
    public static void play(String name, float pitch) {
        DragonConfig config = DragonConfig.get();
        if (!config.modSounds) return;
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.ui(
                SoundEvent.of(Identifier.of(ShoulderDragonClient.MOD_ID, name)), pitch, config.volume / 100f));
    }
}
