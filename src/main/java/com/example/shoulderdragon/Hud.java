package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;

/** Элементы экрана. Каждый можно включить отдельно и перетащить мышкой. */
public final class Hud {
    private static final int BACK = 0xDC17181D;
    private static final int TEXT = 0xFFF1E9EC;
    private static final int DIM = 0xFFAB969D;

    public enum Element {
        WATERMARK(0.01f, 0.02f), ARRAYLIST(0.99f, 0.02f), INFO(0.01f, 0.98f), KEYSTROKES(0.01f, 0.45f),
        ARMOR(0.72f, 0.98f), POTIONS(0.99f, 0.6f), TARGET(0.62f, 0.62f), COOLDOWNS(0.3f, 0.72f),
        INVENTORY(0.99f, 0.8f), KEYS(0.01f, 0.4f), STATS(0.01f, 0.62f), NOTICES(0.99f, 0.99f);

        final float x;
        final float y;

        Element(float x, float y) {
            this.x = x;
            this.y = y;
        }

        public void setEnabled(boolean on) {
            DragonConfig c = DragonConfig.get();
            switch (this) {
                case WATERMARK -> c.watermark = on;
                case ARRAYLIST -> c.arrayList = on;
                case INFO -> c.infoHud = on;
                case KEYSTROKES -> c.keystrokes = on;
                case ARMOR -> c.armorHud = on;
                case POTIONS -> c.potionHud = on;
                case TARGET -> c.targetHud = on;
                case COOLDOWNS -> c.cooldowns = on;
                case INVENTORY -> c.inventoryHud = on;
                case KEYS -> c.keysHud = on;
                case STATS -> c.statsHud = on;
                case NOTICES -> c.notices = on;
            }
        }

        public boolean enabled() {
            DragonConfig c = DragonConfig.get();
            return switch (this) {
                case WATERMARK -> c.watermark;
                case ARRAYLIST -> c.arrayList;
                case INFO -> c.infoHud;
                case KEYSTROKES -> c.keystrokes;
                case ARMOR -> c.armorHud;
                case POTIONS -> c.potionHud;
                case TARGET -> c.targetHud;
                case COOLDOWNS -> c.cooldowns;
                case INVENTORY -> c.inventoryHud;
                case KEYS -> c.keysHud;
                case STATS -> c.statsHud;
                case NOTICES -> c.notices;
            };
        }
    }

    /** Положение и размер элемента на экране в последнем кадре. */
    public record Bounds(int x, int y, int w, int h) {}

    private static final ArrayDeque<Long> LEFT_CLICKS = new ArrayDeque<>();
    private static final ArrayDeque<Long> RIGHT_CLICKS = new ArrayDeque<>();
    private static boolean wasLeft;
    private static boolean wasRight;

