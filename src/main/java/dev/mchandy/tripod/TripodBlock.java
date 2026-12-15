package dev.mchandy.tripod;

import com.mojang.serialization.MapCodec;
import dev.mchandy.MCHandy;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Das Stativ. Rechtsklick mit dem Handy stellt es darauf, Rechtsklick mit leerer Hand nimmt es
 * wieder herunter, Shift+Rechtsklick mit leerer Hand dreht den Kopf (16 Stufen wie ein Schild), die Beine bleiben stehen.
 * Die Kamera schaut in die Richtung, in die man beim Aufstellen geschaut hat.
 */
public class TripodBlock extends BaseEntityBlock {
    public static final MapCodec<TripodBlock> CODEC = simpleCodec(TripodBlock::new);
    public static final IntegerProperty ROTATION = BlockStateProperties.ROTATION_16;

    /** Wo das Handy steht (Unterkante, in Blockeinheiten ueber dem Boden des Blocks). */
    public static final double PHONE_BASE = 22 / 16.0;

    private static final VoxelShape OUTLINE = Shapes.or(
            Block.box(1, 0, 1, 15, 17, 15),
            Block.box(5.5, 17, 5.5, 10.5, 22, 10.5));
    private static final VoxelShape COLLISION = Block.box(5, 0, 5, 11, 16, 11);

    public TripodBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(ROTATION, 0));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ROTATION);
    }

    /** Blickrichtung der Kamera in Grad (wie die Blickrichtung eines Spielers, 0 = Sueden). */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state,
                            @org.jetbrains.annotations.Nullable net.minecraft.world.entity.LivingEntity placer,
                            net.minecraft.world.item.ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        // Beine bleiben so stehen, wie aufgestellt; Shift+Rechtsklick dreht danach nur den Kopf
        if (level.getBlockEntity(pos) instanceof TripodBlockEntity be) be.setLegRot(state.getValue(ROTATION));
    }

    public static float yaw(BlockState state) {
        return RotationSegment.convertToDegrees(state.getValue(ROTATION));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        // oben muss Platz fuer das Handy sein
        if (!ctx.getLevel().getBlockState(ctx.getClickedPos().above()).canBeReplaced()) return null;
        return defaultBlockState().setValue(ROTATION, RotationSegment.convertToSegment(ctx.getRotation()));
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(ROTATION, rotation.rotate(state.getValue(ROTATION), 16));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(ROTATION, mirror.mirror(state.getValue(ROTATION), 16));
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        // alles zeichnet der TripodRenderer (Beine muessen frei drehbar sein, nicht nur in 90-Grad-Schritten)
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return OUTLINE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return COLLISION;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TripodBlockEntity(pos, state);
    }

    // ------------------------------------------------------------ Benutzen

    /** Rechtsklick mit einem Gegenstand: nur das Handy macht etwas, alles andere wird normal benutzt. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!stack.is(MCHandy.PHONE.get())) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if (!(level.getBlockEntity(pos) instanceof TripodBlockEntity be)) return ItemInteractionResult.FAIL;
        if (level.isClientSide) return be.hasPhone() ? ItemInteractionResult.CONSUME : ItemInteractionResult.SUCCESS;

        ServerPlayer sp = (ServerPlayer) player;
        if (be.hasPhone()) {
            sp.displayClientMessage(Component.translatable("tripod.mchandy.occupied"), true);
            return ItemInteractionResult.CONSUME;
        }
        if (TripodManager.hasPhoneOnTripod(sp)) {
            sp.displayClientMessage(Component.translatable("tripod.mchandy.already_placed"), true);
            return ItemInteractionResult.CONSUME;
        }
        ItemStack one = stack.copyWithCount(1);
        stack.shrink(1);
        be.put(one, sp.getUUID(), sp.getGameProfile().getName());
        TripodManager.placed(sp, (ServerLevel) level, pos);
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1f, 1.2f);
        sp.displayClientMessage(Component.translatable("tripod.mchandy.placed"), true);
        return ItemInteractionResult.SUCCESS;
    }

    /** Rechtsklick mit leerer Hand: Handy herausnehmen. Mit Shift: drehen. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof TripodBlockEntity be)) return InteractionResult.PASS;
        // leeres Stativ, Handy in der Nebenhand: weiter zur Nebenhand (die stellt das Handy darauf)
        if (!be.hasPhone() && !player.isSecondaryUseActive() && player.getOffhandItem().is(MCHandy.PHONE.get())) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;
        ServerPlayer sp = (ServerPlayer) player;

        if (player.isSecondaryUseActive()) {
            if (be.hasPhone() && !TripodManager.mayUse(sp, be)) {
                sp.displayClientMessage(TripodManager.notYours(be), true);
                return InteractionResult.CONSUME;
            }
            // Beine bleiben stehen (falls das Stativ ohne Aufstellen entstand: jetzt festhalten), nur der Kopf dreht
            if (be.legYawUnset()) be.setLegRot(state.getValue(ROTATION));
            int rot = (state.getValue(ROTATION) + 1) % 16;
            level.setBlock(pos, state.setValue(ROTATION, rot), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.LANTERN_HIT, SoundSource.BLOCKS, 0.6f, 1.6f);
            return InteractionResult.CONSUME;
        }

        if (!be.hasPhone()) {
            sp.displayClientMessage(Component.translatable("tripod.mchandy.empty_hint"), true);
            return InteractionResult.CONSUME;
        }
        if (!TripodManager.mayUse(sp, be)) {
            sp.displayClientMessage(TripodManager.notYours(be), true);
            return InteractionResult.CONSUME;
        }
        java.util.UUID owner = be.owner();
        ItemStack phone = be.take();
        TripodManager.cleared(sp.server, owner);
        TripodManager.giveBack(sp.serverLevel(), pos, phone, owner, sp);
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1f, 1.2f);
        return InteractionResult.CONSUME;
    }

    /** Abgebaut, gesprengt, ersetzt: das Handy geht an den Besitzer zurueck (oder faellt heraus). */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel sl
                && level.getBlockEntity(pos) instanceof TripodBlockEntity be && be.hasPhone()) {
            java.util.UUID owner = be.owner();
            ItemStack phone = be.take();
            TripodManager.cleared(sl.getServer(), owner);
            TripodManager.giveBack(sl, pos, phone, owner, null);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
