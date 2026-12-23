package dev.blockphone.tripod;

import dev.blockphone.Blockphone;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
//? if <26.4 {
import net.minecraft.world.level.block.SoundType;
//?}
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.function.Supplier;

public final class Tripods {
//? if >=26.4 {
/*    private static final TripodBlock BLOCK = new TripodBlock(
            BlockBehaviour.Properties.of().setId(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.BLOCK, Blockphone.id("tripod")))
                    .mapColor(MapColor.METAL).strength(0.8f)
                    .sound(net.minecraft.world.level.block.sounds.BlockSoundSets.LANTERN)
                    .noOcclusion().pushReaction(PushReaction.IMMOVEABLE));
    private static final BlockItem ITEM = new BlockItem(BLOCK, new Item.Properties()
            .useBlockDescriptionPrefix()
            .setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM, Blockphone.id("tripod"))));
    private static final BlockEntityType<TripodBlockEntity> TYPE =
            new BlockEntityType<>(TripodBlockEntity::new, java.util.Set.of(BLOCK));
*///?} else {
    private static final TripodBlock BLOCK = new TripodBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(0.8f)
                    .sound(SoundType.LANTERN).noOcclusion().pushReaction(PushReaction.BLOCK));
    private static final BlockItem ITEM = new BlockItem(BLOCK, new Item.Properties());
    private static final BlockEntityType<TripodBlockEntity> TYPE =
            BlockEntityType.Builder.of(TripodBlockEntity::new, BLOCK).build(null);
//?}
    public static final Supplier<TripodBlock> TRIPOD = () -> BLOCK;
    public static final Supplier<BlockItem> TRIPOD_ITEM = () -> ITEM;
    public static final Supplier<BlockEntityType<TripodBlockEntity>> TRIPOD_BE = () -> TYPE;

    public static void register() {
        var id = Blockphone.id("tripod");
        Registry.register(BuiltInRegistries.BLOCK, id, BLOCK);
        Registry.register(BuiltInRegistries.ITEM, id, ITEM);
        Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id, TYPE);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            var state = level.getBlockState(hit.getBlockPos());
            if (state.is(BLOCK) && !player.isSpectator() && player.isSecondaryUseActive()
                    && hand == net.minecraft.world.InteractionHand.MAIN_HAND && player.getMainHandItem().isEmpty()
                    && !player.getOffhandItem().isEmpty() && level.mayInteract(player, hit.getBlockPos())) {
                return BLOCK.useWithoutItem(state, level, hit.getBlockPos(), player, hit);
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> {
            if (!state.is(BLOCK) || !(player instanceof ServerPlayer p)) return true;
            if (level.getBlockEntity(TripodBlock.lowerPos(state, pos)) instanceof TripodBlockEntity be
                    && be.hasPhone() && !TripodManager.mayUse(p, be)) {
                //? if >=26.4 {
                /*p.sendOverlayMessage(TripodManager.notYours(be));
                *///?} else {
                p.displayClientMessage(TripodManager.notYours(be), true);
                //?}
                return false;
            }
            return true;
        });
    }
}
