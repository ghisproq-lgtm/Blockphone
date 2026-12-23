package dev.blockphone.client;

//? if <26.4 {
import com.mojang.authlib.GameProfile;
//?}
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
//? if <26.4 {
import net.minecraft.world.level.block.entity.SkullBlockEntity;
//?}

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Skin eines Spielers fuer die Koepfe in den Apps, auch wenn er gerade offline ist. Online kommt er aus der
 * Spielerliste, offline holt Minecraft ihn selbst bei Mojang (derselbe Weg wie bei Spielerkoepfen in der Welt).
 */
public final class PlayerHeads {
    private PlayerHeads() {}

    /** Offline geladene Konten, null = laedt noch oder gibt es nicht. */
//? if >=26.4 {
/*    private static final Map<UUID, java.util.function.Supplier<PlayerSkin>> PROFILES = new HashMap<>();
*///?} else {
    private static final Map<UUID, GameProfile> PROFILES = new HashMap<>();
//?}

    public static PlayerSkin skin(UUID id) {
        Minecraft mc = Minecraft.getInstance();
        PlayerInfo info = mc.getConnection() != null ? mc.getConnection().getPlayerInfo(id) : null;
        if (info != null) return info.getSkin();
        // Version 4 = echtes Konto. Server ohne Anmeldung geben Version 3 aus, dafuer gibt es keinen Skin.
        if (id.version() != 4) return DefaultPlayerSkin.get(id);
//? if >=26.4 {
/*        if (!PROFILES.containsKey(id)) {
            java.util.function.Supplier<PlayerSkin> pending = () -> DefaultPlayerSkin.get(id);
            PROFILES.put(id, pending);
            net.minecraft.world.item.component.ResolvableProfile.createUnresolved(id)
                    .resolveProfile(mc.localProfileResolver())
                    .thenAcceptAsync(profile -> PROFILES.replace(id, pending,
                            mc.getSkinManager().createLookup(profile, false)), mc);
        }
        return PROFILES.get(id).get();
*///?} else {
        if (!PROFILES.containsKey(id)) {
            PROFILES.put(id, null);
            SkullBlockEntity.fetchGameProfile(id).thenAcceptAsync(p -> p.ifPresent(x -> PROFILES.put(id, x)), mc);
        }
        GameProfile profile = PROFILES.get(id);
        return profile != null ? mc.getSkinManager().getInsecureSkin(profile) : DefaultPlayerSkin.get(id);
//?}
    }

    /** Beim Verlassen eines Servers: beim naechsten Mal neu holen (Skin geaendert, vorher kein Internet). */
    static void clear() {
        PROFILES.clear();
    }
}
