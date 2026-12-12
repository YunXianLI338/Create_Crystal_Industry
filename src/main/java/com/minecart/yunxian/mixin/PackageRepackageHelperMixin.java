package com.minecart.yunxian.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.minecart.yunxian.resonance.PackageProducts;
import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.packager.repackager.PackageRepackageHelper;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts.CraftingEntry;

import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

/**
 * 理包机（{@code RepackagerBlockEntity}）与本模组「产物提示」的两处配合：
 *
 * <ol>
 *   <li><b>别把提示当配方打出去</b>：Create 的
 *       {@code PackageRepackageHelper#repackBasedOnRecipes} 会把 {@code orderedCrafts} 里的
 *       <b>每一条</b>（不管 {@code count} 是多少）都打成一个「内容 = pattern 物品」的包裹。
 *       本模组的产物提示是 {@code count = 0} 的标记条目，于是会多出一个装着<b>产物本身</b>的
 *       假包裹（实测：下单安山合金，理包后多出一包「安山合金×1」）。这里在方法入口把
 *       {@code count <= 0} 的标记条目摘掉，剩下的才是 Create 真正要打的合成包裹。</li>
 *   <li><b>理包后仍带产物信息</b>：原版 {@code repack} 只给<b>最后一个</b>包裹挂
 *       {@code orderContext}（第 142 行 {@code isfinal && orderContext != null}），所以理包后
 *       的包裹全都丢了提示。这里把「只含产物提示」的上下文记进 {@link ThreadLocal}，
 *       在 {@code PackageItem#setOrder} 被调用且 Create 传了 {@code null} 时补上——
 *       只对提示上下文生效，真正的合成网格仍按原逻辑只给最后一个包裹。</li>
 * </ol>
 */
@Mixin(PackageRepackageHelper.class)
public abstract class PackageRepackageHelperMixin {

    /** 当前这次 {@code repack} 要跟随每个新包裹一起写下去的「只含产物提示」上下文。 */
    private static final ThreadLocal<PackageOrderWithCrafts> yunxian$hint = new ThreadLocal<>();

    @Shadow
    protected Map<Integer, List<ItemStack>> collectedPackages;

    /**
     * 进入 {@code repack} 时，从这一单被收集的包裹里挑出产物提示上下文。
     */
    @Inject(method = "repack", at = @At("HEAD"))
    private void yunxian$captureHint(int orderId, RandomSource random,
            CallbackInfoReturnable<List<BigItemStack>> cir) {
        PackageOrderWithCrafts hint = null;
        List<ItemStack> boxes = collectedPackages.get(orderId);
        if (boxes != null) {
            for (ItemStack box : boxes) {
                PackageOrderWithCrafts context = PackageItem.getOrderContext(box);
                if (PackageProducts.isHintOnly(context)) {
                    hint = context;
                    break;
                }
            }
        }
        yunxian$hint.set(hint);
    }

    @Inject(method = "repack", at = @At("RETURN"))
    private void yunxian$clearHint(int orderId, RandomSource random,
            CallbackInfoReturnable<List<BigItemStack>> cir) {
        yunxian$hint.remove();
    }

    /**
     * 给理包产生的新包裹补上产物提示（Create 只在最后一个包裹上挂上下文）。
     */
    @Redirect(
            method = "repack",
            at = @At(value = "INVOKE",
                    target = "Lcom/simibubi/create/content/logistics/box/PackageItem;setOrder(Lnet/minecraft/world/item/ItemStack;IIZIZLcom/simibubi/create/content/logistics/stockTicker/PackageOrderWithCrafts;)V"))
    private void yunxian$setOrderWithHint(ItemStack box, int orderId, int linkIndex, boolean isFinalLink,
            int fragmentIndex, boolean isFinal, @Nullable PackageOrderWithCrafts context) {
        PackageOrderWithCrafts effective = context != null ? context : yunxian$hint.get();
        PackageItem.setOrder(box, orderId, linkIndex, isFinalLink, fragmentIndex, isFinal, effective);
    }

    /**
     * 把 {@code count <= 0} 的产物提示条目从「按配方打包裹」的输入里摘掉，避免打出假包裹。
     */
    @ModifyVariable(method = "repackBasedOnRecipes", at = @At("HEAD"), argsOnly = true, index = 2)
    private PackageOrderWithCrafts yunxian$stripHintEntries(PackageOrderWithCrafts order) {
        if (order == null || order.orderedCrafts()
                .isEmpty())
            return order;

        boolean hasHint = false;
        for (CraftingEntry entry : order.orderedCrafts())
            if (entry.count() <= 0) {
                hasHint = true;
                break;
            }
        if (!hasHint)
            return order;

        List<CraftingEntry> kept = new ArrayList<>();
        for (CraftingEntry entry : order.orderedCrafts())
            if (entry.count() > 0)
                kept.add(entry);
        return new PackageOrderWithCrafts(order.orderedStacks(), kept);
    }
}
