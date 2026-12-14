package com.example.shoulderdragon;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;

import java.util.UUID;

/** Тестовый игрок только у тебя на экране. Сервер о нём не знает. */
public final class TestDummy {
    private static final int ID = -77421;

    private static boolean enabled;
    private static OtherClientPlayerEntity dummy;
    private static int respawn;

    public static boolean enabled() {
        return enabled;
    }

    public static void toggle() {
        enabled = !enabled;
        if (!enabled) remove(MinecraftClient.getInstance());
        respawn = 0;
    }

    public static OtherClientPlayerEntity get() {
        return dummy != null && dummy.isAlive() ? dummy : null;
    }

    public static boolean is(Entity entity) {
        return dummy != null && entity == dummy;
    }

    public static void tick(MinecraftClient client) {
        if (client.world == null || client.player == null) {
            enabled = false;
            dummy = null;
            return;
        }
        if (dummy != null && dummy.getEntityWorld() != client.world) dummy = null;
        if (!enabled) return;
        if (dummy != null && !dummy.isAlive()) {
            remove(client);
            respawn = 100;
        }
        if (dummy != null && dummy.hurtTime > 0) dummy.hurtTime--;
        if (dummy == null && --respawn <= 0) spawn(client);
    }

    private static void spawn(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        float yaw = player.getYaw() * MathHelper.RADIANS_PER_DEGREE;
        double x = player.getX() - MathHelper.sin(yaw) * 2.5;
        double z = player.getZ() + MathHelper.cos(yaw) * 2.5;

        dummy = new OtherClientPlayerEntity(client.world,
                new GameProfile(UUID.nameUUIDFromBytes("shoulderdragon-dummy".getBytes()), "TestPlayer"));
        dummy.setId(ID);
        dummy.refreshPositionAndAngles(x, player.getY(), z, player.getYaw() + 180f, 0f);
        dummy.setHeadYaw(player.getYaw() + 180f);
        dummy.setBodyYaw(player.getYaw() + 180f);
        dummy.setHealth(20f);
        dummy.equipStack(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
        dummy.equipStack(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        dummy.equipStack(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
        dummy.equipStack(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
        dummy.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
        dummy.equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        client.world.addEntity(dummy);
    }

    /** Удар по тестовому игроку: считается здесь же, на сервер ничего не уходит. */
    public static void hit() {
        if (dummy == null || !dummy.isAlive()) return;
        dummy.hurtTime = dummy.maxHurtTime = 10;
        dummy.setHealth(Math.max(0f, dummy.getHealth() - 4f));
        MinecraftClient.getInstance().getSoundManager()
                .play(PositionedSoundInstance.ui(SoundEvents.ENTITY_PLAYER_HURT, 1f, 0.6f));
    }

    private static void remove(MinecraftClient client) {
        if (dummy != null && client.world != null) client.world.removeEntity(ID, Entity.RemovalReason.DISCARDED);
        dummy = null;
    }
}
