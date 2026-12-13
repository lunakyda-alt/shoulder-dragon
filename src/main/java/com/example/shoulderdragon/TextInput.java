package com.example.shoulderdragon;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import org.lwjgl.glfw.GLFW;

import java.util.function.Consumer;

/** Своё поле ввода, чтобы текст писался тем же шрифтом, что и меню. */
public class TextInput {
    private static final int MAX = 24;
    private final String placeholder;
    private final Consumer<String> changed;
    String text;
    boolean focused;

    public TextInput(String placeholder, String text, Consumer<String> changed) {
        this.placeholder = placeholder;
        this.text = text;
        this.changed = changed;
    }

    public void draw(DrawContext context, int x, int y, int width) {
        context.enableScissor(x, y - 2, x + width, y + 12);
        boolean empty = text.isEmpty();
        String shown = empty ? placeholder : text;
        int textWidth = Fonts.width(shown);
        int offset = empty ? 0 : Math.max(0, textWidth - width + 4);
        Fonts.draw(context, shown, x - offset, y, empty ? 0xFF8F7C82 : 0xFFF1E9EC);
        if (focused && System.currentTimeMillis() / 500 % 2 == 0) {
            int caret = x + (empty ? 0 : textWidth - offset + 1);
            context.fill(caret, y - 1, caret + 1, y + 9, 0xFFF1E9EC);
        }
        context.disableScissor();
    }

    public boolean type(CharInput input) {
        if (!focused || !input.isValidChar() || text.length() >= MAX) return false;
        set(text + input.asString());
        return true;
    }

    public boolean key(KeyInput input) {
        if (!focused) return false;
        if (input.key() == GLFW.GLFW_KEY_BACKSPACE) {
            if (!text.isEmpty()) set(text.substring(0, text.offsetByCodePoints(text.length(), -1)));
        } else if (input.key() == GLFW.GLFW_KEY_ESCAPE || input.key() == GLFW.GLFW_KEY_ENTER) {
            focused = false;
        }
        return true;
    }

    private void set(String value) {
        text = value;
        changed.accept(value);
    }
}
