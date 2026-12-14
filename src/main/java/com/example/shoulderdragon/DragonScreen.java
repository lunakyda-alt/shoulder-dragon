package com.example.shoulderdragon;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Меню визуального мода: категории слева, цвет темы и поиск сверху, карточки функций. */
public class DragonScreen extends Screen {
    private static final int CARD_H = 28;
    private static final int GAP = 5;
    private static final int ROW_H = 22;

    // 0 косметика, 1 мир, 2 экран, 3 бой, 4 настройки
    private static final float[][] ICONS = {Ui.SPARKLE, Ui.MOUNTAIN, Ui.SCREEN, Ui.SHIELD, Ui.GEAR};
    private static final String[] NAMES = {"cosmetic", "world", "screen", "combat", "settings"};
    private static final int CATEGORIES = 5;
    private static final int SIDE_W = 92;

    /** Настройка на странице функции. slider == null: кнопка с вариантами. */
    private record Option(String key, Supplier<Text> value, Runnable click, Slider slider) {}

    private record Slider(int min, int max, IntSupplier get, IntConsumer set) {}

    private record Module(String key, int category, BooleanSupplier on, Runnable toggle, List<Option> options) {}
    // модуль без переключателя (on == null) это кнопка

    private final List<Module> modules = new ArrayList<>();
    private static int category = 1;
    private Module opened;
    private Option dragging;
    private int scroll;
    private int optionScroll;
    private TextInput search;
    private TextInput name;
    private TextInput phrase;
    private TextInput clan;
    private Module dropdown;
    private String query = "";

    public DragonScreen() {
        super(Fonts.regular("Dragon Visuals"));
        buildModules();
        search = new TextInput(Fonts.tr("search"), "", text -> {
            query = text;
            scroll = 0;
            if (!text.isEmpty()) opened = null;
        });
        DragonConfig c = DragonConfig.get();
        name = new TextInput(Fonts.tr("name"), c.name, text -> c.name = text);
        phrase = new TextInput(Fonts.tr("phrase_hint"), c.customPhrase, text -> c.customPhrase = text);
        clan = new TextInput(Fonts.tr("clan_hint"), c.clanTag, text -> c.clanTag = text);
    }

    // ---------- содержимое ----------

    private static Text tr(String key, Object... args) {
        return Text.translatable("screen.shoulderdragon." + key, args);
    }

    private static <E extends Enum<E>> Option choice(String key, String group, Supplier<E> get, Consumer<E> set) {
        return new Option(key,
                () -> tr(group + "." + get.get().name().toLowerCase(Locale.ROOT)),
                () -> {
                    E[] all = get.get().getDeclaringClass().getEnumConstants();
                    set.accept(all[(get.get().ordinal() + 1) % all.length]);
                }, null);
    }

    private static Option flag(String key, BooleanSupplier get, Consumer<Boolean> set) {
        return new Option(key, () -> Text.translatable(get.getAsBoolean() ? "options.on" : "options.off"),
                () -> set.accept(!get.getAsBoolean()), null);
    }

    private static Option slider(String key, int min, int max, IntSupplier get, IntConsumer set) {
        return new Option(key, () -> Text.literal(String.valueOf(get.getAsInt())), () -> { },
                new Slider(min, max, get, set));
    }

    private void module(String key, int cat, BooleanSupplier on, Consumer<Boolean> set, Option... options) {
        modules.add(new Module(key, cat, on, () -> set.accept(!on.getAsBoolean()), List.of(options)));
    }

