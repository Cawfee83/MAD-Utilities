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
        TransferRequest.register(event.registrar("1"));
        var excavation = event.registrar("6");
        excavation.playToServer(ReleaseAttack.TYPE, ReleaseAttack.CODEC, (message, context) -> {
            if (context.player() instanceof net.minecraft.server.level.ServerPlayer player) Tunnel.releaseAttack(player);
        });
        excavation.playToServer(StopExcavation.TYPE, StopExcavation.CODEC, (message, context) -> {
            if (context.player() instanceof net.minecraft.server.level.ServerPlayer player) Tunnel.finish(player);
        });
        excavation.playToServer(TunnelRequest.TYPE, TunnelRequest.CODEC, (message, context) -> {
            if (context.player() instanceof net.minecraft.server.level.ServerPlayer player) Tunnel.start(player,message.mode(),message.limit(),message.target());
        });
        event.registrar("1").playToServer(TorchRequest.TYPE, TorchRequest.CODEC, (message, context) -> {
            if (context.player() instanceof net.minecraft.server.level.ServerPlayer player) {
                TorchPlacement.place(player);
            }
        });
    }
}
