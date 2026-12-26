package com.cawfee83.myadvantage;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@Mod(MyAdvantage.ID)
public final class MyAdvantage {
    public static final String ID = "myadvantage";
    public MyAdvantage(IEventBus bus) {
        bus.addListener(this::registerPayloads);
        Settings.load();
    }
    private void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("3").playToServer(TunnelRequest.TYPE, TunnelRequest.CODEC, (message, context) -> {
            if (context.player() instanceof net.minecraft.server.level.ServerPlayer player) Tunnel.start(player,message.mode(),message.limit());
        });
        event.registrar("1").playToServer(TorchRequest.TYPE, TorchRequest.CODEC, (message, context) -> {
            if (context.player() instanceof net.minecraft.server.level.ServerPlayer player) {
                TorchPlacement.place(player);
            }
        });
    }
}
