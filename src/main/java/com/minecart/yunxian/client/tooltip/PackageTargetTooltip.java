package com.minecart.yunxian.client.tooltip;

import java.util.List;

import com.minecart.yunxian.Yunxian;
import com.minecart.yunxian.resonance.PackageProducts;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * 给带订单数据的包裹加一行玫瑰石英色的「目标产物」，让人不用拆包就能看出这单要做成什么。
 *
 * <p>产物从包裹的 {@link PackageOrderWithCrafts} 里解析（与非合成配方的产物提示、
 * 合成网格反推共用 {@link PackageProducts} 这一份逻辑），所以普通手搓包裹、没有配方信息的
 * 包裹不会多出这一行。</p>
 */
@EventBusSubscriber(modid = Yunxian.MODID, value = Dist.CLIENT)
public final class PackageTargetTooltip {

    /** 玫瑰石英色，取自 polished_rose_quartz 贴图的平均色。 */
    private static final int ROSE_QUARTZ = 0xE9A5B4;

    private PackageTargetTooltip() {}

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof PackageItem))
            return;
        if (!stack.has(AllDataComponents.PACKAGE_ORDER_DATA))
            return;

        List<ItemStack> products;
        try {
            products = PackageProducts.resolve(Minecraft.getInstance().level, PackageItem.getOrderContext(stack));
        } catch (RuntimeException e) {
            // 悬浮提示里宁可少一行，也不能因为解析异常让客户端崩在物品栏上
            return;
        }
        if (products.isEmpty())
            return;

        MutableComponent names = Component.empty();
        for (int i = 0; i < products.size(); i++) {
            if (i > 0)
                names.append(Component.literal(", "));
            names.append(products.get(i)
                    .getHoverName());
        }
        event.getToolTip()
                .add(Component.translatable("create_crystal_industry.package.target_products", names)
                        .withStyle(Style.EMPTY.withColor(ROSE_QUARTZ)));
    }
}