    private void buildModules() {
        DragonConfig c = DragonConfig.get();
        module("dragon", 0, () -> c.enabled, v -> c.enabled = v,
                choice("color", "color", () -> c.color, v -> c.color = v),
                choice("eyes", "eyes", () -> c.eyes, v -> c.eyes = v),
                choice("hat", "hat", () -> c.hat, v -> c.hat = v),
                choice("neck", "neck", () -> c.neck, v -> c.neck = v),
                flag("glasses", () -> c.glasses, v -> c.glasses = v),
                choice("place", "place", () -> c.place, v -> c.place = v),
                new Option("side", () -> tr(c.leftShoulder ? "side.left" : "side.right"),
                        () -> c.leftShoulder = !c.leftShoulder, null),
                slider("size", 50, 200, () -> Math.round(c.size * 100), v -> c.size = v / 100f),
                slider("up", -4, 8, () -> c.offsetUp, v -> c.offsetUp = v),
                slider("out", -4, 4, () -> c.offsetOut, v -> c.offsetOut = v),
                slider("forward", -4, 4, () -> c.offsetForward, v -> c.offsetForward = v),
                flag("two", () -> c.twoDragons, v -> c.twoDragons = v),
                choice("color2", "color", () -> c.secondColor, v -> c.secondColor = v),
                flag("autofly", () -> c.autoFly, v -> c.autoFly = v),
                flag("sleep", () -> c.sleep, v -> c.sleep = v),
                flag("particles", () -> c.particles, v -> c.particles = v),
                flag("breath", () -> c.breath, v -> c.breath = v),
                flag("sounds", () -> c.sounds, v -> c.sounds = v));
        module("chinahat", 0, () -> c.chinaHat, v -> c.chinaHat = v);
        module("targetesp", 1, () -> c.targetEsp, v -> c.targetEsp = v,
                choice("espmode", "espmode", () -> c.marker, v -> c.marker = v));
        module("ambience", 1, () -> c.ambience, v -> c.ambience = v);
        module("emotes", 0, () -> c.phrases, v -> c.phrases = v,
                choice("emote", "emote", () -> c.emote, v -> c.emote = v),
                flag("phrases", () -> c.phrases, v -> c.phrases = v));
        module("cooldowns", 0, () -> c.cooldowns, v -> c.cooldowns = v);
        module("killeffect", 0, () -> c.killEffect != DragonConfig.KillEffect.OFF,
                v -> c.killEffect = v ? DragonConfig.KillEffect.DRAGON : DragonConfig.KillEffect.OFF,
                choice("killmode", "killmode", () -> c.killEffect, v -> c.killEffect = v));
        module("nametags", 2, () -> c.nametags, v -> c.nametags = v);
        module("nofriend", 3, () -> c.noFriendDamage, v -> c.noFriendDamage = v,
                flag("team", () -> c.protectTeam, v -> c.protectTeam = v),
                new Option("friends", () -> Fonts.regular(String.valueOf(c.friends.size())), () -> { }, null),
                new Option("clearfriends", () -> Fonts.regular("x"), c.friends::clear, null));
        module("blockoverlay", 1, () -> c.blockOverlay, v -> c.blockOverlay = v,
                flag("blockfill", () -> c.blockFill, v -> c.blockFill = v));
        module("hitbubble", 1, () -> c.hitBubble, v -> c.hitBubble = v);
        module("jumpcircles", 1, () -> c.jumpCircles, v -> c.jumpCircles = v);
        module("fullbright", 1, () -> c.fullBright, v -> c.fullBright = v);
        module("crosshair", 2, () -> c.crosshair, v -> c.crosshair = v,
                choice("style", "style", () -> c.crosshairStyle, v -> c.crosshairStyle = v),
                slider("crosshairsize", 2, 12, () -> c.crosshairSize, v -> c.crosshairSize = v));
        module("watermark", 2, () -> c.watermark, v -> c.watermark = v);
        module("arraylist", 2, () -> c.arrayList, v -> c.arrayList = v);
        module("infohud", 2, () -> c.infoHud, v -> c.infoHud = v);
        module("keystrokes", 2, () -> c.keystrokes, v -> c.keystrokes = v);
        module("armor", 2, () -> c.armorHud, v -> c.armorHud = v);
        module("potions", 2, () -> c.potionHud, v -> c.potionHud = v);
        module("targethud", 2, () -> c.targetHud, v -> c.targetHud = v);
        modules.add(new Module("testplayer", 4, TestDummy::enabled, TestDummy::toggle, List.of()));
        modules.add(new Module("edithud", 4, null, () -> {
            if (client != null) client.setScreen(new HudEditScreen());
        }, List.of()));
        modules.add(new Module("resethud", 4, null, () -> {
            c.hudPos.clear();
            DragonConfig.save();
        }, List.of()));
    }

    // ---------- размеры ----------

    private int panelW() { return Math.min(470, width - 8); }
    private int panelH() { return Math.min(264, height - 8); }
    private int left() { return (width - panelW()) / 2; }
    private int top() { return (height - panelH()) / 2; }
    private int contentX() { return left() + SIDE_W; }
    private int contentY() { return top() + 34; }
    private int contentW() { return panelW() - SIDE_W - 8; }
    private int contentH() { return panelH() - 40; }
    private int cardW() { return (contentW() - GAP) / 2; }
    private int previewW() { return 92; }
    private int optionW() { return contentW() - previewW() - GAP; }
    private int accentX(int i) { return left() + panelW() - 12 - (DragonConfig.ACCENTS.length - 1 - i) * 17 - 6; }

