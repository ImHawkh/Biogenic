package biogenic.client;

import biogenic.multiblock.FlywheelBlock;
import biogenic.multiblock.FlywheelBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.client.model.data.ModelData;

public class FlywheelRenderer implements BlockEntityRenderer<FlywheelBlockEntity> {
    public FlywheelRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(FlywheelBlockEntity flywheel, float partialTick, PoseStack poses, MultiBufferSource buffers,
                       int light, int overlay) {
        Direction facing = flywheel.getBlockState().getValue(FlywheelBlock.FACING);
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(BiogenicClient.WHEEL_MODEL);
        // The block itself is mostly closed, so the light in front of it looks right.
        int frontLight = LevelRenderer.getLightColor(flywheel.getLevel(), flywheel.getBlockPos().relative(facing));
        poses.pushPose();
        poses.translate(0.5, 0.5, 0.5);
        poses.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
        poses.mulPose(Axis.ZP.rotationDegrees(flywheel.angle(partialTick)));
        poses.translate(-0.5, -0.5, -0.5);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(poses.last(),
                buffers.getBuffer(RenderType.cutout()), null, model, 1, 1, 1, frontLight, overlay,
                ModelData.EMPTY, RenderType.cutout());
        poses.popPose();
    }
}
