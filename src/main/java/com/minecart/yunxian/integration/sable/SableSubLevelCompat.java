package com.minecart.yunxian.integration.sable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

import java.util.function.Predicate;

/**
 * 「Sable」（机械动力：航空学的物理结构底座）的可选兼容：把普通世界坐标和物理结构（sublevel）的局部坐标互相换算。
 * <p>
 * Sable 的物理结构（飞船、载具）不是实体，它的方块与方块实体仍然存放在<b>同一个 {@link Level} 的 plot 区块里</b>，
 * {@code worldPosition}、{@code level.getBlockState}、{@code level.clip} 用的全都是 plot 局部坐标；
 * 而物品、生物这些实体始终待在主世界坐标里，两边只靠 sublevel 的 {@code logicalPose()} 做刚体变换。
 * 所以"按 {@code worldPosition} 算出来的方块坐标 AABB / 射线"去和实体位置比较，在物理结构上必然对不上，
 * 需要先把实体的世界坐标投回该结构自己的坐标系里再比（吸尘器侧的用法见
 * {@code MechanicalCleanerBlockEntity#toLocalSpace}）。
 * <p>
 * 另外 Sable 把 {@code ServerLevel#addFreshEntity} 里落在 plot 上的实体"踢"回了世界坐标
 * （{@code EntitySubLevelUtil#kickEntity}），因此掉落物事件拿到的是世界坐标，而"掉落物直接入库存"是从世界点
 * 沿六轴找吸尘器的——这里提供 {@link #checkInAnySpace}：直接走 Sable 自己的
 * {@code findIncludingSubLevels}，先在主世界试一次，再对每个把点罩住的物理结构各试一次。
 * <p>
 * <b>为什么本类一条 Sable 的类都不引用</b>：Sable 只是运行期可选项，本模组不能因为没装它就在加载期炸掉。
 * 编译期我们确实有它的接口 jar（{@code libs/} 里那份 35 KB 的 companion），但运行期可能根本没有这些类；
 * 一旦本类的方法签名或字段里出现 {@code SubLevelAccess} 之类的类型，HotSpot 校验本类时就会去加载它们，
 * 没装 Sable 的存档直接 {@code NoClassDefFoundError}。所以真正的调用全放在包内的 {@link SableBridge} 里，
 * 只有 {@link #isAvailable()} 为真之后才会第一次碰到那个类（那一条 {@code invokestatic} 才是它的首次主动使用），
 * 没装 Sable 的整合包永远不会加载 {@code SableBridge}。
 * <p>
 * 兼容层只降级、不连累调用方：Sable 的 API 任何一步抛异常（含版本漂移造成的 {@code LinkageError}），
 * 都让 {@link #disable()} 关掉这个兼容层，之后一律按"没装 Sable"的原版行为走。
 */
public final class SableSubLevelCompat {

    /** Sable 的 modid（取自它 jar 里的 {@code neoforge.mods.toml}） */
    private static final String MOD_ID = "sable";

    private static final int UNKNOWN = 0;
    private static final int AVAILABLE = 1;
    private static final int UNAVAILABLE = 2;

    /** {@link #UNKNOWN} / {@link #AVAILABLE} / {@link #UNAVAILABLE}；只在第一次判断时写，之后都是读 */
    private static volatile int state = UNKNOWN;

    private SableSubLevelCompat() {
    }

    /** Sable 是否可用；没装、或兼容层已因异常自我关闭时为 {@code false}。 */
    public static boolean isAvailable() {
        int current = state;
        if (current != UNKNOWN)
            return current == AVAILABLE;
        // 加载早期的 ModList 可能还没建好：这时候不能就此判"没装"，留到下次再问
        ModList mods = ModList.get();
        if (mods == null)
            return false;
        boolean loaded = mods.isLoaded(MOD_ID);
        state = loaded ? AVAILABLE : UNAVAILABLE;
        return loaded;
    }

    /** 兼容层自我关闭：之后的调用一律退回原版路径，不再碰 Sable 的类。 */
    static void disable() {
        state = UNAVAILABLE;
    }

