package com.minecart.yunxian.blockentity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.minecart.yunxian.block.ResonanceLinkBlock;
import com.minecart.yunxian.registry.ModBlockEntities;
import com.minecart.yunxian.resonance.ResonanceNetworkMember;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.kinetics.crafter.RecipeGridHandler;
import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packager.repackager.RepackagerBlockEntity;
import com.simibubi.create.content.logistics.packagerLink.WiFiParticle;
import com.simibubi.create.content.logistics.stockTicker.PackageOrder;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts.CraftingEntry;
import com.simibubi.create.content.redstone.displayLink.LinkWithBulbBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour;
import com.simibubi.create.infrastructure.config.AllConfigs;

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
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * 共振链接站的方块实体：一枚挂在打包机上的「共振网络接入点」。
 * <p>
 * 与 Create 的 {@code PackagerLinkBlockEntity} 是同一套骨架（都是 {@link LinkWithBulbBlockEntity}：
 * 辉光 + 灯泡位置 + 脉冲同步），区别只有两点：
 * <ul>
 *   <li>{@link LogisticallyLinkedBehaviour} 传 <b>false</b>：走的是我们自己的共振网络
 *       （和共振台同一套 UUID 注册表），完全不碰 {@code Create.LOGISTICS}；</li>
 *   <li>不参与库存/订货，而是有两个额外的职责 —— 拆开<b>网络订单包裹</b>时解读出「将要合成的
 *       产物」并<b>整体重写</b>白名单（上一次的条目全删，普通包裹完全不动）、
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

    /** 拆包粒子相对方块中心的竖直偏移（格子单位），0.5 就是方块正中。 */
    public static final double PARTICLE_UP_OFFSET = 0.2;

    /** 合成网格固定 3×3。 */
    private static final int CRAFTING_GRID_SIZE = 9;

    /** 白名单条目上限，防跨维度刷数量。 */
    private static final int MAX_WHITELIST_ENTRIES = 64;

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
     * 白名单的来源按 Create 的 {@code PackageOrderWithCrafts} 语义决定：
     * <ul>
     *   <li>包裹是「网络订单」且恰好只含一条配方（{@code hasCraftingInformation}）时，
     *       用配方网格反推出<b>将要合成的最终产物</b>——和机械动力的机械合成器一样，
     *       包裹里本身没有产物，产物是现场按网格匹配 {@code RecipeType.CRAFTING} 得到的；</li>
     *   <li>拿不到配方（普通包裹、手动打包、多配方订单、碎片包裹）时，退回「包裹内容物」。</li>
     * </ul>
     * 闪烁不管哪种情况都先做（这就是仓储链接站在拆包时的表现）。
     */
    /**
     * 打包机拆开一个包裹时被调用（服务端）。
     * <p>
     * 只有<b>带网络订单数据</b>的包裹才解读：玩家手搓/手动塞进去的普通包裹完全不动
     * （白名单不变、也不闪），表现和没有链接站时一模一样。
     * <p>
     * 白名单<b>整体重写</b>：先清空上一次写进去的条目，再写入本次结果，
     * 所以它永远只反映「最近一次解读的包裹」，不会只增不减。
     * <p>
     * 结果来源按优先级：
     * <ol>
     *   <li>包裹里的配方信息里，{@code count <= 0} 的条目是发货端塞进来的<b>产物提示</b>
     *       （熔炉/烟熏/高炉/切石机这类非合成配方，客户端在发货时把产物写进订单，见
     *       {@code StockKeeperRequestScreenMixin}）；</li>
     *   <li>{@code count > 0} 的条目是合成网格，按网格反推产物（和机械合成器一致）；</li>
     *   <li>没有配方信息时退回「包裹内容物」。</li>
     * </ol>
     */
    public void onPackageContents(ItemStack box) {
        if (getLevel() == null || getLevel().isClientSide)
            return;
        if (!isNetworkPackage(box))
            return;

        whitelist.clear();
        for (ItemStack stack : resolvePackageContents(box))
            addToWhitelist(stack);

        // 临时诊断：确认包裹到底带了什么、我们解析出了什么
        PackageOrderWithCrafts dbgOrder = PackageItem.getOrderContext(box);
        StringBuilder dbg = new StringBuilder();
        if (dbgOrder != null)
            for (CraftingEntry entry : dbgOrder.orderedCrafts())
                dbg.append(entry.count()).append(':').append(entry.pattern()
                        .stacks()
                        .stream()
                        .map(s -> s.stack.getHoverName()
                                .getString() + "x" + s.count)
                        .toList())
                        .append(' ');
        org.slf4j.LoggerFactory.getLogger("create_crystal_industry")
                .info("[resonance-link] 拆包：orderData={} orderId={} context空={} crafts=[{}] 白名单={}",
                        isNetworkPackage(box), PackageItem.getOrderId(box), dbgOrder == null, dbg.toString()
                                .trim(),
                        whitelist.stream()
                                .map(s -> s.getHoverName()
                                        .getString())
                                .toList());

        setChanged();
        sendData();
        flash();
    }

    /** 是否是我们该解读的「网络订单包裹」；玩家自己做的包裹没有订单数据。 */
    private static boolean isNetworkPackage(ItemStack box) {
        return box.has(AllDataComponents.PACKAGE_ORDER_DATA);
    }

    /** 包裹要被记进白名单的物品；空列表表示这次解读没有解析出任何产物。 */
    private List<ItemStack> resolvePackageContents(ItemStack box) {
        PackageOrderWithCrafts order = PackageItem.getOrderContext(box);
        if (order != null && !order.orderedCrafts()
                .isEmpty()) {
            List<ItemStack> products = new ArrayList<>();
            for (CraftingEntry entry : order.orderedCrafts()) {
                if (entry.count() <= 0) {
                    // 发货端写进来的产物提示：一条就是「这次要做的东西」
                    collectHintedProducts(entry.pattern(), products);
                    continue;
                }
                ItemStack product = resolveCraftingResult(entry.pattern()
                        .stacks());
                if (!product.isEmpty())
                    products.add(product);
            }
            // 有配方信息却一条都没解析出来（碎片包裹、配方被数据包改过）时不猜，也不退回原料
            return products;
        }
        return packagedStacks(box);
    }

    /** 把一条产物提示里的物品按「一种一个」收进列表。 */
    private static void collectHintedProducts(PackageOrder pattern, List<ItemStack> products) {
        for (BigItemStack hinted : pattern.stacks())
            if (!hinted.stack.isEmpty())
                products.add(hinted.stack.copyWithCount(1));
    }

    /**
     * 照抄 {@code RecipeGridHandler#tryToApplyRecipe}：先按服务器配置尝试普通合成配方，
     * 失败再试机械动力的 {@code mechanical_crafting} 配方。这样解析结果与机械合成器一致。
     */
    private ItemStack resolveCraftingResult(List<BigItemStack> pattern) {
        if (pattern.isEmpty() || pattern.size() > CRAFTING_GRID_SIZE)
            return ItemStack.EMPTY;

        List<ItemStack> grid = new ArrayList<>(CRAFTING_GRID_SIZE);
        for (int i = 0; i < CRAFTING_GRID_SIZE; i++) {
            ItemStack stack = i < pattern.size() ? pattern.get(i).stack : ItemStack.EMPTY;
            grid.add(stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
        }

        CraftingInput input = CraftingInput.of(3, 3, grid);
        Level level = getLevel();
        ItemStack result = ItemStack.EMPTY;

        if (AllConfigs.server().recipes.allowRegularCraftingInCrafter.get())
            result = level.getRecipeManager()
                    .getRecipeFor(RecipeType.CRAFTING, input, level)
                    .filter(recipe -> RecipeGridHandler.isRecipeAllowed(recipe, input))
                    .map(recipe -> recipe.value().assemble(input, level.registryAccess()))
                    .orElse(ItemStack.EMPTY);
        if (result.isEmpty())
            result = AllRecipeTypes.MECHANICAL_CRAFTING.find(input, level)
                    .map(recipe -> recipe.value().assemble(input, level.registryAccess()))
                    .orElse(ItemStack.EMPTY);
        return result;
    }

    /** 普通包裹：把内容物（非空槽位）原样交出来。 */
    private static List<ItemStack> packagedStacks(ItemStack box) {
        ItemStackHandler contents = PackageItem.getContents(box);
        List<ItemStack> stacks = new ArrayList<>(contents.getSlots());
        for (int i = 0; i < contents.getSlots(); i++) {
            ItemStack stack = contents.getStackInSlot(i);
            if (!stack.isEmpty())
                stacks.add(stack.copy());
        }
        return stacks;
    }

    /** 去重、限长地记一条白名单；返回是否真的写入了新条目。 */
    private boolean addToWhitelist(ItemStack stack) {
        if (stack.isEmpty() || whitelist.size() >= MAX_WHITELIST_ENTRIES)
            return false;
        ItemStack entry = stack.copyWithCount(1);
        for (ItemStack existing : whitelist)
            if (ItemStack.isSameItemSameComponents(existing, entry))
                return false;
        whitelist.add(entry);
        return true;
    }

    /** 闪一下：辉光脉冲 + 声音 + 粒子（客户端在读到 "Pulse" 时执行 {@link #playEffect()}）。 */
    public void flash() {
        sendPulseNextSync();
        sendData();
    }

    /** 照抄 {@code PackagerLinkBlockEntity#playEffect} 的音效，粒子挪到方块中心偏上的位置。 */
    public void playEffect() {
        if (getLevel() == null)
            return;
        AllSoundEvents.STOCK_LINK.playAt(getLevel(), worldPosition, 0.75f, 1.25f, false);

        // 粒子从方块中心偏上冒出来。原来照抄的是「贴着贴附面再往外偏 1/8 格」，
        // 视觉上会跑到方块边缘外；现在只保留竖直方向的上浮，水平方向回到方块中心。
        Vec3 vec3 = Vec3.atCenterOf(worldPosition).add(0, PARTICLE_UP_OFFSET, 0);
        AttachFace face = getBlockState().getOptionalValue(ResonanceLinkBlock.FACE)
                .orElse(AttachFace.FLOOR);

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
