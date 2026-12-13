package com.example.shoulderdragon;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

public class DragonScreen extends Screen {
    private static final int PANEL_W = 310;
    private static final int PANEL_H = 230;
    private static final int COLUMN_W = 170;
    private static final int ROW = 21;

    private static int tab = 0;
    private int row;

    public DragonScreen() {
        super(Text.translatable("screen.shoulderdragon.title"));
    }

    private int left() { return (width - PANEL_W) / 2; }
    private int top() { return (height - PANEL_H) / 2; }
    private int column() { return left() + 130; }
    private int nextY() { return top() + 46 + ROW * row++; }

    private static Text tr(String key, Object... args) {
        return Text.translatable("screen.shoulderdragon." + key, args);
    }

    private static Text value(String group, Enum<?> value) {
        return tr(group + "." + value.name().toLowerCase(Locale.ROOT));
    }

    private static <E extends Enum<E>> E next(E value) {
        E[] all = value.getDeclaringClass().getEnumConstants();
        return all[(value.ordinal() + 1) % all.length];
    }

    @Override
    protected void init() {
        DragonConfig c = DragonConfig.get();
        String[] tabs = {"look", "place", "effects"};
        for (int i = 0; i < tabs.length; i++) {
            int index = i;
            ButtonWidget button = addDrawableChild(ButtonWidget.builder(tr("tab." + tabs[i]), b -> {
                tab = index;
                clearAndInit();
            }).dimensions(column() + i * 58, top() + 22, 54, 18).build());
            button.active = tab != i;
        }

        row = 0;
        if (tab == 0) {
            cycle(() -> tr("color", value("color", c.color)), () -> c.color = next(c.color));
            cycle(() -> tr("eyes", value("eyes", c.eyes)), () -> c.eyes = next(c.eyes));
            cycle(() -> tr("hat", value("hat", c.hat)), () -> c.hat = next(c.hat));
            cycle(() -> tr("neck", value("neck", c.neck)), () -> c.neck = next(c.neck));
            toggle("glasses", () -> c.glasses, () -> c.glasses = !c.glasses);
            toggle("two", () -> c.twoDragons, () -> c.twoDragons = !c.twoDragons);
            cycle(() -> tr("color2", value("color", c.secondColor)), () -> c.secondColor = next(c.secondColor));
            TextFieldWidget name = new TextFieldWidget(textRenderer, column(), nextY(), COLUMN_W, 18, tr("name"));
            name.setMaxLength(24);
            name.setText(c.name);
            name.setPlaceholder(tr("name"));
            name.setChangedListener(text -> c.name = text);
            addDrawableChild(name);
        } else if (tab == 1) {
            toggle("enabled", () -> c.enabled, () -> c.enabled = !c.enabled);
            cycle(() -> tr("place", value("place", c.place)), () -> c.place = next(c.place));
            cycle(() -> tr("side", tr(c.leftShoulder ? "side.left" : "side.right")),
                    () -> c.leftShoulder = !c.leftShoulder);
            slider("size", 50, 200, Math.round(c.size * 100), v -> c.size = v / 100f);
            slider("up", -4, 8, c.offsetUp, v -> c.offsetUp = v);
            slider("out", -4, 4, c.offsetOut, v -> c.offsetOut = v);
            slider("forward", -4, 4, c.offsetForward, v -> c.offsetForward = v);
        } else {
            toggle("autofly", () -> c.autoFly, () -> c.autoFly = !c.autoFly);
            toggle("sleep", () -> c.sleep, () -> c.sleep = !c.sleep);
            toggle("particles", () -> c.particles, () -> c.particles = !c.particles);
            toggle("breath", () -> c.breath, () -> c.breath = !c.breath);
            toggle("sounds", () -> c.sounds, () -> c.sounds = !c.sounds);
        }

        addDrawableChild(ButtonWidget.builder(Text.translatable("gui.done"), b -> close())
                .dimensions(left() + 10, top() + PANEL_H - 28, 110, 20).build());
    }

    private void cycle(Supplier<Text> label, Runnable change) {
        addDrawableChild(ButtonWidget.builder(label.get(), b -> {
            change.run();
            b.setMessage(label.get());
        }).dimensions(column(), nextY(), COLUMN_W, 20).build());
    }

    private void toggle(String key, BooleanSupplier get, Runnable change) {
        cycle(() -> tr(key, Text.translatable(get.getAsBoolean() ? "options.on" : "options.off")), change);
    }

    private void slider(String key, int min, int max, int current, IntConsumer set) {
        Consumer<IntSlider> add = this::addDrawableChild;
        add.accept(new IntSlider(column(), nextY(), key, min, max, current, set));
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        int x = left();
        int y = top();
        context.fill(x, y, x + PANEL_W, y + PANEL_H, 0xE0140A1E);
        context.drawStrokedRectangle(x, y, PANEL_W, PANEL_H, 0xFF9B4DCA);
        context.fill(x + 10, y + 22, x + 120, y + 196, 0x60000000);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, top() + 8, 0xFFE79CFF);
        if (tab == 2) {
            context.drawCenteredTextWithShadow(textRenderer,
                    tr("happy_hint", ShoulderDragonClient.happyKeyName()), column() + COLUMN_W / 2,
                    top() + 46 + ROW * 5 + 8, 0xFFB9A6C8);
        }
        if (client != null && client.player != null) {
            int x = left() + 10;
            int y = top() + 22;
            InventoryScreen.drawEntity(context, x, y, x + 110, y + 174, 56, 0.0625f, mouseX, mouseY, client.player);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void removed() {
        DragonConfig.save();
    }

    private static class IntSlider extends SliderWidget {
        private final String key;
        private final int min;
        private final int max;
        private final IntConsumer set;

        IntSlider(int x, int y, String key, int min, int max, int current, IntConsumer set) {
            super(x, y, COLUMN_W, 20, Text.empty(), (current - min) / (double) (max - min));
            this.key = key;
            this.min = min;
            this.max = max;
            this.set = set;
            updateMessage();
        }

        private int number() {
            return (int) Math.round(min + value * (max - min));
        }

        @Override
        protected void updateMessage() {
            // родительский конструктор может вызвать это до того, как поля заполнены
            if (key != null) setMessage(tr(key, number()));
        }

        @Override
        protected void applyValue() {
            set.accept(number());
        }
    }
}
