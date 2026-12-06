package com.minecart.yunxian.mixin;

import java.util.List;

import com.minecart.yunxian.advancement.YunxianAdvancements;
import com.minecart.yunxian.util.FanImmunityHelper;
import com.simibubi.create.content.kinetics.fan.AirCurrent;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import org.mixinlite.injector.InjectLite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AirCurrent.class)
public abstract class AirCurrentMixin {

    @Shadow
    protected List<Entity> caughtEntities;

    /**
     * 每刻把免疫风力的实体从 {@code caughtEntities} 里清掉：用 MixinLite 的 {@code @InjectLite}，
     * 不产生 {@code CallbackInfo} 分配。方法体不用提前返回，所以不用它的 {@code cancel} 那套。
     */
    @InjectLite(method = "tickAffectedEntities", at = @At("HEAD"))
    private void yunxian$removeFanImmunePlayers(Level world) {
        caughtEntities.removeIf(entity -> {
            if (!FanImmunityHelper.isImmune(entity)) {
                return false;
            }
            if (entity instanceof ServerPlayer player) {
                YunxianAdvancements.award(player, YunxianAdvancements.GEAR_UNSHAKEN);
            }
            return true;
        });
    }
}
