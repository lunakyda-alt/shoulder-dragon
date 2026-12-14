package com.example.shoulderdragon;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Меню: разделы слева, поиск сверху, карточки функций и панель настроек справа. */
public class DragonScreen extends Screen {
    private static final int SIDE_W = 116;
    private static final int CARD_H = 31;
    private static final int GAP = 5;
    private static final int PREVIEW_H = 86;

    // разделы боковой колонки: 0..4 совпадают с Modules, дальше свои страницы
    private static final int FAVORITES = 5, CONFIGS = 6, THEMES = 7;
    private static final int[] ORDER = {Modules.COMBAT, Modules.WORLD, Modules.SCREEN, Modules.COSMETIC,
            CONFIGS, THEMES, Modules.OTHER, FAVORITES};
    private static final String[] NAMES = {"cosmetic", "world", "screen", "combat", "settings", "favorites",
            "configs", "themes"};
    private static final float[][] ICONS = {Ui.WING, Ui.MOUNTAIN, Ui.SCREEN, Ui.TARGET_ICON, Ui.GEAR, Ui.STAR,
            Ui.FOLDER, Ui.PALETTE};

    private static final int TEXT = 0xFFF2F4FF;
    private static final int MUTED = 0xFF8A93B0;
    private static final int CARD = 0xFF10141F;
    private static final int BORDER = 0xFF222A3E;

    /** Нажимаемая область, запомненная при отрисовке. */
    private record Hit(int x, int y, int w, int h, Action action) {}

    private interface Action {
        void run(double mouseX, int button);
    }

    private static int page = Modules.COMBAT;
    private static String opened;
    /** true, если панель настроек закрыли крестиком: тогда карточки идут в две колонки. */
    private static boolean closed;

    private List<Modules.Module> modules = Modules.build();
    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, TextInput> fields = new HashMap<>();
    private final Map<String, Float> anim = new HashMap<>();
    private final TextInput search;
    private Modules.Option dropdown;
    private int dropX, dropY, dropW;
    private Modules.Slider dragging;
    private int draggingX, draggingW;
    private String binding;
    private int scroll, panelScroll, listHeight, panelHeight;
    private String query = "";

    public DragonScreen() {
        super(Fonts.regular("Dragon Visuals"));
        search = new TextInput(Fonts.tr("search"), "", text -> {
            query = text;
            scroll = 0;
        });
        DragonConfig c = DragonConfig.get();
        fields.put("dragon", new TextInput(Fonts.tr("name"), c.name, text -> c.name = text));
        fields.put("emotes", new TextInput(Fonts.tr("phrase_hint"), c.customPhrase, text -> c.customPhrase = text));
        fields.put("nofriend", new TextInput(Fonts.tr("clan_hint"), c.clanTag, text -> c.clanTag = text));
    }

    // ---------- размеры ----------

    private int panelW() { return Math.min(500, width - 8); }
    private int panelH() { return Math.min(336, height - 8); }
    private int left() { return (width - panelW()) / 2; }
    private int top() { return (height - panelH()) / 2; }
    private int contentX() { return left() + SIDE_W + 8; }
    private int contentY() { return top() + 39; }
    private int contentW() { return panelW() - SIDE_W - 16; }
    private int contentH() { return panelH() - 47; }

    private Modules.Module module(String key) {
        return modules.stream().filter(m -> m.key().equals(key)).findFirst().orElse(null);
    }

    private List<Modules.Module> visible() {
        String q = query.trim().toLowerCase(Locale.ROOT);
        List<String> favorites = DragonConfig.get().favorites;
        return modules.stream().filter(m -> !q.isEmpty()
                ? Fonts.tr("module." + m.key()).toLowerCase(Locale.ROOT).contains(q)
                : page == FAVORITES ? favorites.contains(m.key()) : m.category() == page).toList();
    }

    // ---------- рисование ----------

    private static int light(int accent) {
        return DragonMesh.mix(accent, 0xFFFFFFFF, 0.72f);
    }

    /** Прямоугольник с рамкой. */
    private static void box(DrawContext context, int x, int y, int w, int h, int radius, int fill, int border) {
        Ui.round(context, x, y, w, h, radius, border);
        Ui.round(context, x + 1, y + 1, w - 2, h - 2, radius - 1, fill);
    }

