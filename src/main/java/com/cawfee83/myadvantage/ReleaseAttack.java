package com.cawfee83.myadvantage;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

record ReleaseAttack() implements CustomPacketPayload {
    static final ReleaseAttack INSTANCE = new ReleaseAttack();
    static final Type<ReleaseAttack> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MyAdvantage.ID, "release_attack"));
    static final StreamCodec<RegistryFriendlyByteBuf, ReleaseAttack> CODEC = StreamCodec.unit(INSTANCE);
    @Override public Type<ReleaseAttack> type() { return TYPE; }
}
