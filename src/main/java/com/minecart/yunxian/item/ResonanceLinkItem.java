package com.minecart.yunxian.item;

import net.minecraft.world.level.block.Block;

/**
 * 共振链接站的方块物品。组网/调频/放置提示的通用逻辑都在 {@link ResonanceNetworkBlockItem}：
 * <ul>
 *   <li>直接放置：新建一张共振网络（台子/链接站构造时各拿一个随机 UUID），并提示"新建网络"；</li>
 *   <li>潜行右键任意共振成员：物品记住对方网络，之后放置的链接站直接接入那张网络；</li>
 *   <li>潜行右键空气：清掉物品上记住的网络。</li>
 * </ul>
 */
public class ResonanceLinkItem extends ResonanceNetworkBlockItem {

    public ResonanceLinkItem(Block block, Properties properties) {
        super(block, properties);
    }
}
