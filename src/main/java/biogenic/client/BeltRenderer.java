package biogenic.client;

import biogenic.Biogenic;
import biogenic.conveyor.BeltItem;
import biogenic.conveyor.ConveyorBlock;
import biogenic.conveyor.ConveyorBlockEntity;
import biogenic.conveyor.ScannerBlockEntity;
import biogenic.conveyor.Side;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;

/** Draws the stacks on a belt and the lamp of a scanner. Everything is computed for a belt that moves north. */
public class BeltRenderer implements BlockEntityRenderer<ConveyorBlockEntity> {
    private static final float BELT_HEIGHT = 4 / 16F;
    private static final int OFF = 0xFF3A4442;
    private static final int GREEN = 0xFF86F03C;
    private static final int RED = 0xFFFF4A33;
    private static final int YELLOW = 0xFFFFC21F;

    private final ItemRenderer itemRenderer;

    public BeltRenderer(BlockEntityRendererProvider.Context context) {
        itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(ConveyorBlockEntity belt, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        boolean scanner = belt instanceof ScannerBlockEntity;
        if (belt.items().isEmpty() && !scanner) {
            return;
        }
        poses.pushPose();
        poses.translate(0.5F, 0, 0.5F);
        poses.mulPose(Axis.YP.rotationDegrees(180 - belt.facing().toYRot()));
        int slope = switch (ConveyorBlock.shapeOf(belt.getBlockState())) {
            case UP -> 1;
            case DOWN -> -1;
            default -> 0;
        };
        for (BeltItem item : belt.items()) {
            item(belt, item, scanner, slope, partialTick, poses, buffers, light, overlay);
        }
        if (belt instanceof ScannerBlockEntity block) {
            lamp(lampColor(block), poses, buffers.getBuffer(RenderType.solid()));
        }
        poses.popPose();
    }

    private void item(ConveyorBlockEntity belt, BeltItem item, boolean scanner, int slope, float partialTick,
                      PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        float progress = item.progress(partialTick);
        float x = 0;
        float z = 0.5F - progress;
        if (scanner && progress > 0.5F && item.to() != Side.FRONT) {
            x = (progress - 0.5F) * (item.to() == Side.LEFT ? -1 : 1);
            z = 0;
        } else if (item.from() != Side.BACK) {
            // Quarter circle around the corner between the two open sides.
            float angle = progress * Mth.HALF_PI;
            x = (item.from() == Side.LEFT ? -1 : 1) * (0.5F - 0.5F * Mth.sin(angle));
            z = -0.5F + 0.5F * Mth.cos(angle);
        }
        // Tiny height steps keep overlapping stacks from flickering.
        float rise = (slope == 0 ? 0 : 0.5F - slope * z) + (item.id() & 7) * 0.002F;
        BakedModel model = itemRenderer.getModel(item.stack(), belt.getLevel(), null, 0);
        poses.pushPose();
        poses.translate(x, BELT_HEIGHT + rise, z);
        poses.mulPose(Axis.XP.rotationDegrees(45 * slope));
        if (model.isGui3d()) {
            poses.translate(0, 0.15F, 0);
            poses.scale(0.6F, 0.6F, 0.6F);
        } else {
            poses.translate(0, 0.02F, 0);
            poses.mulPose(Axis.XP.rotationDegrees(90));
            poses.scale(0.4F, 0.4F, 0.4F);
        }
        itemRenderer.render(item.stack(), ItemDisplayContext.FIXED, false, poses, buffers, light, overlay, model);
        poses.popPose();
    }

    private static int lampColor(ScannerBlockEntity scanner) {
        if (scanner.isBlocked()) {
            return scanner.getLevel().getGameTime() / 8 % 2 == 0 ? YELLOW : OFF;
        }
        for (BeltItem item : scanner.items()) {
            if (item.position() > 0) {
                return item.to() == Side.FRONT ? GREEN : RED;
            }
        }
        return OFF;
    }

    /** Lamp strips on both faces of the arch. */
    private static void lamp(int color, PoseStack poses, VertexConsumer buffer) {
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(Biogenic.id("block/scanner_lamp"));
        PoseStack.Pose pose = poses.last();
        float bottom = 13 / 16F;
        float top = 15 / 16F;
        float half = 5 / 16F;
        float front = 3 / 16F - 0.005F;
        float back = 7 / 16F + 0.005F;
        vertex(buffer, pose, sprite, color, half, top, front, 1, 0, -1);
        vertex(buffer, pose, sprite, color, half, bottom, front, 1, 1, -1);
        vertex(buffer, pose, sprite, color, -half, bottom, front, 0, 1, -1);
        vertex(buffer, pose, sprite, color, -half, top, front, 0, 0, -1);
        vertex(buffer, pose, sprite, color, -half, top, back, 0, 0, 1);
        vertex(buffer, pose, sprite, color, -half, bottom, back, 0, 1, 1);
        vertex(buffer, pose, sprite, color, half, bottom, back, 1, 1, 1);
        vertex(buffer, pose, sprite, color, half, top, back, 1, 0, 1);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, TextureAtlasSprite sprite, int color,
                               float x, float y, float z, float u, float v, int normal) {
        buffer.addVertex(pose, x, y, z).setColor(color).setUv(sprite.getU(u), sprite.getV(v))
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, normal);
    }
}
