package com.minecart.yunxian.mixin;

import com.minecart.yunxian.registry.ModBlocks;
import com.simibubi.create.content.logistics.packager.PackagerBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 让共振链接站能像仓储链接站一样<b>直接贴在打包机上</b>。
 * <p>
 * {@code PackagerBlock#useItemOn} 除了白名单里的四样东西（扳手、工厂仪表、仓储链接站、包裹蛙港）
 * 之外，一律返回 {@code SUCCESS} 把右键吃掉 —— 所以拿着我们自己的方块右键打包机时，
 * 原版放置流程根本轮不到。这里在方法开头补一条：拿的是共振链接站、且这台打包机还没被链接时，
 * 退回默认交互，让原版的 {@code BlockItem} 放置逻辑接管。
 * <p>
 * 「还没被链接」的判定与 Create 对仓储链接站的处理一致：一台打包机只挂一个链接站。
 */
@Mixin(PackagerBlock.class)
public class PackagerBlockUseItemOnMixin {

    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void yunxian$allowResonanceLinkPlacement(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                    Player player, InteractionHand hand, BlockHitResult hitResult,
                                                    CallbackInfoReturnable<ItemInteractionResult> cir) {
        if (stack.getItem() != ModBlocks.RESONANCE_LINK.get()
                .asItem())
            return;
        if (state.hasProperty(PackagerBlock.LINKED) && state.getValue(PackagerBlock.LINKED))
            return;
        cir.setReturnValue(ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION);
    }
}
