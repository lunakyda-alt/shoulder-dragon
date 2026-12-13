package com.example.shoulderdragon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Свои таблички над игроками. Показываются только там, где игра сама показала бы ник.
 * Предметы и здоровье видны, только если игрока видно: сквозь стены остаётся один ник.
 */
public final class Nametags {
    private static final Map<Integer, Text> VISIBLE = new HashMap<>();

    /** Вызывается из миксина вместо обычной таблички. */
    public static void add(int entityId, Text name) {
        VISIBLE.put(entityId, name);
    }

    public static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!DragonConfig.get().nametags || client.world == null || client.player == null) {
            VISIBLE.clear();
            return;
        }
        float tickDelta = client.getRenderTickCounter().getTickProgress(false);
        var camera = client.gameRenderer.getCamera();
        double yaw = Math.toRadians(camera.getYaw()), pitch = Math.toRadians(camera.getPitch());
        Vec3d forward = new Vec3d(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));

        for (Map.Entry<Integer, Text> entry : VISIBLE.entrySet()) {
            Entity entity = client.world.getEntityById(entry.getKey());
            if (!(entity instanceof PlayerEntity player)) continue;
            Vec3d at = player.getLerpedPos(tickDelta).add(0, player.getHeight() + 0.45, 0);
            if (at.subtract(CameraHolder.position).dotProduct(forward) <= 0) continue;
            Vec3d screen = client.gameRenderer.project(at);
            int x = (int) Math.round((screen.x + 1) / 2 * context.getScaledWindowWidth());
            int y = (int) Math.round((1 - screen.y) / 2 * context.getScaledWindowHeight());
            tag(context, player, entry.getValue(), x, y, client.player.canSee(player) && !player.isInvisible());
        }
        VISIBLE.clear();
    }

    private static void tag(DrawContext context, PlayerEntity player, Text name, int x, int y, boolean full) {
        Text shown = Fonts.styled(name);
        String health = full ? String.format(Locale.ROOT, "%.0f/%.0f",
                player.getHealth() + player.getAbsorptionAmount(), player.getMaxHealth()) : "";
        boolean friend = Friends.isFriend(player);
        int nameWidth = Fonts.width(shown);
        int width = nameWidth + (full ? Fonts.boldWidth(health) + 8 : 0) + 12;
        int left = x - width / 2;
        Ui.round(context, left, y - 7, width, 14, 4, friend ? 0xB0164A28 : 0xA8101012);
        Fonts.draw(context, shown, left + 6, y - 4, 0xFFFFFFFF);
        if (!full) return;
        Fonts.drawBold(context, health, left + 14 + nameWidth, y - 4, 0xFFFF6B6B);

        List<ItemStack> items = new ArrayList<>();
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
                EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND}) {
            ItemStack stack = player.getEquippedStack(slot);
            if (!stack.isEmpty()) items.add(stack);
        }
        if (items.isEmpty()) return;
        int row = items.size() * 14 + 4;
        Ui.round(context, x - row / 2, y - 23, row, 15, 4, 0x80101012);
        for (int i = 0; i < items.size(); i++) {
            Hud.item(context, items.get(i), x - row / 2 + 3 + i * 14, y - 22, 0.8f);
        }
    }
}
