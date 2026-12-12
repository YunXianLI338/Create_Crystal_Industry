package com.minecart.yunxian.client.mechanical;

import com.minecart.yunxian.block.ResonanceLinkBlock;
import com.minecart.yunxian.blockentity.ResonanceLinkBlockEntity;
import com.simibubi.create.content.logistics.packager.PackagerBlock;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.redstone.displayLink.LinkBulbRenderer;
import com.simibubi.create.content.redstone.displayLink.LinkWithBulbBlockEntity;
import com.simibubi.create.foundation.render.RenderTypes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * 共振链接站的渲染：一层是打包机面板的共振配色覆盖层，另一层是拆包时的方块本体辉光。
 * <p>
 * 覆盖层用的模型 {@code block/resonance_link/packager_resonance} 是个 16×16 的薄片，
 * 顶面 y=4.01、贴图 uv 与打包机本体 y=4 那块 {@code linked} 指示面板完全同槽
 * （打包机的 {@code #2} 贴图，uv {@code [8,0,16,8]}）。所以它正好「盖在那一层上」，
 * 把原本的品红指示灯换成共振配色 —— 这就是需求里「打包机的 linked 指示」那一项。
 * <p>
 * 辉光不再借 Create 那根悬空的 display-link 灯泡，而是直接盖在本模型<b>偏红色的长方体</b>
 * （{@code block.json} 里 {@code 3.75,3.75,3.75 → 12.25,7.25,12.25} 那个 element）上：
 * 独立部分模型 {@code bulb_glow} 比它往外胀 0.1px 防止 z-fighting，用加色混合按辉光强度染色。
 */
public class ResonanceLinkRenderer extends LinkBulbRenderer {

    /** 打包机 y=4 那块指示面板的共振配色替换层 */
    public static final PartialModel PACKAGER_PANEL =
            PartialModel.of(ResourceLocation.parse(
                    "create_crystal_industry:block/resonance_link/packager_resonance"
            ));

    /** 拆包脉冲时发亮的那截红色长方体（比方块模型里那块略大 0.1px） */
    public static final PartialModel BULB_GLOW =
            PartialModel.of(ResourceLocation.parse(
                    "create_crystal_industry:block/resonance_link/bulb_glow"
            ));

    public ResonanceLinkRenderer(BlockEntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    protected void renderSafe(LinkWithBulbBlockEntity be, float partialTicks, PoseStack ms,
                              MultiBufferSource buffer, int light, int overlay) {
        renderPackagerPanel(be, ms, buffer, light);
        renderBulbGlow(be, partialTicks, ms, buffer);
    }

    private void renderPackagerPanel(LinkWithBulbBlockEntity be, PoseStack ms,
                                     MultiBufferSource buffer, int light) {
        if (!(be instanceof ResonanceLinkBlockEntity link))
            return;
        PackagerBlockEntity packager = link.getPackager();
        if (packager == null)
            return;

        BlockState packagerState = packager.getBlockState();
        if (!packagerState.hasProperty(PackagerBlock.FACING))
            return;
        Direction facing = packagerState.getValue(PackagerBlock.FACING);
        float yRot = switch (facing) {
            case NORTH -> 180;
            case WEST -> 90;
            case EAST -> 270;
            default -> 0;   // SOUTH / UP / DOWN：上下朝向的模型本来就水平，不转
        };

        ms.pushPose();
        // 从链接站自己的方块空间挪到打包机那一格
        Vec3 offset = Vec3.atLowerCornerOf(packager.getBlockPos().subtract(be.getBlockPos()));
        ms.translate(offset.x, offset.y, offset.z);
        // 绕方块中心转，和 blockstate 的 y 旋转同号
        ms.translate(0.5, 0, 0.5);
        ms.mulPose(Axis.YP.rotationDegrees(-yRot));
        ms.translate(-0.5, 0, -0.5);

        SuperByteBuffer panel = CachedBuffers.partial(PACKAGER_PANEL, packagerState);
        panel.light(light);
        panel.renderInto(ms, buffer.getBuffer(RenderType.cutout()));
        ms.popPose();
    }

    /** 照 Create 的灯泡辉光曲线（{@code LinkBulbRenderer}），只是把发光体换成方块自己的红色长方体。 */
    private void renderBulbGlow(LinkWithBulbBlockEntity be, float partialTicks, PoseStack ms,
                                MultiBufferSource buffer) {
        float glow = be.getGlow(partialTicks);
        if (glow < 0.125f)
            return;

        glow = (float) (1 - (2 * Math.pow(glow - 0.75f, 2)));
        glow = Mth.clamp(glow, -1, 1);
        int color = (int) (200 * glow);

        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof ResonanceLinkBlock))
            return;

        // 和 blockstates/resonance_link.json 的 x/y 旋转对齐：绕方块中心转
        int[] rot = modelRotation(state);
        ms.pushPose();
        ms.translate(0.5, 0.5, 0.5);
        ms.mulPose(new Quaternionf().rotateYXZ(-rot[1] * Mth.DEG_TO_RAD, -rot[0] * Mth.DEG_TO_RAD, 0));
        ms.translate(-0.5, -0.5, -0.5);

        CachedBuffers.partial(BULB_GLOW, state)
                .light(LightTexture.FULL_BRIGHT)
                .color(color, color, color, 255)
                .disableDiffuse()
                .renderInto(ms, buffer.getBuffer(RenderTypes.additive()));
        ms.popPose();
    }

    /** 当前方块状态在 blockstate 里的模型旋转（x, y），见 {@code blockstates/resonance_link.json}。 */
    private static int[] modelRotation(BlockState state) {
        AttachFace face = state.getValue(ResonanceLinkBlock.FACE);
        Direction facing = state.getValue(ResonanceLinkBlock.FACING);

        if (face == AttachFace.WALL) {
            int y = switch (facing) {
                case NORTH -> 0;
                case EAST -> 90;
                case SOUTH -> 180;
                case WEST -> 270;
                default -> 0;
            };
            return new int[] { 90, y };
        }

        int y = switch (facing) {
            case SOUTH -> 0;
            case WEST -> 90;
            case NORTH -> 180;
            case EAST -> 270;
            default -> 0;
        };
        return new int[] { face == AttachFace.CEILING ? 180 : 0, y };
    }
}
