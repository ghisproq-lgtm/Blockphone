package dev.blockphone.tripod;

import dev.blockphone.Blockphone;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
//? if >=26.4 {
/*import net.minecraft.world.level.block.sounds.BlockSoundSets;
*///?} else {
import net.minecraft.world.level.block.SoundType;
//?}
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
//? if >=26.4 {
/*import net.minecraft.util.TriState;
*///?} else {
import net.neoforged.neoforge.common.util.TriState;
//?}
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Das Stativ: Block, Item, Block-Objekt und die Ereignisse dazu. Alles in eigenen Dateien,
 * Blockphone ruft nur {@link #register(IEventBus)} auf.
 */
public final class Tripods {
    private Tripods() {}

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Blockphone.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Blockphone.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Blockphone.MOD_ID);

//? if >=26.4 {
/*    public static final DeferredBlock<TripodBlock> TRIPOD = BLOCKS.registerBlock("tripod", TripodBlock::new,
            properties -> properties.mapColor(MapColor.METAL)
                    .strength(0.8f).sound(BlockSoundSets.LANTERN)
                    .noOcclusion().pushReaction(PushReaction.IMMOVEABLE));
*///?} else {
    public static final DeferredBlock<TripodBlock> TRIPOD = BLOCKS.register("tripod", () -> new TripodBlock(
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(0.8f)
                    .sound(SoundType.LANTERN)
                    .noOcclusion()
                    .pushReaction(PushReaction.BLOCK)));
//?}

//? if >=26.4 {
/*    public static final DeferredItem<BlockItem> TRIPOD_ITEM = ITEMS.registerSimpleBlockItem(TRIPOD);
*///?} else {
    public static final DeferredItem<BlockItem> TRIPOD_ITEM = ITEMS.registerSimpleBlockItem(TRIPOD, new Item.Properties());
//?}

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TripodBlockEntity>> TRIPOD_BE =
//? if >=26.4 {
/*            BLOCK_ENTITIES.register("tripod", () -> new BlockEntityType<>(TripodBlockEntity::new, java.util.Set.of(TRIPOD.get())));
*///?} else {
            BLOCK_ENTITIES.register("tripod", () -> BlockEntityType.Builder.of(TripodBlockEntity::new, TRIPOD.get()).build(null));
//?}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        NeoForge.EVENT_BUS.addListener(Tripods::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(Tripods::onBreak);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) TripodManager.sendStatus(p);
        });
    }

    /**
     * Shift+Rechtsklick mit leerer Hand soll das Stativ drehen, auch wenn in der Nebenhand etwas liegt
     * (Minecraft wuerde den Block beim Schleichen sonst ueberspringen).
     */
    private static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        if (!event.getEntity().isSecondaryUseActive() || !event.getEntity().getMainHandItem().isEmpty()) return;
        if (event.getLevel().getBlockState(event.getPos()).is(TRIPOD.get())) {
            event.setUseBlock(TriState.TRUE);
        }
    }

    /** Fremde koennen ein Stativ mit Handy nicht abbauen (sonst koennten sie das Handy klauen). */
//? if >=26.4 {
/*    private static void onBreak(net.neoforged.neoforge.event.level.block.BreakBlockEvent event) {
*///?} else {
    private static void onBreak(BlockEvent.BreakEvent event) {
//?}
        if (!(event.getPlayer() instanceof ServerPlayer p)) return;
        if (!event.getState().is(TRIPOD.get())) return;
        // auch der obere Teil (Kopf, Handy) gehoert zum Stativ darunter
        net.minecraft.core.BlockPos pos = TripodBlock.lowerPos(event.getState(), event.getPos());
        if (!(event.getLevel().getBlockEntity(pos) instanceof TripodBlockEntity be) || !be.hasPhone()) return;
        if (!TripodManager.mayUse(p, be)) {
            event.setCanceled(true);
            //? if >=26.4 {
            /*p.sendOverlayMessage(TripodManager.notYours(be));
            *///?} else {
            p.displayClientMessage(TripodManager.notYours(be), true);
            //?}
        }
    }
}
