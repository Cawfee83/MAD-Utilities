package com.cawfee83.myadvantage;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

record StopExcavation() implements CustomPacketPayload {
    static final StopExcavation INSTANCE = new StopExcavation();
    static final Type<StopExcavation> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MyAdvantage.ID, "stop_excavation"));
    static final StreamCodec<RegistryFriendlyByteBuf, StopExcavation> CODEC = StreamCodec.unit(INSTANCE);
    @Override public Type<StopExcavation> type() { return TYPE; }
}
