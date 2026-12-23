package dev.blockphone.tripod;

//? if <26.4 {
import com.mojang.serialization.MapCodec;
//?}
import dev.blockphone.Blockphone;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
//? if <26.4 {
import net.minecraft.world.ItemInteractionResult;
//?}
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
//? if <26.4 {
import net.minecraft.world.level.LevelAccessor;
//?}
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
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
 *
 * <p>Das Stativ ist zwei Bloecke hoch (wie eine Tuer): unten Beine und Block-Objekt, oben ein
 * unsichtbarer Teil fuer Kopf und Handy. So treffen Klicks auf Kopf und Handy das Stativ; der Server
 * nimmt naemlich nur Klicks an, die hoechstens einen Block vom angeklickten Block entfernt liegen.
 * Alles, was oben passiert, wird an den unteren Teil weitergegeben.
 */
public class TripodBlock extends BaseEntityBlock {
//? if <26.4 {
    public static final MapCodec<TripodBlock> CODEC = simpleCodec(TripodBlock::new);
//?}
    public static final IntegerProperty ROTATION = BlockStateProperties.ROTATION_16;
    /** Unten = das eigentliche Stativ (mit Block-Objekt), oben = Kopf und Handy (nur Umriss, keine Kollision). */
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    /** Name der Taste "Handy oeffnen" (BlockphoneClient.OPEN_PHONE); der Client zeigt die belegte Taste an. */
    private static final String OPEN_KEY = "key.blockphone.open_phone";

    /** Wo das Handy steht (Unterkante, in Blockeinheiten ueber dem Boden des Blocks). */
    public static final double PHONE_BASE = 22 / 16.0;

    private static final VoxelShape OUTLINE = Block.box(1, 0, 1, 15, 16, 15);
    private static final VoxelShape COLLISION = Block.box(5, 0, 5, 11, 16, 11);

    // Oberer Teil in Pixeln, Kopf nach Sueden gedreht (Drehung 0), y ab Boden des unteren Blocks (16 = Grenze)
    /** Teller, Kugelgelenk und Halter samt Klemmbacken (aus tripod_head.json). */
    private static final double[] HEAD = {4.6, 16, 5.75, 11.4, 26.5, 10.25};
    /** Griff nach hinten (schraeg, grob umfasst). */
    private static final double[] GRIP = {7.25, 16, -1.5, 8.75, 23.5, 6.75};
    /** Handy im Halter (wie TripodRenderer: Grundlinie PHONE_BASE, 0.8-fach, Modell phone_body.json). */
    private static final double[] PHONE = {5.4, 22, 7.2, 10.6, 31.7, 8.6};
    /** Umriss oben je Drehung: [Drehung][0 = ohne Handy, 1 = mit Handy]. */
    private static final VoxelShape[][] TOP = new VoxelShape[16][2];

    static {
        for (int r = 0; r < 16; r++) {
            float yaw = RotationSegment.convertToDegrees(r);
            VoxelShape head = Shapes.or(turned(HEAD, yaw), turned(GRIP, yaw));
            TOP[r][0] = head;
            TOP[r][1] = Shapes.or(head, turned(PHONE, yaw));
        }
    }

    /**
     * Ein Kasten des Kopfes, um die Mittelachse gedreht wie im TripodRenderer (YP um -yaw), als
     * umfassender Kasten im oberen Block. Was ueber den Block hinausragt, wird abgeschnitten.
     */
    private static VoxelShape turned(double[] b, float yaw) {
        double a = Math.toRadians(-yaw), cos = Math.cos(a), sin = Math.sin(a);
        double minX = 16, minZ = 16, maxX = 0, maxZ = 0;
        for (int i = 0; i < 4; i++) {
            double x = (i & 1) == 0 ? b[0] - 8 : b[3] - 8;
            double z = (i & 2) == 0 ? b[2] - 8 : b[5] - 8;
            double rx = x * cos + z * sin + 8, rz = -x * sin + z * cos + 8;
            minX = Math.min(minX, rx); maxX = Math.max(maxX, rx);
            minZ = Math.min(minZ, rz); maxZ = Math.max(maxZ, rz);
        }
        return Block.box(clamp(minX), clamp(b[1] - 16), clamp(minZ), clamp(maxX), clamp(b[4] - 16), clamp(maxZ));
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(16, v));
    }

    public TripodBlock(Properties properties) {
        super(properties.forceSolidOn()); // Fluessigkeiten ersetzen keine Haelfte; die Kollision bleibt schmal.
        registerDefaultState(stateDefinition.any().setValue(ROTATION, 0).setValue(HALF, DoubleBlockHalf.LOWER));
    }

