package dev.mchandy.tripod;

import dev.mchandy.MCHandy;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Das Stativ: Block, Item, Block-Objekt und die Ereignisse dazu. Alles in eigenen Dateien,
 * MCHandy ruft nur {@link #register(IEventBus)} auf.
 */
public final class Tripods {
    private Tripods() {}

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MCHandy.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MCHandy.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MCHandy.MOD_ID);

    public static final DeferredBlock<TripodBlock> TRIPOD = BLOCKS.register("tripod", () -> new TripodBlock(
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(0.8f)
                    .sound(SoundType.LANTERN)
                    .noOcclusion()
                    .pushReaction(PushReaction.BLOCK)));

    public static final DeferredItem<BlockItem> TRIPOD_ITEM = ITEMS.registerSimpleBlockItem(TRIPOD, new Item.Properties());

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TripodBlockEntity>> TRIPOD_BE =
            BLOCK_ENTITIES.register("tripod", () -> BlockEntityType.Builder.of(TripodBlockEntity::new, TRIPOD.get()).build(null));

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        modBus.addListener(Tripods::addToCreativeTab);
        NeoForge.EVENT_BUS.addListener(Tripods::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(Tripods::onBreak);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) TripodManager.sendStatus(p);
        });
    }

    private static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES
                || event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(TRIPOD_ITEM.get());
        }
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
    private static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer p)) return;
        if (!(event.getLevel().getBlockEntity(event.getPos()) instanceof TripodBlockEntity be) || !be.hasPhone()) return;
        if (!TripodManager.mayUse(p, be)) {
            event.setCanceled(true);
            p.displayClientMessage(TripodManager.notYours(be), true);
        }
    }
}
