package biogenic.client;

import biogenic.InfoSource;
import biogenic.Transport;
import biogenic.menu.IncineratorMenu;
import biogenic.multiblock.IncineratorBlockEntity;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public class IncineratorScreen extends HollowPlantScreen<IncineratorMenu> {
    public static final int FLAME_X = 100;
    public static final int FLAME_Y = 36;
    private static final int GAS_X = 128;
    private static final int ENERGY_X = 154;
    private static final int GAUGE_Y = 18;

    public IncineratorScreen(IncineratorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, "incinerator");
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        gauge(graphics, GAS_X, GAUGE_Y, GAS_U, menu.carbonDioxide(), IncineratorBlockEntity.gasCapacity(menu.volume()));
        gauge(graphics, ENERGY_X, GAUGE_Y, ENERGY_U, menu.energy(), IncineratorBlockEntity.energyCapacity(menu.volume()));
        if (menu.status() == IncineratorBlockEntity.Status.WORKING) {
            graphics.blit(texture, leftPos + FLAME_X, topPos + FLAME_Y, 176, 52, 16, 16);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        IncineratorBlockEntity.Status status = menu.status();
        Component text = status == IncineratorBlockEntity.Status.WORKING
                ? Transport.ENERGY.perSecond(menu.energyPerTick() * 20L)
                : Component.translatable("gui.biogenic.status." + status.name().toLowerCase(Locale.ROOT));
        graphics.drawString(font, text, 8, 76, TEXT_COLOR, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        gaugeTooltip(graphics, GAS_X, GAUGE_Y, mouseX, mouseY,
                InfoSource.carbonDioxide(menu.carbonDioxide(), IncineratorBlockEntity.gasCapacity(menu.volume())));
        gaugeTooltip(graphics, ENERGY_X, GAUGE_Y, mouseX, mouseY,
                InfoSource.energy(menu.energy(), IncineratorBlockEntity.energyCapacity(menu.volume())));
    }
}
