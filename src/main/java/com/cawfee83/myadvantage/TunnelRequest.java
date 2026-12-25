package com.cawfee83.myadvantage;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TunnelRequest(boolean stopAtOpening) implements CustomPacketPayload {
    public static final Type<TunnelRequest> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MyAdvantage.ID, "tunnel"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TunnelRequest> CODEC = StreamCodec.of(
        (buf,request)->buf.writeBoolean(request.stopAtOpening()),
        buf->new TunnelRequest(buf.readBoolean()));
    @Override public Type<TunnelRequest> type() { return TYPE; }
}
