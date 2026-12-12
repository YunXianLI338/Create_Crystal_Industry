package com.minecart.yunxian.registry;

import com.minecart.yunxian.*;
import com.minecart.yunxian.blockentity.*;
import com.minecart.yunxian.blockentity.budding.ArclightBuddingBlockEntity;
import com.minecart.yunxian.blockentity.budding.BuddingGrowthBlockEntity;
import com.minecart.yunxian.blockentity.budding.EchoConvertingBuddingBlockEntity;
import com.minecart.yunxian.blockentity.budding.FlammableIceBuddingBlockEntity;
import com.minecart.yunxian.blockentity.budding.FluidTankBuddingBlockEntity;
import com.minecart.yunxian.budding.BuddingFamilies;
import com.minecart.yunxian.budding.BuddingRegistration;
import com.minecart.yunxian.integration.ae2.AE2BlockEntities;
import com.minecart.yunxian.integration.anvilcraft.AnvilCraftCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.Arrays;
import java.util.function.Supplier;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(BuiltInRegistries.BLOCK_ENTITY_TYPE, Yunxian.MODID);

    public static final Supplier<BlockEntityType<AcceleratorBlockEntity>> ACCELERATOR =
            BLOCK_ENTITIES.register("accelerator", () -> BlockEntityType.Builder.of(
                    ModBlockEntities::createAccelerator,
                    ModBlocks.ACCELERATOR.get()
            ).build(null));

    public static final Supplier<BlockEntityType<CreativeAcceleratorBlockEntity>> CREATIVE_ACCELERATOR =
            BLOCK_ENTITIES.register("creative_accelerator", () -> BlockEntityType.Builder.of(
                    CreativeAcceleratorBlockEntity::new,
                    ModBlocks.CREATIVE_ACCELERATOR.get()
            ).build(null));

    /**
     * 加速器方块实体的工厂：AnvilCraft 在场时用其电网子类，否则用纯 FE 版本。
     * <p>
     * 软依赖边界：本方法签名只出现原版/NeoForge 类型，AnvilCraft 的 API 引用全部
     * 封装在 {@link AnvilCraftCompat} 里；AnvilCraft 缺席时那个分支不会被调用，
     * 因此不会去解析它的类。
     */
    public static AcceleratorBlockEntity createAccelerator(BlockPos pos, BlockState state) {
        return acceleratorSupplier().create(pos, state);
    }

    private static BlockEntityType.BlockEntitySupplier<? extends AcceleratorBlockEntity> acceleratorSupplier() {
        return ModList.get().isLoaded("anvilcraft")
                ? AnvilCraftCompat.acceleratorSupplier()
                : AcceleratorBlockEntity::new;
    }

    public static final Supplier<BlockEntityType<SmartDrillBlockEntity>> SMART_DRILL =
            BLOCK_ENTITIES.register("smart_drill", () -> BlockEntityType.Builder.of(
                    SmartDrillBlockEntity::new,
                    ModBlocks.SMART_DRILL.get()
            ).build(null));

    // 动力催生器
    public static final Supplier<BlockEntityType<MechanicalAcceleratorBlockEntity>> MECHANICAL_ACCELERATOR =
            BLOCK_ENTITIES.register("mechanical_accelerator", () -> BlockEntityType.Builder.of(
                    MechanicalAcceleratorBlockEntity::new,
                    ModBlocks.MECHANICAL_ACCELERATOR.get()
            ).build(null));

    // 动力吸尘器
    public static final Supplier<BlockEntityType<MechanicalCleanerBlockEntity>> MECHANICAL_CLEANER =
            BLOCK_ENTITIES.register("mechanical_cleaner", () -> BlockEntityType.Builder.of(
                    MechanicalCleanerBlockEntity::new,
                    ModBlocks.MECHANICAL_CLEANER.get()
            ).build(null));

    // 泄压舱口：自己不带库存，只有侧面过滤槽与被风打到就吐货的逻辑
    public static final Supplier<BlockEntityType<PressureReliefHatchBlockEntity>> PRESSURE_RELIEF_HATCH =
            BLOCK_ENTITIES.register("pressure_relief_hatch", () -> BlockEntityType.Builder.of(
                    PressureReliefHatchBlockEntity::new,
                    ModBlocks.PRESSURE_RELIEF_HATCH.get()
            ).build(null));

    // 智能泄压舱口：与上面同一个方块实体，只是侧面槽上多了个"数量"滑块
    public static final Supplier<BlockEntityType<SmartPressureReliefHatchBlockEntity>> SMART_PRESSURE_RELIEF_HATCH =
            BLOCK_ENTITIES.register("smart_pressure_relief_hatch", () -> BlockEntityType.Builder.of(
                    SmartPressureReliefHatchBlockEntity::new,
                    ModBlocks.SMART_PRESSURE_RELIEF_HATCH.get()
            ).build(null));

    // 共振台：组合 Create 的 DepotBehaviour，交互/渲染都照置物台那套
    public static final Supplier<BlockEntityType<ResonanceTableBlockEntity>> RESONANCE_TABLE =
            BLOCK_ENTITIES.register("resonance_table", () -> BlockEntityType.Builder.of(
                    ResonanceTableBlockEntity::new,
                    ModBlocks.RESONANCE_TABLE.get()
            ).build(null));

    // 共振链接站：贴打包机，复用 Create 的「辉光灯泡」基类，只有脉冲同步那一层是自己补的
    public static final Supplier<BlockEntityType<ResonanceLinkBlockEntity>> RESONANCE_LINK =
            BLOCK_ENTITIES.register("resonance_link", () -> BlockEntityType.Builder.of(
                    ResonanceLinkBlockEntity::new,
                    ModBlocks.RESONANCE_LINK.get()
            ).build(null));

    // 智能温控室：可燃冰沙的罐 + 每 8 tick 扣 5 mB，方块状态上的 blaze 档位由罐现算（见该类注释）
    public static final Supplier<BlockEntityType<SmartTemperatureChamberBlockEntity>> SMART_TEMPERATURE_CHAMBER =
            BLOCK_ENTITIES.register("smart_temperature_chamber", () -> BlockEntityType.Builder.of(
                    SmartTemperatureChamberBlockEntity::new,
                    ModBlocks.SMART_TEMPERATURE_CHAMBER.get()
            ).build(null));

    // 水晶电池：尚未实装，整条链暂时注释（2026-12-05）；恢复时去掉下面各行行首的 "// "，
    // 并恢复 ModBlocks#CRYSTAL_BATTERY、ModCapabilities 的 FE 能力与电池类文件
    // // 水晶电池：多方块容器，骨架复用 Create 的 ConnectivityHandler
    // public static final Supplier<BlockEntityType<CrystalBatteryBlockEntity>> CRYSTAL_BATTERY =
    //         BLOCK_ENTITIES.register("crystal_battery", () -> BlockEntityType.Builder.of(
    //                 CrystalBatteryBlockEntity::new,
    //                 ModBlocks.CRYSTAL_BATTERY.get()
    //         ).build(null));
    // 可燃冰母岩：纯展示 BE，仅用于护目镜信息
    public static final Supplier<BlockEntityType<FlammableIceBuddingBlockEntity>> FLAMMABLE_ICE_BUDDING =
            BLOCK_ENTITIES.register("flammable_ice_budding", () -> BlockEntityType.Builder.of(
                    FlammableIceBuddingBlockEntity::new,
                    BuddingFamilies.FLAMMABLE_ICE.budding().get()
            ).build(null));
    // 回响母岩：纯展示 BE，仅用于护目镜信息
    public static final Supplier<BlockEntityType<EchoConvertingBuddingBlockEntity>> ECHO_BUDDING =
            BLOCK_ENTITIES.register("echo_budding", () -> BlockEntityType.Builder.of(
                    EchoConvertingBuddingBlockEntity::new,
                    BuddingFamilies.ECHO.budding().get()
            ).build(null));
    // 弧光石母岩：存 FE 的能量 BE（会落盘，也实现能量能力，见 ModCapabilities）
    public static final Supplier<BlockEntityType<ArclightBuddingBlockEntity>> ARCLIGHT_BUDDING =
            BLOCK_ENTITIES.register("arclight_budding", () -> BlockEntityType.Builder.of(
                    ArclightBuddingBlockEntity::new,
                    BuddingFamilies.ARCLIGHT.budding().get()
            ).build(null));
    // 母岩共享的“生长速度”展示 BE：凡是没指定专用 BE 的家族都走这里。
    // 合法方块表见 goggleInfoBlocks()：BuddingRegistration 的汇总 + 原版紫水晶母岩
    public static final Supplier<BlockEntityType<BuddingGrowthBlockEntity>> BUDDING_GROWTH =
            BLOCK_ENTITIES.register("budding_growth", () -> BlockEntityType.Builder
                    .of(BuddingGrowthBlockEntity::new, goggleInfoBlocks())
                    .build(null));

    // 母岩的流体罐 BE：容量、每次消耗、认哪种流体都读方块自己的 GrowthDefinition，
    // 所以一个类型就能服务任意多块母岩——脚本注册的（kubejs 的 needfluid）与本模组自带的
    // 远古残骸母岩（熔岩罐）共用它（见 FluidTankBuddingBlockEntity）。
    // 合法方块表来自 BuddingRegistration：自带家族按家族表算出来、脚本在方块注册事件里
    // 用 declareFluidBuddingBlock 登记，那时方块还没建出来，这里（方块实体类型注册时）才解析得到
    public static final Supplier<BlockEntityType<FluidTankBuddingBlockEntity>> FLUID_TANK_BUDDING =
            BLOCK_ENTITIES.register("fluid_tank_budding", () -> BlockEntityType.Builder.of(
                    FluidTankBuddingBlockEntity::new,
                    BuddingRegistration.fluidTankBlocks()
            ).build(null));

    /**
     * 共享护目镜 BE 的合法方块 = 自带家族 + 附属模组声明的方块 + 原版紫水晶母岩。
     * <p>
     * 原版母岩只是“信息展示”的借名对象：客户端按需为它合成一个临时实例
     * （见 {@code client/budding/VanillaBuddingGoggles}），实例不进世界、
     * 不落盘。但这里仍必须登记——方块实体的构造器会校验
     * {@code BlockEntityType#isValid}，不在表里当场抛异常。
     */
    private static Block[] goggleInfoBlocks() {
        Block[] declared = BuddingRegistration.sharedGogglesBlocks();
        Block[] blocks = Arrays.copyOf(declared, declared.length + 1);
        blocks[declared.length] = Blocks.BUDDING_AMETHYST;
        return blocks;
    }

    // ★ 软依赖：类型刻意写成 BlockEntityType<?>，避免 FluixBuddingBlockEntity
    // 出现在本常驻类的任何签名/描述符中（否则 JVM 校验时会去加载 AE2 类型而崩溃）。
    // 真正的 AE2 引用全部封装在 AE2BlockEntities 内。
    public static final Supplier<BlockEntityType<?>> FLUIX_BUDDING;

    static {
        if (BuddingFamilies.FLUIX.isRegistered()) {
            FLUIX_BUDDING = AE2BlockEntities.registerFluix(
                    BLOCK_ENTITIES, () -> BuddingFamilies.FLUIX.budding().get());
        } else {
            FLUIX_BUDDING = null;
        }
    }
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        if (FLUIX_BUDDING != null) {
            AE2BlockEntities.registerCapabilities(event, FLUIX_BUDDING);
        }
    }

    private ModBlockEntities() {
    }

    public static void register(IEventBus modEventBus) {
        BLOCK_ENTITIES.register(modEventBus);
    }
}