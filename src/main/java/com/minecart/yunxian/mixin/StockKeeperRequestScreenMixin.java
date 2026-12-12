package com.minecart.yunxian.mixin;

import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.minecart.yunxian.resonance.PackageProducts;
import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.stockTicker.CraftableBigItemStack;
import com.simibubi.create.content.logistics.stockTicker.PackageOrder;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts.CraftingEntry;
import com.simibubi.create.content.logistics.stockTicker.StockKeeperRequestScreen;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;

/**
 * 让「仓库管理员」下单时，把<b>非合成类配方</b>（熔炉、烟熏、高炉、营火、切石机、压块……）的产物
 * 也写进包裹的订单数据里，这样接收端的共振链接站才能从包裹本身读到「将要合成的最终产物」。
 * <p>
 * 为什么必须在这里做：Create 的 {@code StockKeeperRequestScreen#sendIt} 只会为
 * {@code CraftingRecipe} 构造 9 格网格写进 {@link PackageOrderWithCrafts}，其余配方被直接
 * {@code continue} 掉 —— 于是包裹里只剩原料（生物质），产物（生物质颗粒）在链路上彻底丢失。
 * <p>
 * 两条注入点覆盖 {@code sendIt} 的两种出口：
 * <ul>
 *   <li>{@code PackageOrderWithCrafts.simple(itemsToOrder)} —— {@code canRequestCraftingPackage}
 *       为 false 时订单就停在这里（压块配方就是这种情况：它不是 {@code CraftingRecipe}，
 *       {@code revalidateOrders} 算不平用量，于是整段合成网格逻辑被跳过）；</li>
 *   <li>{@code new PackageOrderWithCrafts(order.orderedStacks(), craftList)} ——
 *       {@code canRequestCraftingPackage} 为 true 时走这条，熔炉这类订单就是从这里出包的。</li>
 * </ul>
 * 提示条目的标记是 <b>{@code count = 0}</b>（真实网格的合成次数恒 ≥ 1），{@code pattern} 里放产物本身；
 * 接收端（{@code PackageProducts}）见到 {@code count <= 0} 就把它当产物，而不是拿去反推配方。
 */
@Mixin(StockKeeperRequestScreen.class)
public abstract class StockKeeperRequestScreenMixin {

    @Shadow
    public List<CraftableBigItemStack> recipesToOrder;

    @Shadow
    public List<BigItemStack> itemsToOrder;

    /**
     * 覆盖「不做合成网格」的出口：把产物提示附在 {@code simple(...)} 造出来的订单上。
     */
    @Redirect(
            method = "sendIt",
            at = @At(value = "INVOKE",
                    target = "Lcom/simibubi/create/content/logistics/stockTicker/PackageOrderWithCrafts;simple(Ljava/util/List;)Lcom/simibubi/create/content/logistics/stockTicker/PackageOrderWithCrafts;"))
    private PackageOrderWithCrafts yunxian$simpleWithHints(List<BigItemStack> orderedStacks) {
        List<CraftingEntry> crafts = new ArrayList<>(yunxian$collectHints());
        return new PackageOrderWithCrafts(new PackageOrder(orderedStacks), crafts);
    }

    /**
     * 覆盖「带合成网格」的出口：Create 只会为 {@code CraftingRecipe} 生成条目，其余配方补提示条目。
     */
    @Redirect(
            method = "sendIt",
            at = @At(value = "NEW",
                    target = "com/simibubi/create/content/logistics/stockTicker/PackageOrderWithCrafts"))
    private PackageOrderWithCrafts yunxian$attachRecipeHints(PackageOrder orderedStacks, List<CraftingEntry> craftList) {
        List<CraftingEntry> crafts = new ArrayList<>(craftList);
        if (crafts.isEmpty()) {
            crafts.addAll(yunxian$collectHints());
        }
        return new PackageOrderWithCrafts(orderedStacks, crafts);
    }

    /**
     * 从 {@code recipesToOrder} 收集「非合成配方」的产物提示条目。
     */
    private List<CraftingEntry> yunxian$collectHints() {
        List<ItemStack> products = new ArrayList<>();
        for (CraftableBigItemStack craftable : recipesToOrder) {
            if (craftable.recipe == null || craftable.recipe instanceof CraftingRecipe)
                continue;
            if (!craftable.stack.isEmpty())
                products.add(craftable.stack.copyWithCount(1));
        }
        return PackageProducts.hintEntries(products);
    }
}
