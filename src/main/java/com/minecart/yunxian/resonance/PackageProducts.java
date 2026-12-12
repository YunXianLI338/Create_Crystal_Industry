package com.minecart.yunxian.resonance;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.crafter.RecipeGridHandler;
import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.stockTicker.PackageOrder;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts.CraftingEntry;
import com.simibubi.create.infrastructure.config.AllConfigs;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * 从包裹的订单上下文（{@link PackageOrderWithCrafts}）里解析出「将要合成的最终产物」。
 *
 * <p>两种条目分开处理，对应发货端两种写法：</p>
 * <ol>
 *   <li>{@code count <= 0}：本模组发货时塞进来的<b>产物提示</b>（熔炉、烟熏、高炉、切石机、
 *       压块这类非合成配方无法用 9 格网格表达，就把产物本身写进 pattern，见
 *       {@code StockKeeperRequestScreenMixin}）；</li>
 *   <li>{@code count > 0}：Create 自己写的合成网格，按网格反推产物，判定与机械合成器一致。</li>
 * </ol>
 *
 * <p>服务端（共振链接站拆包）和客户端（包裹提示）共用这一份逻辑，避免两边算出来的产物不一致。</p>
 */
public final class PackageProducts {

    private static final int CRAFTING_GRID_SIZE = 9;

    private PackageProducts() {}

    /** 解析包裹里的目标产物；没有配方信息、或一条都解析不出来时返回空列表。 */
    public static List<ItemStack> resolve(@Nullable Level level, @Nullable PackageOrderWithCrafts order) {
        if (level == null || order == null || order.orderedCrafts()
                .isEmpty())
            return List.of();

        List<ItemStack> products = new ArrayList<>();
        for (CraftingEntry entry : order.orderedCrafts()) {
            if (entry.count() <= 0) {
                collectHintedProducts(entry.pattern(), products);
                continue;
            }
            ItemStack product = resolveCraftingResult(level, entry.pattern()
                    .stacks());
            if (!product.isEmpty())
                products.add(product);
        }
        return products;
    }

    /**
     * 判断上下文是不是「只含产物提示」——即本模组写的 {@code count <= 0} 标记，没有任何真合成网格。
     */
    public static boolean isHintOnly(@Nullable PackageOrderWithCrafts order) {
        if (order == null || order.orderedCrafts()
                .isEmpty())
            return false;
        for (CraftingEntry entry : order.orderedCrafts())
            if (entry.count() > 0)
                return false;
        return true;
    }

    /**
     * 构造只含产物提示的上下文：每种产物一条 {@code count = 0} 条目，最后补一条空标记条目。
     *
     * <p>补空条目的原因是 Create 的 {@code PackageOrderWithCrafts#hasCraftingInformation} 只认
     * 「恰好一条配方」——机械合成器的拆包处理器会把它当成真网格去摆物品。凑成两条之后该判定为
     * false，提示就只对提示框与共振链接站生效。</p>
     *
     * @param source   原始订单（用来延续 orderedStacks）；可为 null
     * @param products 产物（一种一个即可）
     * @return 提示上下文；没有产物时返回 null
     */
    @Nullable
    public static PackageOrderWithCrafts hintContext(@Nullable PackageOrderWithCrafts source,
            List<ItemStack> products) {
        List<CraftingEntry> hints = hintEntries(products);
        if (hints.isEmpty())
            return null;
        PackageOrder orderedStacks = source != null ? source.orderedStacks() : new PackageOrder(List.of());
        return new PackageOrderWithCrafts(orderedStacks, hints);
    }

    /** 把产物转成 {@code count = 0} 的提示条目（末尾带空标记条目）。没有产物时返回空列表。 */
    public static List<CraftingEntry> hintEntries(List<ItemStack> products) {
        List<CraftingEntry> hints = new ArrayList<>();
        for (ItemStack product : products)
            if (!product.isEmpty())
                hints.add(new CraftingEntry(
                        new PackageOrder(List.of(new BigItemStack(product.copyWithCount(1), 1))), 0));
        if (!hints.isEmpty())
            hints.add(new CraftingEntry(new PackageOrder(List.of()), 0));
        return hints;
    }

    /** 把一条产物提示里的物品按「一种一个」收进列表。 */
    private static void collectHintedProducts(PackageOrder pattern, List<ItemStack> products) {
        for (BigItemStack hinted : pattern.stacks())
            if (!hinted.stack.isEmpty())
                products.add(hinted.stack.copyWithCount(1));
    }

    /**
     * 照抄 {@code RecipeGridHandler#tryToApplyRecipe}：先按服务器配置尝试普通合成配方，
     * 失败再试机械动力的 {@code mechanical_crafting} 配方。
     */
    private static ItemStack resolveCraftingResult(Level level, List<BigItemStack> pattern) {
        if (pattern.isEmpty() || pattern.size() > CRAFTING_GRID_SIZE)
            return ItemStack.EMPTY;

        List<ItemStack> grid = new ArrayList<>(CRAFTING_GRID_SIZE);
        for (int i = 0; i < CRAFTING_GRID_SIZE; i++) {
            ItemStack stack = i < pattern.size() ? pattern.get(i).stack : ItemStack.EMPTY;
            grid.add(stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
        }

        CraftingInput input = CraftingInput.of(3, 3, grid);
        ItemStack result = ItemStack.EMPTY;

        if (AllConfigs.server().recipes.allowRegularCraftingInCrafter.get())
            result = level.getRecipeManager()
                    .getRecipeFor(RecipeType.CRAFTING, input, level)
                    .filter(recipe -> RecipeGridHandler.isRecipeAllowed(recipe, input))
                    .map(recipe -> recipe.value()
                            .assemble(input, level.registryAccess()))
                    .orElse(ItemStack.EMPTY);
        if (result.isEmpty())
            result = AllRecipeTypes.MECHANICAL_CRAFTING.find(input, level)
                    .map(recipe -> recipe.value()
                            .assemble(input, level.registryAccess()))
                    .orElse(ItemStack.EMPTY);
        return result;
    }
}
