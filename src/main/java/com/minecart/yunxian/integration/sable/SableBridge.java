package com.minecart.yunxian.integration.sable;

import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/**
 * 真正调用 Sable companion API 的一层（只看得到公开入口，不做任何防御）。
 * <p>
 * <b>本类的加载本身就是一次探测</b>：{@link SableSubLevelCompat} 只在
 * {@link SableSubLevelCompat#isAvailable()} 为真之后才调到这里，所以没装 Sable 的运行环境永远不会加载本类，
 * 也就永远不会因为缺 {@code dev.ryanhcode.sable.*} 而 {@code NoClassDefFoundError}。
 * 改这个类时不要破坏这个前提：所有方法签名只允许出现 Minecraft / JDK 的类型，Sable 的类型只能出现在方法体内。
 * <p>
 * 用的是 Sable 的公开入口 {@code SableCompanion.INSTANCE}——companion jar 的
 * {@code META-INF/services/dev.ryanhcode.sable.companion.SableCompanion} 里注册的就是
 * {@code ActiveSableCompanion}，与 {@code Sable.HELPER} 是同一个对象（同一个 ServiceLoader 实例）。
 * <p>
 * 异常一律交给调用方 {@link SableSubLevelCompat} 兜：链接期错误（版本漂移、类缺失）要到第一次执行这里的方法
 * 才会抛，落在 SableSubLevelCompat 的 try 块里，所以防护放在那一层才兜得住。
 */
final class SableBridge {

    private SableBridge() {
    }

    static boolean isInSubLevel(Level level, BlockPos plotPos) {
        return SableCompanion.INSTANCE.getContaining(level, plotPos) != null;
    }

    static Vec3 toLocalSpace(Level level, BlockPos anchor, Vec3 worldPoint) {
        SubLevelAccess subLevel = SableCompanion.INSTANCE.getContaining(level, anchor);
        // 不在物理结构上：同一套世界坐标，不换算
        return subLevel == null ? worldPoint : subLevel.logicalPose().transformPositionInverse(worldPoint);
    }

    static boolean isNearPlotPoint(Level level, BlockPos plotPos, Vec3 worldPoint, int radius) {
        SubLevelAccess subLevel = SableCompanion.INSTANCE.getContaining(level, plotPos);
        if (subLevel == null)
            return false;
        BlockPos local = BlockPos.containing(subLevel.logicalPose().transformPositionInverse(worldPoint));
        int dx = Math.abs(local.getX() - plotPos.getX());
        int dy = Math.abs(local.getY() - plotPos.getY());
        int dz = Math.abs(local.getZ() - plotPos.getZ());
        return Math.max(dx, Math.max(dy, dz)) <= radius;
    }

    static boolean checkInAnySpace(Level level, Vec3 worldPoint, Predicate<BlockPos> check) {
        // 回调返回 null 才表示"这个空间里没有"、Sable 才会继续试下一个结构；
        // 它内部包了一层 Boolean.TRUE.equals(...)，返回 FALSE 也会被归一成 null，但这里按契约只用两态。
        return SableCompanion.INSTANCE.<SubLevelAccess>findIncludingSubLevels(level, worldPoint, true, null,
                (ignored, localPos) -> check.test(localPos) ? Boolean.TRUE : null);
    }
}
