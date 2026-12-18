package dev.blockphone.server;

import dev.blockphone.PhoneTotem;
import dev.blockphone.net.TotemPayloads;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gameevent.GameEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Totem im Handy auf dem Server: Einsetzen/Herausnehmen pruefen und beim Tod retten.
 *
 * <p>Rettung: Vanilla probiert ein echtes Totem in der Hand, bevor {@code die()} kommt. Erst wenn das
 * nichts war, kommt {@link LivingDeathEvent}. Dort brechen wir den Tod ab, wenn das Handy mit Totem in der
 * Nebenhand ist, und machen dasselbe wie Vanilla (Gesundheit, Effekte, Animation und Ton per Ereignis 35).
 * Prioritaet HIGH: vor Grabstein-Mods usw.; {@link KeepPhoneOnDeath} (LOWEST) prueft isCanceled.
 */
public final class TotemManager {
    private TotemManager() {}

    /** Mindestabstand zwischen zwei Wuenschen eines Spielers (Ticks). */
    private static final int COOLDOWN_TICKS = 10;
    private static final Map<UUID, Integer> LAST_USE = new HashMap<>();

    // ------------------------------------------------------------ Einsetzen / Herausnehmen

    public static void onUse(ServerPlayer player, TotemPayloads.Use msg) {
        if (!PhoneTotem.enabled() || player.isSpectator() || !player.isAlive()) return;
        int now = player.server.getTickCount();
        Integer last = LAST_USE.get(player.getUUID());
        if (last != null && now - last >= 0 && now - last < COOLDOWN_TICKS) return; // zu oft
        LAST_USE.put(player.getUUID(), now);

        ItemStack phone = PhoneTotem.targetPhone(player);
        if (phone.isEmpty()) return; // kein Handy im Inventar
        Inventory inv = player.getInventory();
        if (msg.insert()) {
            if (PhoneTotem.hasTotem(phone)) return; // schon eins drin
            int slot = PhoneTotem.findTotemSlot(player);
            if (slot < 0) return; // kein Totem im Inventar
            ItemStack one = inv.getItem(slot).split(1);
            inv.setChanged();
            PhoneTotem.setTotem(phone, one);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ARMOR_EQUIP_GOLD.value(), SoundSource.PLAYERS, 0.8f, 1.2f);
        } else {
            ItemStack totem = PhoneTotem.totem(phone);
            if (totem.isEmpty()) return;
            PhoneTotem.setTotem(phone, ItemStack.EMPTY);
            inv.placeItemBackInInventory(totem); // Inventar voll: faellt vor die Fuesse
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4f, 1.0f);
        }
        player.containerMenu.broadcastChanges();
    }

    // ------------------------------------------------------------ Rettung vor dem Tod

    public static boolean savePlayer(ServerPlayer player, DamageSource source) {
        if (!PhoneTotem.enabled()) return false;
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false; // /kill, Leere: wie beim echten Totem
        // Echtes Totem in einer Hand hat Vorrang. Ist es noch da, hat eine andere Mod es abgelehnt: nicht vordraengeln.
        for (InteractionHand hand : InteractionHand.values()) {
            if (player.getItemInHand(hand).is(Items.TOTEM_OF_UNDYING)) return false;
        }
        ItemStack phone = player.getItemInHand(InteractionHand.OFF_HAND);
        ItemStack totem = PhoneTotem.totem(phone);
        if (totem.isEmpty()) return false;
        // Andere Mods duerfen es wie ein normales Totem verbieten
        if (!dev.blockphone.Platform.allowTotem(player, source, totem.copy(), InteractionHand.OFF_HAND)) return false;

        PhoneTotem.setTotem(phone, ItemStack.EMPTY);
        player.awardStat(Stats.ITEM_USED.get(Items.TOTEM_OF_UNDYING), 1);
        CriteriaTriggers.USED_TOTEM.trigger(player, totem);
        player.gameEvent(GameEvent.ITEM_INTERACT_FINISH);
        player.setHealth(1.0F);
        dev.blockphone.Platform.clearEffects(player);
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 900, 1));
        player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 100, 1));
        player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 800, 0));
        player.level().broadcastEntityEvent(player, (byte) 35); // Totem-Animation und Ton bei allen
        player.containerMenu.broadcastChanges();
        return true;
    }

    // ------------------------------------------------------------ Aufraeumen

    public static void onLogout(ServerPlayer p) {
        LAST_USE.remove(p.getUUID());
    }

    public static void onServerStopped() {
        LAST_USE.clear();
    }
}
