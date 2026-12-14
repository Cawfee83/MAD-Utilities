package com.cawfee83.myadvantage;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TunnelRequest() implements CustomPacketPayload {
    public static final Type<TunnelRequest> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MyAdvantage.ID, "tunnel"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TunnelRequest> CODEC = StreamCodec.unit(new TunnelRequest());
    @Override public Type<TunnelRequest> type() { return TYPE; }
}
