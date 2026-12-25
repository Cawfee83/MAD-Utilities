package com.cawfee83.myadvantage;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class ClientControls {
    private static final KeyMapping QUICK_TORCH = new KeyMapping("key.myadvantage.quick_torch", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.myadvantage");
    @EventBusSubscriber(modid = MyAdvantage.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent public static void register(RegisterKeyMappingsEvent event) { event.register(QUICK_TORCH); }
    }
    @EventBusSubscriber(modid = MyAdvantage.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
    public static final class Ticks {
        private static boolean sent;

        @SubscribeEvent public static void tunnelMode(net.neoforged.neoforge.client.event.InputEvent.Key event) {
            if (event.getAction() != GLFW.GLFW_PRESS || (event.getModifiers() & GLFW.GLFW_MOD_ALT) == 0) return;
            int key = event.getKey();
            if (key != GLFW.GLFW_KEY_LEFT_BRACKET && key != GLFW.GLFW_KEY_RIGHT_BRACKET) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen != null || mc.player == null || mc.level == null || mc.player.isSpectator()) return;

            // With two modes, cycling in either direction selects the other one.
            Settings.STOP_AT_OPENING = !Settings.STOP_AT_OPENING;
            String label = Settings.STOP_AT_OPENING ? "Tunnel: Stop at opening" : "Tunnel: Long distance";
            try {
                Settings.save();
            } catch (IllegalStateException ex) {
                label += " (could not save)";
            }
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(label), true);
        }

        @SubscribeEvent public static void attack(net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered event) {
            Minecraft mc = Minecraft.getInstance();
            if (!event.isAttack() || mc.player == null || mc.screen != null || !alt() || !(mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return;
            event.setCanceled(true);
            event.setSwingHand(false);
            if (!sent) { sent = true; PacketDistributor.sendToServer(new TunnelRequest(Settings.STOP_AT_OPENING)); }
        }
        static boolean alt() {
            long window = Minecraft.getInstance().getWindow().getWindow();
            return GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_ALT) == GLFW.GLFW_PRESS || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_ALT) == GLFW.GLFW_PRESS;
        }

        @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            if (!mc.options.keyAttack.isDown() || !alt()) sent = false;
            while (QUICK_TORCH.consumeClick()) {
                if (mc.player != null && mc.screen == null && mc.getConnection() != null) {
                    PacketDistributor.sendToServer(new TorchRequest());
                }
            }
        }
    }
}
