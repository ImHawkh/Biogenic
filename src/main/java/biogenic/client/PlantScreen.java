package biogenic.client;

import biogenic.Biogenic;
import biogenic.menu.PlantMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** Draws background, gauges and tooltips. Gauge fillings sit to the right of the 176 pixel wide background. */
public abstract class PlantScreen<T extends PlantMenu> extends AbstractContainerScreen<T> {
    protected static final int GAUGE_WIDTH = 14;
    protected static final int GAUGE_HEIGHT = 50;
    protected static final int GAS_U = 176;
    protected static final int ENERGY_U = 190;
    protected static final int TEXT_COLOR = 0x404040;

    protected final ResourceLocation texture;

    protected PlantScreen(T menu, Inventory inventory, Component title, String texture) {
        super(menu, inventory, title);
        this.texture = Biogenic.id("textures/gui/" + texture + ".png");
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(texture, leftPos, topPos, 0, 0, imageWidth, imageHeight);
    }

    protected void gauge(GuiGraphics graphics, int x, int y, int u, long amount, long capacity) {
        int filled = (int) Math.min(GAUGE_HEIGHT, (amount * GAUGE_HEIGHT + capacity - 1) / capacity);
        int empty = GAUGE_HEIGHT - filled;
        graphics.blit(texture, leftPos + x, topPos + y + empty, u, empty, GAUGE_WIDTH, filled);
    }

    protected void gaugeTooltip(GuiGraphics graphics, int x, int y, int mouseX, int mouseY, Component text) {
        if (isHovering(x, y, GAUGE_WIDTH, GAUGE_HEIGHT, mouseX, mouseY)) {
            graphics.renderTooltip(font, text, mouseX, mouseY);
        }
    }
}
