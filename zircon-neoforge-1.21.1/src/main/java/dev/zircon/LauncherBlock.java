package dev.zircon;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Vertical launch canister. It holds one missile; the model is ten blocks tall, the block itself is one. */
public class LauncherBlock extends Block {
    public static final BooleanProperty LOADED = BooleanProperty.create("loaded");
    /** Placed by the designator: drops nothing, and is moved when the player walks away from it. */
    public static final BooleanProperty SUMMONED = BooleanProperty.create("summoned");
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 16, 16);

    public LauncherBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LOADED, false).setValue(SUMMONED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LOADED, SUMMONED);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.is(Zircon.DESIGNATOR.get())) {
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
        if (!stack.is(Zircon.MISSILE_ITEM.get())) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            if (state.getValue(LOADED)) {
                player.displayClientMessage(Component.translatable("zircon.msg.already_loaded"), true);
            } else {
                level.setBlockAndUpdate(pos, state.setValue(LOADED, true));
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 1f, 0.6f);
                player.displayClientMessage(Component.translatable("zircon.msg.loaded"), true);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!level.isClientSide) {
            player.displayClientMessage(Component.translatable(
                    state.getValue(LOADED) ? "zircon.msg.status_loaded" : "zircon.msg.status_empty"), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        if (!state.is(oldState.getBlock()) && !state.getValue(LOADED)) {
            scheduleReload(level, pos);
        }
    }

    /** Starts the reload timer unless it is already running or auto reload is off. */
    public void scheduleReload(Level level, BlockPos pos) {
        int seconds = ZirconConfig.RELOAD_SECONDS.get();
        if (!level.isClientSide && seconds > 0 && !level.getBlockTicks().hasScheduledTick(pos, this)) {
            level.scheduleTick(pos, this, seconds * 20);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LOADED)) {
            level.setBlockAndUpdate(pos, state.setValue(LOADED, true));
            level.playSound(null, pos, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 1f, 0.6f);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        // A self-reloading launcher must not hand its missile back, or breaking it would print missiles.
        if (!state.is(newState.getBlock()) && state.getValue(LOADED) && !state.getValue(SUMMONED)
                && ZirconConfig.RELOAD_SECONDS.get() == 0) {
            popResource(level, pos, new ItemStack(Zircon.MISSILE_ITEM.get()));
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
