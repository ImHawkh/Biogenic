package biogenic.client;

import biogenic.Transport;
import biogenic.menu.DigesterMenu;
import biogenic.multiblock.DigesterBlockEntity;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public class DigesterScreen extends HollowPlantScreen<DigesterMenu> {
    private static final int GAS_X = 154;
    private static final int GAS_Y = 18;
    private static final int ARROW_WIDTH = 22;

    public DigesterScreen(DigesterMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, "digester");
    }

    @Override
    protected void init() {
        super.init();
        addRenderableWidget(new Switch(leftPos + 122, topPos + 72, DigesterMenu.BUTTON_DESTROY_COMPOST,
                "gui.biogenic.destroy_compost", menu::destroysCompost));
        addRenderableWidget(new Switch(leftPos + 153, topPos + 72, DigesterMenu.BUTTON_DESTROY_GAS,
                "gui.biogenic.destroy_gas", menu::destroysGas));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        gauge(graphics, GAS_X, GAS_Y, GAS_U, menu.gas(), DigesterBlockEntity.gasCapacity(menu.volume()));
        graphics.blit(texture, leftPos + 94, topPos + 36, 176, 52, menu.progress() * ARROW_WIDTH / 100, 16);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        DigesterBlockEntity.Status status = menu.status();
        Component text = status == DigesterBlockEntity.Status.WORKING
                ? Transport.GAS.perSecond(menu.gasPerSecond())
                : Component.translatable("gui.biogenic.status." + status.name().toLowerCase(Locale.ROOT));
        graphics.drawString(font, text, 8, 76, TEXT_COLOR, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        gaugeTooltip(graphics, GAS_X, GAS_Y, mouseX, mouseY, Component.translatable("gui.biogenic.gas",
                String.format(Locale.ROOT, "%,d", menu.gas()),
                String.format(Locale.ROOT, "%,d", DigesterBlockEntity.gasCapacity(menu.volume()))));
    }

    private class Switch extends AbstractButton {
        private final int button;
        private final String key;
        private final BooleanSupplier on;
        private boolean shown;

        Switch(int x, int y, int button, String key, BooleanSupplier on) {
            super(x, y, 16, 16, Component.empty());
            this.button = button;
            this.key = key;
            this.on = on;
            update();
        }

        private void update() {
            shown = on.getAsBoolean();
            setMessage(Component.translatable(key, shown ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF));
            setTooltip(Tooltip.create(getMessage()));
        }

        @Override
        public void onPress() {
            press(button);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (shown != on.getAsBoolean()) {
                update();
            }
            graphics.blit(texture, getX(), getY(), shown ? 192 : 176, 72, width, height);
            if (isHoveredOrFocused()) {
                graphics.renderOutline(getX(), getY(), width, height, 0xFFFFFFFF);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
