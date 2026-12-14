package com.example.shoulderdragon;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Меню: разделы слева, поиск и цвета сверху, карточки в две колонки.
 * Настройки раскрываются прямо внутри карточки, звёздочка добавляет в избранное.
 */
public class DragonScreen extends Screen {
    private static final int HEAD_H = 24;
    private static final int ROW_H = 18;
    private static final int GAP = 6;
    private static final int SIDE_W = 100;
    private static final int FAVORITES = 5;

    // 0 косметика, 1 мир, 2 экран, 3 бой, 4 настройки, 5 избранное
    private static final float[][] ICONS = {Ui.SPARKLE, Ui.MOUNTAIN, Ui.SCREEN, Ui.SHIELD, Ui.GEAR, Ui.STAR};
    private static final String[] NAMES = {"cosmetic", "world", "screen", "combat", "settings", "favorites"};

    /** Настройка внутри карточки. slider == null: кнопка с вариантами. */
    private record Option(String key, Supplier<Text> value, Runnable click, Slider slider) {}

    private record Slider(int min, int max, IntSupplier get, IntConsumer set) {}

    /** on == null: это просто кнопка. */
    private record Module(String key, int category, BooleanSupplier on, Runnable toggle, List<Option> options) {}

    /** Нарисованная карточка в текущем кадре. */
    private record Card(Module module, int x, int y, int w, int h) {}

    private static int category = 1;
    private static final Set<String> EXPANDED = new HashSet<>();

    private final List<Module> modules = new ArrayList<>();
    private final Map<String, TextInput> fields = new HashMap<>();
    private final Map<String, Float> switches = new HashMap<>();
    private final TextInput search;
    private Option dragging;
    private int draggingX;
    private int draggingW;
    private int scroll;
    private int contentHeight;
    private String query = "";

    public DragonScreen() {
        super(Fonts.regular("Dragon Visuals"));
        buildModules();
        search = new TextInput(Fonts.tr("search"), "", text -> {
            query = text;
            scroll = 0;
        });
        DragonConfig c = DragonConfig.get();
        fields.put("dragon", new TextInput(Fonts.tr("name"), c.name, text -> c.name = text));
        fields.put("emotes", new TextInput(Fonts.tr("phrase_hint"), c.customPhrase, text -> c.customPhrase = text));
        fields.put("nofriend", new TextInput(Fonts.tr("clan_hint"), c.clanTag, text -> c.clanTag = text));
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
        module("emotes", 0, () -> c.phrases, v -> c.phrases = v,
                choice("emote", "emote", () -> c.emote, v -> c.emote = v));
        module("killeffect", 0, () -> c.killEffect != DragonConfig.KillEffect.OFF,
                v -> c.killEffect = v ? DragonConfig.KillEffect.DRAGON : DragonConfig.KillEffect.OFF,
                choice("killmode", "killmode", () -> c.killEffect, v -> c.killEffect = v));

        module("ambience", 1, () -> c.ambience, v -> c.ambience = v,
                new Option("window", () -> tr("open_window"), () -> {
                    if (client != null) client.setScreen(new AmbienceScreen());
                }, null));
        module("blockoverlay", 1, () -> c.blockOverlay, v -> c.blockOverlay = v,
                flag("blockfill", () -> c.blockFill, v -> c.blockFill = v));
        module("jumpcircles", 1, () -> c.jumpCircles, v -> c.jumpCircles = v);
        module("fullbright", 1, () -> c.fullBright, v -> c.fullBright = v);

        module("watermark", 2, () -> c.watermark, v -> c.watermark = v);
        module("arraylist", 2, () -> c.arrayList, v -> c.arrayList = v);
        module("targethud", 2, () -> c.targetHud, v -> c.targetHud = v);
        module("cooldowns", 2, () -> c.cooldowns, v -> c.cooldowns = v);
        module("armor", 2, () -> c.armorHud, v -> c.armorHud = v);
        module("potions", 2, () -> c.potionHud, v -> c.potionHud = v);
        module("inventory", 2, () -> c.inventoryHud, v -> c.inventoryHud = v);
        module("keys", 2, () -> c.keysHud, v -> c.keysHud = v);
        module("stats", 2, () -> c.statsHud, v -> c.statsHud = v);
        module("notices", 2, () -> c.notices, v -> c.notices = v);
        module("infohud", 2, () -> c.infoHud, v -> c.infoHud = v);
        module("keystrokes", 2, () -> c.keystrokes, v -> c.keystrokes = v);
        module("nametags", 2, () -> c.nametags, v -> c.nametags = v);
        module("crosshair", 2, () -> c.crosshair, v -> c.crosshair = v,
                choice("style", "style", () -> c.crosshairStyle, v -> c.crosshairStyle = v),
                slider("crosshairsize", 2, 12, () -> c.crosshairSize, v -> c.crosshairSize = v));

        module("targetesp", 3, () -> c.targetEsp, v -> c.targetEsp = v,
                choice("espmode", "espmode", () -> c.marker, v -> c.marker = v));
        module("hiteffect", 3, () -> c.hitEffect, v -> c.hitEffect = v);
        module("hitbubble", 3, () -> c.hitBubble, v -> c.hitBubble = v);
        module("nofriend", 3, () -> c.noFriendDamage, v -> c.noFriendDamage = v,
                flag("team", () -> c.protectTeam, v -> c.protectTeam = v),
                new Option("friends", () -> Fonts.regular(String.valueOf(c.friends.size())), () -> { }, null),
                new Option("clearfriends", () -> Fonts.regular("x"), c.friends::clear, null));

        module("modsounds", 4, () -> c.modSounds, v -> c.modSounds = v,
                slider("volume", 0, 100, () -> c.volume, v -> c.volume = v));
        module("testplayer", 4, TestDummy::enabled, v -> TestDummy.toggle());
        modules.add(new Module("edithud", 4, null, () -> {
            if (client != null) client.setScreen(new HudEditScreen());
        }, List.of()));
        modules.add(new Module("resethud", 4, null, () -> c.hudPos.clear(), List.of()));
    }