    /**
     * 该 plot 坐标是否落在某个物理结构里（主世界坐标恒为 {@code false}）。
     * <p>
     * Sable 只按<b>区块所在的 plot</b> 查（{@code getContaining(Level, Vec3i)} 内部就是
     * {@code plotContainer.getPlot(x >> 4, z >> 4)}），所以传进来的必须是这台机器/这颗喷嘴自己的
     * {@code worldPosition}——拿实体位置或换算后的世界坐标来问，查到的可能是别的结构。
     */
    public static boolean isInSubLevel(Level level, BlockPos plotPos) {
        if (level == null || plotPos == null || !isAvailable())
            return false;
        try {
            return SableBridge.isInSubLevel(level, plotPos);
        } catch (Throwable failure) {
            disable();
            return false;
        }
    }

    /**
     * 把世界坐标换成 {@code anchor} 所在物理结构的局部坐标；不在物理结构上时原样返回。
     * <p>
     * 锚点必须是"这台机器自己的 {@code worldPosition}"，不是被换算的那个点：plot 区块与主世界区块共用同一套
     * 区块坐标，拿实体位置去查会查错结构（甚至查到相邻结构上）。这台机器不在物理结构上时，
     * 它整条判定链本来就在世界坐标里，换算是恒等变换。
     */
    public static Vec3 toLocalSpace(Level level, BlockPos anchor, Vec3 worldPoint) {
        if (level == null || anchor == null || worldPoint == null || !isAvailable())
            return worldPoint;
        try {
            return SableBridge.toLocalSpace(level, anchor, worldPoint);
        } catch (Throwable failure) {
            disable();
            return worldPoint;
        }
    }

    /**
     * 把世界坐标投进 {@code plotPos} 所在物理结构后，与 {@code plotPos} 的立方体距离是否不超过 {@code radius}。
     * <p>
     * 喷嘴（分散网）的登记表里存的是 plot 坐标，而落点是世界坐标，两者直接比距离在物理结构上恒超上限；
     * 只有"这颗喷嘴确实在物理结构上"才需要这一步，普通世界里这条分支根本不会进。
     * 比的是取整后的方块坐标（与调用方 {@code cubeDistance} 的口径一致），不是浮点距离。
     */
    public static boolean isNearPlotPoint(Level level, BlockPos plotPos, Vec3 worldPoint, int radius) {
        if (level == null || plotPos == null || worldPoint == null || !isAvailable())
            return false;
        try {
            return SableBridge.isNearPlotPoint(level, plotPos, worldPoint, radius);
        } catch (Throwable failure) {
            disable();
            return false;
        }
    }

    /**
     * 依次在「主世界」和「每个把该点罩在世界包围盒里的物理结构」各自的坐标系里试一次，命中即停。
     * <p>
     * 主世界那一次永远先跑（也就是没装 Sable 时的原行为）；之后的物理结构由 Sable 自己的
     * {@code findIncludingSubLevels} 给出——它的实现就是"先试主世界（{@code shouldCheckOrigin}），
     * 再对 {@code getAllIntersecting} 拿到的每个结构做 {@code logicalPose().transformPositionInverse()}
     * 换成局部坐标再试"，而且回调给的是现成的 {@link BlockPos}：调用方既不用自己造包围盒，
     * 也不用把 {@link Vec3} 取整，少一层"坐标系对不上"的机会。
     * <p>
     * {@code check} 收到的是<b>当前空间</b>里的方块坐标；返回 {@code true} 表示"这台机器能收"。
     * 没装 Sable 时这里等价于在主世界坐标上试一次。
     */
    public static boolean checkInAnySpace(Level level, Vec3 worldPoint, Predicate<BlockPos> check) {
        if (worldPoint == null)
            return false;
        BlockPos vanilla = BlockPos.containing(worldPoint);
        if (level == null || !isAvailable())
            return check.test(vanilla);
        try {
            return SableBridge.checkInAnySpace(level, worldPoint, check);
        } catch (Throwable failure) {
            disable();
            return check.test(vanilla);
        }
    }
}