    /** Мир, экран и бой сверху; косметика и настройки прижаты к низу. */
    private int categoryY(int i) {
        return switch (i) {
            case 0 -> top() + panelH() - 50;
            case 4 -> top() + panelH() - 27;
            default -> top() + 37 + (i - 1) * 23;
        };
    }

    private List<Module> visible() {
        String q = query.trim().toLowerCase(Locale.ROOT);
        return modules.stream().filter(m -> q.isEmpty()
                ? m.category() == category
                : tr("module." + m.key()).getString().toLowerCase(Locale.ROOT).contains(q)).toList();
    }

    // ---------- рисование ----------

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        DragonConfig config = DragonConfig.get();
        int accent = config.accentColor();
        int x = left(), y = top();

        Ui.round(context, x - 1, y - 1, panelW() + 2, panelH() + 2, 13, Shapes.alpha(accent, 0.25f));
        Ui.round(context, x, y, panelW(), panelH(), 12, 0xF4231619);

        // боковая колонка: основные разделы сверху, MISC внизу
        Ui.icon(context, Ui.WING, x + 10, y + 7, 18, 1.3f, accent);
        Fonts.drawBold(context, "Dragon", x + 33, y + 12, 0xFFF1E9EC);
        context.fill(x + 9, y + 30, x + SIDE_W - 9, y + 31, 0x40FFFFFF);
        Fonts.draw(context, "MISC", x + 12, categoryY(0) - 12, 0xFF8F7C82);
        for (int i = 0; i < CATEGORIES; i++) {
            int by = categoryY(i);
            boolean active = category == i && query.isEmpty();
            Ui.round(context, x + 7, by, SIDE_W - 14, 20, 7, active ? Shapes.alpha(accent, 0.55f) : 0x18FF8090);
            Ui.icon(context, ICONS[i], x + 12, by + 4, 12, 1.5f, active ? 0xFFFFFFFF : accent);
            Fonts.draw(context, Fonts.tr("category." + NAMES[i]), x + 29, by + 6, active ? 0xFFFFFFFF : 0xFFC9B4BA);
        }

        // поиск и цвета темы
        int searchW = Math.max(40, accentX(0) - contentX() - 22);
        Ui.round(context, contentX(), y + 9, searchW, 18, 6, 0x30FFFFFF);
        Ui.circle(context, contentX() + 8, y + 17, 3, 0x90FFFFFF);
        Ui.circle(context, contentX() + 8, y + 17, 2, 0xFF332529);
        for (int i = 0; i < DragonConfig.ACCENTS.length; i++) {
            if (i == config.accent) Ui.circle(context, accentX(i), y + 18, 8, Shapes.alpha(DragonConfig.ACCENTS[i], 0.45f));
            Ui.circle(context, accentX(i), y + 18, 5, DragonConfig.ACCENTS[i]);
        }