    // ---------- размеры ----------

    private int panelW() { return Math.min(490, width - 8); }
    private int panelH() { return Math.min(290, height - 8); }
    private int left() { return (width - panelW()) / 2; }
    private int top() { return (height - panelH()) / 2; }
    private int contentX() { return left() + SIDE_W + 6; }
    private int contentY() { return top() + 34; }
    private int contentW() { return panelW() - SIDE_W - 14; }
    private int contentH() { return panelH() - 40; }
    private int columnW() { return (contentW() - GAP) / 2; }
    private int accentX(int i) { return left() + panelW() - 14 - (DragonConfig.ACCENTS.length - 1 - i) * 14; }
    private int searchW() { return Math.max(50, accentX(0) - contentX() - 12); }

    /** Избранное и три основных раздела сверху; косметика и настройки прижаты к низу. */
    private int categoryY(int i) {
        return switch (i) {
            case FAVORITES -> top() + 37;
            case 0 -> top() + panelH() - 48;
            case 4 -> top() + panelH() - 26;
            default -> top() + 37 + i * 22;
        };
    }

    private List<Module> visible() {
        String q = query.trim().toLowerCase(Locale.ROOT);
        List<String> favorites = DragonConfig.get().favorites;
        return modules.stream().filter(m -> !q.isEmpty()
                ? tr("module." + m.key()).getString().toLowerCase(Locale.ROOT).contains(q)
                : category == FAVORITES ? favorites.contains(m.key()) : m.category() == category).toList();
    }

    private int cardHeight(Module m) {
        if (!EXPANDED.contains(m.key())) return HEAD_H;
        int h = HEAD_H + m.options().size() * ROW_H + 4;
        if (fields.containsKey(m.key())) h += ROW_H;
        if (m.key().equals("nofriend")) h += 12;
        return h;
    }

    /** Раскладывает карточки по колонкам; при раскрытом драконе правую колонку занимает превью. */
    private List<Card> layout() {
        List<Module> list = visible();
        boolean preview = previewShown(list);
        List<Card> cards = new ArrayList<>();
        int[] bottom = {0, 0};
        for (Module m : list) {
            int column = preview || bottom[0] <= bottom[1] ? 0 : 1;
            int h = cardHeight(m);
            cards.add(new Card(m, contentX() + column * (columnW() + GAP), contentY() + bottom[column] - scroll,
                    columnW(), h));
            bottom[column] += h + GAP;
        }
        contentHeight = Math.max(bottom[0], bottom[1]) - GAP;
        return cards;
    }

    private boolean previewShown(List<Module> list) {
        return EXPANDED.contains("dragon") && list.stream().anyMatch(m -> m.key().equals("dragon"));
    }

    // ---------- рисование ----------

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        DragonConfig config = DragonConfig.get();
        int accent = config.accentColor();
        int x = left(), y = top();

        Ui.round(context, x - 1, y - 1, panelW() + 2, panelH() + 2, 13, 0x24FFFFFF);
        Ui.round(context, x, y, panelW(), panelH(), 12, 0xF60E0E11);
        Ui.round(context, x + 5, y + 5, SIDE_W - 8, panelH() - 10, 9, 0xFF15151A);

