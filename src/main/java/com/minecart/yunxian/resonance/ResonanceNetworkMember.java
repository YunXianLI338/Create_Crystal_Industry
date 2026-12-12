package com.minecart.yunxian.resonance;

import java.util.List;
import java.util.UUID;

import net.minecraft.world.item.ItemStack;

/**
 * 「共振网络里的一个成员方块」的公共契约。
 * <p>
 * 共振网络本身只是 {@code LogisticallyLinkedBehaviour#freqId} 这一个 UUID；凡是从这个 UUID
 * 里<b>读得到过滤规则</b>、又<b>能被共振台/共振过滤器绑定</b>的方块实体，都实现本接口。
 * 目前有三个实现者：
 * <ul>
 *   <li>{@code ResonanceTableBlockEntity} —— 共振台，规则来自台面上的那一件过滤物品；</li>
 *   <li>{@code ResonanceLinkBlockEntity} —— 共振链接站，规则来自它自己的白名单。</li>
 * </ul>
 * 这三处消费方（{@code ResonanceFilterItemStack}、{@code ResonanceTableBlockEntity#collectNetworkText}、
 * {@code ResonanceRulesSync}）只认接口、不认具体类，所以以后再加成员不用动它们。
 */
public interface ResonanceNetworkMember {

    /** 该成员所在的共振网络；未绑定时也返回一个独立的随机 UUID（等价于只属于自己）。 */
    UUID getNetwork();

    /**
     * 该成员向网络贡献的过滤规则。
     * <p>
     * 每条 {@link ItemStack} 会被 {@code FilterItemStack.of(...)} 解释成一条规则；空栈会被忽略。
     * 共振台返回「台面上那一件」，链接站返回它拆包后写进白名单的那几件。
     */
    List<ItemStack> getNetworkFilterContents();

    /** 把该成员绑到指定网络（保留原有 filtered/non-filtered 语义，见各实现）。 */
    void joinNetwork(UUID network);
}