        search.draw(context, contentX() + 16, y + 14, searchW - 20);
        if (opened == null) {
            cards(context, mouseX, mouseY, accent);
        } else {
            settings(context, mouseX, mouseY, delta, accent);
        }
    }

    private void cards(DrawContext context, int mouseX, int mouseY, int accent) {
        List<Module> list = visible();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, (list.size() + 1) / 2 * (CARD_H + GAP) - GAP - contentH())));
        context.enableScissor(contentX(), contentY(), contentX() + contentW(), contentY() + contentH());
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            int cx = contentX() + (i % 2) * (cardW() + GAP);
            int cy = contentY() + (i / 2) * (CARD_H + GAP) - scroll;
            boolean hover = inside(mouseX, mouseY, cx, cy, cardW(), CARD_H);
            Ui.round(context, cx, cy, cardW(), CARD_H, 8, hover ? 0xFF3A252A : 0xFF301E22);
            Fonts.draw(context, Fonts.tr("module." + m.key()), cx + 10, cy + 10, 0xFFE8DADD);
            if (!m.options().isEmpty() || m.key().equals("ambience")) {
                // три точки: открыть настройки
                for (int d = 0; d < 3; d++) Ui.circle(context, cx + cardW() - 46, cy + 9 + d * 5, 1.4f, 0xFFB89AA0);
            }
            if (m.on() == null) {
                Fonts.drawBold(context, ">", cx + cardW() - 20, cy + 10, accent);
            } else {
                toggle(context, cx + cardW() - 34, cy + 8, m.on().getAsBoolean(), accent);
            }
        }
        context.disableScissor();
        int[] at = dropdownAt();
        if (at != null) {
            boolean hover = inside(mouseX, mouseY, at[0], at[1], 110, 20);
            Ui.round(context, at[0] - 1, at[1] - 1, 112, 22, 8, Shapes.alpha(accent, 0.6f));
            Ui.round(context, at[0], at[1], 110, 20, 7, hover ? 0xFF4A2E34 : 0xFF2A1A1E);
            Fonts.draw(context, Fonts.tr("open_window"), at[0] + 10, at[1] + 6, 0xFFF1E9EC);
        }
    }

    /** Где рисовать выпавший пункт: сразу под карточкой. */
    private int[] dropdownAt() {
        int i = dropdown == null || opened != null ? -1 : visible().indexOf(dropdown);
        if (i < 0) return null;
        return new int[] {contentX() + (i % 2) * (cardW() + GAP) + cardW() - 112,
                contentY() + (i / 2) * (CARD_H + GAP) - scroll + CARD_H + 2};
    }

    private void toggle(DrawContext context, int x, int y, boolean on, int accent) {
        if (on) Ui.round(context, x - 2, y - 2, 28, 16, 8, Shapes.alpha(accent, 0.3f));
        Ui.round(context, x, y, 24, 12, 6, on ? accent : 0xFF4A383D);
        Ui.circle(context, on ? x + 18 : x + 6, y + 6, 5, on ? 0xFFE8E4F0 : 0xFF9A868B);
    }

    private void settings(DrawContext context, int mouseX, int mouseY, float delta, int accent) {
        int x = contentX(), y = contentY(), w = optionW();
        Ui.round(context, x, y, w, 18, 6, Shapes.alpha(accent, 0.35f));
        Fonts.drawBold(context, "<", x + 8, y + 5, 0xFFFFFFFF);
        Fonts.drawBold(context, Fonts.tr("module." + opened.key()), x + 20, y + 5, 0xFFFFFFFF);

        TextInput field = field();
        int listY = y + 22;
        int listH = contentH() - 22 - (field != null ? 22 : 0);
        optionScroll = Math.max(0, Math.min(optionScroll, Math.max(0, opened.options().size() * ROW_H - listH)));
        context.enableScissor(x, listY, x + w, listY + listH);
        int row = listY - optionScroll;
        for (Option o : opened.options()) {
            Ui.round(context, x, row, w, ROW_H - 3, 6, 0xFF301E22);
            Fonts.draw(context, Fonts.tr("option." + o.key()), x + 8, row + 6, 0xFFE8DADD);
            if (o.slider() == null) {
                String value = o.value().get().getString();
                int vw = Fonts.width(value) + 14;
                Ui.round(context, x + w - vw - 4, row + 3, vw, 13, 6, Shapes.alpha(accent, 0.45f));
                Fonts.draw(context, value, x + w - vw + 3, row + 6, 0xFFFFFFFF);
            } else {
                Slider s = o.slider();
                int bx = x + w - 92;
                float part = (s.get().getAsInt() - s.min()) / (float) (s.max() - s.min());
                Fonts.draw(context, o.value().get().getString(), bx - 22, row + 6, 0xFFB89AA0);
                Ui.round(context, bx, row + 7, 84, 5, 2, 0xFF4A383D);
                Ui.round(context, bx, row + 7, Math.max(5, Math.round(84 * part)), 5, 2, accent);
                Ui.circle(context, bx + Math.round(84 * part), row + 9, 5, 0xFFF0EAF2);
            }
            row += ROW_H;
        }
        context.disableScissor();

        if (field != null) {
            int ny = y + contentH() - 18;
            Ui.round(context, x, ny, w, 18, 6, 0x30FFFFFF);
            field.draw(context, x + 8, ny + 5, w - 16);
        }
        if (opened.key().equals("nofriend")) {
            Fonts.draw(context, Fonts.tr("friend_hint"), x + 6, y + contentH() - 34, 0xFF8F7C82);
        }

        int px = x + w + GAP;
        Ui.round(context, px, y, previewW(), contentH(), 8, 0x50000000);
        if (client != null && client.player != null) {
            InventoryScreen.drawEntity(context, px, y, px + previewW(), y + contentH(),
                    Math.min(58, contentH() / 3), 0.0625f, mouseX, mouseY, client.player);
        }
    }

    // ---------- управление ----------

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        DragonConfig config = DragonConfig.get();
        search.focused = inside(mx, my, contentX(), top() + 9, Math.max(40, accentX(0) - contentX() - 22), 18);
        boolean onField = inside(mx, my, contentX(), contentY() + contentH() - 18, optionW(), 18);
        for (TextInput input : new TextInput[] {name, phrase, clan}) input.focused = input == field() && onField;
        if (search.focused || (field() != null && onField)) return true;

        if (dropdown != null) {
            int[] at = dropdownAt();
            dropdown = null;
            if (at != null && inside(mx, my, at[0], at[1], 110, 20)) {
                if (client != null) client.setScreen(new AmbienceScreen());
                return true;
            }
        }
        for (int i = 0; i < CATEGORIES; i++) {
            if (inside(mx, my, left() + 7, categoryY(i), SIDE_W - 14, 20)) {
                category = i;
                opened = null;
                scroll = 0;
                search.text = "";
                query = "";
                return true;
            }
        }
        for (int i = 0; i < DragonConfig.ACCENTS.length; i++) {
            if (inside(mx, my, accentX(i) - 8, top() + 10, 16, 16)) {
                config.accent = i;
                return true;
            }
        }
        if (inside(mx, my, contentX(), contentY(), contentW(), contentH())) {
            if (opened == null) {
                List<Module> list = visible();
                for (int i = 0; i < list.size(); i++) {
                    Module m = list.get(i);
                    int cx = contentX() + (i % 2) * (cardW() + GAP);
                    int cy = contentY() + (i / 2) * (CARD_H + GAP) - scroll;
                    if (!inside(mx, my, cx, cy, cardW(), CARD_H)) continue;
                    boolean onDots = mx >= cx + cardW() - 54 && mx < cx + cardW() - 38;
                    // у атмосферы по правому клику выпадает пункт «открыть окно»
                    if (m.key().equals("ambience") && (onDots || click.button() == 1)) {
                        dropdown = m;
                        return true;
                    }
                    if (!m.options().isEmpty() && (onDots || click.button() == 1)) {
                        opened = m;
                        optionScroll = 0;
                    } else {
                        m.toggle().run();
                    }
                    return true;
                }
            } else {
                if (inside(mx, my, contentX(), contentY(), optionW(), 18)) {
                    opened = null;
                    return true;
                }
                int listY = contentY() + 22;
                int listH = contentH() - 22 - (field() != null ? 22 : 0);
                if (inside(mx, my, contentX(), listY, optionW(), listH)) {
                    int index = (int) (my - listY + optionScroll) / ROW_H;
                    if (index >= 0 && index < opened.options().size()) {
                        Option o = opened.options().get(index);
                        if (o.slider() == null) {
                            o.click().run();
                        } else {
                            dragging = o;
                            drag(mx);
                        }
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    private TextInput field() {
        if (opened == null) return null;
        return switch (opened.key()) {
            case "dragon" -> name;
            case "emotes" -> phrase;
            case "nofriend" -> clan;
            default -> null;
        };
    }

    private void drag(double mouseX) {
        Slider s = dragging.slider();
        double part = Math.max(0, Math.min(1, (mouseX - (contentX() + optionW() - 92)) / 84.0));
        s.set().accept((int) Math.round(s.min() + part * (s.max() - s.min())));
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        if (dragging != null) {
            drag(click.x());
            return true;
        }
        return super.mouseDragged(click, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        dragging = null;
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (opened == null) {
            scroll -= (int) (vertical * 18);
        } else {
            optionScroll -= (int) (vertical * 18);
        }
        return true;
    }

    @Override
    public boolean charTyped(CharInput input) {
        return search.type(input) || name.type(input) || phrase.type(input) || clan.type(input)
                || super.charTyped(input);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        return search.key(input) || name.key(input) || phrase.key(input) || clan.key(input)
                || super.keyPressed(input);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void removed() {
        DragonConfig.save();
    }
}
