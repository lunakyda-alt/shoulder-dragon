package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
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
    private static final int BACK = 0xD0181114;
    private static final int TEXT = 0xFFF1E9EC;
    private static final int DIM = 0xFFAB969D;

    public enum Element {
        WATERMARK(0.01f, 0.02f), ARRAYLIST(0.99f, 0.02f), INFO(0.01f, 0.98f), KEYSTROKES(0.01f, 0.45f),
        ARMOR(0.72f, 0.98f), POTIONS(0.99f, 0.6f), TARGET(0.62f, 0.62f), COOLDOWNS(0.3f, 0.72f);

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
                case COOLDOWNS -> c.cooldowns;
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
        return switch (element) {
            case WATERMARK -> watermark(context, element);
            case ARRAYLIST -> arrayList(context, element, preview);
            case INFO -> info(context, element);
            case KEYSTROKES -> keystrokes(context, element);
            case ARMOR -> armor(context, element, preview);
            case POTIONS -> potions(context, element, preview);
            case TARGET -> target(context, element, preview);
            case COOLDOWNS -> cooldowns(context, element, preview);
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
        Ui.icon(context, Ui.WING, b.x + 7, b.y + 3, 12, 1.5f, accent);
        Fonts.drawBold(context, title, b.x + 22, b.y + 5, accent);
        int split = b.x + 22 + Fonts.boldWidth(title) + 7;
        context.fill(split, b.y + 4, split + 1, b.y + 14, 0x40FFFFFF);
        Fonts.draw(context, rest, split + 8, b.y + 5, TEXT);
        return b;
    }

    private static Bounds arrayList(DrawContext context, Element element, boolean preview) {
        DragonConfig c = DragonConfig.get();
        boolean[] on = {c.enabled, c.chinaHat, c.targetEsp, c.blockOverlay, c.hitBubble, c.jumpCircles,
                c.fullBright, c.crosshair, c.ambience, c.nametags, c.noFriendDamage};
        String[] keys = {"dragon", "chinahat", "targetesp", "blockoverlay", "hitbubble", "jumpcircles",
                "fullbright", "crosshair", "ambience", "nametags", "nofriend"};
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

    /** Значок предмета в уменьшенном размере. */
    static void item(DrawContext context, ItemStack stack, int x, int y, float scale) {
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(x, y);
        context.getMatrices().scale(scale, scale);
        context.drawItem(stack, 0, 0);
        context.getMatrices().popMatrix();
    }

    private static Bounds target(DrawContext context, Element element, boolean preview) {
        MinecraftClient client = MinecraftClient.getInstance();
        LivingEntity target = Targets.get();
        if (target == null && !preview) return null;
        boolean hidden = target != null && target.isInvisible();
        // на FunTime по невидимым панель не показывается совсем
        if (hidden && !preview && Friends.onFunTime()) return null;

        String name = hidden ? "???" : target == null ? client.player.getName().getString()
                : target.getName().getString();
        float max = target == null ? 20f : Math.max(1f, target.getMaxHealth());
        float health = target == null ? 24f : target.getHealth() + target.getAbsorptionAmount();
        String number = hidden ? "?" : String.valueOf((int) Math.ceil(health));
        LivingEntity wearer = target == null ? client.player : target;

        List<ItemStack> armor = new ArrayList<>();
        List<ItemStack> hands = new ArrayList<>();
        if (!hidden) {
            for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                ItemStack stack = wearer.getEquippedStack(slot);
                if (!stack.isEmpty()) armor.add(stack);
            }
            for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND}) {
                ItemStack stack = wearer.getEquippedStack(slot);
                if (!stack.isEmpty()) hands.add(stack);
            }
        }

        int w = Math.max(156, Fonts.boldWidth(name) + 90);
        Bounds b = place(context, element, w, 40);
        int alpha = hidden ? 0x80000000 : 0xFF000000;
        // тёплая полупрозрачная панель; у невидимки ещё прозрачнее
        Ui.round(context, b.x, b.y, w, 40, 8, hidden ? 0x503E3320 : 0xC4463A24);
        Ui.round(context, b.x + 1, b.y + 1, w - 2, 1, 0, hidden ? 0x10FFFFFF : 0x22FFFFFF);

        if (!hidden && wearer instanceof AbstractClientPlayerEntity player) {
            PlayerSkinDrawer.draw(context, player.getSkin(), b.x + 4, b.y + 4, 32, -1);
        } else {
            Ui.round(context, b.x + 4, b.y + 4, 32, 32, 6, alpha | 0x2E2A24);
            String letter = hidden ? "?" : name.substring(0, name.offsetByCodePoints(0, 1));
            Fonts.drawBold(context, letter, b.x + 20 - Fonts.boldWidth(letter) / 2, b.y + 16, alpha | 0xFFFFFF);
        }
        if (target != null && target.hurtTime > 0) Ui.round(context, b.x + 4, b.y + 4, 32, 32, 6, 0x70FF3040);

        Fonts.drawBold(context, name, b.x + 42, b.y + 7, alpha | 0xFFFFFF);
        for (int i = 0; i < 4; i++) {
            int x = b.x + 42 + i * 15;
            Ui.round(context, x, b.y + 21, 13, 13, 3, hidden ? 0x20000000 : 0x40000000);
            if (i < armor.size()) item(context, armor.get(i), x + 1, b.y + 22, 0.7f);
        }

        // здоровье в цветной «таблетке» справа сверху
        float part = health / max;
        int tone = hidden ? 0x808080 : part > 0.5f ? 0x3FBF5A : part > 0.25f ? 0xD9A32B : 0xD9434F;
        int pill = Fonts.boldWidth(number) + 19;
        Ui.round(context, b.x + w - pill - 5, b.y + 5, pill, 14, 5, (hidden ? 0x60000000 : 0xD0000000) | tone);
        Fonts.drawBold(context, number, b.x + w - pill - 1, b.y + 8, alpha | 0xFFFFFF);
        Ui.icon(context, Ui.OUTLINE_HEART, b.x + w - 17, b.y + 7, 10, 1.7f, alpha | 0xFFFFFF);
        for (int i = 0; i < hands.size(); i++) item(context, hands.get(i), b.x + w - 18 - i * 14, b.y + 22, 0.8f);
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

        List<Object[]> rows = new ArrayList<>();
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
            String left = seen[2] > 0 ? String.format(Locale.ROOT, "%.1f s", progress / seen[2] / 20f) : "...";
            rows.add(new Object[] {stack, stack.getName().getString(), left, progress});
        }

        int w = 112;
        for (Object[] row : rows) w = Math.max(w, Fonts.width((String) row[1]) + 70);
        int h = Math.max(1, rows.size()) * 19 + 6;
        Bounds b = place(context, element, w, h);
        panel(context, b.x, b.y, w, h);
        if (rows.isEmpty()) Fonts.draw(context, Fonts.tr("module.cooldowns"), b.x + 8, b.y + 9, DIM);
        int accent = DragonConfig.get().accentColor();
        for (int i = 0; i < rows.size(); i++) {
            Object[] row = rows.get(i);
            int y = b.y + 4 + i * 19;
            item(context, (ItemStack) row[0], b.x + 5, y + 1, 0.9f);
            Fonts.draw(context, (String) row[1], b.x + 24, y + 2, TEXT);
            String left = (String) row[2];
            Fonts.drawBold(context, left, b.x + w - 8 - Fonts.boldWidth(left), y + 2, accent);
            Ui.round(context, b.x + 24, y + 14, w - 32, 2, 1, 0x40FFFFFF);
            Ui.round(context, b.x + 24, y + 14, Math.max(1, Math.round((w - 32) * (float) row[3])), 2, 1, accent);
        }
        return b;
    }

    /** Иней по краям и лёгкий оттенок экрана. */
    private static void overlays(DrawContext context) {
        DragonConfig c = DragonConfig.get();
        if (!c.ambience) return;
        int w = context.getScaledWindowWidth(), h = context.getScaledWindowHeight();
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
