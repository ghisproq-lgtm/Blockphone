package dev.blockphone.client;

import com.mojang.authlib.GameProfile;
import dev.blockphone.Blockphone;
import dev.blockphone.tripod.TripodBlock;
import dev.blockphone.tripod.Tripods;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.util.UUID;

/**
 * Nur fuer das Testfenster (gradlew runClientTestTripodModel): stellt drei Stative auf (zwei mit Handy,
 * eins leer, verschieden gedreht), einen Dorfbewohner zum Groessenvergleich daneben, und fotografiert
 * das Modell aus vielen Blickwinkeln ohne Hotbar/Chat nach run-test-tripod/screenshots/handyshot-modell_*.png.
 */
final class TripodModelShots {
    private TripodModelShots() {}

    private static volatile BlockPos base, t1, t2, t3;

    /** Blickpunkte: Name, Versatz der Kamera (Augen) zum Stativ 1, Zielhoehe ueber dem Stativ-Boden. */
    private record Shot(String name, double dx, double dy, double dz, BlockPos target, double ty) {}

    static void tick(Minecraft mc, IntegratedServer server, int ticks) {
        UUID uuid = mc.player.getUUID();
        if (ticks == 2) {
            try {
                NeoTestCompat.resize(mc, 1280, 720);
            } catch (Exception ignored) {
            }
        }
        if (ticks == 20) {
            mc.options.fov().set(55);
            mc.options.pauseOnLostFocus = false;
            cmd(server, "gamemode creative @a");
            cmd(server, "time set 6000");
            cmd(server, "gamerule doDaylightCycle false");
            cmd(server, "weather clear");
            server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
                if (sp == null) return;
                ServerLevel level = sp.serverLevel();
//? if >=26.4 {
/*                BlockPos s = level.getRespawnData().pos();
*///?} else {
                BlockPos s = level.getSharedSpawnPos();
//?}
                base = new BlockPos(s.getX(), level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, s.getX(), s.getZ()), s.getZ());
                t1 = base.offset(0, 0, 3);
                t2 = base.offset(4, 0, 3);
                t3 = base.offset(-4, 0, 3);
                sp.getInventory().clearContent();
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
                place(level, t1, 0, sp);
                place(level, t2, 6, FakePlayerFactory.get(level, new GameProfile(UUID.fromString("00000000-0000-0000-0000-00000000f070"), "Freund")));
                place(level, t3, 10, null);
                cmd(server, "summon villager " + (t1.getX() - 1.6) + " " + t1.getY() + " " + (t1.getZ() - 0.4)
                        + " {NoAI:1b,Silent:1b,Rotation:[200f,0f],VillagerData:{profession:\"minecraft:cartographer\",level:2,type:\"minecraft:plains\"}}");
                BlockPos w = t1.offset(0, 0, -6);
                cmd(server, "fill " + (w.getX() - 7) + " " + w.getY() + " " + w.getZ() + " " + (w.getX() + 7) + " "
                        + (w.getY() + 3) + " " + w.getZ() + " minecraft:spruce_planks");
                cmd(server, "fill " + (w.getX() - 7) + " " + (w.getY() - 1) + " " + (w.getZ() + 1) + " " + (w.getX() + 7) + " "
                        + (w.getY() - 1) + " " + (w.getZ() + 12) + " minecraft:grass_block");
            });
        }

        Shot[] shots = shots();
        int first = 60, gap = 30;
        for (int i = 0; i < shots.length; i++) {
            int at = first + i * gap;
            Shot sh = shots[i];
            if (ticks == at) {
                NeoTestCompat.hideHud(mc, true);
                teleport(server, uuid, Vec3.atBottomCenterOf(t1).add(sh.dx, sh.dy - 1.62, sh.dz), sh.target, sh.ty);
            }
            if (ticks == at + gap - 2) grab(mc, "modell_" + sh.name);
        }
        int end = first + shots.length * gap;
        // Gegenstand: Hotbar und in der Hand (mit Oberflaeche)
        if (ticks == end) {
            NeoTestCompat.hideHud(mc, false);
            server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
                if (sp == null) return;
                sp.getInventory().setItem(0, new ItemStack(Tripods.TRIPOD_ITEM.get()));
                sp.getInventory().setItem(1, new ItemStack(Blockphone.PHONE.get()));
            });
            NeoTestCompat.selectSlot(mc.player.getInventory(), 0);
            teleport(server, uuid, Vec3.atBottomCenterOf(t1).add(0.5, 0, 6), t1, 0.8);
        }
        if (ticks == end + 30) grab(mc, "modell_item");
        // Abends mit Fackeln: wie sieht es im Dunkeln aus?
        if (ticks == end + 32) {
            NeoTestCompat.hideHud(mc, true);
            cmd(server, "time set 13800");
            cmd(server, "setblock " + (t1.getX() + 1) + " " + t1.getY() + " " + (t1.getZ() + 2) + " minecraft:lantern");
            teleport(server, uuid, Vec3.atBottomCenterOf(t1).add(1.8, 0.0, 2.6), t1, 1.3);
        }
        if (ticks == end + 70) grab(mc, "modell_abend");
        if (ticks == end + 80) mc.stop();
    }

    private static Shot[] shots() {
        return new Shot[] {
                new Shot("vorne_schraeg", 1.9, 1.75, 2.4, t1, 1.35),
                new Shot("vorne", 0.0, 1.85, 2.3, t1, 1.55),
                new Shot("seite", 2.6, 1.5, 0.0, t1, 1.2),
                new Shot("hinten_schraeg", -1.9, 1.9, -2.4, t1, 1.3),
                new Shot("oben", 1.0, 3.2, 1.4, t1, 1.0),
                new Shot("kopf_nah", 0.9, 1.95, 1.1, t1, 1.6),
                new Shot("beine_nah", 1.3, 0.7, 1.5, t1, 0.4),
                new Shot("gruppe", 0.0, 2.2, 8.5, t1, 0.9),
                new Shot("weit", 2.0, 3.0, 13.0, t1, 0.9),
        };
    }

    private static void place(ServerLevel level, BlockPos pos, int rotation, Player owner) {
        level.setBlock(pos, Tripods.TRIPOD.get().defaultBlockState().setValue(TripodBlock.ROTATION, rotation), 3);
        if (owner == null) return;
        ItemStack phone = new ItemStack(Blockphone.PHONE.get());
        owner.setItemInHand(InteractionHand.MAIN_HAND, phone);
        level.getBlockState(pos).useItemOn(phone, level, owner, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false));
    }

    private static void teleport(IntegratedServer server, UUID uuid, Vec3 at, BlockPos lookAt, double lookY) {
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
            if (sp == null) return;
            Vec3 target = Vec3.atBottomCenterOf(lookAt).add(0, lookY, 0);
            Vec3 d = target.subtract(at.add(0, sp.getEyeHeight(), 0));
            float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            float pitch = (float) Math.toDegrees(-Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
            sp.getAbilities().flying = true;
            sp.onUpdateAbilities();
            sp.connection.teleport(at.x, at.y, at.z, yaw, pitch);
        });
    }

    private static void cmd(IntegratedServer server, String command) {
        server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
    }

    private static void grab(Minecraft mc, String name) {
        dev.blockphone.client.PhoneRenderTargets.save(mc.gameDirectory, "handyshot-" + name + ".png", mc.getMainRenderTarget(), c -> {});
    }
}
