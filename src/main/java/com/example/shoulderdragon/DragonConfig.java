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

    public static final float MIN_SIZE = 0.5f;
    public static final float MAX_SIZE = 2.0f;

    public boolean enabled = true;
    public Place place = Place.SHOULDER;
    public boolean leftShoulder = false;
    public float size = 1.0f;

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
            DragonConfig loaded = GSON.fromJson(Files.readString(file(), StandardCharsets.UTF_8), DragonConfig.class);
            if (loaded != null) {
                if (loaded.place == null) loaded.place = Place.SHOULDER;
                loaded.size = Math.max(MIN_SIZE, Math.min(MAX_SIZE, loaded.size));
                instance = loaded;
            }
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