        Ui.icon(context, Ui.WING, x + 12, y + 10, 18, 1.3f, accent);
        Fonts.drawBold(context, "Dragon", x + 35, y + 15, 0xFFF4F4F6);
        Fonts.draw(context, "MISC", x + 14, categoryY(0) - 12, 0xFF6E6E78);
        for (int i = 0; i < NAMES.length; i++) {
            int by = categoryY(i);
            boolean active = category == i && query.isEmpty();
            boolean hover = inside(mouseX, mouseY, x + 9, by, SIDE_W - 16, 19);
            if (active || hover) Ui.round(context, x + 9, by, SIDE_W - 16, 19, 6, active ? 0x1CFFFFFF : 0x0CFFFFFF);
            if (active) Ui.round(context, x + 9, by + 4, 2, 11, 1, accent);
            Ui.icon(context, ICONS[i], x + 15, by + 4, 11, 1.5f, active ? accent : 0xFF80808A);
            Fonts.draw(context, Fonts.tr("category." + NAMES[i]), x + 31, by + 5, active ? 0xFFF4F4F6 : 0xFF9A9AA4);
        }

        Ui.round(context, contentX(), y + 9, searchW(), 18, 6, 0xFF1A1A20);
        Ui.icon(context, Ui.SEARCH, contentX() + 4, y + 13, 10, 1.6f, 0xFF80808A);
        search.draw(context, contentX() + 18, y + 14, searchW() - 22);
        for (int i = 0; i < DragonConfig.ACCENTS.length; i++) {
            if (i == config.accent) Ui.circle(context, accentX(i), y + 18, 6, 0x60FFFFFF);
            Ui.circle(context, accentX(i), y + 18, 4, DragonConfig.ACCENTS[i]);
        }