    /** Мягкое свечение вокруг выбранного. */
    private static void glow(DrawContext context, int x, int y, int w, int h, int radius, int accent) {
        for (int i = 3; i >= 1; i--) {
            Ui.round(context, x - i, y - i, w + i * 2, h + i * 2, radius + i, Shapes.alpha(accent, 0.07f));
        }
    }

    private void hit(int x, int y, int w, int h, Action action) {
        hits.add(new Hit(x, y, w, h, action));
    }

    /** То же, но только внутри видимой части списка. */
    private void hitIn(int top, int bottom, int x, int y, int w, int h, Action action) {
        int from = Math.max(top, y), to = Math.min(bottom, y + h);
        if (to > from) hit(x, from, w, to - from, action);
    }

    private float smooth(String key, boolean on) {
        float target = on ? 1f : 0f;
        return anim.merge(key, target, (old, t) -> Math.abs(t - old) < 0.02f ? t : old + (t - old) * 0.3f);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        DragonConfig config = DragonConfig.get();
        int accent = config.accentColor();
        int x = left(), y = top();
        hits.clear();

        box(context, x, y, panelW(), panelH(), 12, 0xF8090B13, Shapes.alpha(accent, 0.35f));
        sidebar(context, mouseX, mouseY, accent);
        context.fill(x + SIDE_W, y + 8, x + SIDE_W + 1, y + panelH() - 8, BORDER);

        // поиск и две кнопки справа
        int sw = contentW() - 48;
        box(context, contentX(), y + 10, sw, 21, 10, CARD, search.focused ? accent : BORDER);
        Ui.icon(context, Ui.SEARCH, contentX() + 8, y + 15, 10, 1.8f, TEXT);
        search.draw(context, contentX() + 23, y + 17, sw - 30);
        hit(contentX(), y + 10, sw, 21, (mx, b) -> search.focused = true);
        topButton(context, contentX() + sw + 8, y + 13, Ui.FOLDER, CONFIGS);
        topButton(context, contentX() + sw + 29, y + 13, Ui.GEAR, Modules.OTHER);

        // как на референсе, справа сразу открыты настройки первой функции
        if (!closed && (opened == null || module(opened) == null) && !visible().isEmpty()) {
            opened = visible().get(0).key();
        }
        Modules.Module open = closed || opened == null ? null : module(opened);
        if (query.isEmpty() && page == CONFIGS) {
            configs(context, accent);
        } else if (query.isEmpty() && page == THEMES) {
            themes(context, accent);
        } else {
            cards(context, mouseX, mouseY, accent, open);
            if (open != null) settings(context, mouseX, mouseY, accent, open);
        }
        if (dropdown != null) dropdown(context, mouseX, mouseY, accent);
    }

    private void topButton(DrawContext context, int x, int y, float[] icon, int target) {
        Ui.icon(context, icon, x, y, 15, 1.9f, page == target ? light(DragonConfig.get().accentColor()) : TEXT);
        hit(x - 2, y - 2, 19, 19, (mx, b) -> show(target));
    }

    private void show(int target) {
        page = target;
        scroll = 0;
        opened = null;
        closed = false;
        search.text = "";
        query = "";
    }

    private void sidebar(DrawContext context, int mouseX, int mouseY, int accent) {
        int x = left(), y = top(), h = panelH();
        glow(context, x + 10, y + 10, 26, 26, 8, accent);
        Ui.gradient(context, x + 10, y + 10, 26, 26, 8, light(accent), accent);
        Ui.icon(context, Ui.WING, x + 14, y + 14, 18, 1.6f, 0xFFFFFFFF);
        Fonts.drawBold(context, "Dragon", x + 42, y + 14, TEXT);
        Fonts.drawSmall(context, "4.1 RELEASE", x + 42, y + 26, DragonMesh.mix(accent, 0xFFFFFFFF, 0.35f));

        int step = h < 300 ? 17 : 21;
        int row = y + 42;
        for (int i = 0; i < ORDER.length; i++) {
            if (i == 0 || i == 4 || i == 6) {
                String label = Fonts.tr(i == 0 ? "section.modules" : i == 4 ? "section.settings" : "section.more");
                Fonts.drawSmall(context, label, x + 12, row + 2, MUTED);
                row += 12;
            }
            int target = ORDER[i];
            boolean active = page == target && query.isEmpty();
            int bx = x + 8, bw = SIDE_W - 16, bh = step - 2;
            if (active) {
                glow(context, bx, row, bw, bh, 7, accent);
                Ui.gradient(context, bx, row, bw, bh, 7, light(accent), accent);
            } else if (mouseX >= bx && mouseX < bx + bw && mouseY >= row && mouseY < row + bh) {
                Ui.round(context, bx, row, bw, bh, 7, 0x12FFFFFF);
            }
            Ui.icon(context, ICONS[target], bx + 7, row + (bh - 11) / 2, 11, 1.8f, TEXT);
            Fonts.drawBold(context, Fonts.tr("category." + NAMES[target]), bx + 24, row + (bh - 8) / 2, TEXT);
            hit(bx, row, bw, bh, (mx, b) -> show(target));
            row += step;
        }

        int by = y + h - 22;
        Ui.icon(context, Ui.POWER, x + 14, by + 2, 12, 1.9f, TEXT);
        Fonts.drawBold(context, Fonts.tr("exit"), x + 31, by + 4, TEXT);
        hit(x + 8, by - 1, SIDE_W - 16, 18, (mx, b) -> close());
    }

