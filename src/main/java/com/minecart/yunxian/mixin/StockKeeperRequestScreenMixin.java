package com.minecart.yunxian.mixin;

import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.stockTicker.CraftableBigItemStack;
import com.simibubi.create.content.logistics.stockTicker.PackageOrder;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderRequestPacket;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts.CraftingEntry;
import com.simibubi.create.content.logistics.stockTicker.StockKeeperRequestScreen;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;

/**
 * 让「仓库管理员」下单时，把<b>非合成类配方</b>（熔炉、烟熏、高炉、营火、切石机……）的产物
 * 也写进包裹的订单数据里，这样接收端的共振链接站才能从包裹本身读到「将要合成的最终产物」。
 * <p>
 * 为什么必须在这里做：Create 的 {@code StockKeeperRequestScreen#sendIt} 只会为
 * {@code CraftingRecipe} 构造 9 格网格写进 {@link PackageOrderWithCrafts}，其余配方被直接
 * {@code continue} 掉 —— 于是包裹里只剩原料（橡木原木），产物（木炭）在链路上彻底丢失。
 * 这里在发单前补一条 <b>{@code count = 0} 的 {@link CraftingEntry}</b> 作为「产物提示」：
 * <ul>
 *   <li>{@code pattern} 放产物本身（一种一个），{@code count} 用 {@code 0} 与真实网格区分；
 *   <li>接收端（{@code ResonanceLinkBlockEntity#resolvePackageContents}）看到
 *       {@code count <= 0} 就把它当产物，而不是拿去反推配方。
 * </ul>
 * 副作用（已知且接受）：这类订单的 {@code orderedCrafts} 会因为多出来的提示条目而不再是
 * 「恰好一条」，Create 的机械合成器会按普通包裹处理（它本来也处理不了熔炉订单）。
 */
@Mixin(StockKeeperRequestScreen.class)
public abstract class StockKeeperRequestScreenMixin {

    @Shadow
    public List<CraftableBigItemStack> recipesToOrder;

    /**
     * 拦截 {@code sendIt} 里新建的订单包，替换成「补了产物提示」的订单。
     * <p>
     * {@code encodeRequester == true} 是「写进红石请求器」的分支，不是真发单，原样放行。
     */
    @Redirect(
            method = "sendIt",
            at = @At(value = "NEW",
                    target = "com/simibubi/create/content/logistics/stockTicker/PackageOrderRequestPacket"))
    private PackageOrderRequestPacket yunxian$attachRecipeHints(BlockPos pos, PackageOrderWithCrafts order,
            String address, boolean encodeRequester) {
        if (encodeRequester)
            return new PackageOrderRequestPacket(pos, order, address, encodeRequester);

        StringBuilder types = new StringBuilder();
        for (CraftableBigItemStack craftable : recipesToOrder)
            types.append(craftable.recipe != null ? craftable.recipe.getClass().getSimpleName() : "null").append(' ');
        org.slf4j.LoggerFactory.getLogger("create_crystal_industry")
                .info("[resonance-link] 客户端发单：recipesToOrder={} [{}] 原 craftList={}",
                        recipesToOrder.size(), types.toString().trim(), order.orderedCrafts().size());

        List<CraftingEntry> crafts = new ArrayList<>(order.orderedCrafts());
        boolean added = false;
        for (CraftableBigItemStack craftable : recipesToOrder) {
            // 合成类配方自带上一步写好的 9 格网格，不需要提示
            if (craftable.recipe == null || craftable.recipe instanceof CraftingRecipe)
                continue;
            ItemStack product = craftable.stack;
            if (product.isEmpty())
                continue;
            // count = 0 是「产物提示」的标记：真实网格的 craft 次数恒 ≥ 1
            crafts.add(new CraftingEntry(
                    new PackageOrder(List.of(new BigItemStack(product.copyWithCount(1), 1))), 0));
            added = true;
        }

        if (!added)
            return new PackageOrderRequestPacket(pos, order, address, encodeRequester);
        org.slf4j.LoggerFactory.getLogger("create_crystal_industry")
                .info("[resonance-link] 客户端加产物提示：recipesToOrder={} craftList {} -> {}（原料条目 {}）",
                        recipesToOrder.size(), order.orderedCrafts().size(), crafts.size(),
                        order.orderedStacks().stacks().size());
        return new PackageOrderRequestPacket(pos, new PackageOrderWithCrafts(order.orderedStacks(), crafts), address,
                encodeRequester);
    }
}