    public static void register() {
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, vanilla -> (context, tickCounter) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (DragonConfig.get().crosshair && client.options.getPerspective().isFirstPerson()
                    && !client.options.hudHidden) {
                crosshair(context);
            } else {
                vanilla.render(context, tickCounter);
            }
        });
        // перед чатом: этот слой игра рисует всегда (последний слой рисуется только вместе с субтитрами)
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.of(ShoulderDragonClient.MOD_ID, "hud"), (context, tickCounter) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            // не getDebugHud().shouldShowDebugHud(): с 1.21.9 он отвечает «да», даже когда включена
            // всего одна постоянная отладочная надпись, и весь наш HUD пропадал
            if (client.player == null || client.options.hudHidden || client.debugHudEntryList.isF3Enabled()) return;
            countClicks(client);
            if (client.currentScreen instanceof DragonScreen || client.currentScreen instanceof HudEditScreen
                    || client.currentScreen instanceof AmbienceScreen) return;
            overlays(context);
            Nametags.render(context);
            bubble(context);
            if (client.currentScreen instanceof ChatScreen) {
                ChatDrag.render(context);
                return;
            }
            ChatDrag.stop();
            for (Element element : Element.values()) {
                if (element.enabled()) draw(context, element, false);
            }
        });
    }

    private static void countClicks(MinecraftClient client) {
        long now = System.currentTimeMillis();
        boolean left = client.options.attackKey.isPressed();
        boolean right = client.options.useKey.isPressed();
        if (left && !wasLeft) LEFT_CLICKS.add(now);
        if (right && !wasRight) RIGHT_CLICKS.add(now);
        wasLeft = left;
        wasRight = right;
        while (!LEFT_CLICKS.isEmpty() && now - LEFT_CLICKS.peek() > 1000) LEFT_CLICKS.poll();
        while (!RIGHT_CLICKS.isEmpty() && now - RIGHT_CLICKS.peek() > 1000) RIGHT_CLICKS.poll();
    }

    /** Рисует элемент. preview: в редакторе, когда нужны примерные данные. Возвращает границы или null. */
    public static Bounds draw(DrawContext context, Element element, boolean preview) {
        DragonConfig config = DragonConfig.get();
        scale = config.hudScale.getOrDefault(element.name(), 100) / 100f;
        opacity = config.hudOpacity.getOrDefault(element.name(), 100) / 100f;
        back = config.hudBack.getOrDefault(element.name(), 100) / 100f;
        radius = config.hudRadius.getOrDefault(element.name(), 10);
        context.getMatrices().pushMatrix();
        Bounds b = switch (element) {
            case WATERMARK -> watermark(context, element);
            case ARRAYLIST -> arrayList(context, element, preview);
            case INFO -> info(context, element);
            case KEYSTROKES -> keystrokes(context, element);
            case ARMOR -> armor(context, element, preview);
            case POTIONS -> potions(context, element, preview);
            case TARGET -> target(context, element, preview);
            case COOLDOWNS -> cooldowns(context, element, preview);
            case INVENTORY -> inventory(context, element);
            case KEYS -> keys(context, element, preview);
            case STATS -> stats(context, element);
            case NOTICES -> notices(context, element, preview);
        };
        context.getMatrices().popMatrix();
        Bounds shown = b == null ? null
                : new Bounds(b.x, b.y, Math.round(b.w * scale), Math.round(b.h * scale));
        scale = 1f;
        opacity = 1f;
        back = 1f;
        radius = 10;
        return shown;
    }

    /** Размер и прозрачность фона той панели, что рисуется сейчас. */
    private static float scale = 1f;
    private static float opacity = 1f;
    private static float back = 1f;
    private static int radius = 10;

    /** Во сколько раз сейчас увеличен рисуемый элемент (нужно, чтобы значки не были пиксельными). */
    static float currentScale() {
        return scale;
    }

    private static int fade(int color) {
        return (color & 0xFFFFFF) | (Math.round((color >>> 24) * opacity) << 24);
    }

    /** Цвет фона панели: учитывает и прозрачность элемента, и отдельную прозрачность фона. */
    private static int fadeBack(int color) {
        return (color & 0xFFFFFF) | (Math.round((color >>> 24) * opacity * back) << 24);
    }

    private static Bounds place(DrawContext context, Element element, int w, int h) {
        float[] at = DragonConfig.get().hudPos.get(element.name());
        float fx = at == null || at.length < 2 ? element.x : at[0];
        float fy = at == null || at.length < 2 ? element.y : at[1];
        int x = Math.round(fx * (context.getScaledWindowWidth() - w * scale));
        int y = Math.round(fy * (context.getScaledWindowHeight() - h * scale));
        if (scale != 1f) {
            // увеличиваем панель вокруг её левого верхнего угла
            context.getMatrices().translate(x, y);
            context.getMatrices().scale(scale, scale);
            context.getMatrices().translate(-x, -y);
        }
        return new Bounds(x, y, w, h);
    }

    private static void panel(DrawContext context, int x, int y, int w, int h) {
        Ui.round(context, x - 1, y - 1, w + 2, h + 2, radius + 1, fade(0x1CFFFFFF));
        Ui.round(context, x, y, w, h, radius, fadeBack(BACK));
    }

    private static int ping(MinecraftClient client) {
        if (client.getNetworkHandler() == null) return 0;
        PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
        return entry == null ? 0 : entry.getLatency();
    }

    private static float speed;

    private static final int LABEL = 0xFF8B8E97;

    /** Тёмная строка из частей: название, FPS, пинг, TPS и скорость, между ними тонкие черты. */
    private static Bounds watermark(DrawContext context, Element element) {
        MinecraftClient client = MinecraftClient.getInstance();
        double dx = client.player.getX() - client.player.lastX;
        double dz = client.player.getZ() - client.player.lastZ;
        speed += ((float) (Math.sqrt(dx * dx + dz * dz) * 20) - speed) * 0.1f;

        float[][] icons = {Ui.WING, Ui.BOLT, Ui.GLOBE, Ui.SERVER, Ui.RUN};
        String[][] parts = {
                {"Dragon", ""},
                {String.valueOf(client.getCurrentFps()), "Fps"},
                {String.valueOf(ping(client)), "MS"},
                {String.format(Locale.ROOT, "%.1f", Tps.get()), "TPS"},
                {String.format(Locale.ROOT, "%.1f", speed), "BPS"}};
        int[] widths = new int[parts.length];
        int w = 0;
        for (int i = 0; i < parts.length; i++) {
            widths[i] = 25 + Fonts.boldWidth(parts[i][0])
                    + (parts[i][1].isEmpty() ? 0 : Fonts.width(parts[i][1]) + 3);
            w += widths[i];
        }
        Bounds b = place(context, element, w, 18);
        Ui.round(context, b.x, b.y, w, 18, 5, fade(0xF0141519));
        int x = b.x;
        int accent = DragonConfig.get().accentColor();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) context.fill(x, b.y + 4, x + 1, b.y + 14, 0x30FFFFFF);
            Ui.icon(context, icons[i], x + 7, b.y + 4, 10, 1.2f, i == 0 ? accent : LABEL);
            Fonts.drawBold(context, parts[i][0], x + 20, b.y + 5, 0xFFF4F4F6);
            if (!parts[i][1].isEmpty()) {
                Fonts.draw(context, parts[i][1], x + 23 + Fonts.boldWidth(parts[i][0]), b.y + 5, LABEL);
            }
            x += widths[i];
        }
        return b;
    }

    private static Bounds arrayList(DrawContext context, Element element, boolean preview) {
        DragonConfig c = DragonConfig.get();
        boolean[] on = {c.enabled, c.chinaHat, c.targetEsp, c.blockOverlay, c.hitBubble, c.jumpCircles,
                c.fullBright, c.crosshair, c.ambience, c.nametags, c.hitEffect};
        String[] keys = {"dragon", "chinahat", "targetesp", "blockoverlay", "hitbubble", "jumpcircles",
                "fullbright", "crosshair", "ambience", "nametags", "hiteffect"};
        List<String> names = new ArrayList<>();
        for (int i = 0; i < on.length; i++) {
            if (on[i]) names.add(Fonts.tr("module." + keys[i]));
        }
        if (names.isEmpty()) {
            if (!preview) return null;
            names.add(Fonts.tr("module.arraylist"));
        }
        names.sort(Comparator.comparingInt((String s) -> Fonts.width(s)).reversed());
        int w = Fonts.width(names.get(0)) + 14;
        Bounds b = place(context, element, w, names.size() * 13);
        boolean rightSide = b.x + w / 2 > context.getScaledWindowWidth() / 2;
        int y = b.y;
        for (String name : names) {
            int rowW = Fonts.width(name) + 14;
            int x = rightSide ? b.x + w - rowW : b.x;
            context.fill(x, y, x + rowW, y + 13, fadeBack(BACK));
            int bar = rightSide ? x + rowW - 2 : x;
            context.fill(bar, y, bar + 2, y + 13, c.accentColor());
            Fonts.draw(context, name, x + 6, y + 3, TEXT);
            y += 13;
        }
        return b;
    }

    private static Bounds info(DrawContext context, Element element) {
        MinecraftClient client = MinecraftClient.getInstance();
        String at = client.player.getBlockX() + "  " + client.player.getBlockY() + "  " + client.player.getBlockZ();
        int w = Fonts.boldWidth("XYZ") + Fonts.width(at) + 22;
        Bounds b = place(context, element, w, 18);
        panel(context, b.x, b.y, w, 18);
        Fonts.drawBold(context, "XYZ", b.x + 8, b.y + 5, DragonConfig.get().accentColor());
        Fonts.draw(context, at, b.x + 14 + Fonts.boldWidth("XYZ"), b.y + 5, TEXT);
        return b;
    }

    private static Bounds keystrokes(DrawContext context, Element element) {
        MinecraftClient client = MinecraftClient.getInstance();
        Bounds b = place(context, element, 66, 82);
        key(context, client.options.forwardKey, "W", b.x + 23, b.y, 20, 20);
        key(context, client.options.leftKey, "A", b.x, b.y + 23, 20, 20);
        key(context, client.options.backKey, "S", b.x + 23, b.y + 23, 20, 20);
        key(context, client.options.rightKey, "D", b.x + 46, b.y + 23, 20, 20);
        key(context, client.options.attackKey, "L " + LEFT_CLICKS.size(), b.x, b.y + 46, 31, 20);
        key(context, client.options.useKey, "R " + RIGHT_CLICKS.size(), b.x + 35, b.y + 46, 31, 20);
        key(context, client.options.jumpKey, "—", b.x, b.y + 69, 66, 13);
        return b;
    }

    private static void key(DrawContext context, KeyBinding key, String label, int x, int y, int w, int h) {
        boolean down = key.isPressed();
        Ui.round(context, x, y, w, h, 5, down ? Shapes.alpha(DragonConfig.get().accentColor(), 0.85f) : fade(BACK));
        Fonts.drawBold(context, label, x + (w - Fonts.boldWidth(label)) / 2, y + (h - 8) / 2, TEXT);
    }

    private static Bounds armor(DrawContext context, Element element, boolean preview) {
        MinecraftClient client = MinecraftClient.getInstance();
        List<ItemStack> items = new ArrayList<>();
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND}) {
            ItemStack stack = client.player.getEquippedStack(slot);
            if (!stack.isEmpty()) items.add(stack);
        }
        if (items.isEmpty() && !preview) return null;
        int w = Math.max(1, items.size()) * 20 + 6;
        Bounds b = place(context, element, w, 26);
        panel(context, b.x, b.y, w, 26);
        for (int i = 0; i < items.size(); i++) {
            ItemStack stack = items.get(i);
            int x = b.x + 5 + i * 20;
            context.drawItem(stack, x, b.y + 3);
            if (stack.isDamageable()) {
                float left = 1f - stack.getDamage() / (float) stack.getMaxDamage();
                int color = 0xFF000000 | MathHelper.hsvToRgb(Math.max(0f, left) / 3f, 0.8f, 1f);
                Ui.round(context, x, b.y + 21, 16, 2, 1, 0x50FFFFFF);
                Ui.round(context, x, b.y + 21, Math.max(1, Math.round(16 * left)), 2, 1, color);
            }
        }
        return b;
    }

    private static Bounds potions(DrawContext context, Element element, boolean preview) {
        MinecraftClient client = MinecraftClient.getInstance();
        List<Row> rows = new ArrayList<>();
        List<Object> seen = new ArrayList<>();
        for (StatusEffectInstance effect : client.player.getStatusEffects()) {
            if (!effect.shouldShowIcon()) continue;
            Object type = effect.getEffectType();
            seen.add(type);
            int max = EFFECT_MAX.merge(type, effect.getDuration(), Math::max);
            int seconds = effect.getDuration() / 20;
            String time = effect.isInfinite() ? "∞" : String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
            rows.add(new Row(InGameHud.getEffectTexture(effect.getEffectType()),
                    effect.getEffectType().value().getName().getString(),
                    effect.getAmplifier() > 0 ? roman(effect.getAmplifier() + 1) : "", time,
                    effect.isInfinite() ? 1f : effect.getDuration() / (float) Math.max(1, max), false));
        }
        EFFECT_MAX.keySet().retainAll(seen);
        if (rows.isEmpty()) {
            if (!preview) return null;
            rows.add(new Row(Ui.SPARKLE, Fonts.tr("hud.example.potion"), "", "0:09", 0.6f, false));
        }
        return window(context, element, Ui.POTION, Fonts.tr("module.potions"), rows, Fonts.tr("hud.effect"),
                Fonts.tr("hud.duration"), 150);
    }

    /** Значок предмета в уменьшенном размере. */
    static void item(DrawContext context, ItemStack stack, int x, int y, float scale) {
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(x, y);
        context.getMatrices().scale(scale, scale);
        context.drawItem(stack, 0, 0);
        context.getMatrices().popMatrix();
    }

    private static float shownHealth;
    private static LivingEntity shownFor;

    /** Голова отдельным квадратом, рядом панель: ник, здоровье, броня и то, что в руках. */
    private static Bounds target(DrawContext context, Element element, boolean preview) {
        MinecraftClient client = MinecraftClient.getInstance();
        LivingEntity target = Targets.get();
        if (target == null && !preview) return null;
        boolean hidden = target != null && target.isInvisible();
        // на FunTime по невидимым панель не показывается совсем
        if (hidden && !preview && Friends.onFunTime()) return null;

        String name = hidden ? "???" : target == null ? client.player.getName().getString()
                : target.getName().getString();
        LivingEntity wearer = target == null ? client.player : target;
        float max = Math.max(1f, wearer.getMaxHealth());
        float health = wearer.getHealth() + wearer.getAbsorptionAmount();
        // число и цвет меняются плавно
        if (shownFor != wearer) shownHealth = health;
        shownFor = wearer;
        shownHealth = MathHelper.lerp(0.15f, shownHealth, health);
        String number = hidden ? "?" : String.valueOf((int) Math.ceil(shownHealth - 0.05f));

        DragonConfig config = DragonConfig.get();
        boolean head = config.targetHead;
        boolean items = config.targetArmor || config.targetHands;
        int w = Math.max(122, Fonts.boldWidth(name) + 54);
        int h = items ? 36 : 22;
        int headW = head ? 40 : 0;
        Bounds b = place(context, element, headW + w, h);
        int x = b.x + headW;
        int alpha = hidden ? 0x80000000 : 0xFF000000;
        panel(context, x, b.y, w, h);
        if (head) {
            panel(context, b.x, b.y, 36, h);
            int size = Math.min(30, h - 6);
            int hx = b.x + (36 - size) / 2, hy = b.y + 3;
            if (hidden) {
                Fonts.drawBold(context, "?", b.x + 18 - Fonts.boldWidth("?") / 2, b.y + h / 2 - 4, alpha | 0xFFFFFF);
            } else if (wearer instanceof AbstractClientPlayerEntity player) {
                face(context, player.getSkin().body().texturePath(), hx, hy, size);
            } else {
                mobHead(context, wearer, b.x, b.y, hx, hy, size);
            }
            if (target != null && target.hurtTime > 0) Ui.round(context, hx, hy, size, size, size / 5, 0x70FF3040);
        }

        Fonts.drawBold(context, name, x + 6, b.y + 6, alpha | 0xF4F4F6);

        // от красного через жёлтый к зелёному
        float part = MathHelper.clamp(shownHealth / max, 0f, 1f);
        int tone = hidden ? 0xFF9A9AA2 : part < 0.5f
                ? DragonMesh.mix(0xFFFF4D5A, 0xFFFFC043, part * 2)
                : DragonMesh.mix(0xFFFFC043, 0xFF4CE07A, part * 2 - 1);
        int pill = Fonts.boldWidth(number) + 17;
        Ui.round(context, x + w - pill - 4, b.y + 3, pill, 13, 4, Shapes.alpha(tone, hidden ? 0.15f : 0.25f));
        Fonts.drawBold(context, number, x + w - pill, b.y + 6, alpha | (tone & 0xFFFFFF));
        Ui.icon(context, Ui.OUTLINE_HEART, x + w - 14, b.y + 5, 9, 1.9f, alpha | (tone & 0xFFFFFF));

        EquipmentSlot[] armor = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        if (config.targetArmor) {
            for (int i = 0; i < armor.length; i++) slot(context, wearer, armor[i], x + 5 + i * 15, b.y + 20, hidden);
        }
        if (config.targetHands) {
            slot(context, wearer, EquipmentSlot.OFFHAND, x + w - 33, b.y + 20, hidden);
            slot(context, wearer, EquipmentSlot.MAINHAND, x + w - 18, b.y + 20, hidden);
        }
        return b;
    }

    /** Голова игрока из скина со скруглёнными углами. Рисуется по настоящим пикселям экрана. */
    private static void face(DrawContext context, Identifier skin, int x, int y, int size) {
        int gui = Math.max(1, (int) MinecraftClient.getInstance().getWindow().getScaleFactor());
        int s = size * gui;
        int r = s / 5;
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(x, y);
        context.getMatrices().scale(1f / gui, 1f / gui);
        // лицо и второй слой скина (шапка, волосы): 8x8 из картинки 64x64
        for (int layer : new int[] {s, 5 * s}) {
            part(context, skin, 0, r, s, s - r * 2, layer, s);
            for (int j = 0; j < r; j++) {
                double dy = r - j - 0.5;
                int inset = (int) Math.ceil(r - Math.sqrt(r * r - dy * dy));
                part(context, skin, inset, j, s - inset * 2, 1, layer, s);
                part(context, skin, inset, s - 1 - j, s - inset * 2, 1, layer, s);
            }
        }
        context.getMatrices().popMatrix();
    }

    private static void part(DrawContext context, Identifier skin, int x, int y, int w, int h, int u, int s) {
        // картинка скина считается растянутой до 8s x 8s, тогда лицо в ней как раз s x s
        context.drawTexture(RenderPipelines.GUI_TEXTURED, skin, x, y, u + x, s + y, w, h, w, h, s * 8, s * 8, -1);
    }

    /** Голова моба: настоящая модель, обрезанная квадратиком вокруг уровня глаз. */
    private static void mobHead(DrawContext context, LivingEntity mob, int left, int top, int x, int y, int size) {
        // модель игра рисует по координатам экрана, поэтому размер панели учитываем сами
        int sx = Math.round(left + (x - left) * scale), sy = Math.round(top + (y - top) * scale);
        int box = Math.round(size * scale);
        int model = Math.max(5, Math.min(44, Math.round(box * 0.75f / Math.max(0.6f, mob.getWidth()))));
        int middle = sy + box / 2 + Math.round((mob.getStandingEyeHeight() - mob.getHeight() / 2) * model);
        int reach = box * 3;
        context.getMatrices().pushMatrix();
        context.getMatrices().identity();
        context.enableScissor(sx, sy, sx + box, sy + box);
        InventoryScreen.drawEntity(context, sx - reach, middle - reach, sx + box + reach, middle + reach, model,
                0.0625f, sx + box / 2f, middle, mob);
        context.disableScissor();
        context.getMatrices().popMatrix();
    }

    /** Ячейка предмета; пустая или скрытая помечается крестиком. */
    private static void slot(DrawContext context, LivingEntity wearer, EquipmentSlot slot, int x, int y,
                             boolean hidden) {
        Ui.round(context, x, y, 13, 13, 3, hidden ? 0x0CFFFFFF : 0x18FFFFFF);
        ItemStack stack = hidden ? ItemStack.EMPTY : wearer.getEquippedStack(slot);
        if (stack.isEmpty()) {
            Ui.icon(context, Ui.CROSS, x + 3, y + 3, 7, 1.8f, 0x50FFFFFF);
        } else {
            item(context, stack, x + 1, y + 1, 0.7f);
            if (stack.getCount() > 1) {
                String count = String.valueOf(stack.getCount());
                Fonts.drawBold(context, count, x + 13 - Fonts.boldWidth(count), y + 6, 0xFFFFFFFF);
            }
        }
    }

    /** Заголовок панели: значок, название и черта под ними. */
    // ---------- окна в одном стиле: значок и название сверху, строки со значениями, подписи снизу ----------

    /** Одна строка окна. icon: float[] (линии), ItemStack или Identifier (картинка эффекта). */
    private record Row(Object icon, String name, String tag, String value, float ring, boolean key) {}

    private static void header(DrawContext context, Bounds b, float[] icon, String title) {
        panel(context, b.x, b.y, b.w, b.h);
        Ui.icon(context, icon, b.x + 9, b.y + 6, 11, 1.4f, fade(TEXT));
        Fonts.drawBold(context, title, b.x + 25, b.y + 8, fade(TEXT));
        for (int i = 0; i < 3; i++) Ui.circle(context, b.x + b.w - 20 + i * 4, b.y + 12, 1f, fade(0xFF6D7078));
    }

    /** Значок строки: линии, предмет или картинка эффекта. */
    private static void rowIcon(DrawContext context, Object icon, int x, int y, int accent) {
        if (icon instanceof float[] lines) {
            Ui.icon(context, lines, x, y, 14, 1.5f, fade(accent));
        } else if (icon instanceof ItemStack stack) {
            item(context, stack, x - 1, y - 1, 0.95f);
        } else if (icon instanceof Identifier texture) {
            context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, texture, x - 1, y - 1, 16, 16);
        }
    }

    /** Окно как на референсе. footLeft и footRight: подписи столбцов внизу. */
    private static Bounds window(DrawContext context, Element element, float[] icon, String title, List<Row> rows,
                                 String footLeft, String footRight, int minWidth) {
        int accent = DragonMesh.mix(DragonConfig.get().accentColor(), 0xFFFFFFFF, 0.25f);
        int w = Math.max(minWidth, Fonts.boldWidth(title) + 60);
        int[] pills = new int[rows.size()];
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            pills[i] = Math.max(38, Fonts.width(r.value()) + 30);
            int nameW = Fonts.width(r.name()) + (r.tag().isEmpty() ? 0 : Fonts.smallWidth(r.tag()) + 5);
            w = Math.max(w, 34 + nameW + 12 + pills[i] + 10);
        }
        int h = 24 + rows.size() * 25 + 20;
        Bounds b = place(context, element, w, h);
        header(context, b, icon, title);
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int y = b.y + 25 + i * 25;
            rowIcon(context, r.icon(), b.x + 10, y + 5, accent);
            Fonts.draw(context, r.name(), b.x + 30, y + 8, fade(TEXT));
            if (!r.tag().isEmpty()) {
                Fonts.drawSmall(context, r.tag(), b.x + 30 + Fonts.width(r.name()) + 5, y + 10, fade(0xFF8B8E97));
            }
            int px = b.x + w - 10 - pills[i];
            Ui.round(context, px, y + 2, pills[i], 19, 9, fade(0xFF101116));
            Fonts.drawBold(context, r.value(), px + 9, y + 8, fade(TEXT));
            int cx = px + pills[i] - 11, cy = y + 11;
            if (r.key()) {
                Ui.circle(context, cx, cy, 4f, fade(0xFF5A5C64));
                Ui.circle(context, cx, cy, 2f, fade(TEXT));
            } else {
                // кольцо-таймер: оставшаяся доля светится, остальное тёмное
                for (int k = 0; k < 12; k++) {
                    double a = -Math.PI / 2 + k * Math.PI / 6;
                    int color = k < Math.round(r.ring() * 12) ? accent : 0xFF3A3C44;
                    Ui.circle(context, cx + (int) Math.round(Math.cos(a) * 4.5), cy + (int) Math.round(Math.sin(a) * 4.5),
                            1f, fade(color));
                }
            }
        }
        int fy = b.y + h - 13;
        Fonts.drawSmall(context, footLeft, b.x + 10, fy, fade(0xFF6D7078));
        Fonts.drawSmall(context, footRight, b.x + w - 14 - Fonts.smallWidth(footRight), fy, fade(0xFF6D7078));
        // уголок для растягивания, как на референсе
        context.fill(b.x + w - 7, b.y + h - 4, b.x + w - 4, b.y + h - 3, fade(0xFF6D7078));
        context.fill(b.x + w - 4, b.y + h - 7, b.x + w - 3, b.y + h - 3, fade(0xFF6D7078));
        return b;
    }

    private static String roman(int n) {
        String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return n >= 0 && n < r.length ? r[n] : String.valueOf(n);
    }

    /** Самое большое время каждого эффекта, чтобы кольцо шло от полного к пустому. */
    private static final Map<Object, Integer> EFFECT_MAX = new HashMap<>();

    private static Bounds inventory(DrawContext context, Element element) {
        var items = MinecraftClient.getInstance().player.getInventory();
        Bounds b = place(context, element, 9 * 16 + 14, 3 * 16 + 30);
        header(context, b, Ui.SPARKLE, Fonts.tr("module.inventory"));
        for (int i = 0; i < 27; i++) {
            int x = b.x + 7 + (i % 9) * 16, y = b.y + 26 + (i / 9) * 16;
            Ui.round(context, x, y, 14, 14, 4, fade(0xFF101116));
            ItemStack stack = items.getStack(9 + i);
            if (stack.isEmpty()) continue;
            item(context, stack, x + 1, y + 1, 0.75f);
            if (stack.getCount() > 1) {
                String count = String.valueOf(stack.getCount());
                Fonts.drawSmall(context, count, x + 14 - Fonts.smallWidth(count), y + 7, 0xFFFFFFFF);
            }
        }
        return b;
    }

    private static Bounds keys(DrawContext context, Element element, boolean preview) {
        MinecraftClient client = MinecraftClient.getInstance();
        List<Row> rows = new ArrayList<>();
        // функции, которым ты назначил клавишу
        for (Map.Entry<String, Integer> bind : DragonConfig.get().binds.entrySet()) {
            if (rows.size() >= 7) break;
            String key = InputUtil.Type.KEYSYM.createFromCode(bind.getValue()).getLocalizedText().getString();
            rows.add(new Row(Ui.DOTS, Fonts.tr("module." + bind.getKey()), Fonts.tr("hud.toggle"), key, 0f, true));
        }
        // только то, что ты сам повесил на клавиши; клавиши меню и эмоций не показываем
        if (rows.isEmpty()) {
            if (!preview) return null;
            rows.add(new Row(Ui.DOTS, Fonts.tr("hud.example.bind"), Fonts.tr("hud.toggle"), "R", 0f, true));
        }
        return window(context, element, Ui.DOTS, Fonts.tr("module.keys"), rows, Fonts.tr("hud.module"),
                Fonts.tr("hud.key"), 150);
    }

    private static final long STARTED = System.currentTimeMillis();

    private static Bounds stats(DrawContext context, Element element) {
        long seconds = (System.currentTimeMillis() - STARTED) / 1000;
        List<Row> rows = List.of(
                new Row(Ui.CLOCK, Fonts.tr("stats.time"), "", String.format(Locale.ROOT, "%d:%02d:%02d",
                        seconds / 3600, seconds / 60 % 60, seconds % 60), 0f, true),
                new Row(Ui.TARGET_ICON, Fonts.tr("stats.kills"), "", String.valueOf(KillEffects.kills()), 0f, true));
        return window(context, element, Ui.STAR, Fonts.tr("module.stats"), rows, Fonts.tr("hud.stat"),
                Fonts.tr("hud.value"), 140);
    }

    private static Bounds notices(DrawContext context, Element element, boolean preview) {
        var list = Notices.current();
        if (list.isEmpty() && !preview) return null;
        int w = 130;
        for (Notices.Notice n : list) w = Math.max(w, Fonts.width(n.title()) + 56);
        int count = Math.max(1, list.size());
        Bounds b = place(context, element, w, count * 22 - 3);
        if (list.isEmpty()) {
            panel(context, b.x, b.y, w, 19);
            Fonts.draw(context, Fonts.tr("module.notices"), b.x + 8, b.y + 6, DIM);
            return b;
        }
        long now = System.currentTimeMillis();
        int y = b.y;
        for (Notices.Notice n : list) {
            long age = now - n.born();
            // выезжает справа и уезжает обратно
            float away = 1f - MathHelper.clamp(Math.min(age, Notices.LIFE - age) / 180f, 0f, 1f);
            int x = b.x + Math.round(away * away * (w + 6));
            panel(context, x, y, w, 19);
            int color = n.on() ? 0xFF4CE07A : 0xFFFF4D5A;
            Ui.circle(context, x + 10, y + 9, 3, color);
            Fonts.draw(context, n.title(), x + 18, y + 6, TEXT);
            String state = Text.translatable(n.on() ? "options.on" : "options.off").getString();
            Fonts.drawBold(context, state, x + w - 7 - Fonts.boldWidth(state), y + 6, color);
            context.fill(x + 6, y + 17, x + 6 + Math.round((w - 12) * (1f - age / (float) Notices.LIFE)), y + 18,
                    Shapes.alpha(color, 0.5f));
            y += 22;
        }
        return b;
    }

    /** Для каждого предмета: прошлое значение и скорость, чтобы посчитать секунды. */
    private static final Map<Item, float[]> COOLDOWNS = new HashMap<>();

    private static Bounds cooldowns(DrawContext context, Element element, boolean preview) {
        MinecraftClient client = MinecraftClient.getInstance();
        Map<Item, ItemStack> active = new LinkedHashMap<>();
        var inventory = client.player.getInventory();
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty() && client.player.getItemCooldownManager().getCooldownProgress(stack, 0f) > 0f) {
                active.putIfAbsent(stack.getItem(), stack);
            }
        }
        COOLDOWNS.keySet().retainAll(active.keySet());
        if (active.isEmpty() && !preview) return null;

        List<Row> rows = new ArrayList<>();
        float now = client.player.age + client.getRenderTickCounter().getTickProgress(false);
        for (Map.Entry<Item, ItemStack> entry : active.entrySet()) {
            ItemStack stack = entry.getValue();
            float progress = client.player.getItemCooldownManager()
                    .getCooldownProgress(stack, client.getRenderTickCounter().getTickProgress(false));
            float[] seen = COOLDOWNS.computeIfAbsent(entry.getKey(), k -> new float[] {progress, now, 0f});
            if (progress < seen[0] && now - seen[1] >= 4f) {
                seen[2] = (seen[0] - progress) / (now - seen[1]); // доля за тик
                seen[0] = progress;
                seen[1] = now;
            } else if (progress > seen[0]) {
                seen[0] = progress;
                seen[1] = now;
            }
            float left = seen[2] > 0 ? progress / seen[2] / 20f : -1f;
            String text = left < 0 ? "..." : left >= 10 ? Math.round(left) + "s"
                    : String.format(Locale.ROOT, "%.1fs", left);
            rows.add(new Row(stack, stack.getName().getString(), "", text, progress, false));
        }
        if (rows.isEmpty()) {
            rows.add(new Row(Ui.CLOCK, Fonts.tr("hud.example.cooldown"), "", "9s", 0.7f, false));
        }
        return window(context, element, Ui.CLOCK, Fonts.tr("module.cooldowns"), rows, Fonts.tr("hud.item"),
                Fonts.tr("hud.time"), 150);
    }

    /** Иней по краям и лёгкий оттенок экрана. */
    private static void overlays(DrawContext context) {
        DragonConfig c = DragonConfig.get();
        if (!c.ambience) return;
        int w = context.getScaledWindowWidth(), h = context.getScaledWindowHeight();
        if (c.coldAir) {
            // морозный воздух: синева сверху и белёсая дымка снизу
            context.fillGradient(0, 0, w, h / 2, 0x50285AB4, 0x00285AB4);
            context.fillGradient(0, h * 2 / 3, w, h, 0x00DCEBFF, 0x38DCEBFF);
        }
        if (c.tint) context.fill(0, 0, w, h, Shapes.alpha(c.accentColor(), 0.08f));
        if (c.frost) {
            context.drawTexture(RenderPipelines.GUI_TEXTURED,
                    Identifier.of(ShoulderDragonClient.MOD_ID, "textures/entity/frost.png"),
                    0, 0, 0f, 0f, w, h, w, h);
        }
    }

    /** От первого лица дракончика на плече не видно, поэтому его фраза показывается внизу. */
    private static void bubble(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        String phrase = DragonState.phrase();
        if (phrase == null || !DragonConfig.get().enabled || !client.options.getPerspective().isFirstPerson()
                || DragonState.flight(1f) > 0f) return;
        int w = Fonts.width(phrase) + 30;
        int x = context.getScaledWindowWidth() / 2 + (DragonConfig.get().leftShoulder ? -w - 30 : 30);
        int y = context.getScaledWindowHeight() - 76;
        panel(context, x, y, w, 18);
        Ui.icon(context, Ui.WING, x + 5, y + 3, 12, 1.5f, DragonConfig.get().accentColor());
        Fonts.draw(context, phrase, x + 22, y + 5, TEXT);
    }

    private static void crosshair(DrawContext context) {
        DragonConfig config = DragonConfig.get();
        int cx = context.getScaledWindowWidth() / 2;
        int cy = context.getScaledWindowHeight() / 2;
        int size = config.crosshairSize;
        int color = config.accentColor();
        switch (config.crosshairStyle) {
            case CROSS -> {
                int gap = 2;
                context.fill(cx - gap - size, cy, cx - gap, cy + 1, color);
                context.fill(cx + gap + 1, cy, cx + gap + 1 + size, cy + 1, color);
                context.fill(cx, cy - gap - size, cx + 1, cy - gap, color);
                context.fill(cx, cy + gap + 1, cx + 1, cy + gap + 1 + size, color);
            }
            case DOT -> Ui.circle(context, cx, cy, Math.max(1, size / 3f), color);
            case CIRCLE -> {
                for (int i = 0; i < 48; i++) {
                    double a = Math.PI * 2 * i / 48;
                    int x = cx + (int) Math.round(Math.cos(a) * size);
                    int y = cy + (int) Math.round(Math.sin(a) * size);
                    context.fill(x, y, x + 1, y + 1, color);
                }
                context.fill(cx, cy, cx + 1, cy + 1, color);
            }
        }
    }
}