    private void cards(DrawContext context, int mouseX, int mouseY, int accent, Modules.Module open) {
        List<Modules.Module> list = visible();
        int columns = open == null ? 2 : 1;
        int w = open == null ? (contentW() - GAP - 4) / 2 : contentW() / 2 - 8;
        int rows = (list.size() + columns - 1) / columns;
        listHeight = rows * (CARD_H + GAP) - GAP + 4;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, listHeight - contentH())));
        int topY = contentY(), bottom = contentY() + contentH();

        context.enableScissor(contentX() - 3, topY, contentX() + contentW(), bottom);
        for (int i = 0; i < list.size(); i++) {
            Modules.Module m = list.get(i);
            int x = contentX() + (i % columns) * (w + GAP);
            int y = topY + 2 + (i / columns) * (CARD_H + GAP) - scroll;
            if (y > bottom || y + CARD_H < topY) continue;
            card(context, mouseX, mouseY, accent, m, x, y, w);
        }
        context.disableScissor();
        if (listHeight > contentH()) {
            // тонкая полоса прокрутки справа от карточек
            int bar = Math.max(20, contentH() * contentH() / listHeight);
            int at = topY + (contentH() - bar) * scroll / (listHeight - contentH());
            int bx = contentX() + columns * (w + GAP) - GAP + 2;
            Ui.round(context, bx, at, 2, bar, 1, DragonMesh.mix(accent, 0xFFFFFFFF, 0.35f));
        }
        if (list.isEmpty()) {
            Fonts.draw(context, Fonts.tr(page == FAVORITES && query.isEmpty() ? "no_favorites" : "nothing"),
                    contentX() + 8, topY + 12, MUTED);
        }
    }

    private void card(DrawContext context, int mouseX, int mouseY, int accent, Modules.Module m,
                      int x, int y, int w) {
        boolean on = m.on() != null && m.on().getAsBoolean();
        float lit = smooth("card." + m.key(), on);
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + CARD_H;
        if (lit > 0.01f) {
            if (lit > 0.5f) glow(context, x, y, w, CARD_H, 7, accent);
            Ui.gradient(context, x, y, w, CARD_H, 7,
                    DragonMesh.mix(CARD, light(accent), lit), DragonMesh.mix(CARD, accent, lit));
        } else {
            box(context, x, y, w, CARD_H, 7, hover ? 0xFF161B29 : CARD,
                    !closed && m.key().equals(opened) ? accent : BORDER);
        }

        String bound = bindName(m.key());
        String title = Fonts.fit(Fonts.tr("module." + m.key()), w - 50 - (bound.isEmpty() ? 0 : 18), true);
        Fonts.drawBold(context, title, x + 8, y + 6, TEXT);
        int ix = x + 14 + Fonts.boldWidth(title);
        Ui.icon(context, Ui.GEAR, ix, y + 5, 10, 1.9f, TEXT);
        Ui.icon(context, Ui.CLIP, ix + 13, y + 5, 10, 1.6f, binding != null && binding.equals(m.key())
                ? 0xFFFFC043 : DragonMesh.mix(MUTED, TEXT, lit));
        if (!bound.isEmpty()) {
            Fonts.drawSmall(context, "[" + bound + "]", x + w - 8 - Fonts.smallWidth("[" + bound + "]"), y + 6, TEXT);
        }
        Fonts.drawSmall(context, Fonts.fitSmall(Fonts.tr("desc." + m.key()), w - 16), x + 8, y + 19,
                DragonMesh.mix(MUTED, TEXT, lit));

        int topY = contentY(), bottom = contentY() + contentH();
        // значки проверяются первыми, потом сама карточка
        hitIn(topY, bottom, x, y, w, CARD_H, (mx, button) -> {
            if (button == 1) {
                openSettings(m.key());
            } else {
                Modules.toggle(m);
            }
        });
        hitIn(topY, bottom, ix - 2, y + 2, 14, 15, (mx, button) -> openSettings(m.key()));
        hitIn(topY, bottom, ix + 12, y + 2, 13, 15, (mx, button) -> binding = m.key());
    }

    private void openSettings(String key) {
        closed = key.equals(opened) && !closed;
        opened = key;
        panelScroll = 0;
        dropdown = null;
    }

    private String bindName(String key) {
        if (key.equals(binding)) return "...";
        Integer code = DragonConfig.get().binds.get(key);
        return code == null ? "" : InputUtil.Type.KEYSYM.createFromCode(code).getLocalizedText().getString();
    }

    private void settings(DrawContext context, int mouseX, int mouseY, int accent, Modules.Module m) {
        int w = contentW() / 2 + 2, x = contentX() + contentW() - w, y = contentY() + 2, h = contentH() - 2;
        box(context, x, y, w, h, 8, 0xFF0D111C, BORDER);

        // шапка панели
        Ui.gradient(context, x, y, w, 23, 8, light(accent), accent);
        Ui.icon(context, Ui.GEAR, x + 8, y + 6, 11, 1.9f, 0xFFFFFFFF);
        String title = Fonts.fit(Fonts.tr("module." + m.key()), w - 70, true);
        Fonts.drawBold(context, title, x + (w - Fonts.boldWidth(title)) / 2, y + 8, 0xFFFFFFFF);
        boolean favorite = DragonConfig.get().favorites.contains(m.key());
        Ui.icon(context, Ui.STAR, x + w - 36, y + 6, 11, 1.9f, favorite ? 0xFFFFC043 : 0xA0FFFFFF);
        Ui.icon(context, Ui.CROSS, x + w - 18, y + 7, 9, 2.4f, 0xFFFFFFFF);
        hit(x + w - 38, y + 2, 16, 19, (mx, b) -> {
            List<String> favorites = DragonConfig.get().favorites;
            if (!favorites.remove(m.key())) favorites.add(m.key());
        });
        hit(x + w - 21, y + 2, 18, 19, (mx, b) -> openSettings(m.key()));

        int topY = y + 26, bottom = y + h - 4;
        panelScroll = Math.max(0, Math.min(panelScroll, Math.max(0, panelHeight - (bottom - topY))));
        context.enableScissor(x + 1, topY, x + w - 1, bottom);
        int row = topY - panelScroll;
        int start = row;

        if (m.key().equals("dragon") && client != null && client.player != null) {
            Ui.round(context, x + 8, row + 1, w - 16, PREVIEW_H - 4, 7, CARD);
            InventoryScreen.drawEntity(context, x + 8, row + 1, x + w - 8, row + PREVIEW_H - 3, 34, 0.0625f,
                    mouseX, mouseY, client.player);
            row += PREVIEW_H;
        }

        // клавиша функции
        Fonts.drawBold(context, Fonts.tr("bind"), x + 9, row + 7, TEXT);
        String bound = bindName(m.key());
        String shown = bound.isEmpty() ? "-" : bound;
        int bw = Math.max(56, Fonts.width(shown) + 14);
        box(context, x + w - bw - 9, row + 3, bw, 16, 6, CARD, m.key().equals(binding) ? accent : BORDER);
        Fonts.draw(context, shown, x + w - 9 - bw + (bw - Fonts.width(shown)) / 2, row + 7, TEXT);
        hitIn(topY, bottom, x + w - bw - 9, row + 3, bw, 16, (mx, b) -> binding = m.key());
        row += 22;

        for (Modules.Option o : m.options()) {
            String name = Fonts.tr("option." + o.key());
            if (o.slider() != null) {
                Modules.Slider s = o.slider();
                String value = String.valueOf(s.get().getAsInt());
                Fonts.drawBold(context, name, x + 9, row + 3, TEXT);
                Fonts.drawBold(context, value, x + w - 9 - Fonts.boldWidth(value), row + 3, light(accent));
                int bx = x + 9, length = w - 18;
                float part = (s.get().getAsInt() - s.min()) / (float) (s.max() - s.min());
                Ui.round(context, bx, row + 17, length, 4, 2, BORDER);
                int filled = Math.max(5, Math.round(length * part));
                Ui.gradient(context, bx, row + 17, filled, 4, 2, light(accent), accent);
                Ui.circle(context, bx + filled, row + 19, 4, 0xFFFFFFFF);
                hitIn(topY, bottom, bx - 3, row + 12, length + 6, 14, (mx, b) -> {
                    dragging = s;
                    draggingX = bx;
                    draggingW = length;
                    drag(mx);
                });
                row += 28;
                continue;
            }
            Fonts.drawBold(context, Fonts.fit(name, w / 2, true), x + 9, row + 6, TEXT);
            if (o.on() != null) {
                float at = smooth("opt." + m.key() + o.key(), o.on().getAsBoolean());
                int tx = x + w - 34;
                Ui.round(context, tx, row + 3, 25, 13, 6, BORDER);
                if (at > 0.01f) {
                    Ui.gradient(context, tx, row + 3, 25, 13, 6,
                            DragonMesh.mix(BORDER, accent, at), DragonMesh.mix(BORDER, light(accent), at));
                }
                Ui.circle(context, tx + 6 + Math.round(12 * at), row + 9, 5, 0xFFFFFFFF);
                hitIn(topY, bottom, x, row, w, 20, (mx, b) -> o.click().run());
            } else if (o.choices() != null) {
                List<String> labels = o.choices().labels().get();
                String value = labels.get(o.choices().current().getAsInt());
                int vw = Fonts.boldWidth(value) + 26;
                int vx = x + w - vw - 9, vy = row + 2;
                Ui.gradient(context, vx, vy, vw, 16, 8, light(accent), accent);
                Fonts.drawBold(context, value, vx + 8, vy + 4, 0xFFFFFFFF);
                Ui.icon(context, Ui.DOWN, vx + vw - 14, vy + 4, 8, 2.6f, 0xFFFFFFFF);
                hitIn(topY, bottom, vx, vy, vw, 16, (mx, b) -> {
                    dropdown = o;
                    dropW = Math.max(vw, 80);
                    dropX = vx + vw - dropW;
                    dropY = Math.min(vy + 18, height - labels.size() * 15 - 8);
                });
            } else {
                String value = o.value().get();
                int vw = Fonts.width(value) + 16;
                box(context, x + w - vw - 9, row + 2, vw, 16, 6, CARD, BORDER);
                Fonts.draw(context, value, x + w - vw - 1, row + 6, TEXT);
                hitIn(topY, bottom, x + w - vw - 9, row + 2, vw, 16, (mx, b) -> {
                    o.click().run();
                    DragonConfig.save();
                });
            }
            row += 21;
        }

        TextInput field = fields.get(m.key());
        if (field != null) {
            box(context, x + 8, row + 3, w - 16, 18, 7, CARD, field.focused ? accent : BORDER);
            field.draw(context, x + 14, row + 8, w - 28);
            hitIn(topY, bottom, x + 8, row + 3, w - 16, 18, (mx, b) -> field.focused = true);
            row += 24;
        }
        if (m.key().equals("nofriend")) {
            Fonts.drawSmall(context, Fonts.tr("friend_hint"), x + 9, row + 4, MUTED);
            row += 14;
        }
        context.disableScissor();
        panelHeight = row - start;
    }

    private void dropdown(DrawContext context, int mouseX, int mouseY, int accent) {
        List<String> labels = dropdown.choices().labels().get();
        hits.clear(); // пока список открыт, нажимается только он
        Modules.Option o = dropdown;
        box(context, dropX, dropY, dropW, labels.size() * 15 + 6, 7, 0xFF121727, accent);
        for (int i = 0; i < labels.size(); i++) {
            int iy = dropY + 3 + i * 15, index = i;
            boolean current = o.choices().current().getAsInt() == i;
            boolean hover = mouseX >= dropX && mouseX < dropX + dropW && mouseY >= iy && mouseY < iy + 15;
            if (current) Ui.gradient(context, dropX + 3, iy, dropW - 6, 14, 5, light(accent), accent);
            else if (hover) Ui.round(context, dropX + 3, iy, dropW - 6, 14, 5, 0x14FFFFFF);
            Fonts.draw(context, labels.get(i), dropX + 9, iy + 3, TEXT);
            hit(dropX, iy, dropW, 15, (mx, b) -> {
                o.choices().pick().accept(index);
                dropdown = null;
            });
        }
    }

    private void configs(DrawContext context, int accent) {
        for (int slot = 1; slot <= 3; slot++) {
            int number = slot;
            int y = contentY() + 2 + (slot - 1) * 46, x = contentX(), w = contentW();
            box(context, x, y, w, 40, 8, CARD, BORDER);
            Ui.icon(context, Ui.FOLDER, x + 10, y + 12, 15, 1.7f, light(accent));
            Fonts.drawBold(context, Fonts.tr("config", slot), x + 32, y + 9, TEXT);
            boolean saved = DragonConfig.hasSlot(slot);
            Fonts.drawSmall(context, Fonts.tr(saved ? "config.saved" : "config.empty"), x + 32, y + 24, MUTED);
            int bw = 66;
            Ui.gradient(context, x + w - bw * 2 - 14, y + 11, bw, 18, 8, light(accent), accent);
            String save = Fonts.tr("config.save"), load = Fonts.tr("config.load");
            Fonts.drawBold(context, save, x + w - bw * 2 - 14 + (bw - Fonts.boldWidth(save)) / 2, y + 16, 0xFFFFFFFF);
            box(context, x + w - bw - 8, y + 11, bw, 18, 8, CARD, saved ? accent : BORDER);
            Fonts.drawBold(context, load, x + w - bw - 8 + (bw - Fonts.boldWidth(load)) / 2, y + 16,
                    saved ? TEXT : MUTED);
            hit(x + w - bw * 2 - 14, y + 11, bw, 18, (mx, b) -> {
                DragonConfig.saveSlot(number);
                Sfx.play("enable", 1f);
            });
            hit(x + w - bw - 8, y + 11, bw, 18, (mx, b) -> {
                if (DragonConfig.loadSlot(number) && client != null) {
                    // настройки заменились целиком, поэтому меню открывается заново
                    client.setScreen(new DragonScreen());
                }
            });
        }
    }

    private void themes(DrawContext context, int accent) {
        DragonConfig config = DragonConfig.get();
        int w = (contentW() - GAP) / 2;
        for (int i = 0; i < DragonConfig.ACCENTS.length; i++) {
            int index = i;
            int color = DragonConfig.ACCENTS[i];
            int x = contentX() + (i % 2) * (w + GAP), y = contentY() + 2 + (i / 2) * 36;
            box(context, x, y, w, 31, 8, CARD, config.theme == i ? color : BORDER);
            Ui.gradient(context, x + 7, y + 7, 40, 17, 7, light(color), color);
            Fonts.drawBold(context, Fonts.tr("theme." + i), x + 55, y + 12, TEXT);
            hit(x, y, w, 31, (mx, b) -> config.theme = index);
        }
    }

    // ---------- управление ----------

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        search.focused = false;
        fields.values().forEach(f -> f.focused = false);
        binding = null;
        // последняя нарисованная область лежит сверху
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (mx >= h.x() && my >= h.y() && mx < h.x() + h.w() && my < h.y() + h.h()) {
                h.action().run(mx, click.button());
                return true;
            }
        }
        dropdown = null;
        return super.mouseClicked(click, doubled);
    }

    private void drag(double mouseX) {
        double part = Math.max(0, Math.min(1, (mouseX - draggingX) / draggingW));
        dragging.set().accept((int) Math.round(dragging.min() + part * (dragging.max() - dragging.min())));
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
        dropdown = null;
        if (!closed && mouseX >= contentX() + contentW() / 2) {
            panelScroll = Math.max(0, panelScroll - (int) (vertical * 20));
        } else {
            scroll = Math.max(0, scroll - (int) (vertical * 20));
        }
        return true;
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (binding != null) return true;
        if (search.type(input)) return true;
        for (TextInput field : fields.values()) {
            if (field.type(input)) return true;
        }
        return super.charTyped(input);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (binding != null) {
            // Esc, Delete и Backspace убирают клавишу
            if (input.key() == GLFW.GLFW_KEY_ESCAPE || input.key() == GLFW.GLFW_KEY_DELETE
                    || input.key() == GLFW.GLFW_KEY_BACKSPACE) {
                DragonConfig.get().binds.remove(binding);
            } else {
                DragonConfig.get().binds.put(binding, input.key());
            }
            binding = null;
            return true;
        }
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
