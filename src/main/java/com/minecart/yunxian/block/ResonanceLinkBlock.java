package com.minecart.yunxian.block;

import com.minecart.yunxian.blockentity.ResonanceLinkBlockEntity;
import com.minecart.yunxian.registry.ModBlockEntities;
import com.mojang.serialization.MapCodec;
import com.simibubi.create.AllShapes;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.foundation.block.IBE;
import com.simibubi.create.foundation.block.ProperWaterloggedBlock;

import net.createmod.catnip.data.Iterate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition.Builder;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 共振链接站：贴在打包机上的「共振网络接入点」。
 * <p>
 * 行为和 Create 的仓储链接站（{@code create:stock_link}）逐条对齐：
 * <ul>
 *   <li>六个面都能贴，贴上去就等于挂在那台打包机上（{@link #getConnectedDirection} 指回打包机）；</li>
 *   <li>打包机拆包成功后闪一下（{@code POWERED} 方块状态 + 辉光 + 粒子 + 音效），
 *       同时把包裹里的物品写进自己的共振网络白名单；</li>
 *   <li>有链接站贴着时，打包机的 {@code linked} 方块状态亮起（指示灯）。</li>
 * </ul>
 * 方块本体照抄 {@code PackagerLinkBlock}：同样的贴面/朝向/含水/扳手语义、同样的红石断电
 * （{@code POWERED} 既当指示灯又当红石开关，充能 15 时链接站断开与打包机的连接）。
 */
public class ResonanceLinkBlock extends FaceAttachedHorizontalDirectionalBlock
        implements IBE<ResonanceLinkBlockEntity>, ProperWaterloggedBlock, IWrenchable {

    public static final MapCodec<ResonanceLinkBlock> CODEC = simpleCodec(ResonanceLinkBlock::new);

    /** 拆包闪烁时的指示灯状态；也是「被红石充能」的那个属性（同一份状态，见 {@link #getPower}）。 */
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    public ResonanceLinkBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(POWERED, false)
                .setValue(WATERLOGGED, false));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        BlockState placed = super.getStateForPlacement(context);
        if (placed == null)
            return null;
        // 贴到天花板下时把朝向翻过来，和 Create 的贴面方块一致
        if (placed.getValue(FACE) == AttachFace.CEILING)
            placed = placed.setValue(FACING, placed.getValue(FACING).getOpposite());
        return withWater(placed.setValue(POWERED, getPower(placed, context.getLevel(), pos) > 0), context);
    }

    /** 链接站「贴着的那个面」指向的方向，也就是打包机所在的方向。 */
    public static Direction getConnectedDirection(BlockState state) {
        return FaceAttachedHorizontalDirectionalBlock.getConnectedDirection(state);
    }

    /**
     * 找出贴着这台打包机的第一个共振链接站。
     * <p>
     * 判据和 Create 的 {@code PackagerBlockEntity#getLinkPos} 一模一样：相邻、是我们的方块、
     * 且它的「贴附方向」正指着这台打包机。闪光的定位与打包机 linked 指示灯的判定都走这里。
     */
    @Nullable
    public static BlockPos findAttached(Level level, BlockPos packagerPos) {
        for (Direction d : Iterate.directions) {
            BlockState adjacent = level.getBlockState(packagerPos.relative(d));
            if (!(adjacent.getBlock() instanceof ResonanceLinkBlock))
                continue;
            if (getConnectedDirection(adjacent) != d)
                continue;
            return packagerPos.relative(d);
        }
        return null;
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return true;
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return fluidState(state);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
                                  LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        updateWater(level, state, pos);
        return state;
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block blockIn, BlockPos fromPos,
                                boolean isMoving) {
        if (level.isClientSide)
            return;

        int power = getPower(state, level, pos);
        boolean powered = power > 0;
        boolean previouslyPowered = state.getValue(POWERED);
        // 只在值真变了的时候设方块，否则会和红石元件互相广播成死循环
        if (previouslyPowered != powered)
            level.setBlock(pos, state.cycle(POWERED), Block.UPDATE_CLIENTS);
        withBlockEntityDo(level, pos, link -> link.behaviour.redstonePowerChanged(power));
    }

    /** 六个邻居里取最大信号强度，跳过「贴着打包机」的那一面（那一面不算输入）。 */
    public static int getPower(BlockState state, Level level, BlockPos pos) {
        int power = 0;
        for (Direction d : Iterate.directions)
            if (d.getOpposite() != getConnectedDirection(state))
                power = Math.max(power, level.getSignal(pos.relative(d), d));
        return power;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        withBlockEntityDo(level, pos, link -> {
            if (placer instanceof Player player) {
                link.placedBy = player.getUUID();
                link.notifyUpdate();
            }
        });
        // 刚贴上去就让打包机把 linked 亮起来（不等它的 lazyTick）
        notifyPackager(level, pos, state);
    }

    /** 位置或状态变了就顺手提醒一下打包机；方块实体那边的 {@code setRemoved} 也会再叫一次。 */
    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!oldState.is(state.getBlock()))
            notifyPackager(level, pos, state);
    }

    private static void notifyPackager(Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide)
            return;
        BlockPos source = pos.relative(getConnectedDirection(state).getOpposite());
        if (level.getBlockEntity(source) instanceof PackagerBlockEntity packager)
            packager.recheckIfLinksPresent();
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return AllShapes.STOCK_LINK.get(getConnectedDirection(state));
    }

    @Override
    protected void createBlockStateDefinition(Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder.add(POWERED, WATERLOGGED, FACE, FACING));
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType pathComputationType) {
        return false;
    }

    @Override
    public Class<ResonanceLinkBlockEntity> getBlockEntityClass() {
        return ResonanceLinkBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends ResonanceLinkBlockEntity> getBlockEntityType() {
        return ModBlockEntities.RESONANCE_LINK.get();
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        IBE.onRemove(state, level, pos, newState);
        // 被拆掉之后打包机得把 linked 熄掉
        if (!newState.is(state.getBlock()))
            notifyPackager(level, pos, state);
    }

    @Override
    protected MapCodec<? extends FaceAttachedHorizontalDirectionalBlock> codec() {
        return CODEC;
    }
}
