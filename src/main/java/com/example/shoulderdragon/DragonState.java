package com.example.shoulderdragon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.Random;

/** Что дракончик делает прямо сейчас: спит, летит, радуется. Обновляется каждый тик. */
public final class DragonState {
    private static final int SLEEP_AFTER = 20 * 20; // 20 секунд без движения
    private static final int HAPPY_TICKS = 40;
    private static final Random RANDOM = new Random();

    private static Vec3d lastPos = Vec3d.ZERO;
    private static int stillTicks;
    private static int airTicks;
    private static int flyHold;
    private static float flight;
    private static float lastFlight;
    private static int happy;
    private static float happyStart;
    private static int mood;
    private static int phraseTimer = 400;
    private static String phrase;
    private static int phraseTicks;
    private static int breathTimer = 200;
    private static int soundTimer = 500;

    /** Эмоция по клавише: та, что выбрана в меню. */
    public static void emote(ClientPlayerEntity player) {
        DragonConfig.Emote choice = DragonConfig.get().emote;
        express(player, choice == DragonConfig.Emote.RANDOM ? 1 + RANDOM.nextInt(5) : choice.ordinal());
    }

    /** 1 радуется, 2 злится, 3 влюблён, 4 грустит, 5 смеётся. */
    public static void express(ClientPlayerEntity player, int newMood) {
        mood = newMood;
        happy = HAPPY_TICKS * (newMood == 1 ? 1 : 2);
        happyStart = player.age;
        stillTicks = 0;
        say(newMood);
        if (DragonConfig.get().sounds) chirp(newMood == 2 ? 1.2f : 2.0f, 0.15f);
    }

    public static int mood() {
        return happy > 0 ? mood : 0;
    }

    public static String phrase() {
        return phraseTicks > 0 && DragonConfig.get().phrases ? phrase : null;
    }

    private static void say(int about) {
        DragonConfig config = DragonConfig.get();
        if (!config.phrases) return;
        if (!config.customPhrase.isBlank() && RANDOM.nextInt(3) == 0) {
            phrase = config.customPhrase;
        } else {
            String[] groups = {"idle", "happy", "angry", "love", "sad", "laugh"};
            phrase = Fonts.tr("phrase." + groups[about] + "." + RANDOM.nextInt(3));
        }
        phraseTicks = 70;
    }

    public static float happyProgress(float time) {
        return MathHelper.clamp((time - happyStart) / HAPPY_TICKS, 0f, 1f);
    }

    /** 0: сидит на игроке, 1: летает. */
    public static float flight(float tickDelta) {
        if (DragonConfig.get().place == DragonConfig.Place.FLY) return 1f;
        return MathHelper.lerp(tickDelta, lastFlight, flight);
    }

    public static boolean isSleeping() {
        return DragonConfig.get().sleep && stillTicks > SLEEP_AFTER && flight <= 0f
                && DragonConfig.get().place != DragonConfig.Place.FLY;
    }

    public static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.isPaused()) return;
        DragonConfig config = DragonConfig.get();
        boolean inMenu = client.currentScreen instanceof DragonScreen;

        Vec3d pos = new Vec3d(player.getX(), player.getY(), player.getZ());
        boolean moved = pos.squaredDistanceTo(lastPos) > 0.0004;
        lastPos = pos;
        stillTicks = moved || inMenu ? 0 : stillTicks + 1;
        if (happy > 0) happy--;
        if (phraseTicks > 0) phraseTicks--;
        if (--phraseTimer <= 0) {
            phraseTimer = 700 + RANDOM.nextInt(600);
            if (config.enabled && !inMenu) say(0);
        }
        // тебя ударили: дракончик злится
        if (player.hurtTime == 9 && happy == 0 && config.enabled) express(player, 2);

        airTicks = player.isOnGround() || player.hasVehicle() ? 0 : airTicks + 1;
        if (config.autoFly && (player.isSprinting() || airTicks > 3)) flyHold = 25;
        else if (flyHold > 0) flyHold--;

        lastFlight = flight;
        if (inMenu || !config.autoFly) {
            flight = lastFlight = 0f;
        } else {
            flight = MathHelper.clamp(flight + (flyHold > 0 ? 0.1f : -0.07f), 0f, 1f);
        }

        if (!config.enabled || player.isInvisible()) return;
        effects(client, player, config);
    }

    private static void effects(MinecraftClient client, ClientPlayerEntity player, DragonConfig config) {
        boolean flying = flight(1f) > 0.5f;
        boolean sleeping = isSleeping();
        boolean firstPerson = client.options.getPerspective().isFirstPerson();
        int count = config.twoDragons ? 2 : 1;

        if (--breathTimer <= 0) {
            breathTimer = 160 + RANDOM.nextInt(160);
            // вблизи камеры дымок мешал бы, поэтому от первого лица только в полёте
            if (config.breath && !sleeping && (flying || !firstPerson)) {
                Vec3d mouth = DragonPositions.mouth(player, 0, 1f);
                for (int i = 0; i < 6; i++) {
                    client.world.addParticleClient(ParticleTypes.WITCH,
                            mouth.x + jitter(), mouth.y + jitter(), mouth.z + jitter(), 0, 0, 0);
                }
            }
        }

        for (int index = 0; index < count; index++) {
            if (flying && config.particles && player.age % 3 == 0) {
                Vec3d at = DragonPositions.current(player, index, 1f);
                client.world.addParticleClient(ParticleTypes.PORTAL,
                        at.x + jitter(), at.y + jitter(), at.z + jitter(), jitter(), -0.3, jitter());
            }
            if (happy > 0 && happy % 8 == 0 && (flying || !firstPerson)) {
                var particle = mood == 2 ? ParticleTypes.SMOKE : mood == 4 ? ParticleTypes.FALLING_WATER
                        : mood == 5 ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.HEART;
                Vec3d at = DragonPositions.current(player, index, 1f);
                client.world.addParticleClient(particle,
                        at.x, at.y + 0.6 * config.size, at.z, 0, 0, 0);
            }
        }

        if (--soundTimer <= 0) {
            soundTimer = 500 + RANDOM.nextInt(500);
            if (config.sounds && !sleeping) chirp(1.9f, 0.08f);
        }
    }

    private static double jitter() {
        return (RANDOM.nextDouble() - 0.5) * 0.2;
    }

    private static void chirp(float pitch, float volume) {
        MinecraftClient.getInstance().getSoundManager()
                .play(PositionedSoundInstance.ui(SoundEvents.ENTITY_ENDER_DRAGON_AMBIENT, pitch, volume));
    }
}
