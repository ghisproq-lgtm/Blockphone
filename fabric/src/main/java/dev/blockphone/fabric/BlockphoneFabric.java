package dev.blockphone.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;

import dev.blockphone.*;
import dev.blockphone.tripod.*;
import dev.blockphone.server.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerPlayer;

public final class BlockphoneFabric implements ModInitializer {
    /** Fabric meldet den Beitritt, bevor der Spieler in der Spielerliste steht. Deshalb erst am Ende des Ticks begruessen. */
    private static final java.util.List<ServerPlayer> JOINING = new java.util.ArrayList<>();

    // PlayerList.remove laeuft im Server-Thread, auch bei einem Verbindungsabbruch.
    public static void leaving(ServerPlayer player) {
        JOINING.remove(player);
        if (player.server.getPlayerList().getPlayer(player.getUUID()) == player) {
            PhoneEvents.onLogout(player);
        }
    }

    @Override
    public void onInitialize() {
        PhoneColor.register();
        PhoneTotem.register();
        Tripods.register();
        var phone = Registry.register(BuiltInRegistries.ITEM, Blockphone.id("phone"), Blockphone.PHONE.get());
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, Blockphone.id("main"),
                FabricItemGroup.builder()
                        .title(Component.translatable("itemGroup.blockphone"))
                        .icon(phone::getDefaultInstance)
                        .displayItems((parameters, output) -> {
                            output.accept(phone);
                            for (var dye : net.minecraft.world.item.DyeColor.values()) output.accept(PhoneColor.phone(dye));
                            output.accept(Tripods.TRIPOD_ITEM.get());
                        }).build());
        var network = new dev.blockphone.net.PayloadRegistrar();
        dev.blockphone.net.ModNetwork.register(network);
        dev.blockphone.net.Protocol.register(network);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            PrivacyManager.enterWorld(server);
            JOINING.add(handler.player);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!JOINING.isEmpty()) {
                var joined = java.util.List.copyOf(JOINING);
                JOINING.clear();
                for (ServerPlayer p : joined) {
                    if (server.getPlayerList().getPlayer(p.getUUID()) != p || Platform.fake(p)) continue;
                    PhoneEvents.onLogin(p);
                    TripodManager.sendStatus(p);
                }
            }
            PhoneEvents.onServerTick(server);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            JOINING.clear();
            PhoneEvents.onServerStopped();
        });
        net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.COPY_FROM.register((old, player, alive) -> {
            if (old.getInventory() instanceof KeptPhonesHolder h) h.blockphone$flushKeptPhones();
            if (alive || old.isSpectator() || !BlockphoneConfig.KEEP_PHONE_ON_DEATH.get()
                    || old.level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY)) return;
            var inv = old.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                if (!inv.getItem(i).is(phone)) continue;
                var stack = inv.removeItemNoUpdate(i);
                if (player.getInventory().getItem(i).isEmpty()) player.getInventory().setItem(i, stack);
                else player.getInventory().placeItemBackInInventory(stack);
            }
        });
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) ->
                !(entity instanceof ServerPlayer player && TotemManager.savePlayer(player, source)));
    }
}
