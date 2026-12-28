package biogenic.client;

import biogenic.menu.PowerPlantMenu;
import biogenic.multiblock.PowerPlantBlockEntity;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public class PowerPlantScreen extends PlantScreen<PowerPlantMenu> {
    private static final int GAS_X = 26;
    private static final int ENERGY_X = 136;
    private static final int GAUGE_Y = 18;

    public PowerPlantScreen(PowerPlantMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, "power_plant");
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        gauge(graphics, GAS_X, GAUGE_Y, GAS_U, menu.gas(), PowerPlantBlockEntity.gasCapacity(menu.size()));
        gauge(graphics, ENERGY_X, GAUGE_Y, ENERGY_U, menu.energy(), PowerPlantBlockEntity.energyCapacity(menu.size()));
        if (menu.energyPerTick() > 0) {
            graphics.blit(texture, leftPos + 80, topPos + 24, 176, 52, 16, 16);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        Component text = Component.translatable("gui.biogenic.energy_per_tick", menu.energyPerTick());
        graphics.drawString(font, text, (imageWidth - font.width(text)) / 2, 48, TEXT_COLOR, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        gaugeTooltip(graphics, GAS_X, GAUGE_Y, mouseX, mouseY, Component.translatable("gui.biogenic.gas",
                String.format(Locale.ROOT, "%,d", menu.gas()),
                String.format(Locale.ROOT, "%,d", PowerPlantBlockEntity.gasCapacity(menu.size()))));
        gaugeTooltip(graphics, ENERGY_X, GAUGE_Y, mouseX, mouseY, Component.translatable("gui.biogenic.energy",
                String.format(Locale.ROOT, "%,d", menu.energy()),
                String.format(Locale.ROOT, "%,d", PowerPlantBlockEntity.energyCapacity(menu.size()))));
    }
}
