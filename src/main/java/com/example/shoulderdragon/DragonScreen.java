package com.example.shoulderdragon;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

import java.util.Locale;

public class DragonScreen extends Screen {
    private static final int PANEL_W = 300;
    private static final int PANEL_H = 190;

    private ButtonWidget enabledButton;
    private ButtonWidget placeButton;
    private ButtonWidget sideButton;

    public DragonScreen() {
        super(Text.translatable("screen.shoulderdragon.title"));
    }

    private int left() { return (width - PANEL_W) / 2; }
    private int top() { return (height - PANEL_H) / 2; }

    @Override
    protected void init() {
        DragonConfig config = DragonConfig.get();
        int x = left() + 130;
        int y = top() + 28;
        int w = 160;

        enabledButton = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> {
            config.enabled = !config.enabled;
            refresh();
        }).dimensions(x, y, w, 20).build());

        placeButton = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> {
            DragonConfig.Place[] places = DragonConfig.Place.values();
            config.place = places[(config.place.ordinal() + 1) % places.length];
            refresh();
        }).dimensions(x, y + 26, w, 20).build());

        sideButton = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> {
            config.leftShoulder = !config.leftShoulder;
            refresh();
        }).dimensions(x, y + 52, w, 20).build());

        addDrawableChild(new SizeSlider(x, y + 78, w, 20));

        addDrawableChild(ButtonWidget.builder(Text.translatable("gui.done"), b -> close())
                .dimensions(x, y + 130, w, 20).build());

        refresh();
    }

    private void refresh() {
        DragonConfig config = DragonConfig.get();
        enabledButton.setMessage(Text.translatable("screen.shoulderdragon.enabled",
                Text.translatable(config.enabled ? "options.on" : "options.off")));
        placeButton.setMessage(Text.translatable("screen.shoulderdragon.place",
                Text.translatable("screen.shoulderdragon.place." + config.place.name().toLowerCase(Locale.ROOT))));
        sideButton.setMessage(Text.translatable("screen.shoulderdragon.side",
                Text.translatable(config.leftShoulder
                        ? "screen.shoulderdragon.side.left" : "screen.shoulderdragon.side.right")));
        sideButton.active = config.place == DragonConfig.Place.SHOULDER;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        int x = left();
        int y = top();
        context.fill(x, y, x + PANEL_W, y + PANEL_H, 0xE0140A1E);
        context.drawStrokedRectangle(x, y, PANEL_W, PANEL_H, 0xFF9B4DCA);
        context.fill(x + 10, y + 28, x + 120, y + 178, 0x60000000);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, top() + 10, 0xFFE79CFF);
        if (client != null && client.player != null) {
            int x = left() + 10;
            int y = top() + 28;
            InventoryScreen.drawEntity(context, x, y, x + 110, y + 150, 52, 0.0625f, mouseX, mouseY, client.player);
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

    private static class SizeSlider extends SliderWidget {
        private static final float RANGE = DragonConfig.MAX_SIZE - DragonConfig.MIN_SIZE;

        SizeSlider(int x, int y, int width, int height) {
            super(x, y, width, height, Text.empty(),
                    (DragonConfig.get().size - DragonConfig.MIN_SIZE) / RANGE);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Text.translatable("screen.shoulderdragon.size",
                    Math.round(DragonConfig.get().size * 100)));
        }

        @Override
        protected void applyValue() {
            DragonConfig.get().size = DragonConfig.MIN_SIZE + (float) value * RANGE;
        }
    }
}
