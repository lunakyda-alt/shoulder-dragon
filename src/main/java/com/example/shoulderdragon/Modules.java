package com.example.shoulderdragon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Все функции мода и их настройки. Ими пользуются меню и бинды. */
public final class Modules {
    public static final int COSMETIC = 0, WORLD = 1, SCREEN = 2, COMBAT = 3, OTHER = 4;

    /** Настройка: ползунок (slider), список вариантов (choices) или переключатель (on). */
    public record Option(String key, Slider slider, Choices choices, BooleanSupplier on, Runnable click,
                         Supplier<String> value) {}

    public record Slider(int min, int max, IntSupplier get, IntConsumer set) {}

    public record Choices(Supplier<List<String>> labels, IntSupplier current, IntConsumer pick) {}

    /** on == null: это просто кнопка. */
    public record Module(String key, int category, BooleanSupplier on, Runnable toggle, List<Option> options) {}

    /** Переключить функцию и показать всплывающее сообщение. */
    public static void toggle(Module m) {
        m.toggle().run();
        if (m.on() != null) {
            boolean on = m.on().getAsBoolean();
            Notices.add(Fonts.tr("module." + m.key()), on);
        }
    }

    private static String tr(String key) {
        return Text.translatable("screen.shoulderdragon." + key).getString();
    }

    private static <E extends Enum<E>> Option choice(String key, String group, Supplier<E> get, Consumer<E> set) {
        E[] all = get.get().getDeclaringClass().getEnumConstants();
        Supplier<List<String>> labels = () -> {
            List<String> names = new ArrayList<>();
            for (E e : all) names.add(tr(group + "." + e.name().toLowerCase(Locale.ROOT)));
            return names;
        };
        return new Option(key, null, new Choices(labels, () -> get.get().ordinal(), i -> set.accept(all[i])),
                null, null, null);
    }

    private static Option flag(String key, BooleanSupplier get, Consumer<Boolean> set) {
        return new Option(key, null, null, get, () -> set.accept(!get.getAsBoolean()), null);
    }

    private static Option slider(String key, int min, int max, IntSupplier get, IntConsumer set) {
        return new Option(key, new Slider(min, max, get, set), null, null, null, null);
    }

    private static Option button(String key, Supplier<String> value, Runnable click) {
        return new Option(key, null, null, null, click, value);
    }

    private static void add(List<Module> list, String key, int cat, BooleanSupplier on, Consumer<Boolean> set,
                            Option... options) {
        list.add(new Module(key, cat, on, () -> set.accept(!on.getAsBoolean()), List.of(options)));
    }

