package com.example.shoulderdragon;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DragonConfig {
    public enum Place { SHOULDER, HEAD, FLY }
    public enum BodyColor {
        BLACK(0xFF35303F), PURPLE(0xFF9A55DD), RED(0xFFD23A42), ICE(0xFFB5E8FF), GOLD(0xFFFFCC3D), RAINBOW(0);
        public final int argb;
        BodyColor(int argb) { this.argb = argb; }
    }
    public enum EyeColor {
        PURPLE(0xFFE860FF), RED(0xFFFF3838), GREEN(0xFF45FF75), BLUE(0xFF45C4FF), YELLOW(0xFFFFE245), WHITE(0xFFFFFFFF);
        public final int argb;
        EyeColor(int argb) { this.argb = argb; }
    }
    public enum Hat { NONE, CAP, CROWN, SANTA }
    public enum Neck { NONE, COLLAR, SCARF }

    public static final float MIN_SIZE = 0.5f;
    public static final float MAX_SIZE = 2.0f;

    public boolean enabled = true;
    public Place place = Place.SHOULDER;
    public boolean leftShoulder = false;
    public float size = 1.0f;
    public int offsetUp = 0;       // -4..8 пикселей
    public int offsetOut = 0;      // -4..4
    public int offsetForward = 0;  // -4..4

    public BodyColor color = BodyColor.BLACK;
    public EyeColor eyes = EyeColor.PURPLE;
    public Hat hat = Hat.NONE;
    public Neck neck = Neck.NONE;
    public boolean glasses = false;
    public boolean twoDragons = false;
    public BodyColor secondColor = BodyColor.ICE;
    public String name = "";

    public boolean autoFly = true;
    public boolean sleep = true;
    public boolean particles = true;
    public boolean breath = true;

    // остальные визуальные функции
    public boolean chinaHat = false;
    public boolean crosshair = false;
    public CrosshairStyle crosshairStyle = CrosshairStyle.CROSS;
    public int crosshairSize = 5;
    public boolean blockOverlay = false;
    public boolean blockFill = true;
    public boolean hitBubble = false;
    public boolean jumpCircles = false;
    public boolean fullBright = false;
    public boolean infoHud = false;
    public boolean targetEsp = true;
    public EspMode marker = EspMode.MARKER;
    public MarkerStyle markerStyle = MarkerStyle.CORNERS;
    public EspShape espShape = EspShape.STAR;
    public int espSize = 100;
    public int espSpeed = 100;
    public boolean watermark = true;
    public boolean arrayList = true;
    public boolean keystrokes = false;
    public boolean armorHud = false;
    public boolean potionHud = false;
    public boolean targetHud = true;
    public Map<String, float[]> hudPos = new HashMap<>();

    public enum EspMode { MARKER, RING, GHOSTS, STARS, BLOOM }
    public enum MarkerStyle { CORNERS, ARCS, ARROWS, SQUARES }
    public enum EspShape { STAR, HEART, SNOWFLAKE, CROSS, BOLT }
    public enum Emote { RANDOM, HAPPY, ANGRY, LOVE, SAD, LAUGH }
    public enum KillEffect { OFF, DRAGON, PARTICLES, DRONE, BLACKHOLE }
    public enum TimeMode { OFF, DAY, SUNSET, NIGHT }

    public Emote emote = Emote.RANDOM;
    public boolean phrases = true;
    public boolean voice = true;
    public boolean autoSprint = false;
    public boolean aspectRatio = false;
    public boolean viewModel = false;
    public int vmX = 0, vmY = 0, vmScale = 100;
    public int aspectValue = 133;
    public boolean noRender = false;
    public boolean nrFire = true, nrWater = true, nrWall = true, nrHurt = true, nrExplosion = true, nrSmoke = true;
    public String customPhrase = "";
    public KillEffect killEffect = KillEffect.DRAGON;
    public boolean cooldowns = true;
    public boolean nametags = false;

    public boolean noFriendDamage = false;
    public boolean protectTeam = true;
    public String clanTag = "";
    public List<String> friends = new ArrayList<>();

    public boolean ambience = false;
    public boolean snow = true;
    public boolean snowCover = true;
    public boolean footprints = true;
    public boolean sparkles = true;
    public boolean ribbon = true;
    public boolean aurora = true;
    public boolean lights = true;
    public boolean icicles = true;
    public boolean blizzard = false;
    public boolean breathSteam = true;
    public boolean coldAir = true;
    public boolean snowmen = true;
    public boolean targetHead = true;
    public boolean targetArmor = true;
    public boolean targetHands = true;
    /** Размер и непрозрачность фона каждой панели, в процентах. */
    public Map<String, Integer> hudScale = new HashMap<>();
    public Map<String, Integer> hudOpacity = new HashMap<>();
    public Map<String, Integer> hudBack = new HashMap<>();
    public Map<String, Integer> hudRadius = new HashMap<>();

    /** Цвет темы: номер в ACCENTS, по умолчанию синяя. */
    public int theme = 10;
    public Map<String, Integer> binds = new HashMap<>();

    public boolean hitEffect = true;
    public boolean inventoryHud = false;
    public boolean keysHud = false;
    public boolean statsHud = false;
    public boolean notices = true;
    public List<String> favorites = new ArrayList<>();
    public boolean fireflies = false;
    public boolean petals = false;
    public TimeMode time = TimeMode.OFF;
    public boolean frost = true;
    public boolean tint = false;

    public enum CrosshairStyle { CROSS, DOT, CIRCLE }

    public static final int[] ACCENTS = {0xFF8FB0FF, 0xFFFF8FBF, 0xFFC08BFF, 0xFFFFE066, 0xFFFFB04D,
            0xFFFF8540, 0xFF55D8FF, 0xFF5CE8B8, 0xFF70F58C, 0xFFFF6B78, 0xFF5566F0};

    public int accentColor() {
        return ACCENTS[Math.floorMod(theme, ACCENTS.length)];
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static DragonConfig instance = new DragonConfig();

    public static DragonConfig get() {
        return instance;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("shoulderdragon.json");
    }

    public static void load() {
        read(file());
    }

    private static Path slotFile(int slot) {
        return file().resolveSibling("shoulderdragon-slot" + slot + ".json");
    }

    public static boolean hasSlot(int slot) {
        return Files.exists(slotFile(slot));
    }

    public static void saveSlot(int slot) {
        try {
            Files.writeString(slotFile(slot), GSON.toJson(instance), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[shoulderdragon] не удалось сохранить конфиг: " + e);
        }
    }

    public static boolean loadSlot(int slot) {
        if (!read(slotFile(slot))) return false;
        save();
        return true;
    }

    private static boolean read(Path path) {
        if (!Files.exists(path)) return false;
        try {
            DragonConfig c = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), DragonConfig.class);
            if (c == null) return false;
            if (c.place == null) c.place = Place.SHOULDER;
            if (c.color == null) c.color = BodyColor.BLACK;
            if (c.secondColor == null) c.secondColor = BodyColor.ICE;
            if (c.eyes == null) c.eyes = EyeColor.PURPLE;
            if (c.hat == null) c.hat = Hat.NONE;
            if (c.neck == null) c.neck = Neck.NONE;
            if (c.name == null) c.name = "";
            if (c.marker == null) c.marker = EspMode.MARKER;
            if (c.markerStyle == null) c.markerStyle = MarkerStyle.CORNERS;
            if (c.espShape == null) c.espShape = EspShape.STAR;
            if (c.emote == null) c.emote = Emote.RANDOM;
            if (c.killEffect == null) c.killEffect = KillEffect.DRAGON;
            if (c.time == null) c.time = TimeMode.OFF;
            if (c.customPhrase == null) c.customPhrase = "";
            if (c.clanTag == null) c.clanTag = "";
            if (c.friends == null) c.friends = new ArrayList<>();
            if (c.favorites == null) c.favorites = new ArrayList<>();
            if (c.binds == null) c.binds = new HashMap<>();
            if (c.hudScale == null) c.hudScale = new HashMap<>();
            if (c.hudOpacity == null) c.hudOpacity = new HashMap<>();
            if (c.hudBack == null) c.hudBack = new HashMap<>();
            if (c.hudRadius == null) c.hudRadius = new HashMap<>();
            if (c.hudPos == null) c.hudPos = new HashMap<>();
            if (c.crosshairStyle == null) c.crosshairStyle = CrosshairStyle.CROSS;
            c.crosshairSize = Math.max(2, Math.min(12, c.crosshairSize));
            c.size = Math.max(MIN_SIZE, Math.min(MAX_SIZE, c.size));
            instance = c;
            return true;
        } catch (IOException | RuntimeException e) {
            System.err.println("[shoulderdragon] не удалось прочитать настройки: " + e);
            return false;
        }
    }

    public static void save() {
        try {
            Files.writeString(file(), GSON.toJson(instance), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[shoulderdragon] не удалось сохранить настройки: " + e);
        }
    }
}
