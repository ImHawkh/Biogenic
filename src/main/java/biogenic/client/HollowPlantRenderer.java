package biogenic.client;

import biogenic.Biogenic;
import biogenic.multiblock.ControllerBlock;
import biogenic.multiblock.HollowPlantBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.inventory.InventoryMenu;

/** Shows the contents behind the glass. */
public class HollowPlantRenderer<T extends HollowPlantBlockEntity> extends ControllerRenderer<T> {
    // Keeps the trash from flickering with the walls.
    private static final float GAP = 0.002F;

    private final ResourceLocation idle;
    private final ResourceLocation working;
    private final boolean glows;

    /** @param glows the contents shine while the plant is working */
    public HollowPlantRenderer(BlockEntityRendererProvider.Context context, String idle, String working, boolean glows) {
        super(context);
        this.idle = Biogenic.id("block/" + idle);
        this.working = Biogenic.id("block/" + working);
        this.glows = glows;
    }

    @Override
    public void render(T plant, float partialTick, PoseStack poses, MultiBufferSource buffers,
                       int light, int overlay) {
        super.render(plant, partialTick, poses, buffers, light, overlay);
        float height = plant.shownHeight();
        if (height <= 0) {
            return;
        }
        BlockPos min = plant.shownMin();
        BlockPos size = plant.shownSize();
        BlockPos offset = min.subtract(plant.getBlockPos());
        boolean lit = plant.getBlockState().getValue(ControllerBlock.LIT);
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(lit ? working : idle);
        VertexConsumer buffer = buffers.getBuffer(RenderType.solid());
        poses.pushPose();
        poses.translate(offset.getX(), offset.getY(), offset.getZ());
        PoseStack.Pose pose = poses.last();
        int lastX = size.getX() - 1;
        int lastZ = size.getZ() - 1;
        for (int layer = 0; layer < height; layer++) {
            float top = Math.min(layer + 1, height);
            for (int x = 0; x <= lastX; x++) {
                for (int z = 0; z <= lastZ; z++) {
                    boolean outside = x == 0 || z == 0 || x == lastX || z == lastZ;
                    if (!outside && top < height) {
                        continue;
                    }
                    int cellLight = lit && glows ? LightTexture.FULL_BRIGHT : LevelRenderer.getLightColor(plant.getLevel(), min.offset(x, layer, z));
                    float x1 = x == 0 ? GAP : x;
                    float z1 = z == 0 ? GAP : z;
                    float x2 = x == lastX ? x + 1 - GAP : x + 1;
                    float z2 = z == lastZ ? z + 1 - GAP : z + 1;
                    if (z == 0) {
                        side(buffer, pose, sprite, cellLight, x2, z1, x1, z1, layer, top, 0, -1);
                    }
                    if (z == lastZ) {
                        side(buffer, pose, sprite, cellLight, x1, z2, x2, z2, layer, top, 0, 1);
                    }
                    if (x == 0) {
                        side(buffer, pose, sprite, cellLight, x1, z1, x1, z2, layer, top, -1, 0);
                    }
                    if (x == lastX) {
                        side(buffer, pose, sprite, cellLight, x2, z2, x2, z1, layer, top, 1, 0);
                    }
                    if (top == height) {
                        vertex(buffer, pose, sprite, cellLight, x1, top, z1, 0, 0, 0, 1, 0, 255);
                        vertex(buffer, pose, sprite, cellLight, x1, top, z2, 0, 1, 0, 1, 0, 255);
                        vertex(buffer, pose, sprite, cellLight, x2, top, z2, 1, 1, 0, 1, 0, 255);
                        vertex(buffer, pose, sprite, cellLight, x2, top, z1, 1, 0, 0, 1, 0, 255);
                    }
                }
            }
        }
        poses.popPose();
    }

    private static void side(VertexConsumer buffer, PoseStack.Pose pose, TextureAtlasSprite sprite, int light,
                             float x1, float z1, float x2, float z2, float bottom, float top, int normalX, int normalZ) {
        int shade = normalX == 0 ? 204 : 153;
        float v = 1 - (top - bottom);
        vertex(buffer, pose, sprite, light, x1, top, z1, 0, v, normalX, 0, normalZ, shade);
        vertex(buffer, pose, sprite, light, x1, bottom, z1, 0, 1, normalX, 0, normalZ, shade);
        vertex(buffer, pose, sprite, light, x2, bottom, z2, 1, 1, normalX, 0, normalZ, shade);
        vertex(buffer, pose, sprite, light, x2, top, z2, 1, v, normalX, 0, normalZ, shade);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, TextureAtlasSprite sprite, int light,
                               float x, float y, float z, float u, float v, int nx, int ny, int nz, int shade) {
        buffer.addVertex(pose, x, y, z)
                .setColor(FastColor.ARGB32.color(255, shade, shade, shade))
                .setUv(sprite.getU(u), sprite.getV(v))
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }
}
