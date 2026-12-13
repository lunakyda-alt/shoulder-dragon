package com.example.shoulderdragon;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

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
    public boolean sounds = true;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static DragonConfig instance = new DragonConfig();

    public static DragonConfig get() {
        return instance;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("shoulderdragon.json");
    }

    public static void load() {
        if (!Files.exists(file())) return;
        try {
            DragonConfig c = GSON.fromJson(Files.readString(file(), StandardCharsets.UTF_8), DragonConfig.class);
            if (c == null) return;
            if (c.place == null) c.place = Place.SHOULDER;
            if (c.color == null) c.color = BodyColor.BLACK;
            if (c.secondColor == null) c.secondColor = BodyColor.ICE;
            if (c.eyes == null) c.eyes = EyeColor.PURPLE;
            if (c.hat == null) c.hat = Hat.NONE;
            if (c.neck == null) c.neck = Neck.NONE;
            if (c.name == null) c.name = "";
            c.size = Math.max(MIN_SIZE, Math.min(MAX_SIZE, c.size));
            instance = c;
        } catch (IOException | RuntimeException e) {
            System.err.println("[shoulderdragon] не удалось прочитать настройки: " + e);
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
