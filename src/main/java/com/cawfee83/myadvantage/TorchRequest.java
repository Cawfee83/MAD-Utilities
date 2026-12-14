package com.cawfee83.myadvantage;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TorchRequest() implements CustomPacketPayload {
    public static final Type<TorchRequest> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MyAdvantage.ID, "quick_torch"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TorchRequest> CODEC = StreamCodec.unit(new TorchRequest());
    @Override public Type<TorchRequest> type() { return TYPE; }
}
