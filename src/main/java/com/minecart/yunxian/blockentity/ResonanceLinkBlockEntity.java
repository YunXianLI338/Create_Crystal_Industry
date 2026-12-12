package com.minecart.yunxian.blockentity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.minecart.yunxian.block.ResonanceLinkBlock;
import com.minecart.yunxian.registry.ModBlockEntities;
import com.minecart.yunxian.resonance.ResonanceNetworkMember;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packager.repackager.RepackagerBlockEntity;
import com.simibubi.create.content.logistics.packagerLink.WiFiParticle;
import com.simibubi.create.content.redstone.displayLink.LinkWithBulbBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour;

import net.createmod.catnip.math.AngleHelper;
import net.createmod.catnip.math.VecHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.Vec3;

/**
 * 共振链接站的方块实体：一枚挂在打包机上的「共振网络接入点」。
 * <p>
 * 与 Create 的 {@code PackagerLinkBlockEntity} 是同一套骨架（都是 {@link LinkWithBulbBlockEntity}：
 * 辉光 + 灯泡位置 + 脉冲同步），区别只有两点：
 * <ul>
 *   <li>{@link LogisticallyLinkedBehaviour} 传 <b>false</b>：走的是我们自己的共振网络
 *       （和共振台同一套 UUID 注册表），完全不碰 {@code Create.LOGISTICS}；</li>
 *   <li>不参与库存/订货，而是有两个额外的职责 —— 拆包时把物品记进白名单、
 *       以及给所贴的打包机当「linked 指示灯」。后者由方块侧的
 *       {@code PackagerBlockEntity} 链接检查（见 {@code PackagerBlockEntityLinkMixin}）驱动。</li>
 * </ul>
 * <p>
 * <b>闪烁怎么传到客户端</b>：Create 原本发 {@code WiFiEffectPacket}，但那个包的客户端处理器
 * 只认 {@code PackagerLinkBlockEntity} 与 {@code StockTickerBlockEntity}，认不了我们。
 * 这里改用基类自带的脉冲通道：服务端 {@code sendPulseNextSync()} 把 "Pulse" 标记写进
 * update tag，客户端 {@code read(..., clientPacket=true)} 收到后播 {@link #playEffect()}。
 */
public class ResonanceLinkBlockEntity extends LinkWithBulbBlockEntity implements ResonanceNetworkMember {

    public LogisticallyLinkedBehaviour behaviour;
    public UUID placedBy;

    /**
     * 拆包时记下来的白名单。每一条都会被网络侧的三个消费方当成一条过滤规则
     * （见 {@link ResonanceNetworkMember#getNetworkFilterContents()}）。
     */
    private final List<ItemStack> whitelist = new ArrayList<>();

