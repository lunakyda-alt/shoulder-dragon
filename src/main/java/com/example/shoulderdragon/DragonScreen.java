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
    private static final int SIDE_W = 122;
    private static final int CARD_H = 31;
    private static final int GAP = 5;
    private static final int PREVIEW_H = 86;

    // разделы боковой колонки: 0..4 совпадают с Modules, дальше свои страницы
    private static final int FAVORITES = 5, CONFIGS = 6, THEMES = 7;
    private static final int[] ORDER = {Modules.COMBAT, Modules.WORLD, Modules.SCREEN,
            Modules.COSMETIC, Modules.OTHER, FAVORITES, CONFIGS, THEMES};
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
    }

    // ---------- размеры ----------

    private static int tab; // 0 все, 1 включённые, 2 с клавишей
    private static final java.util.Set<String> COLLAPSED = new java.util.HashSet<>();
    private static final int MUTED2 = 0xFF5F6B72;
    private static final int PANEL = 0xFF0C1215;
    private static final int ROW = 0xFF0F171B;
    private static final int LINE = 0xFF1B262B;

    private int panelW() { return Math.min(640, width - 8); }
    private int panelH() { return Math.min(364, height - 8); }
    private int left() { return (width - panelW()) / 2; }
    private int top() { return (height - panelH()) / 2; }
    private int contentX() { return left() + SIDE_W + 10; }
    private int contentY() { return top() + 42; }
    private int contentW() { return panelW() - SIDE_W - 20; }
    private int contentH() { return panelH() - 42 - 22; }
    private int listW() { return Math.max(176, contentW() * 42 / 100); }
    private int setX() { return contentX() + listW() + 10; }
    private int setW() { return contentW() - listW() - 10; }

    private Modules.Module module(String key) {
        return modules.stream().filter(m -> m.key().equals(key)).findFirst().orElse(null);
    }

    private List<Modules.Module> inPage() {
        String q = query.trim().toLowerCase(Locale.ROOT);
        List<String> favorites = DragonConfig.get().favorites;
        return modules.stream().filter(m -> !q.isEmpty()
                ? Fonts.tr("module." + m.key()).toLowerCase(Locale.ROOT).contains(q)
                : page == FAVORITES ? favorites.contains(m.key()) : m.category() == page).toList();
    }

    private List<Modules.Module> visible() {
        return inPage().stream().filter(m -> switch (tab) {
            case 1 -> m.on() != null && m.on().getAsBoolean();
            case 2 -> DragonConfig.get().binds.containsKey(m.key());
            default -> true;
        }).toList();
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

    /** Переключатель-таблетка. */
    private void toggle(DrawContext context, int x, int y, float at, int accent) {
        Ui.round(context, x, y, 24, 12, 6, DragonMesh.mix(0xFF26323A, accent, at));
        Ui.circle(context, x + 6 + Math.round(12 * at), y + 6, 4.5f, 0xFFFFFFFF);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        DragonConfig config = DragonConfig.get();
        int accent = config.accentColor();
        int x = left(), y = top();
        hits.clear();

        box(context, x, y, panelW(), panelH(), 12, 0xF5070C0F, 0x26FFFFFF);
        sidebar(context, mouseX, mouseY, accent);
        context.fill(x + SIDE_W, y + 10, x + SIDE_W + 1, y + panelH() - 10, LINE);

        // сверху: поиск слева, подсказка про сохранение и конфиги справа
        int sw = Math.min(230, contentW() * 45 / 100);
        box(context, contentX(), y + 10, sw, 22, 8, ROW, search.focused ? accent : LINE);
        Ui.icon(context, Ui.SEARCH, contentX() + 8, y + 16, 10, 1.4f, MUTED);
        search.draw(context, contentX() + 24, y + 18, sw - 32);
        hit(contentX(), y + 10, sw, 22, (mx, b) -> search.focused = true);
        String chip = Fonts.tr("saved");
        int cw = Fonts.monoSmallWidth(chip) + 24;
        int cx = contentX() + contentW() - cw;
        box(context, cx, y + 10, cw, 22, 8, ROW, LINE);
        Ui.circle(context, cx + 10, y + 21, 2.5f, 0xFF4CD27A);
        Fonts.drawMonoSmall(context, chip, cx + 18, y + 18, MUTED);
        int configW = Fonts.monoSmallWidth(Fonts.tr("category.configs")) + 28;
        int configX = cx - configW - 6;
        box(context, configX, y + 10, configW, 22, 8, ROW, page == CONFIGS ? accent : LINE);
        Ui.icon(context, Ui.FOLDER, configX + 7, y + 16, 10, 1.4f, MUTED);
        Fonts.drawMonoSmall(context, Fonts.tr("category.configs"), configX + 20, y + 18, TEXT);
        hit(configX, y + 10, configW, 22, (mx, b) -> show(CONFIGS));

        if (query.isEmpty() && page == CONFIGS) {
            configs(context, accent);
        } else if (query.isEmpty() && page == THEMES) {
            themes(context, accent);
        } else {
            List<Modules.Module> list = visible();
            if ((opened == null || module(opened) == null) && !list.isEmpty()) opened = list.get(0).key();
            if (opened != null && list.stream().noneMatch(m -> m.key().equals(opened)) && !list.isEmpty()) {
                opened = list.get(0).key();
            }
            list(context, mouseX, mouseY, accent, list);
            Modules.Module open = opened == null ? null : module(opened);
            if (open != null && !list.isEmpty()) settings(context, mouseX, mouseY, accent, open);
        }

        // подсказка внизу
        String hint = Fonts.tr("hints");
        Fonts.drawMonoSmall(context, hint, x + panelW() - 14 - Fonts.monoSmallWidth(hint), y + panelH() - 15, MUTED2);
        if (dropdown != null) dropdown(context, mouseX, mouseY, accent);
    }

    private void show(int target) {
        page = target;
        scroll = 0;
        panelScroll = 0;
        opened = null;
        tab = 0;
        search.text = "";
        query = "";
    }

    private void sidebar(DrawContext context, int mouseX, int mouseY, int accent) {
        int x = left(), y = top(), h = panelH();
        Ui.gradient(context, x + 12, y + 12, 24, 24, 8, light(accent), accent);
        Ui.icon(context, Ui.WING, x + 15, y + 15, 18, 1.4f, 0xFFFFFFFF);
        Fonts.drawSerif(context, "Dragon", x + 42, y + 12, TEXT);
        Fonts.drawMonoSmall(context, "v4.11.0", x + 42, y + 29, MUTED2);

        int step = h < 320 ? 18 : 21;
        int row = y + 46;
        for (int i = 0; i < ORDER.length; i++) {
            if (i == 0 || i == 5) {
                Fonts.drawMonoSmall(context, Fonts.tr(i == 0 ? "section.modules" : "section.client"), x + 14, row + 1,
                        MUTED2);
                row += 13;
            }
            int target = ORDER[i];
            boolean active = page == target && query.isEmpty();
            int bx = x + 8, bw = SIDE_W - 16, bh = step - 2;
            if (active) {
                Ui.round(context, bx, row, bw, bh, 7, DragonMesh.mix(0xFF111A1F, accent, 0.2f));
                Ui.round(context, bx, row + 4, 2, bh - 8, 1, accent);
            } else if (mouseX >= bx && mouseX < bx + bw && mouseY >= row && mouseY < row + bh) {
                Ui.round(context, bx, row, bw, bh, 7, 0x10FFFFFF);
            }
            Ui.icon(context, ICONS[target], bx + 8, row + (bh - 10) / 2, 10, 1.4f, active ? TEXT : MUTED);
            Fonts.drawMono(context, Fonts.tr("category." + NAMES[target]), bx + 24, row + (bh - 8) / 2,
                    active ? TEXT : 0xFFB4BDC2);
            if (target <= Modules.OTHER) {
                long on = modules.stream().filter(m -> m.category() == target && m.on() != null
                        && m.on().getAsBoolean()).count();
                long all = modules.stream().filter(m -> m.category() == target).count();
                String count = on + "/" + all;
                Fonts.drawMonoSmall(context, count, bx + bw - 7 - Fonts.monoSmallWidth(count), row + (bh - 6) / 2,
                        on > 0 ? light(accent) : MUTED2);
            }
            hit(bx, row, bw, bh, (mx, b) -> show(target));
            row += step;
        }

        // внизу: игрок и выход
        int by = y + h - 40;
        Ui.round(context, x + 8, by, SIDE_W - 16, 30, 8, ROW);
        Ui.gradient(context, x + 14, by + 5, 20, 20, 10, light(accent), accent);
        String name = client != null && client.getSession() != null ? client.getSession().getUsername() : "Player";
        Fonts.drawMono(context, Fonts.fit(name, SIDE_W - 62, false), x + 40, by + 6, TEXT);
        Fonts.drawMonoSmall(context, Fonts.tr("exit"), x + 40, by + 18, MUTED2);
        Ui.icon(context, Ui.POWER, x + SIDE_W - 28, by + 9, 11, 1.5f, MUTED);
        hit(x + 8, by, SIDE_W - 16, 30, (mx, b) -> close());
    }

    private void list(DrawContext context, int mouseX, int mouseY, int accent, List<Modules.Module> list) {
        int lx = contentX(), lw = listW(), top = contentY();
        String title = query.isEmpty() ? Fonts.tr("category." + NAMES[page]) : Fonts.tr("results");
        List<Modules.Module> all = inPage();
        long live = all.stream().filter(m -> m.on() != null && m.on().getAsBoolean()).count();
        Fonts.drawSerif(context, title, lx, top - 2, TEXT);
        Fonts.drawMonoSmall(context, live + " / " + all.size() + " live", lx + Fonts.serifWidth(title) + 8, top + 6,
                MUTED2);

        // вкладки: все, включённые, с клавишей
        String[] tabs = {Fonts.tr("tab.all"), Fonts.tr("tab.on"), Fonts.tr("tab.bound")};
        int ty = top + 24, tw = lw / 3;
        Ui.round(context, lx, ty, lw, 20, 8, ROW);
        for (int i = 0; i < 3; i++) {
            int index = i;
            if (tab == i) Ui.round(context, lx + i * tw + 2, ty + 2, tw - 4, 16, 6, DragonMesh.mix(0xFF18242A, accent, 0.25f));
            Fonts.drawMonoSmall(context, tabs[i], lx + i * tw + (tw - Fonts.monoSmallWidth(tabs[i])) / 2, ty + 7,
                    tab == i ? TEXT : MUTED);
            hit(lx + i * tw, ty, tw, 20, (mx, b) -> {
                tab = index;
                scroll = 0;
            });
        }

        int rowH = 31, gap = 3, topY = ty + 26, bottom = contentY() + contentH();
        int total = list.size() * (rowH + gap);
        int visibleH = bottom - topY;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, total - visibleH)));
        context.enableScissor(lx - 2, topY, lx + lw + 2, bottom);
        for (int i = 0; i < list.size(); i++) {
            Modules.Module m = list.get(i);
            int y = topY + i * (rowH + gap) - scroll;
            if (y > bottom || y + rowH < topY) continue;
            row(context, mouseX, mouseY, accent, m, i, lx, y, lw, rowH, topY, bottom);
        }
        context.disableScissor();
        if (total > visibleH) {
            int bar = Math.max(18, visibleH * visibleH / total);
            int at = topY + (visibleH - bar) * scroll / (total - visibleH);
            Ui.round(context, lx + lw + 3, at, 2, bar, 1, DragonMesh.mix(accent, 0xFFFFFFFF, 0.3f));
        }
        if (list.isEmpty()) {
            Fonts.drawMonoSmall(context, Fonts.tr(page == FAVORITES && query.isEmpty() ? "no_favorites" : "nothing"),
                    lx + 4, topY + 8, MUTED);
        }
    }

    private void row(DrawContext context, int mouseX, int mouseY, int accent, Modules.Module m, int index, int x,
                     int y, int w, int h, int topY, int bottom) {
        boolean on = m.on() != null && m.on().getAsBoolean();
        float lit = smooth("card." + m.key(), on);
        boolean selected = m.key().equals(opened);
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h && mouseY >= topY && mouseY < bottom;
        if (selected) {
            box(context, x, y, w, h, 8, DragonMesh.mix(0xFF111B20, accent, 0.14f), Shapes.alpha(accent, 0.55f));
        } else {
            Ui.round(context, x, y, w, h, 8, hover ? 0xFF121C21 : ROW);
        }
        Fonts.drawMonoSmall(context, String.valueOf(index + 1), x + 7, y + 7, MUTED2);
        Ui.circle(context, x + 21, y + 10, 2.2f, DragonMesh.mix(0xFF2C3940, light(accent), lit));

        String bound = bindName(m.key());
        int right = x + w - 12 - (m.on() != null ? 30 : 0);
        if (!bound.isEmpty()) {
            String chip = "[" + bound + "]";
            right -= Fonts.monoSmallWidth(chip) + 4;
            Fonts.drawMonoSmall(context, chip, right + 4, y + 7, light(accent));
        }
        String name = Fonts.fit(Fonts.tr("module." + m.key()), right - (x + 30) - 4, false);
        Fonts.drawMono(context, Fonts.fitMono(Fonts.tr("module." + m.key()), right - (x + 30) - 4, false), x + 30, y + 5,
                DragonMesh.mix(0xFFB9C2C7, TEXT, lit));
        Fonts.drawMonoSmall(context, Fonts.fitMono("// " + Fonts.tr("desc." + m.key()), w - 42, true), x + 30, y + 18,
                MUTED2);
        if (m.on() != null) toggle(context, x + w - 34, y + 9, lit, accent);

        hitIn(topY, bottom, x, y, w, h, (mx, button) -> {
            opened = m.key();
            panelScroll = 0;
            dropdown = null;
            if (button == 0 && m.on() != null) Modules.toggle(m);
        });
    }

    private String bindName(String key) {
        if (key.equals(binding)) return "...";
        Integer code = DragonConfig.get().binds.get(key);
        return code == null ? "" : InputUtil.Type.KEYSYM.createFromCode(code).getLocalizedText().getString();
    }

    /** Заголовок раздела с рамкой; возвращает новую позицию по вертикали. */
    private int section(DrawContext context, String id, String title, int count, float[] icon, int x, int w, int row,
                        int accent, int topY, int bottom, int bodyHeight) {
        boolean closedSection = COLLAPSED.contains(id);
        int height = closedSection ? 24 : 24 + bodyHeight;
        box(context, x, row, w, height, 9, PANEL, LINE);
        Ui.icon(context, icon, x + 9, row + 7, 10, 1.4f, light(accent));
        Fonts.drawMono(context, title.toUpperCase(Locale.ROOT), x + 24, row + 8, TEXT);
        String number = String.valueOf(count);
        Fonts.drawMonoSmall(context, number, x + w - 26 - Fonts.monoSmallWidth(number), row + 9, MUTED2);
        Ui.icon(context, closedSection ? Ui.NEXT : Ui.DOWN, x + w - 19, row + 8, 9, 1.6f, MUTED);
        hitIn(topY, bottom, x, row, w, 24, (mx, b) -> {
            if (!COLLAPSED.remove(id)) COLLAPSED.add(id);
        });
        return height;
    }

    private void settings(DrawContext context, int mouseX, int mouseY, int accent, Modules.Module m) {
        int x = setX(), w = setW(), y = contentY() - 2, topY = y;
        int bottom = contentY() + contentH();
        boolean on = m.on() != null && m.on().getAsBoolean();

        // шапка: путь, название и переключатель
        Fonts.drawMonoSmall(context, (Fonts.tr("category." + NAMES[m.category()]) + " . MODULE").toUpperCase(Locale.ROOT),
                x, y, MUTED2);
        if (m.on() != null) {
            float at = smooth("head." + m.key(), on);
            toggle(context, x + w - 26, y - 1, at, accent);
            String state = Fonts.tr(on ? "state.on" : "state.off");
            Fonts.drawMonoSmall(context, state, x + w - 32 - Fonts.monoSmallWidth(state), y + 1, on ? light(accent) : MUTED);
            hit(x + w - 90, y - 3, 90, 17, (mx, b) -> Modules.toggle(m));
        }
        String bound = bindName(m.key());
        String name = Fonts.tr("module." + m.key());
        Fonts.drawSerif(context, name + " {", x, y + 12, TEXT);
        Fonts.drawMonoSmall(context, "@Bind(\"" + (bound.isEmpty() ? "-" : bound) + "\")",
                x + Fonts.serifWidth(name + " {") + 8, y + 22, MUTED);
        hit(x + Fonts.serifWidth(name + " {") + 6, y + 18, 70, 12, (mx, b) -> binding = m.key());
        Fonts.drawMonoSmall(context, Fonts.fitMono("/** " + Fonts.tr("desc." + m.key()) + " */", w, true), x, y + 36,
                MUTED2);
        boolean favorite = DragonConfig.get().favorites.contains(m.key());
        int starX = x + w - 14;
        Ui.icon(context, Ui.STAR, starX, y + 33, 11, 1.4f, favorite ? 0xFFFFC043 : MUTED2);
        hit(starX - 2, y + 31, 15, 15, (mx, b) -> {
            List<String> favorites = DragonConfig.get().favorites;
            if (!favorites.remove(m.key())) favorites.add(m.key());
        });

        int bodyTop = y + 52;
        panelScroll = Math.max(0, Math.min(panelScroll, Math.max(0, panelHeight - (bottom - bodyTop))));
        context.enableScissor(x - 2, bodyTop, x + w + 2, bottom);
        int row = bodyTop - panelScroll;
        int start = row;

        if (m.key().equals("dragon") && client != null && client.player != null) {
            Ui.round(context, x, row, w, PREVIEW_H - 4, 9, PANEL);
            InventoryScreen.drawEntity(context, x, row, x + w, row + PREVIEW_H - 6, 34, 0.0625f,
                    mouseX, mouseY, client.player);
            row += PREVIEW_H + 2;
        }

        List<Modules.Option> flags = new ArrayList<>(), modes = new ArrayList<>(), values = new ArrayList<>();
        for (Modules.Option o : m.options()) {
            if (o.slider() != null) values.add(o);
            else if (o.choices() != null) modes.add(o);
            else flags.add(o);
        }
        TextInput field = fields.get(m.key());
        int inner = w - 20;

        if (!modes.isEmpty()) {
            String id = m.key() + ".modes";
            int body = COLLAPSED.contains(id) ? 0 : modes.size() * 24 + 6;
            int h = section(context, id, Fonts.tr("section.modes"), modes.size(), Ui.TARGET_ICON, x, w, row, accent,
                    bodyTop, bottom, body);
            if (!COLLAPSED.contains(id)) {
                int ry = row + 28;
                for (Modules.Option o : modes) {
                    ry = modeRow(context, o, x, w, ry, accent, bodyTop, bottom);
                }
            }
            row += h + 6;
        }
        if (!flags.isEmpty() || field != null) {
            String id = m.key() + ".options";
            // галочки раскладываются по строкам, как на референсе
            List<int[]> places = new ArrayList<>();
            int cursor = 0, line = 0;
            for (Modules.Option o : flags) {
                int cw = Fonts.monoSmallWidth(Fonts.tr("option." + o.key())) + (o.on() != null ? 18 : 18
                        + Fonts.monoSmallWidth(o.value().get()) + 8);
                if (cursor > 0 && cursor + cw > inner) {
                    cursor = 0;
                    line++;
                }
                places.add(new int[] {cursor, line, cw});
                cursor += cw + 6;
            }
            int lines = flags.isEmpty() ? 0 : line + 1;
            int body = COLLAPSED.contains(id) ? 0 : lines * 22 + (field != null ? 26 : 0) + 6;
            int h = section(context, id, Fonts.tr("section.options"), flags.size() + (field != null ? 1 : 0),
                    Ui.GEAR, x, w, row, accent, bodyTop, bottom, body);
            if (!COLLAPSED.contains(id)) {
                int ry = row + 28;
                for (int i = 0; i < flags.size(); i++) {
                    chip(context, flags.get(i), x + 10 + places.get(i)[0], ry + places.get(i)[1] * 22,
                            places.get(i)[2], accent, bodyTop, bottom);
                }
                ry += lines * 22;
                if (field != null) {
                    box(context, x + 10, ry, w - 20, 18, 7, ROW, field.focused ? accent : LINE);
                    field.draw(context, x + 16, ry + 5, w - 32);
                    hitIn(bodyTop, bottom, x + 10, ry, w - 20, 18, (mx, b) -> field.focused = true);
                }
            }
            row += h + 6;
        }
        if (!values.isEmpty()) {
            String id = m.key() + ".values";
            int body = COLLAPSED.contains(id) ? 0 : values.size() * 24 + 6;
            int h = section(context, id, Fonts.tr("section.values"), values.size(), Ui.SCREEN, x, w, row, accent,
                    bodyTop, bottom, body);
            if (!COLLAPSED.contains(id)) {
                int ry = row + 28;
                for (Modules.Option o : values) {
                    sliderRow(context, o, x, w, ry, accent, bodyTop, bottom);
                    ry += 24;
                }
            }
            row += h + 6;
        }
        context.disableScissor();
        panelHeight = row - start;
    }

    /** Строка «название ... значение v» для выбора из списка. */
    private int modeRow(DrawContext context, Modules.Option o, int x, int w, int row, int accent, int topY, int bottom) {
        List<String> labels = o.choices().labels().get();
        String value = labels.get(o.choices().current().getAsInt());
        Fonts.drawMonoSmall(context, Fonts.tr("option." + o.key()), x + 12, row + 7, MUTED);
        int vw = Fonts.monoWidth(value) + 26;
        int vx = x + w - vw - 10;
        box(context, vx, row, vw, 19, 7, ROW, LINE);
        Fonts.drawMono(context, value, vx + 8, row + 5, TEXT);
        Ui.icon(context, Ui.DOWN, vx + vw - 15, row + 5, 8, 1.8f, MUTED);
        hitIn(topY, bottom, vx, row, vw, 19, (mx, b) -> {
            dropdown = o;
            dropW = Math.max(vw, 96);
            dropX = vx + vw - dropW;
            dropY = Math.min(row + 21, height - labels.size() * 15 - 8);
        });
        return row + 24;
    }

    /** Галочка-кнопка или маленькая кнопка со значением. */
    private void chip(DrawContext context, Modules.Option o, int x, int y, int w, int accent, int topY, int bottom) {
        String name = Fonts.tr("option." + o.key());
        if (o.on() != null) {
            float at = smooth("opt." + o.key() + x, o.on().getAsBoolean());
            box(context, x, y, w, 18, 7, DragonMesh.mix(ROW, accent, 0.3f * at),
                    DragonMesh.mix(LINE, accent, at));
            Ui.circle(context, x + 8, y + 9, 2.5f, DragonMesh.mix(0xFF2C3940, light(accent), at));
            Fonts.drawMonoSmall(context, name, x + 15, y + 6, DragonMesh.mix(MUTED, TEXT, at));
            hitIn(topY, bottom, x, y, w, 18, (mx, b) -> o.click().run());
        } else {
            String value = o.value().get();
            box(context, x, y, w, 18, 7, ROW, LINE);
            Fonts.drawMonoSmall(context, name, x + 8, y + 6, MUTED);
            Fonts.drawMonoSmall(context, value, x + w - 8 - Fonts.monoSmallWidth(value), y + 6, TEXT);
            hitIn(topY, bottom, x, y, w, 18, (mx, b) -> {
                o.click().run();
                DragonConfig.save();
            });
        }
    }

    /** Строка с ползунком: название, значение и полоса. */
    private void sliderRow(DrawContext context, Modules.Option o, int x, int w, int row, int accent, int topY,
                           int bottom) {
        Modules.Slider s = o.slider();
        String value = String.valueOf(s.get().getAsInt());
        Fonts.drawMonoSmall(context, Fonts.fitMono(Fonts.tr("option." + o.key()), w / 2 - 20, true), x + 12, row + 11,
                MUTED);
        int trackX = x + w / 2 + 6, length = w / 2 - 20 - Fonts.monoSmallWidth("000") - 8;
        float part = (s.get().getAsInt() - s.min()) / (float) (s.max() - s.min());
        Ui.round(context, trackX, row + 12, length, 3, 1, 0xFF26323A);
        int filled = Math.max(4, Math.round(length * part));
        Ui.gradient(context, trackX, row + 12, filled, 3, 1, light(accent), accent);
        Ui.circle(context, trackX + filled, row + 13, 4, 0xFFFFFFFF);
        Fonts.drawMonoSmall(context, value, x + w - 10 - Fonts.monoSmallWidth(value), row + 11, light(accent));
        hitIn(topY, bottom, trackX - 4, row + 6, length + 8, 15, (mx, b) -> {
            dragging = s;
            draggingX = trackX;
            draggingW = length;
            drag(mx);
        });
    }

    private void dropdown(DrawContext context, int mouseX, int mouseY, int accent) {
        List<String> labels = dropdown.choices().labels().get();
        hits.clear(); // пока список открыт, нажимается только он
        Modules.Option o = dropdown;
        box(context, dropX, dropY, dropW, labels.size() * 15 + 6, 7, 0xFF0E161A, accent);
        for (int i = 0; i < labels.size(); i++) {
            int iy = dropY + 3 + i * 15, index = i;
            boolean current = o.choices().current().getAsInt() == i;
            boolean hover = mouseX >= dropX && mouseX < dropX + dropW && mouseY >= iy && mouseY < iy + 15;
            if (current) Ui.round(context, dropX + 3, iy, dropW - 6, 14, 5, DragonMesh.mix(0xFF0E161A, accent, 0.5f));
            else if (hover) Ui.round(context, dropX + 3, iy, dropW - 6, 14, 5, 0x14FFFFFF);
            Fonts.drawMono(context, labels.get(i), dropX + 9, iy + 3, TEXT);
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
        if (mouseX >= setX() && !(page == CONFIGS || page == THEMES)) {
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
