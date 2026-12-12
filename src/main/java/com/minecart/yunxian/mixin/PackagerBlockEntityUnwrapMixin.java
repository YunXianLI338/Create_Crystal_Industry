package com.minecart.yunxian.mixin;

import java.util.List;

import com.minecart.yunxian.block.ResonanceLinkBlock;
import com.minecart.yunxian.blockentity.ResonanceLinkBlockEntity;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.foundation.item.ItemHelper;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 打包机<b>真的把包裹拆进了容器</b>时，通知它贴着的共振链接站。
 * <p>
 * 时机对齐 Create 自己的逻辑：{@code PackagerBlockEntity#unwrapBox(box, simulate)}
 * 只有在「模拟拆包为 false、并且目标容器确实收下了物品」时才返回 true —— 容器满、
 * 目标是别的处理者、或者只是预览（{@code simulate = true}）都不会闪。
 * <p>
 * 这里只负责「通知」，闪烁与白名单都在 {@link ResonanceLinkBlockEntity#onPackageContents}
 * 里做：服务端把 "Pulse" 写进 update tag，客户端读到后播辉光/音效/粒子。
 */
@Mixin(PackagerBlockEntity.class)
public class PackagerBlockEntityUnwrapMixin {

    @Inject(method = "unwrapBox", at = @At("RETURN"))
    private void yunxian$notifyResonanceLink(ItemStack box, boolean simulate,
                                             CallbackInfoReturnable<Boolean> cir) {
        if (simulate || !cir.getReturnValueZ())
            return;

        PackagerBlockEntity self = (PackagerBlockEntity) (Object) this;
        Level level = self.getLevel();
        if (level == null || level.isClientSide)
            return;

        BlockPos linkPos = ResonanceLinkBlock.findAttached(level, self.getBlockPos());
        if (linkPos == null)
            return;
        if (!(level.getBlockEntity(linkPos) instanceof ResonanceLinkBlockEntity link))
            return;

        // 包裹里的东西还没决定怎么「指定」，先原样递过去，由链接站决定要不要记
        List<ItemStack> items = ItemHelper.getNonEmptyStacks(PackageItem.getContents(box));
        link.onPackageContents(items);
    }
}
