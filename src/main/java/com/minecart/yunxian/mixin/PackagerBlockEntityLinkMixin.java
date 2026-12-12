package com.minecart.yunxian.mixin;

import com.minecart.yunxian.block.ResonanceLinkBlock;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 让打包机把「贴着共振链接站」也当成「有链接站」。
 * <p>
 * Create 的 {@code PackagerBlockEntity#getLinkPos()} 只认 {@code AllBlocks.STOCK_LINK}，
 * 而 {@code recheckIfLinksPresent()} 用它的返回值来翻 {@code linked} 方块状态（就是打包机上
 * 那颗指示灯）。这里在它返回 null（没找到仓储链接站）时补找一次我们的链接站：
 * 找到了就返回它的位置，打包机的 {@code linked} 就亮起来；拆掉后下一次 lazyTick 会再查，
 * 找不到就熄掉。
 * <p>
 * 用 {@code RETURN} 注入而不是重写方法：{@code getLinkPos} 是私有的，改返回值最省事，
 * 也不会把仓储链接站原本的行为挤掉。
 */
@Mixin(PackagerBlockEntity.class)
public class PackagerBlockEntityLinkMixin {

    @Inject(method = "getLinkPos", at = @At("RETURN"), cancellable = true)
    private void yunxian$acceptResonanceLink(CallbackInfoReturnable<BlockPos> cir) {
        if (cir.getReturnValue() != null)
            return;

        PackagerBlockEntity self = (PackagerBlockEntity) (Object) this;
        Level level = self.getLevel();
        if (level == null)
            return;

        BlockPos linkPos = ResonanceLinkBlock.findAttached(level, self.getBlockPos());
        if (linkPos != null)
            cir.setReturnValue(linkPos);
    }
}
