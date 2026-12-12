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
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts.CraftingEntry;
import com.simibubi.create.content.logistics.stockTicker.StockKeeperRequestScreen;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;

/**
 * 让「仓库管理员」下单时，把<b>非合成类配方</b>（熔炉、烟熏、高炉、营火、切石机……）的产物
 * 也写进包裹的订单数据里，这样接收端的共振链接站才能从包裹本身读到「将要合成的最终产物」。
 * <p>
 * 为什么必须在这里做：Create 的 {@code StockKeeperRequestScreen#sendIt} 只会为
 * {@code CraftingRecipe} 构造 9 格网格写进 {@link PackageOrderWithCrafts}，其余配方被直接
 * {@code continue} 掉 —— 于是包裹里只剩原料（橡木原木），产物（木炭）在链路上彻底丢失。
 * <p>
 * 实现方式：在 {@code sendIt} 构造订单上下文的<b>那一刻</b>（{@code new PackageOrderWithCrafts(...)}）
 * 就把产物提示塞进 craftList，而不是事后替换 {@code PackageOrderRequestPacket}。原因是：
 * <ul>
 *   <li>订单对象在构造后就不再变（记录类持有的是传进去的那个列表），事后改 craftList 不会回写；</li>
 *   <li>整合包里装了 Deployer 时，真正发包的是它自己的 {@code GenericOrderRequestPacket}，
 *       它直接转发 {@code sendIt} 里的订单局部变量、根本不看 Create 的包 —— 只改包等于白改。</li>
 * </ul>
 * 提示条目的标记是 <b>{@code count = 0}</b>（真实网格的合成次数恒 ≥ 1），{@code pattern} 里放产物本身；
 * 接收端（{@code ResonanceLinkBlockEntity#resolvePackageContents}）见到 {@code count <= 0}
 * 就把它当产物，而不是拿去反推配方。
 * <p>
 * 已知副作用：一条熔炉订单的 craftList 会变成「仅一条提示」，于是 Create 的
 * {@code CrafterUnpackingHandler} 会把它当成合成网格 —— 但熔炉订单本来就不该进机械合成器，
 * 这里不额外处理。
 */
@Mixin(StockKeeperRequestScreen.class)
public abstract class StockKeeperRequestScreenMixin {

    @Shadow
    public List<CraftableBigItemStack> recipesToOrder;

    /**
     * 拦截 {@code sendIt} 里订单上下文的构造，把产物提示并进 craftList。
     */
    @Redirect(
            method = "sendIt",
            at = @At(value = "NEW",
                    target = "com/simibubi/create/content/logistics/stockTicker/PackageOrderWithCrafts"))
    private PackageOrderWithCrafts yunxian$attachRecipeHints(PackageOrder orderedStacks, List<CraftingEntry> craftList) {
        List<CraftingEntry> crafts = new ArrayList<>(craftList);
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
        }

        return new PackageOrderWithCrafts(orderedStacks, crafts);
    }
}
