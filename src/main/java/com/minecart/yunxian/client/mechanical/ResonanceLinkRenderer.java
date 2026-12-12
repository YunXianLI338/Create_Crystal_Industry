package com.minecart.yunxian.client.mechanical;

import com.minecart.yunxian.blockentity.ResonanceLinkBlockEntity;
import com.simibubi.create.content.logistics.packager.PackagerBlock;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.redstone.displayLink.LinkBulbRenderer;
import com.simibubi.create.content.redstone.displayLink.LinkWithBulbBlockEntity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 共振链接站的渲染：先在整个方块层补上「打包机面板」的共振配色覆盖层，再走 Create 的灯泡渲染。
 * <p>
 * 覆盖层用的模型 {@code block/resonance_link/packager_resonance} 是个 16×16 的薄片，
 * 顶面 y=4.01、贴图 uv 与打包机本体 y=4 那块 {@code linked} 指示面板完全同槽
 * （打包机的 {@code #2} 贴图，uv {@code [8,0,16,8]}）。所以它正好「盖在那一层上」，
 * 把原本的品红指示灯换成共振配色 —— 这就是需求里「打包机的 linked 指示」那一项。
 * <p>
 * 旋转按打包机的 {@code facing}：水平朝向要跟着转，上下朝向（{@code block_vertical}）不转。
 * 方向和 blockstate 的 {@code y} 同号（南=0/西=90/北=180/东=270，等价于绕 Y 轴 -y 度）。
 */
public class ResonanceLinkRenderer extends LinkBulbRenderer {

    /** 打包机 y=4 那块指示面板的共振配色替换层 */
    public static final PartialModel PACKAGER_PANEL =
            PartialModel.of(ResourceLocation.parse(
                    "create_crystal_industry:block/resonance_link/packager_resonance"
            ));

    public ResonanceLinkRenderer(BlockEntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    protected void renderSafe(LinkWithBulbBlockEntity be, float partialTicks, PoseStack ms,
                              MultiBufferSource buffer, int light, int overlay) {
        // 覆盖层必须在 super 之前画：Create 的 renderSafe 在辉光很弱时会提前 return
        renderPackagerPanel(be, ms, buffer, light);
        super.renderSafe(be, partialTicks, ms, buffer, light, overlay);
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
}
