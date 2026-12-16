package com.example.shoulderdragon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Свой шрифт мода (Open Sans) вместо пиксельного шрифта игры. */
public final class Fonts {
    private static final Style[] REGULAR = styles("ui");
    private static final Style[] BOLD = styles("bold");
    private static final Style[] SMALL = styles("small");
    private static final Style[] MONO = styles("mono");
    private static final Style[] MONO_SMALL = styles("monos");
    private static final Style[] SERIF = styles("serif");

    private static Style[] styles(String name) {
        Style[] styles = new Style[6];
        for (int i = 0; i < styles.length; i++) {
            styles[i] = Style.EMPTY.withFont(new StyleSpriteSource.Font(
                    Identifier.of(ShoulderDragonClient.MOD_ID, name + (i + 1))));
        }
        return styles;
    }

    /** Буквы растрируются ровно под масштаб интерфейса, иначе края получаются рваными. */
    private static Style pick(Style[] styles) {
        int scale = (int) Math.round(MinecraftClient.getInstance().getWindow().getScaleFactor() * Hud.currentScale());
        return styles[Math.max(1, Math.min(styles.length, scale)) - 1];
    }

    public static void drawMono(DrawContext context, String text, int x, int y, int color) {
        context.drawText(MinecraftClient.getInstance().textRenderer, Text.literal(text).setStyle(pick(MONO)), x, y,
                color, false);
    }

    public static void drawMonoSmall(DrawContext context, String text, int x, int y, int color) {
        context.drawText(MinecraftClient.getInstance().textRenderer, Text.literal(text).setStyle(pick(MONO_SMALL)),
                x, y, color, false);
    }

    public static void drawSerif(DrawContext context, String text, int x, int y, int color) {
        context.drawText(MinecraftClient.getInstance().textRenderer, Text.literal(text).setStyle(pick(SERIF)), x, y,
                color, false);
    }

    public static int monoWidth(String text) {
        return width(Text.literal(text).setStyle(pick(MONO)));
    }

    public static int monoSmallWidth(String text) {
        return width(Text.literal(text).setStyle(pick(MONO_SMALL)));
    }

    public static int serifWidth(String text) {
        return width(Text.literal(text).setStyle(pick(SERIF)));
    }

    /** Обрезка для моноширинных шрифтов: small == true для мелкого. */
    public static String fitMono(String text, int width, boolean small) {
        String cut = text;
        while (cut.length() > 3 && (small ? monoSmallWidth(cut) : monoWidth(cut)) > width) {
            cut = cut.substring(0, cut.length() - (cut.endsWith("..") ? 3 : 1)) + "..";
        }
        return cut;
    }

    public static MutableText small(String text) {
        return Text.literal(text).setStyle(pick(SMALL));
    }

    public static int smallWidth(String text) {
        return width(small(text));
    }

    public static void drawSmall(DrawContext context, String text, int x, int y, int color) {
        draw(context, small(text), x, y, color);
    }

    /** Обрезает строку с многоточием, чтобы она влезла в ширину. */
    public static String fit(String text, int width, boolean bold) {
        String cut = text;
        while (cut.length() > 1 && (bold ? boldWidth(cut) : width(cut)) > width) {
            cut = cut.substring(0, cut.length() - (cut.endsWith("..") ? 3 : 1)) + "..";
        }
        return cut;
    }

    public static String fitSmall(String text, int width) {
        String cut = text;
        while (cut.length() > 3 && smallWidth(cut) > width) {
            cut = cut.substring(0, cut.length() - (cut.endsWith("..") ? 3 : 1)) + "..";
        }
        return cut;
    }

    public static MutableText regular(String text) {
        return Text.literal(text).setStyle(pick(REGULAR));
    }

    public static MutableText bold(String text) {
        return Text.literal(text).setStyle(pick(BOLD));
    }

    /** Чужой текст (например, ник с префиксом сервера) нашим шрифтом, цвета сохраняются. */
    public static MutableText styled(Text text) {
        return Text.empty().setStyle(pick(REGULAR)).append(text);
    }

    public static int width(Text text) {
        return MinecraftClient.getInstance().textRenderer.getWidth(text);
    }

    public static int width(String text) {
        return width(regular(text));
    }

    public static int boldWidth(String text) {
        return width(bold(text));
    }

    public static void draw(DrawContext context, String text, int x, int y, int color) {
        context.drawText(MinecraftClient.getInstance().textRenderer, regular(text), x, y, color, false);
    }

    public static void draw(DrawContext context, Text text, int x, int y, int color) {
        context.drawText(MinecraftClient.getInstance().textRenderer, text, x, y, color, false);
    }

    public static void drawBold(DrawContext context, String text, int x, int y, int color) {
        context.drawText(MinecraftClient.getInstance().textRenderer, bold(text), x, y, color, false);
    }

    /** Перевод строки мода. */
    public static String tr(String key, Object... args) {
        return Text.translatable("screen.shoulderdragon." + key, args).getString();
    }
}
