package biogenic.client;

import biogenic.multiblock.ControllerBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

/** Marks the block that is wrong in red and flashes a green frame around a finished plant. */
public class ControllerRenderer<T extends ControllerBlockEntity> implements BlockEntityRenderer<T> {
    private static final double MARGIN = 0.01;

    public ControllerRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(T controller, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        BlockPos origin = controller.getBlockPos();
        BlockPos problem = controller.markedProblem();
        if (problem != null) {
            // Blinks, so it is easy to spot.
            float alpha = controller.getLevel().getGameTime() % 20 < 12 ? 1 : 0.35F;
            LevelRenderer.renderLineBox(poses, buffers.getBuffer(RenderType.lines()),
                    new AABB(problem.subtract(origin)).inflate(MARGIN), 1, 0.15F, 0.1F, alpha);
        }
        BlockPos min = controller.outlineMin();
        if (min != null) {
            AABB frame = AABB.encapsulatingFullBlocks(min.subtract(origin), controller.outlineMax().subtract(origin));
            LevelRenderer.renderLineBox(poses, buffers.getBuffer(RenderType.lines()), frame.inflate(MARGIN), 0.4F, 1, 0.3F, 1);
        }
    }

    @Override
    public AABB getRenderBoundingBox(T controller) {
        return new AABB(controller.getBlockPos()).inflate(12);
    }

    @Override
    public boolean shouldRenderOffScreen(T controller) {
        return true;
    }
}
