package biogenic.client;

import biogenic.Biogenic;
import biogenic.menu.CollectorMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public class CollectorScreen extends AbstractContainerScreen<CollectorMenu> {
    private static final ResourceLocation TEXTURE = Biogenic.id("textures/gui/collector.png");

    private Button less;
    private Button more;

    public CollectorScreen(CollectorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = 50;
    }

    @Override
    protected void init() {
        super.init();
        less = button(8, "-", CollectorMenu.BUTTON_LESS);
        more = button(148, "+", CollectorMenu.BUTTON_MORE);
        containerTick();
    }

    private Button button(int x, String text, int id) {
        return addRenderableWidget(Button.builder(Component.literal(text),
                button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id))
                .bounds(leftPos + x, topPos + 21, 20, 20).build());
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        less.active = menu.range() > 1;
        more.active = menu.range() < menu.maxRange();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, 0x404040, false);
        Component range = Component.translatable("gui.biogenic.collector.range", menu.range());
        graphics.drawString(font, range, (imageWidth - font.width(range)) / 2, 27, 0x404040, false);
    }
}
