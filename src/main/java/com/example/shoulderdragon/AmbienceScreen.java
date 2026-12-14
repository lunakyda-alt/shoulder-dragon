package com.example.shoulderdragon;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;

import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Маленькое окно атмосферы с четырьмя вкладками. */
public class AmbienceScreen extends Screen {
    private static final int W = 300;
    private static final int H = 252;
    private static final String[] TABS = {"atmosphere", "particles", "sky", "overlay"};
    private static int tab;

    private record Row(String key, Supplier<String> value, BooleanSupplier on, Runnable click) {}

    public AmbienceScreen() {
        super(Fonts.regular("Ambience"));
    }

    private static Row flag(String key, BooleanSupplier get, Runnable flip) {
        return new Row(key, null, get, flip);
    }

    private List<Row> rows() {
        DragonConfig c = DragonConfig.get();
        return switch (tab) {
            case 0 -> List.of(flag("winter", () -> c.ambience, () -> c.ambience = !c.ambience),
                    flag("snow", () -> c.snow, () -> c.snow = !c.snow),
                    flag("snowcover", () -> c.snowCover, () -> c.snowCover = !c.snowCover),
                    flag("lights", () -> c.lights, () -> c.lights = !c.lights),
                    flag("icicles", () -> c.icicles, () -> c.icicles = !c.icicles),
                    flag("snowmen", () -> c.snowmen, () -> c.snowmen = !c.snowmen),
                    flag("blizzard", () -> c.blizzard, () -> c.blizzard = !c.blizzard));
            case 1 -> List.of(flag("footprints", () -> c.footprints, () -> c.footprints = !c.footprints),
                    flag("sparkles", () -> c.sparkles, () -> c.sparkles = !c.sparkles),
                    flag("ribbon", () -> c.ribbon, () -> c.ribbon = !c.ribbon),
                    flag("steam", () -> c.breathSteam, () -> c.breathSteam = !c.breathSteam),
                    flag("fireflies", () -> c.fireflies, () -> c.fireflies = !c.fireflies),
                    flag("petals", () -> c.petals, () -> c.petals = !c.petals));
            case 2 -> List.of(flag("aurora", () -> c.aurora, () -> c.aurora = !c.aurora), new Row("time",
                    () -> Fonts.tr("time." + c.time.name().toLowerCase(Locale.ROOT)), null,
                    () -> c.time = DragonConfig.TimeMode.values()[(c.time.ordinal() + 1) % 4]));
            default -> List.of(flag("frost", () -> c.frost, () -> c.frost = !c.frost),
                    flag("cold", () -> c.coldAir, () -> c.coldAir = !c.coldAir),
                    flag("tint", () -> c.tint, () -> c.tint = !c.tint));
        };
    }

    private int left() { return (width - W) / 2; }
    private int top() { return (height - H) / 2; }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        DragonConfig config = DragonConfig.get();
        int accent = config.accentColor();
        int x = left(), y = top();
        Ui.round(context, x - 1, y - 1, W + 2, H + 2, 13, Shapes.alpha(accent, 0.3f));
        Ui.round(context, x, y, W, H, 12, 0xF8090B13);
        Ui.icon(context, Ui.MOUNTAIN, x + 12, y + 9, 14, 1.4f, accent);
        Fonts.drawBold(context, "Ambience", x + 32, y + 12, 0xFFF4F4F6);
        Fonts.drawBold(context, "x", x + W - 18, y + 11, 0xFFB89AA0);

        for (int i = 0; i < 4; i++) {
            int tx = x + 10 + i * 71;
            Ui.round(context, tx, y + 30, 67, 18, 7, tab == i ? Shapes.alpha(accent, 0.7f) : 0xFF10141F);
            String name = Fonts.tr("tab." + TABS[i]);
            Fonts.draw(context, name, tx + (67 - Fonts.width(name)) / 2, y + 35, 0xFFF4F4F6);
        }

        int row = y + 56;
        for (Row r : rows()) {
            Ui.round(context, x + 10, row, W - 20, 23, 7, 0xFF10141F);
            Fonts.draw(context, Fonts.tr("ambience." + r.key()), x + 20, row + 8, 0xFFC4C4CC);
            if (r.on() != null) {
                boolean on = r.on().getAsBoolean();
                Ui.round(context, x + W - 46, row + 6, 24, 12, 6, on ? accent : 0xFF222A3E);
                Ui.circle(context, on ? x + W - 28 : x + W - 40, row + 12, 5, on ? 0xFFF1ECF6 : 0xFF9A868B);
            } else {
                String value = r.value().get();
                int w = Fonts.width(value) + 16;
                Ui.round(context, x + W - 18 - w, row + 5, w, 14, 7, Shapes.alpha(accent, 0.5f));
                Fonts.draw(context, value, x + W - 10 - w, row + 8, 0xFFFFFFFF);
            }
            row += 27;
        }
        if (tab != 0 && !config.ambience) {
            Fonts.draw(context, Fonts.tr("ambience.off_hint"), x + 14, y + H - 14, 0xFF80808A);
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        int x = left(), y = top();
        if (mx >= x + W - 26 && mx < x + W - 6 && my >= y + 6 && my < y + 24) {
            close();
            return true;
        }
        for (int i = 0; i < 4; i++) {
            int tx = x + 10 + i * 71;
            if (mx >= tx && mx < tx + 67 && my >= y + 30 && my < y + 48) {
                tab = i;
                return true;
            }
        }
        int row = y + 56;
        for (Row r : rows()) {
            if (mx >= x + 10 && mx < x + W - 10 && my >= row && my < row + 23) {
                r.click().run();
                return true;
            }
            row += 27;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void removed() {
        DragonConfig.save();
    }

    @Override
    public void close() {
        if (client != null) client.setScreen(new DragonScreen());
    }
}
