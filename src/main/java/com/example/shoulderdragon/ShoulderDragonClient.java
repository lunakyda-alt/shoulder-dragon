package com.example.shoulderdragon;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.ActionResult;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.LivingEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class ShoulderDragonClient implements ClientModInitializer {
    public static final String MOD_ID = "shoulderdragon";

    private static KeyBinding happyKey;

    public static Text happyKeyName() {
        return happyKey.getBoundKeyLocalizedText();
    }

    @Override
    public void onInitializeClient() {
        DragonConfig.load();
        SnowBlocks.register();

        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of(MOD_ID, "main"));
        KeyBinding openMenu = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.shoulderdragon.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J,
                category));
        happyKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.shoulderdragon.happy", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, category));
        KeyBinding friendKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.shoulderdragon.friend", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenu.wasPressed()) {
                if (client.currentScreen == null && client.player != null) {
                    client.setScreen(new DragonScreen());
                }
            }
            while (happyKey.wasPressed()) {
                if (client.player != null) DragonState.emote(client.player);
            }
            DragonState.tick(client);
            WorldVisuals.tick(client);
            Targets.tick(client);
            while (friendKey.wasPressed()) Friends.toggle(client);
            KillEffects.tick(client);
            Winter.tick(client);
            SnowBlocks.tick(client);
            Snowmen.tick(client);
            Binds.tick(client);
            TestDummy.tick(client);
        });

        // Дракончик на плече и на голове (рисуется вместе с игроком)
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer<?> playerRenderer) {
                helper.register(new DragonFeatureRenderer(playerRenderer));
                helper.register(new ChinaHatRenderer(playerRenderer));
            }
        });

        // Летающие дракончики и имя (рисуются в мире, видны и от первого лица)
        WorldRenderEvents.BEFORE_TRANSLUCENT.register(FlyingDragonRenderer::render);
        WorldRenderEvents.BEFORE_TRANSLUCENT.register(WorldVisuals::render);
        WorldRenderEvents.BEFORE_TRANSLUCENT.register(TargetEsp::render);
        WorldRenderEvents.BEFORE_TRANSLUCENT.register(KillEffects::render);
        WorldRenderEvents.BEFORE_TRANSLUCENT.register(Winter::render);
        WorldRenderEvents.BEFORE_TRANSLUCENT.register(Snowmen::render);
        WorldRenderEvents.BEFORE_TRANSLUCENT.register(HitFx::render);
        WorldRenderEvents.BEFORE_BLOCK_OUTLINE.register(WorldVisuals::blockOutline);

        Hud.register();

        // пузырь в месте удара: только картинка, сам удар не меняется
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClient() && player == MinecraftClient.getInstance().player) {
                // по своим удар не отправляется
                if (Friends.blocksAttack(entity)) return ActionResult.FAIL;
                WorldVisuals.hit(entity);
                Targets.set(entity, 60, true);
                if (entity instanceof LivingEntity struck) {
                    HitFx.add(struck);
                }
                if (entity instanceof LivingEntity living) KillEffects.hit(living);
                // тестовый игрок живёт только у тебя, серверу про удар не сообщаем
                if (TestDummy.is(entity)) {
                    TestDummy.hit();
                    return ActionResult.FAIL;
                }
            }
            return ActionResult.PASS;
        });
    }
}
