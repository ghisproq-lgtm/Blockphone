package dev.blockphone.client;

import dev.blockphone.Blockphone;
import dev.blockphone.net.PrivacyPayloads.SetBlocked;
import dev.blockphone.net.PrivacyPayloads.SetDnd;
import dev.blockphone.server.PrivacyManager;
import dev.blockphone.server.call.CallManager;
import dev.blockphone.tripod.Tripods;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;

/** Funktionale Serverfaelle fuer eine frische integrierte Testwelt. */
final class MatrixServerCases {
    private MatrixServerCases() {}

    static void run(Minecraft mc, MatrixHarness.Checks checks) {
        var server = mc.getSingleplayerServer();
        if (server == null || !server.isSameThread()) {
            throw new IllegalStateException("Expected the integrated server thread");
        }
        ServerPlayer player = server.getPlayerList().getPlayers().stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("No test player"));
        UUID owner = player.getUUID();
        UUID fixture = UUID.randomUUID();

        checks.run("server.phone-possession", () -> {
            var inv = player.getInventory();
            var saved = inv.getItem(0);
            try {
                inv.setItem(0, new ItemStack(Blockphone.PHONE.get()));
                require(CallManager.hasPhone(player), "Inventory phone must count as present");
                inv.setItem(0, ItemStack.EMPTY);
                require(!CallManager.hasPhone(player), "Fresh player without phone must not count as present");
            } finally {
                inv.setItem(0, saved);
            }
        });
        checks.run("server.tripod-item-registration", () -> {
            var stack = new ItemStack(Tripods.TRIPOD_ITEM.get());
            require(!stack.isEmpty() && !stack.is(Blockphone.PHONE.get()), "Tripod must register as its own item");
        });
        checks.run("server.dnd-toggle", () -> {
            boolean before = PrivacyManager.isDnd(owner);
            try {
                PrivacyManager.onDnd(player, new SetDnd(true));
                require(PrivacyManager.isDnd(owner), "DND must enable");
                PrivacyManager.onDnd(player, new SetDnd(false));
                require(!PrivacyManager.isDnd(owner), "DND must disable");
            } finally {
                PrivacyManager.onDnd(player, new SetDnd(before));
            }
        });
        checks.run("server.block-unblock-policy", () -> {
            require(!PrivacyManager.eitherBlocked(owner, fixture), "New contact must be allowed");
            try {
                PrivacyManager.onSetBlocked(player, new SetBlocked(fixture, "MatrixFixture", true));
                require(PrivacyManager.isBlocked(owner, fixture), "Owner's block must be stored");
                require(PrivacyManager.eitherBlocked(fixture, owner), "A block must apply in both call directions");
                require(PrivacyManager.blockedWithAny(fixture, List.of(owner)), "Group policy must deny blocked contact");
            } finally {
                PrivacyManager.onSetBlocked(player, new SetBlocked(fixture, "MatrixFixture", false));
            }
            require(!PrivacyManager.eitherBlocked(owner, fixture), "Unblocking must restore contact");
        });
        checks.run("server.missed-call-persistence", () -> {
            UUID offline = UUID.randomUUID();
            UUID caller = UUID.randomUUID();
            var path = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                    .resolve("blockphone").resolve("missed_calls.json");
            dev.blockphone.server.call.MissedCalls.debugAdd(server, offline, caller, "MatrixCaller");
            require(dev.blockphone.server.call.MissedCalls.debugCount(server, offline, caller) == 1,
                    "Exactly one missed call must be queued");
            try (var reader = java.nio.file.Files.newBufferedReader(path)) {
                var entry = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject()
                        .getAsJsonObject(offline.toString()).getAsJsonObject(caller.toString());
                require(entry.get("count").getAsInt() == 1, "Saved missed-call count must match");
                require(entry.get("name").getAsString().equals("MatrixCaller"), "Saved caller name must match");
            } catch (java.io.IOException e) {
                throw new AssertionError("Cannot read world-local missed calls", e);
            }
        });
        checks.run("server.idle-call-state", () -> {
            require(CallManager.activePeers(owner).isEmpty(), "A fresh player must not already have a call");
            require(!CallManager.isMuted(owner), "A fresh player must not have call mute");
        });
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
