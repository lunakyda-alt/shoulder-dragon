package com.example.shoulderdragon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;

import java.util.Locale;

/** Свои: друзья из списка, соклановцы по тегу и (не на FunTime) игроки из твоей команды. */
public final class Friends {
    public static boolean onFunTime() {
        ServerInfo server = MinecraftClient.getInstance().getCurrentServerEntry();
        return server != null && server.address.toLowerCase(Locale.ROOT).contains("funtime");
    }

    public static boolean isFriend(Entity entity) {
        DragonConfig config = DragonConfig.get();
        MinecraftClient client = MinecraftClient.getInstance();
        if (!(entity instanceof PlayerEntity other) || client.player == null) return false;
        String name = other.getName().getString();
        if (config.friends.stream().anyMatch(name::equalsIgnoreCase)) return true;

        String tag = config.clanTag.trim().toLowerCase(Locale.ROOT);
        if (!tag.isEmpty()) {
            StringBuilder shown = new StringBuilder(other.getDisplayName().getString());
            if (client.getNetworkHandler() != null) {
                PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(other.getUuid());
                if (entry != null && entry.getDisplayName() != null) shown.append(' ').append(entry.getDisplayName().getString());
            }
            // сам ник не считаем, только префиксы и суффиксы вокруг него
            if (shown.toString().replace(name, " ").toLowerCase(Locale.ROOT).contains(tag)) return true;
        }
        // на FunTime команды используются для префиксов, поэтому там они не в счёт
        return config.protectTeam && !onFunTime() && client.player.isTeammate(other);
    }

    public static boolean blocksAttack(Entity entity) {
        return DragonConfig.get().noFriendDamage && isFriend(entity);
    }

    /** Добавить или убрать игрока, на которого смотришь. */
    public static void toggle(MinecraftClient client) {
        if (client.player == null || !(client.targetedEntity instanceof PlayerEntity other)) return;
        DragonConfig config = DragonConfig.get();
        String name = other.getName().getString();
        boolean removed = config.friends.removeIf(name::equalsIgnoreCase);
        if (!removed) config.friends.add(name);
        client.player.sendMessage(Text.literal(Fonts.tr(removed ? "friend_removed" : "friend_added", name)), true);
        DragonConfig.save();
    }
}
