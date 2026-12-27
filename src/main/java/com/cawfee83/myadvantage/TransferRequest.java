package com.cawfee83.myadvantage;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

record TransferRequest(int menuId, Action action) implements CustomPacketPayload {
    enum Action { PUT_MATCHING, PUT_ALL, TAKE_MATCHING, TAKE_ALL, NEARBY }
    private static final Type<TransferRequest> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MyAdvantage.ID,"storage_transfer"));
    @Override public Type<TransferRequest> type(){ return TYPE; }

    private void write(RegistryFriendlyByteBuf buf){
        buf.writeVarInt(menuId);
        buf.writeEnum(action);
    }
    private static TransferRequest read(RegistryFriendlyByteBuf buf){
        return new TransferRequest(buf.readVarInt(), buf.readEnum(Action.class));
    }
    static void register(PayloadRegistrar registrar){
        StreamCodec<RegistryFriendlyByteBuf,TransferRequest> codec = StreamCodec.ofMember(TransferRequest::write,TransferRequest::read);
        registrar.playToServer(TYPE,codec,(request,ctx)->{
            if(ctx.player() instanceof ServerPlayer player) StorageTransfers.run(player,request);
        });
    }
}
