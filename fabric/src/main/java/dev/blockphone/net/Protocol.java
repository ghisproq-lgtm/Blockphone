package dev.blockphone.net;

import dev.blockphone.Blockphone;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.Set;

/**
 * Fabric vergleicht keine Netzwerk-Nummern (NeoForge schon). Deshalb meldet jede Seite einen leeren Kanal an, in dem
 * ihre Nummer steht. Fehlt er auf der anderen Seite, wird nichts geschickt, statt falsch gelesene Pakete zu riskieren.
 */
public record Protocol() implements CustomPacketPayload {
    private static final String PREFIX = "protocol_";
    /** Versionen bis 0.5.6 melden noch keinen Kanal, sprechen aber Nummer 11. */
    private static final boolean SAME_AS_SILENT = ModNetwork.VERSION.equals("11");
    public static final Type<Protocol> TYPE = new Type<>(Blockphone.id(PREFIX + ModNetwork.VERSION));
    private static final StreamCodec<FriendlyByteBuf, Protocol> CODEC = StreamCodec.of((buf, p) -> {}, buf -> new Protocol());

    public static void register(PayloadRegistrar r) {
        r.playToServer(TYPE, CODEC, (p, from) -> {});
        r.playToClient(TYPE, CODEC, (p, from) -> {});
    }

    /** channels = alles, was die andere Seite versteht. */
    static boolean matches(Set<ResourceLocation> channels) {
        if (channels.contains(TYPE.id())) return true;
        return SAME_AS_SILENT && channels.stream()
                .noneMatch(id -> id.getNamespace().equals(Blockphone.MOD_ID) && id.getPath().startsWith(PREFIX));
    }

    @Override public Type<Protocol> type() { return TYPE; }
}
