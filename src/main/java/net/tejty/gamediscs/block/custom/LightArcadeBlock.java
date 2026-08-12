package net.tejty.gamediscs.block.custom;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.tejty.gamediscs.block.entity.LightArcadeBlockEntity;
import net.tejty.gamediscs.client.ClientUtils;
import net.tejty.gamediscs.item.custom.GameDiscItem;
import net.tejty.gamediscs.sounds.SoundRegistry;
import org.jetbrains.annotations.Nullable;

public class LightArcadeBlock extends Block implements EntityBlock {
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    private static final VoxelShape SHAPE = Block.box(0.0, 0.0, 0.0, 16.0, 16.0, 16.0);

    public LightArcadeBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(HALF, DoubleBlockHalf.LOWER));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HALF);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new LightArcadeBlockEntity(pos, state) : null;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        Level level = context.getLevel();

        if (pos.getY() >= level.getMaxBuildHeight() - 1) {
            return null;
        }
        if (!level.getBlockState(pos.above()).canBeReplaced(context)) {
            return null;
        }

        return defaultBlockState();
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        if (state.getValue(HALF) == DoubleBlockHalf.LOWER) {
            BlockState below = level.getBlockState(pos.below());
            return !below.is(this) && Block.canSupportCenter(level, pos.below(), Direction.UP);
        }

        BlockState below = level.getBlockState(pos.below());
        return below.is(this) && below.getValue(HALF) == DoubleBlockHalf.LOWER;
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        DoubleBlockHalf half = state.getValue(HALF);
        if (direction.getAxis() == Direction.Axis.Y) {
            if (half == DoubleBlockHalf.LOWER && direction == Direction.UP) {
                return neighborState.is(this) && neighborState.getValue(HALF) == DoubleBlockHalf.UPPER
                        ? state
                        : Blocks.AIR.defaultBlockState();
            }
            if (half == DoubleBlockHalf.UPPER && direction == Direction.DOWN) {
                return neighborState.is(this) && neighborState.getValue(HALF) == DoubleBlockHalf.LOWER
                        ? state
                        : Blocks.AIR.defaultBlockState();
            }
        }

        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            DoubleBlockHalf half = state.getValue(HALF);
            BlockPos otherPos = half == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
            BlockState otherState = level.getBlockState(otherPos);

            if (half == DoubleBlockHalf.LOWER && !level.isClientSide()) {
                if (level.getBlockEntity(pos) instanceof LightArcadeBlockEntity arcade && arcade.hasCartridge()) {
                    ItemStack cartridge = arcade.ejectCartridge();
                    if (!cartridge.isEmpty()) {
                        Block.popResource(level, pos, cartridge);
                    }
                }
            }

            if (otherState.is(this) && otherState.getValue(HALF) != half) {
                level.setBlock(otherPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }

        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        LightArcadeBlockEntity arcade = getArcadeEntity(level, pos);
        if (arcade == null) {
            return InteractionResult.PASS;
        }

        if (player.isShiftKeyDown()) {
            if (arcade.hasCartridge()) {
                ejectCartridge(level, pos, player, arcade);
            } else {
                showNoCartridge(level, player);
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }

        if (!arcade.hasCartridge()) {
            showNoCartridge(level, player);
            return InteractionResult.sidedSuccess(level.isClientSide());
        }

        if (level.isClientSide() && FMLEnvironment.dist == Dist.CLIENT
                && arcade.getCartridge().getItem() instanceof GameDiscItem disc) {
            ClientUtils.openArcadeScreen(arcade.getBlockPos(), disc);
        }

        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        LightArcadeBlockEntity arcade = getArcadeEntity(level, pos);
        if (arcade == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        if (player.isShiftKeyDown()) {
            if (arcade.hasCartridge()) {
                ejectCartridge(level, pos, player, arcade);
            } else {
                showNoCartridge(level, player);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        if (arcade.hasCartridge()) {
            if (level.isClientSide() && FMLEnvironment.dist == Dist.CLIENT
                    && arcade.getCartridge().getItem() instanceof GameDiscItem disc) {
                ClientUtils.openArcadeScreen(arcade.getBlockPos(), disc);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        if (stack.getItem() instanceof GameDiscItem) {
            if (!level.isClientSide() && arcade.insertCartridge(stack)) {
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                level.playSound(null, arcade.getBlockPos(), SoundRegistry.CONFIRM.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
                arcade.syncToClients();
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        showNoCartridge(level, player);
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Nullable
    private static LightArcadeBlockEntity getArcadeEntity(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof LightArcadeBlock)) {
            return null;
        }

        BlockPos lowerPos = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
        if (level.getBlockEntity(lowerPos) instanceof LightArcadeBlockEntity arcade) {
            return arcade;
        }

        return null;
    }

    private static void ejectCartridge(Level level, BlockPos pos, Player player, LightArcadeBlockEntity arcade) {
        if (level.isClientSide()) {
            return;
        }

        ItemStack cartridge = arcade.ejectCartridge();
        if (cartridge.isEmpty()) {
            return;
        }

        if (!player.getInventory().add(cartridge) && !cartridge.isEmpty()) {
            Block.popResource(level, arcade.getBlockPos(), cartridge);
        }
        level.playSound(null, arcade.getBlockPos(), SoundRegistry.SWITCH.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
        arcade.syncToClients();
    }

    private static void showNoCartridge(Level level, Player player) {
        if (!level.isClientSide()) {
            player.displayClientMessage(Component.translatable("message.gamediscs.light_arcade.no_cartridge"), true);
        }
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public boolean isCollisionShapeFullBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }
}