    public static List<Module> build() {
        DragonConfig c = DragonConfig.get();
        List<Module> m = new ArrayList<>();

        add(m, "dragon", COSMETIC, () -> c.enabled, v -> c.enabled = v,
                choice("color", "color", () -> c.color, v -> c.color = v),
                choice("eyes", "eyes", () -> c.eyes, v -> c.eyes = v),
                choice("hat", "hat", () -> c.hat, v -> c.hat = v),
                choice("neck", "neck", () -> c.neck, v -> c.neck = v),
                flag("glasses", () -> c.glasses, v -> c.glasses = v),
                choice("place", "place", () -> c.place, v -> c.place = v),
                new Option("side", null, new Choices(() -> List.of(tr("side.left"), tr("side.right")),
                        () -> c.leftShoulder ? 0 : 1, i -> c.leftShoulder = i == 0), null, null, null),
                slider("size", 50, 200, () -> Math.round(c.size * 100), v -> c.size = v / 100f),
                slider("up", -4, 8, () -> c.offsetUp, v -> c.offsetUp = v),
                slider("out", -4, 4, () -> c.offsetOut, v -> c.offsetOut = v),
                slider("forward", -4, 4, () -> c.offsetForward, v -> c.offsetForward = v),
                flag("two", () -> c.twoDragons, v -> c.twoDragons = v),
                choice("color2", "color", () -> c.secondColor, v -> c.secondColor = v),
                flag("autofly", () -> c.autoFly, v -> c.autoFly = v),
                flag("sleep", () -> c.sleep, v -> c.sleep = v),
                flag("particles", () -> c.particles, v -> c.particles = v),
                flag("breath", () -> c.breath, v -> c.breath = v));
        add(m, "chinahat", COSMETIC, () -> c.chinaHat, v -> c.chinaHat = v);
        add(m, "emotes", COSMETIC, () -> c.phrases, v -> c.phrases = v,
                flag("voice", () -> c.voice, v -> c.voice = v),
                choice("emote", "emote", () -> c.emote, v -> c.emote = v));
        add(m, "killeffect", COSMETIC, () -> c.killEffect != DragonConfig.KillEffect.OFF,
                v -> c.killEffect = v ? DragonConfig.KillEffect.DRAGON : DragonConfig.KillEffect.OFF,
                choice("killmode", "killmode", () -> c.killEffect, v -> c.killEffect = v));

        add(m, "norender", SCREEN, () -> c.noRender, v -> c.noRender = v,
                flag("nrfire", () -> c.nrFire, v -> c.nrFire = v),
                flag("nrwater", () -> c.nrWater, v -> c.nrWater = v),
                flag("nrwall", () -> c.nrWall, v -> c.nrWall = v),
                flag("nrhurt", () -> c.nrHurt, v -> c.nrHurt = v),
                flag("nrexplosion", () -> c.nrExplosion, v -> c.nrExplosion = v),
                flag("nrsmoke", () -> c.nrSmoke, v -> c.nrSmoke = v));
        add(m, "aspectratio", SCREEN, () -> c.aspectRatio, v -> c.aspectRatio = v,
                slider("aspectvalue", 50, 300, () -> c.aspectValue, v -> c.aspectValue = v));
        add(m, "viewmodel", SCREEN, () -> c.viewModel, v -> c.viewModel = v,
                slider("vmx", -150, 150, () -> c.vmX, v -> c.vmX = v),
                slider("vmy", -150, 150, () -> c.vmY, v -> c.vmY = v),
                slider("vmscale", 20, 300, () -> c.vmScale, v -> c.vmScale = v),
                button("vmreset", () -> "0", () -> {
                    c.vmX = 0;
                    c.vmY = 0;
                    c.vmScale = 100;
                }));
        add(m, "autosprint", OTHER, () -> c.autoSprint, v -> c.autoSprint = v);

        add(m, "ambience", WORLD, () -> c.ambience, v -> c.ambience = v,
                button("window", () -> tr("open_window"),
                        () -> MinecraftClient.getInstance().setScreen(new AmbienceScreen())));
        add(m, "blockoverlay", WORLD, () -> c.blockOverlay, v -> c.blockOverlay = v,
                flag("blockfill", () -> c.blockFill, v -> c.blockFill = v));
        add(m, "jumpcircles", WORLD, () -> c.jumpCircles, v -> c.jumpCircles = v);
        add(m, "fullbright", WORLD, () -> c.fullBright, v -> c.fullBright = v);

        add(m, "watermark", SCREEN, () -> c.watermark, v -> c.watermark = v);
        add(m, "arraylist", SCREEN, () -> c.arrayList, v -> c.arrayList = v);
        add(m, "targethud", SCREEN, () -> c.targetHud, v -> c.targetHud = v,
                flag("targethead", () -> c.targetHead, v -> c.targetHead = v),
                flag("targetarmor", () -> c.targetArmor, v -> c.targetArmor = v),
                flag("targethands", () -> c.targetHands, v -> c.targetHands = v));
        add(m, "cooldowns", SCREEN, () -> c.cooldowns, v -> c.cooldowns = v);
        add(m, "armor", SCREEN, () -> c.armorHud, v -> c.armorHud = v);
        add(m, "potions", SCREEN, () -> c.potionHud, v -> c.potionHud = v);
        add(m, "inventory", SCREEN, () -> c.inventoryHud, v -> c.inventoryHud = v);
        add(m, "keys", SCREEN, () -> c.keysHud, v -> c.keysHud = v);
        add(m, "stats", SCREEN, () -> c.statsHud, v -> c.statsHud = v);
        add(m, "notices", SCREEN, () -> c.notices, v -> c.notices = v);
        add(m, "infohud", SCREEN, () -> c.infoHud, v -> c.infoHud = v);
        add(m, "keystrokes", SCREEN, () -> c.keystrokes, v -> c.keystrokes = v);
        add(m, "nametags", SCREEN, () -> c.nametags, v -> c.nametags = v);
        add(m, "crosshair", SCREEN, () -> c.crosshair, v -> c.crosshair = v,
                choice("style", "style", () -> c.crosshairStyle, v -> c.crosshairStyle = v),
                slider("crosshairsize", 2, 12, () -> c.crosshairSize, v -> c.crosshairSize = v));

        add(m, "targetesp", COMBAT, () -> c.targetEsp, v -> c.targetEsp = v,
                choice("espmode", "espmode", () -> c.marker, v -> c.marker = v),
                choice("markerstyle", "markerstyle", () -> c.markerStyle, v -> c.markerStyle = v),
                choice("espshape", "espshape", () -> c.espShape, v -> c.espShape = v),
                slider("espsize", 50, 200, () -> c.espSize, v -> c.espSize = v),
                slider("espspeed", 20, 300, () -> c.espSpeed, v -> c.espSpeed = v));
        add(m, "hiteffect", COMBAT, () -> c.hitEffect, v -> c.hitEffect = v);
        add(m, "hitbubble", COMBAT, () -> c.hitBubble, v -> c.hitBubble = v);

        add(m, "testplayer", OTHER, TestDummy::enabled, v -> TestDummy.toggle());
        m.add(new Module("edithud", OTHER, null,
                () -> MinecraftClient.getInstance().setScreen(new HudEditScreen()), List.of()));
        m.add(new Module("resethud", OTHER, null, () -> c.hudPos.clear(), List.of()));
        return m;
    }
}
