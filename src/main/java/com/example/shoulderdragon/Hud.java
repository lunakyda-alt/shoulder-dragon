package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Элементы экрана. Каждый можно включить отдельно и перетащить мышкой. */
public final class Hud {
    private static final int BACK = 0xD0181114;
    private static final int TEXT = 0xFFF1E9EC;
    private static final int DIM = 0xFFAB969D;

    public enum Element {
        WATERMARK(0.01f, 0.02f), ARRAYLIST(0.99f, 0.02f), INFO(0.01f, 0.98f), KEYSTROKES(0.01f, 0.45f),
        ARMOR(0.72f, 0.98f), POTIONS(0.99f, 0.6f), TARGET(0.62f, 0.62f);

        final float x;
        final float y;

        Element(float x, float y) {
            this.x = x;
            this.y = y;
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
            };
        }
    }

    /** Положение и размер элемента на экране в последнем кадре. */
    public record Bounds(int x, int y, int w, int h) {}

    private static final ArrayDeque<Long> LEFT_CLICKS = new ArrayDeque<>();
    private static final ArrayDeque<Long> RIGHT_CLICKS = new ArrayDeque<>();
    private static boolean wasLeft;
    private static boolean wasRight;
    private static float shownHealth = 1f;
    private static LivingEntity shownTarget;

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
        HudElementRegistry.addLast(Identifier.of(ShoulderDragonClient.MOD_ID, "hud"), (context, tickCounter) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null || client.options.hudHidden || client.getDebugHud().shouldShowDebugHud()) return;
            countClicks(client);
            if (client.currentScreen instanceof DragonScreen || client.currentScreen instanceof HudEditScreen) return;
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
        return switch (element) {
            case WATERMARK -> watermark(context, element);
            case ARRAYLIST -> arrayList(context, element, preview);
            case INFO -> info(context, element);
            case KEYSTROKES -> keystrokes(context, element);
            case ARMOR -> armor(context, element, preview);
            case POTIONS -> potions(context, element, preview);
            case TARGET -> target(context, element, preview);
        };
    }

    private static Bounds place(DrawContext context, Element element, int w, int h) {
        float[] at = DragonConfig.get().hudPos.get(element.name());
        float fx = at == null || at.length < 2 ? element.x : at[0];
        float fy = at == null || at.length < 2 ? element.y : at[1];
        return new Bounds(Math.round(fx * (context.getScaledWindowWidth() - w)),
                Math.round(fy * (context.getScaledWindowHeight() - h)), w, h);
    }

    private static void panel(DrawContext context, int x, int y, int w, int h) {
        Ui.round(context, x - 1, y - 1, w + 2, h + 2, 7, Shapes.alpha(DragonConfig.get().accentColor(), 0.22f));
        Ui.round(context, x, y, w, h, 6, BACK);
    }

    private static int ping(MinecraftClient client) {
        if (client.getNetworkHandler() == null) return 0;
        PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
        return entry == null ? 0 : entry.getLatency();
    }

    private static Bounds watermark(DrawContext context, Element element) {
        MinecraftClient client = MinecraftClient.getInstance();
        String title = "Dragon Visuals";
        String rest = client.getCurrentFps() + " fps   " + ping(client) + " ms";
        int w = 26 + Fonts.boldWidth(title) + 14 + Fonts.width(rest) + 8;
        Bounds b = place(context, element, w, 18);
        panel(context, b.x, b.y, w, 18);
        int accent = DragonConfig.get().accentColor();
        Ui.icon(context, DragonScreen.LOGO, b.x + 8, b.y + 5, accent);
        Fonts.drawBold(context, title, b.x + 22, b.y + 5, accent);
        int split = b.x + 22 + Fonts.boldWidth(title) + 7;
        context.fill(split, b.y + 4, split + 1, b.y + 14, 0x40FFFFFF);
        Fonts.draw(context, rest, split + 8, b.y + 5, TEXT);
        return b;
    }

    private static Bounds arrayList(DrawContext context, Element element, boolean preview) {
        DragonConfig c = DragonConfig.get();
        boolean[] on = {c.enabled, c.chinaHat, c.targetEsp, c.blockOverlay, c.hitBubble, c.jumpCircles,
                c.fullBright, c.crosshair};
        String[] keys = {"dragon", "chinahat", "targetesp", "blockoverlay", "hitbubble", "jumpcircles",
                "fullbright", "crosshair"};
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
            context.fill(x, y, x + rowW, y + 13, BACK);
            int bar = rightSide ? x + rowW - 2 : x;
            context.fill(bar, y, bar + 2, y + 13, c.accentColor());
            Fonts.draw(context, name, x + 6, y + 3, TEXT);
            y += 13;
        }
        return b;
    }

    private static Bounds info(DrawContext context, Element element) {
        MinecraftClient client = MinecraftClient.getInstance();
        double dx = client.player.getX() - client.player.lastX;
        double dz = client.player.getZ() - client.player.lastZ;
        String[][] rows = {
                {"XYZ", client.player.getBlockX() + "  " + client.player.getBlockY() + "  " + client.player.getBlockZ()},
                {"BPS", String.format(Locale.ROOT, "%.2f", Math.sqrt(dx * dx + dz * dz) * 20)}
        };
        int w = 0;
        for (String[] row : rows) w = Math.max(w, Fonts.boldWidth(row[0]) + Fonts.width(row[1]) + 22);
        Bounds b = place(context, element, w, 30);
        panel(context, b.x, b.y, w, 30);
        for (int i = 0; i < rows.length; i++) {
            Fonts.drawBold(context, rows[i][0], b.x + 8, b.y + 5 + i * 12, DragonConfig.get().accentColor());
            Fonts.draw(context, rows[i][1], b.x + 14 + Fonts.boldWidth(rows[i][0]), b.y + 5 + i * 12, TEXT);
        }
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
        Ui.round(context, x, y, w, h, 5, down ? Shapes.alpha(DragonConfig.get().accentColor(), 0.85f) : BACK);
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
        List<String[]> rows = new ArrayList<>();
        for (StatusEffectInstance effect : client.player.getStatusEffects()) {
            if (!effect.shouldShowIcon()) continue;
            String name = effect.getEffectType().value().getName().getString();
            if (effect.getAmplifier() > 0) name += " " + (effect.getAmplifier() + 1);
            int seconds = effect.getDuration() / 20;
            String time = effect.isInfinite() ? "∞" : String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
            rows.add(new String[] {name, time});
        }
        if (rows.isEmpty()) {
            if (!preview) return null;
            rows.add(new String[] {Fonts.tr("module.potions"), "0:30"});
        }
        int w = 90;
        for (String[] row : rows) w = Math.max(w, Fonts.width(row[0]) + Fonts.width(row[1]) + 26);
        int h = rows.size() * 12 + 8;
        Bounds b = place(context, element, w, h);
        panel(context, b.x, b.y, w, h);
        for (int i = 0; i < rows.size(); i++) {
            Fonts.draw(context, rows.get(i)[0], b.x + 8, b.y + 5 + i * 12, TEXT);
            Fonts.draw(context, rows.get(i)[1], b.x + w - 8 - Fonts.width(rows.get(i)[1]), b.y + 5 + i * 12, DIM);
        }
        return b;
    }

    private static Bounds target(DrawContext context, Element element, boolean preview) {
        LivingEntity target = Targets.get();
        if (target == null && !preview) return null;
        String name = target == null ? "Zombie" : target.getName().getString();
        float max = target == null ? 20f : Math.max(1f, target.getMaxHealth());
        float health = target == null ? 14f : target.getHealth() + target.getAbsorptionAmount();
        float part = MathHelper.clamp(health / max, 0f, 1f);
        // полоска плавно догоняет настоящее здоровье
        if (target != shownTarget) shownHealth = part;
        shownTarget = target;
        shownHealth = MathHelper.lerp(0.12f, shownHealth, part);

        int w = Math.max(130, Fonts.boldWidth(name) + 52);
        Bounds b = place(context, element, w, 36);
        panel(context, b.x, b.y, w, 36);
        int accent = DragonConfig.get().accentColor();
        boolean hurt = target != null && target.hurtTime > 0;
        Ui.round(context, b.x + 5, b.y + 5, 26, 26, 7, hurt ? 0xFFD0404A : Shapes.alpha(accent, 0.45f));
        String letter = name.isEmpty() ? "?" : name.substring(0, name.offsetByCodePoints(0, 1));
        Fonts.drawBold(context, letter, b.x + 18 - Fonts.boldWidth(letter) / 2, b.y + 14, 0xFFFFFFFF);
        Fonts.drawBold(context, name, b.x + 37, b.y + 6, TEXT);
        Fonts.draw(context, String.format(Locale.ROOT, "%.1f HP", health), b.x + 37, b.y + 17, DIM);
        Ui.round(context, b.x + 37, b.y + 29, w - 43, 3, 1, 0x40FFFFFF);
        Ui.round(context, b.x + 37, b.y + 29, Math.max(1, Math.round((w - 43) * shownHealth)), 3, 1, accent);
        return b;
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
