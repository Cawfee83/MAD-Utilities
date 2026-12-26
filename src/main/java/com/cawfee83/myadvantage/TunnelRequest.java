package com.cawfee83.myadvantage;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TunnelRequest(DigMode mode, int limit, net.minecraft.core.BlockPos target) implements CustomPacketPayload {
    public static final Type<TunnelRequest> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MyAdvantage.ID, "tunnel"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TunnelRequest> CODEC = StreamCodec.of(
        (buf,request)->{buf.writeEnum(request.mode());buf.writeVarInt(request.limit());buf.writeBlockPos(request.target());},
        buf->new TunnelRequest(buf.readEnum(DigMode.class),buf.readVarInt(),buf.readBlockPos()));
    @Override public Type<TunnelRequest> type() { return TYPE; }
}