        List<Card> cards = layout();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, contentHeight - contentH())));
        context.enableScissor(contentX(), contentY(), contentX() + contentW(), contentY() + contentH());
        for (Card card : cards) card(context, card, mouseX, mouseY, accent);
        context.disableScissor();
        if (cards.isEmpty()) {
            Fonts.draw(context, Fonts.tr(category == FAVORITES && query.isEmpty() ? "no_favorites" : "nothing"),
                    contentX() + 8, contentY() + 10, 0xFF80808A);
        }

        if (previewShown(visible()) && client != null && client.player != null) {
            int px = contentX() + columnW() + GAP;
            Ui.round(context, px, contentY(), columnW(), contentH(), 8, 0xFF15151A);
            InventoryScreen.drawEntity(context, px, contentY(), px + columnW(), contentY() + contentH(),
                    Math.min(62, contentH() / 3), 0.0625f, mouseX, mouseY, client.player);
        }
    }

    private void card(DrawContext context, Card card, int mouseX, int mouseY, int accent) {
        Module m = card.module();
        int x = card.x(), y = card.y(), w = card.w();
        if (y > contentY() + contentH() || y + card.h() < contentY()) return;
        boolean on = m.on() != null && m.on().getAsBoolean();
        boolean expanded = EXPANDED.contains(m.key());
        Ui.round(context, x, y, w, card.h(), 7, inside(mouseX, mouseY, x, y, w, HEAD_H) ? 0xFF212128 : 0xFF1A1A20);

        Fonts.draw(context, Fonts.tr("module." + m.key()), x + 9, y + 8, on ? 0xFFF4F4F6 : 0xFFA8A8B2);
        boolean favorite = DragonConfig.get().favorites.contains(m.key());
        Ui.icon(context, Ui.STAR, x + w - 66, y + 7, 10, 1.5f, favorite ? 0xFFFFC043 : 0xFF4A4A54);
        if (!m.options().isEmpty()) {
            Ui.icon(context, expanded ? Ui.UP : Ui.DOWN, x + w - 50, y + 7, 10, 1.7f, 0xFF80808A);
        }
        if (m.on() == null) {
            Ui.icon(context, Ui.NEXT, x + w - 22, y + 7, 10, 1.8f, accent);
        } else {
            // переключатель плавно переезжает
            float target = on ? 1f : 0f;
            float at = switches.merge(m.key(), target, (old, t) -> old + (t - old) * 0.3f);
            int knob = x + w - 24 + Math.round(10 * at);
            Ui.round(context, x + w - 31, y + 6, 23, 12, 6, DragonMesh.mix(0xFF2E2E36, accent, at));
            Ui.circle(context, knob, y + 12, 4, DragonMesh.mix(0xFF9A9AA4, 0xFFFFFFFF, at));
        }
        if (!expanded) return;

        context.fill(x + 8, y + HEAD_H - 1, x + w - 8, y + HEAD_H, 0x14FFFFFF);
        int row = y + HEAD_H + 1;
        for (Option o : m.options()) {
            Fonts.draw(context, Fonts.tr("option." + o.key()), x + 9, row + 5, 0xFFC4C4CC);
            if (o.slider() == null) {
                String value = o.value().get().getString();
                int vw = Fonts.width(value) + 12;
                Ui.round(context, x + w - vw - 7, row + 2, vw, 13, 5, Shapes.alpha(accent, 0.28f));
                Fonts.draw(context, value, x + w - vw - 1, row + 5, 0xFFF4F4F6);
            } else {
                Slider s = o.slider();
                int bw = w / 3, bx = x + w - bw - 10;
                float part = (s.get().getAsInt() - s.min()) / (float) (s.max() - s.min());
                String value = o.value().get().getString();
                Fonts.draw(context, value, bx - Fonts.width(value) - 7, row + 5, 0xFF80808A);
                Ui.round(context, bx, row + 7, bw, 4, 2, 0xFF2E2E36);
                Ui.round(context, bx, row + 7, Math.max(4, Math.round(bw * part)), 4, 2, accent);
                Ui.circle(context, bx + Math.round(bw * part), row + 9, 4, 0xFFFFFFFF);
            }
            row += ROW_H;
        }
        TextInput field = fields.get(m.key());
        if (field != null) {
            Ui.round(context, x + 6, row + 1, w - 12, 15, 5, 0xFF26262E);
            field.draw(context, x + 11, row + 4, w - 22);
            row += ROW_H;
        }
        if (m.key().equals("nofriend")) Fonts.draw(context, Fonts.tr("friend_hint"), x + 9, row + 2, 0xFF80808A);
    }

    // ---------- управление ----------

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        DragonConfig config = DragonConfig.get();
        search.focused = inside(mx, my, contentX(), top() + 9, searchW(), 18);
        fields.values().forEach(f -> f.focused = false);
        if (search.focused) return true;

        for (int i = 0; i < NAMES.length; i++) {
            if (inside(mx, my, left() + 9, categoryY(i), SIDE_W - 16, 19)) {
                category = i;
                scroll = 0;
                search.text = "";
                query = "";
                return true;
            }
        }
        for (int i = 0; i < DragonConfig.ACCENTS.length; i++) {
            if (inside(mx, my, accentX(i) - 7, top() + 11, 14, 14)) {
                config.accent = i;
                return true;
            }
        }
        if (inside(mx, my, contentX(), contentY(), contentW(), contentH())) {
            for (Card card : layout()) {
                if (inside(mx, my, card.x(), card.y(), card.w(), card.h())) {
                    clickCard(card, mx, my, click.button());
                    return true;
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    private void clickCard(Card card, double mx, double my, int button) {
        Module m = card.module();
        int x = card.x(), y = card.y(), w = card.w();
        if (my < y + HEAD_H) {
            if (mx >= x + w - 68 && mx < x + w - 53) {
                List<String> favorites = DragonConfig.get().favorites;
                if (!favorites.remove(m.key())) favorites.add(m.key());
                return;
            }
            boolean arrow = mx >= x + w - 52 && mx < x + w - 36;
            if (!m.options().isEmpty() && (arrow || button == 1)) {
                if (!EXPANDED.remove(m.key())) EXPANDED.add(m.key());
                return;
            }
            m.toggle().run();
            if (m.on() != null) {
                boolean on = m.on().getAsBoolean();
                Sfx.play(on ? "enable" : "disable", 1f);
                Notices.add(Fonts.tr("module." + m.key()), on);
            }
            return;
        }
        int index = (int) (my - y - HEAD_H - 1) / ROW_H;
        if (index < m.options().size()) {
            Option o = m.options().get(index);
            if (o.slider() == null) {
                o.click().run();
            } else {
                dragging = o;
                draggingW = w / 3;
                draggingX = x + w - draggingW - 10;
                drag(mx);
            }
        } else {
            TextInput field = fields.get(m.key());
            if (field != null && index == m.options().size()) field.focused = true;
        }
    }

    private void drag(double mouseX) {
        Slider s = dragging.slider();
        double part = Math.max(0, Math.min(1, (mouseX - draggingX) / draggingW));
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
        scroll = Math.max(0, scroll - (int) (vertical * 20));
        return true;
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (search.type(input)) return true;
        for (TextInput field : fields.values()) {
            if (field.type(input)) return true;
        }
        return super.charTyped(input);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (search.key(input)) return true;
        for (TextInput field : fields.values()) {
            if (field.key(input)) return true;
        }
        return super.keyPressed(input);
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
