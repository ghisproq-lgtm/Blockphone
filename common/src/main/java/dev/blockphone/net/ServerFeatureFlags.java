package dev.blockphone.net;

import dev.blockphone.Blockphone;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Vom Server festgelegte Funktionen fuer die aktuelle Spielsitzung. */
public record ServerFeatureFlags(boolean totemInPhone, boolean blockfeed) implements CustomPacketPayload {
    public static final Type<ServerFeatureFlags> TYPE = new Type<>(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Blockphone.MOD_ID, "server_features"));
    public static final StreamCodec<FriendlyByteBuf, ServerFeatureFlags> CODEC = StreamCodec.of(
            (buf, flags) -> { buf.writeBoolean(flags.totemInPhone()); buf.writeBoolean(flags.blockfeed()); },
            buf -> new ServerFeatureFlags(buf.readBoolean(), buf.readBoolean()));

    @Override public Type<ServerFeatureFlags> type() { return TYPE; }
}
