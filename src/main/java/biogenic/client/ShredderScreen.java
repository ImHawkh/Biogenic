package biogenic.client;

import biogenic.InfoSource;
import biogenic.menu.ShredderMenu;
import biogenic.shredder.ShredderBlockEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public class ShredderScreen extends PlantScreen<ShredderMenu> {
    public static final int ARROW_X = 88;
    public static final int ARROW_Y = 36;
    public static final int ARROW_WIDTH = 22;
    public static final int ARROW_HEIGHT = 16;
    private static final int GAUGE_X = 154;
    private static final int GAUGE_Y = 18;

    public ShredderScreen(ShredderMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, "shredder");
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        gauge(graphics, GAUGE_X, GAUGE_Y, ENERGY_U, menu.energy(), ShredderBlockEntity.energyCapacity());
        graphics.blit(texture, leftPos + ARROW_X, topPos + ARROW_Y, 176, 52, ARROW_WIDTH * menu.progress() / 100, ARROW_HEIGHT);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        if (menu.status() != ShredderBlockEntity.Status.WORKING) {
            Component text = menu.status().text();
            graphics.drawString(font, text, imageWidth - 8 - font.width(text), titleLabelY, TEXT_COLOR, false);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        gaugeTooltip(graphics, GAUGE_X, GAUGE_Y, mouseX, mouseY,
                InfoSource.energy(menu.energy(), ShredderBlockEntity.energyCapacity()));
    }
}
