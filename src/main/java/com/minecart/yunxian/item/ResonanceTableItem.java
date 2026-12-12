package com.minecart.yunxian.item;

import net.minecraft.world.level.block.Block;

/**
 * 共振台的方块物品。组网/调频/放置提示的通用逻辑都在 {@link ResonanceNetworkBlockItem}，
 * 这里只负责把台子自己的手势差异写清楚：
 * <p>
 * Create 的仓储链接站是"普通右键调频、潜行照常放置"；我们这边共振台的普通右键被自己的
 * "放/取台面物品"占着，所以调频只能放潜行（潜行时原版跳过方块交互，不会顺手放/取）。
 */
public class ResonanceTableItem extends ResonanceNetworkBlockItem {

    public ResonanceTableItem(Block block, Properties properties) {
        super(block, properties);
    }
}