//? if <26.4 {
    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }
//?}

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ROTATION, HALF);
    }

    /** Blickrichtung der Kamera in Grad (wie die Blickrichtung eines Spielers, 0 = Sueden). */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state,
                            @org.jetbrains.annotations.Nullable net.minecraft.world.entity.LivingEntity placer,
                            net.minecraft.world.item.ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        // Beine bleiben so stehen, wie aufgestellt; Shift+Rechtsklick dreht danach nur den Kopf
        if (level.getBlockEntity(pos) instanceof TripodBlockEntity be) be.setLegRot(state.getValue(ROTATION));
        placeTop(level, pos, state);
    }

    /** true fuer den unteren Teil (Beine, Block-Objekt). */
    public static boolean isLower(BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER;
    }

    /** Position des unteren Teils, egal welcher Teil angeklickt wurde. */
    public static BlockPos lowerPos(BlockState state, BlockPos pos) {
        return isLower(state) ? pos : pos.below();
    }

    /**
     * Setzt den oberen Teil auf den unteren, wenn dort Platz ist. Stative aus aelteren Versionen
     * haben noch keinen; sie bekommen ihn beim naechsten Benutzen.
     */
    static void placeTop(Level level, BlockPos pos, BlockState lower) {
        if (level.isClientSide || !lower.is(Tripods.TRIPOD.get()) || !isLower(lower)) return;
        BlockPos up = pos.above();
        BlockState there = level.getBlockState(up);
        if (there.is(lower.getBlock())) {
            if (!isLower(there) && !there.getValue(ROTATION).equals(lower.getValue(ROTATION))) {
                level.setBlock(up, there.setValue(ROTATION, lower.getValue(ROTATION)), Block.UPDATE_ALL);
            }
            return;
        }
        if (!there.canBeReplaced() || !there.getFluidState().isEmpty() || level.isOutsideBuildHeight(up)) return;
        level.setBlock(up, lower.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
    }

    public static float yaw(BlockState state) {
        return RotationSegment.convertToDegrees(state.getValue(ROTATION));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        // oben muss Platz fuer das Handy sein
        BlockPos pos = ctx.getClickedPos();
        if (ctx.getLevel().isOutsideBuildHeight(pos.above())) return null;
        BlockState above = ctx.getLevel().getBlockState(pos.above());
        if (!above.canBeReplaced(ctx) || !above.getFluidState().isEmpty()) return null;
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
        // alles zeichnet der TripodRenderer (Beine muessen frei drehbar sein, nicht nur in 90-Grad-Schritten);
        // der obere Teil ist unsichtbar, Kopf und Handy gehoeren zum Bild des unteren
//? if >=26.4 {
/*        return RenderShape.INVISIBLE;
*///?} else {
        return isLower(state) ? RenderShape.ENTITYBLOCK_ANIMATED : RenderShape.INVISIBLE;
//?}
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return isLower(state) ? OUTLINE : topShape(state, level, pos);
    }

    /** Umriss oben: Kopf in seiner Drehung, mit Handy etwas hoeher. */
    private static VoxelShape topShape(BlockState state, BlockGetter level, BlockPos pos) {
        BlockState below = level.getBlockState(pos.below());
        int rot = below.is(state.getBlock()) ? below.getValue(ROTATION) : state.getValue(ROTATION);
        boolean phone = level.getBlockEntity(pos.below()) instanceof TripodBlockEntity be && be.hasPhone();
        return TOP[rot][phone ? 1 : 0];
    }

    /** Ganzer Umriss beider Teile, vom unteren Block aus gesehen (fuer die Umrisslinie auf dem Client). */
    public static VoxelShape fullShape(BlockGetter level, BlockPos lowerPos) {
        BlockState lower = level.getBlockState(lowerPos);
        BlockState upper = level.getBlockState(lowerPos.above());
        if (!lower.is(Tripods.TRIPOD.get()) || !isLower(lower)) return Shapes.empty();
        if (!upper.is(Tripods.TRIPOD.get()) || isLower(upper)) return OUTLINE;
        return Shapes.or(OUTLINE, topShape(upper, level, lowerPos.above()).move(0, 1, 0));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        // oben keine Kollision: man soll nicht auf dem Handy stehen koennen (wie bisher)
        return isLower(state) ? COLLISION : Shapes.empty();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return isLower(state) ? new TripodBlockEntity(pos, state) : null;
    }

    /** Eine Haelfte ohne ihren passenden Gegenpart darf nicht stehen bleiben. */
    private boolean lostOtherHalf(BlockState state, Direction dir, BlockState neighbor) {
        boolean lower = isLower(state);
        return dir == (lower ? Direction.UP : Direction.DOWN)
                && (!neighbor.is(this) || isLower(neighbor) == lower);
    }

//? if >=26.4 {
/*    @Override
    protected BlockState updateShape(BlockState state, net.minecraft.world.level.LevelReader level,
                                     net.minecraft.world.level.ScheduledTickAccess ticks, BlockPos pos,
                                     Direction dir, BlockPos neighborPos, BlockState neighbor,
                                     net.minecraft.util.RandomSource random) {
        if (lostOtherHalf(state, dir, neighbor)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, level, ticks, pos, dir, neighborPos, neighbor, random);
    }
*///?} else {
    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        if (lostOtherHalf(state, dir, neighbor)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, dir, neighbor, level, pos, neighborPos);
    }