    public ResonanceLinkBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RESONANCE_LINK.get(), pos, state);
        setLazyTickRate(10);
        placedBy = null;
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        // global=false：只借它的「UUID → 同伙们」注册表，不碰库存网络那一套
        behaviours.add(behaviour = new LogisticallyLinkedBehaviour(this, false));
    }

    @Override
    public void initialize() {
        super.initialize();
        behaviour.redstonePowerChanged(ResonanceLinkBlock.getPower(getBlockState(), getLevel(), worldPosition));
        PackagerBlockEntity packager = getPackager();
        if (packager != null)
            packager.recheckIfLinksPresent();
    }

    /** 所贴的打包机；被红石充能（{@code POWERED}）或贴的不是打包机时为 null。 */
    @Nullable
    public PackagerBlockEntity getPackager() {
        if (getLevel() == null)
            return null;
        if (behaviour.redstonePower == 15)
            return null;
        BlockPos source = worldPosition.relative(ResonanceLinkBlock.getConnectedDirection(getBlockState())
                .getOpposite());
        if (!(getLevel().getBlockEntity(source) instanceof PackagerBlockEntity packager))
            return null;
        // 打包机（重新打包）不接收快递，链接站挂上去也读不到库存
        if (packager instanceof RepackagerBlockEntity)
            return null;
        return packager;
    }

    // ==================== 拆包 → 白名单 / 闪烁 ====================

    /**
     * 打包机拆开一个包裹时被调用（服务端）。
     * <p>
     * <b>白名单的写入逻辑还空着</b>：包裹「指定了哪些物品」这一信息怎么携带还没定
     * （见任务清单「包裹携带信息先放着」）。等那套定了之后，在这里把「本包裹指定的物品」
     * 追加进 {@link #whitelist}（去重、限长都在这做），然后 {@code setChanged(); sendData();}
     * 让网络侧立刻看到新规则。
     * <p>
     * 闪烁是已经生效的部分：不管白名单怎么写，都先闪一下（这就是仓储链接站在拆包时的表现）。
     */
    public void onPackageContents(List<ItemStack> items) {
        // TODO: 包裹携带信息的格式确定后，在这里把 items 里「被指定」的那部分写进 whitelist
        //  for (ItemStack stack : items) { ... }
        //  setChanged();
        //  sendData();
        flash();
    }

    /** 闪一下：辉光脉冲 + 声音 + 粒子（客户端在读到 "Pulse" 时执行 {@link #playEffect()}）。 */
    public void flash() {
        sendPulseNextSync();
        sendData();
    }

    /** 照抄 {@code PackagerLinkBlockEntity#playEffect}：音效 + 一团 WiFi 粒子。 */
    public void playEffect() {
        if (getLevel() == null)
            return;
        AllSoundEvents.STOCK_LINK.playAt(getLevel(), worldPosition, 0.75f, 1.25f, false);
        Vec3 vec3 = Vec3.atCenterOf(worldPosition);

        BlockState state = getBlockState();
        float f = 1;

        AttachFace face = state.getOptionalValue(ResonanceLinkBlock.FACE)
                .orElse(AttachFace.FLOOR);
        if (face != AttachFace.FLOOR)
            f = -1;
        if (face == AttachFace.WALL)
            vec3 = vec3.add(0, 0.25, 0);

        vec3 = vec3.add(Vec3.atLowerCornerOf(state.getOptionalValue(ResonanceLinkBlock.FACING)
                        .orElse(Direction.SOUTH)
                        .getNormal())
                .scale(f * 0.125));

        pulse();
        getLevel().addParticle(new WiFiParticle.Data(), vec3.x, vec3.y, vec3.z,
                1, face == AttachFace.CEILING ? -1 : 1, 1);
    }

    // ==================== 共振网络成员 ====================

    @Override
    public UUID getNetwork() {
        return behaviour.freqId;
    }

    @Override
    public List<ItemStack> getNetworkFilterContents() {
        // 给出去必须是副本：FilterItemStack.of 会 trim 掉附魔/属性修饰符等组件
        List<ItemStack> contents = new ArrayList<>(whitelist.size());
        for (ItemStack stack : whitelist)
            contents.add(stack.copy());
        return List.copyOf(contents);
    }

    @Override
    public void joinNetwork(UUID network) {
        if (behaviour.freqId.equals(network))
            return;
        LogisticallyLinkedBehaviour.remove(behaviour);
        behaviour.freqId = network;
        LogisticallyLinkedBehaviour.keepAlive(behaviour);
        setChanged();
        sendData();
    }

    // ==================== 同步与存档 ====================

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (placedBy != null)
            tag.putUUID("PlacedBy", placedBy);

        ListTag list = new ListTag();
        for (ItemStack stack : whitelist)
            if (!stack.isEmpty())
                list.add(stack.saveOptional(registries));
        tag.put("Whitelist", list);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        placedBy = tag.contains("PlacedBy") ? tag.getUUID("PlacedBy") : null;

        whitelist.clear();
        ListTag list = tag.getList("Whitelist", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++)
            whitelist.add(ItemStack.parseOptional(registries, list.getCompound(i)));

        // 基类只负责把辉光脉冲起来；声音和粒子在这一层补
        if (clientPacket && tag.contains("Pulse"))
            playEffect();
    }

    // ==================== 渲染 ====================

    @Override
    public Direction getBulbFacing(BlockState state) {
        return ResonanceLinkBlock.getConnectedDirection(state);
    }

    private static final java.util.Map<BlockState, Vec3> bulbOffsets = new java.util.HashMap<>();

    @Override
    public Vec3 getBulbOffset(BlockState state) {
        return bulbOffsets.computeIfAbsent(state, s -> {
            Vec3 offset = VecHelper.voxelSpace(5, 6, 11);
            Vec3 wallOffset = VecHelper.voxelSpace(11, 6, 5);
            AttachFace face = s.getValue(ResonanceLinkBlock.FACE);
            Vec3 vec = face == AttachFace.WALL ? wallOffset : offset;
            float angle = AngleHelper.horizontalAngle(s.getValue(ResonanceLinkBlock.FACING));
            if (face == AttachFace.CEILING)
                angle = -angle;
            if (face == AttachFace.WALL)
                angle = 0;
            return VecHelper.rotateCentered(vec, angle, Axis.Y);
        });
    }
}
