package com.minecart.yunxian.mixin;

import com.simibubi.create.content.logistics.stockTicker.PackageOrderRequestPacket;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 临时诊断：确认客户端发来的订单（以及我们塞进去的产物提示）真的到了服务端。
 */
@Mixin(PackageOrderRequestPacket.class)
public class PackageOrderRequestPacketMixin {

    @Shadow
    private com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts order;

    @Shadow
    private boolean encodeRequester;

    @Inject(method = "applySettings", at = @At("HEAD"))
    private void yunxian$logOrder(ServerPlayer player, com.simibubi.create.content.logistics.stockTicker.StockTickerBlockEntity be,
            CallbackInfo ci) {
        org.slf4j.LoggerFactory.getLogger("create_crystal_industry")
                .info("[resonance-link] 服务端收到订单：encodeRequester={} stacks={} crafts={} 总条目={}", encodeRequester,
                        order.orderedStacks()
                                .stacks()
                                .size(),
                        order.orderedCrafts()
                                .size(),
                        order.orderedStacks()
                                .stacks()
                                .size()
                                + order.orderedCrafts()
                                        .size());
    }
}