//?}

    /**
     * Wer den oberen Teil abbaut, baut das ganze Stativ ab (im Kreativmodus ohne Drop).
     * Ob er das darf, hat Tripods.onBreak schon geprueft.
     */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && !isLower(state)) {
            BlockPos below = pos.below();
            BlockState lower = level.getBlockState(below);
            if (lower.is(this) && isLower(lower)) {
                if (player.isCreative()) {
                    level.setBlock(below, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                    level.levelEvent(player, 2001, below, Block.getId(lower));
                } else {
                    level.destroyBlock(below, true, player);
                }
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    // ------------------------------------------------------------ Benutzen

    /** Rechtsklick mit einem Gegenstand: nur das Handy macht etwas, alles andere wird normal benutzt. */
    @Override
//? if >=26.4 {
/*    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
*///?} else {
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
//?}
                                              Player player, InteractionHand hand, BlockHitResult hit) {
//? if >=26.4 {
/*        if (stack.isEmpty()) return InteractionResult.TRY_WITH_EMPTY_HAND;
*///?} else {
        if (stack.isEmpty()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
//?}
        if (!isLower(state)) {
            // Klick auf Kopf oder Handy: gilt fuer das Stativ darunter
            BlockState lower = level.getBlockState(pos.below());
//? if >=26.4 {
/*            if (!lower.is(this) || !isLower(lower)) return InteractionResult.FAIL;
*///?} else {
            if (!lower.is(this) || !isLower(lower)) return ItemInteractionResult.FAIL;
//?}
            return useItemOn(stack, lower, level, pos.below(), player, hand, hit);
        }
//? if >=26.4 {
/*        if (!stack.is(Blockphone.PHONE.get())) return InteractionResult.PASS;
*///?} else {
        if (!stack.is(Blockphone.PHONE.get())) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
//?}
//? if >=26.4 {
/*        if (!(level.getBlockEntity(pos) instanceof TripodBlockEntity be)) return InteractionResult.FAIL;
*///?} else {
        if (!(level.getBlockEntity(pos) instanceof TripodBlockEntity be)) return ItemInteractionResult.FAIL;
//?}
//? if >=26.4 {
/*        if (level.isClientSide) return be.hasPhone() ? InteractionResult.CONSUME : InteractionResult.SUCCESS;
*///?} else {
        if (level.isClientSide) return be.hasPhone() ? ItemInteractionResult.CONSUME : ItemInteractionResult.SUCCESS;
//?}

        ServerPlayer sp = (ServerPlayer) player;
        if (be.hasPhone()) {
            //? if >=26.4 {
            /*sp.sendOverlayMessage(Component.translatable("tripod.blockphone.occupied"));
            *///?} else {
            sp.displayClientMessage(Component.translatable("tripod.blockphone.occupied"), true);
            //?}
//? if >=26.4 {
/*            return InteractionResult.CONSUME;
*///?} else {
            return ItemInteractionResult.CONSUME;
//?}
        }
        if (TripodManager.hasPhoneOnTripod(sp)) {
            //? if >=26.4 {
            /*sp.sendOverlayMessage(Component.translatable("tripod.blockphone.already_placed"));
            *///?} else {
            sp.displayClientMessage(Component.translatable("tripod.blockphone.already_placed"), true);
            //?}
//? if >=26.4 {
/*            return InteractionResult.CONSUME;
*///?} else {
            return ItemInteractionResult.CONSUME;
//?}
        }
        placeTop(level, pos, state);
        ItemStack one = stack.copyWithCount(1);
        stack.shrink(1);
        be.put(one, sp.getUUID(), sp.getGameProfile().getName());
        TripodManager.placed(sp, (ServerLevel) level, pos);
        dev.blockphone.server.PhoneAdvancements.award(sp, dev.blockphone.server.PhoneAdvancements.TRIPOD);
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1f, 1.2f);
        // Hinweis mit der Taste, die der Spieler fuer "Handy oeffnen" belegt hat (loest der Client auf)
        //? if >=26.4 {
        /*sp.sendOverlayMessage(Component.translatable("tripod.blockphone.placed", Component.keybind(OPEN_KEY)));
        *///?} else {
        sp.displayClientMessage(Component.translatable("tripod.blockphone.placed", Component.keybind(OPEN_KEY)), true);
        //?}
//? if >=26.4 {
/*        return InteractionResult.SUCCESS;
*///?} else {
        return ItemInteractionResult.SUCCESS;
//?}
    }

    /** Rechtsklick mit leerer Hand: Handy herausnehmen. Mit Shift: drehen. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!isLower(state)) {
            BlockState lower = level.getBlockState(pos.below());
            if (!lower.is(this) || !isLower(lower)) return InteractionResult.PASS;
            return useWithoutItem(lower, level, pos.below(), player, hit);
        }
        if (!(level.getBlockEntity(pos) instanceof TripodBlockEntity be)) return InteractionResult.PASS;
        // leeres Stativ, Handy in der Nebenhand: weiter zur Nebenhand (die stellt das Handy darauf)
        if (!be.hasPhone() && !player.isSecondaryUseActive() && player.getOffhandItem().is(Blockphone.PHONE.get())) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;
        ServerPlayer sp = (ServerPlayer) player;
        placeTop(level, pos, state);

        if (player.isSecondaryUseActive()) {
            if (be.hasPhone() && !TripodManager.mayUse(sp, be)) {
                //? if >=26.4 {
                /*sp.sendOverlayMessage(TripodManager.notYours(be));
                *///?} else {
                sp.displayClientMessage(TripodManager.notYours(be), true);
                //?}
                return InteractionResult.CONSUME;
            }
            // Beine bleiben stehen (falls das Stativ ohne Aufstellen entstand: jetzt festhalten), nur der Kopf dreht
            if (be.legYawUnset()) be.setLegRot(state.getValue(ROTATION));
            int rot = (state.getValue(ROTATION) + 1) % 16;
            BlockState turned = state.setValue(ROTATION, rot);
            level.setBlock(pos, turned, Block.UPDATE_ALL);
            placeTop(level, pos, turned); // oberer Teil dreht mit
//? if >=26.4 {
/*            if (getSounds(state).isPresent()) {
                level.registryAccess().get(getSounds(state).orElseThrow()).flatMap(sound -> sound.value().hitSound())
                        .ifPresent(sound -> level.playSound(null, pos, sound.value(), SoundSource.BLOCKS, 0.6f, 1.6f));
            }
*///?} else {
            level.playSound(null, pos, SoundEvents.LANTERN_HIT, SoundSource.BLOCKS, 0.6f, 1.6f);
//?}
            return InteractionResult.CONSUME;
        }

        if (!be.hasPhone()) {
            //? if >=26.4 {
            /*sp.sendOverlayMessage(Component.translatable("tripod.blockphone.empty_hint"));
            *///?} else {
            sp.displayClientMessage(Component.translatable("tripod.blockphone.empty_hint"), true);
            //?}
            return InteractionResult.CONSUME;
        }
        if (!TripodManager.mayUse(sp, be)) {
            //? if >=26.4 {
            /*sp.sendOverlayMessage(TripodManager.notYours(be));
            *///?} else {
            sp.displayClientMessage(TripodManager.notYours(be), true);
            //?}
            return InteractionResult.CONSUME;
        }
        java.util.UUID owner = be.owner();
        ItemStack phone = be.take();
        TripodManager.cleared(sp.server, owner);
        TripodManager.giveBack(sp.serverLevel(), pos, phone, owner, sp);
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1f, 1.2f);
        return InteractionResult.CONSUME;
    }

//? if <26.4 {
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
//?}
}
