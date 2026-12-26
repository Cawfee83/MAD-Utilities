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
    static final KeyMapping EXCAVATE = new KeyMapping("key.myadvantage.excavate", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.myadvantage");
    private static final KeyMapping QUICK_TORCH = new KeyMapping("key.myadvantage.quick_torch", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.myadvantage");
    @EventBusSubscriber(modid = MyAdvantage.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent public static void register(RegisterKeyMappingsEvent event) { event.register(QUICK_TORCH); event.register(EXCAVATE); }
    }
    @EventBusSubscriber(modid = MyAdvantage.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
    public static final class Ticks {
        private static boolean sent;

        private static int saveDelay;
        @SubscribeEvent public static void scroll(net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent event) {
            Minecraft mc=Minecraft.getInstance();
            if(!EXCAVATE.isDown()||!net.minecraft.client.gui.screens.Screen.hasShiftDown()
                ||mc.screen!=null||mc.player==null||mc.player.isSpectator()||event.getScrollDeltaY()==0)return;
            event.setCanceled(true);
            Settings.MODE=Settings.MODE.offset(event.getScrollDeltaY()>0?-1:1);
            saveDelay=6;
        }

        @SubscribeEvent public static void attack(net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered event) {
            Minecraft mc = Minecraft.getInstance();
            if (!event.isAttack() || mc.player == null || mc.screen != null || !EXCAVATE.isDown() || !(mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return;
            event.setCanceled(true);
            event.setSwingHand(false);
            if (!sent) { sent = true; PacketDistributor.sendToServer(new TunnelRequest(Settings.MODE,Settings.MAX_BLOCKS)); }
        }
        @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            if (!mc.options.keyAttack.isDown() || !EXCAVATE.isDown()) sent = false;
            if(saveDelay>0 && (!EXCAVATE.isDown() || --saveDelay==0)){
                saveDelay=0;
                try{Settings.save();}
                catch(IllegalStateException ex){com.mojang.logging.LogUtils.getLogger().warn("Could not save pattern",ex);}
            }
            while (QUICK_TORCH.consumeClick()) {
                if (mc.player != null && mc.screen == null && mc.getConnection() != null) {
                    PacketDistributor.sendToServer(new TorchRequest());
                }
            }
        }
    }
}
