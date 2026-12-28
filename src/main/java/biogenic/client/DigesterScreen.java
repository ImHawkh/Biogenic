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

public class DigesterScreen extends PlantScreen<DigesterMenu> {
    private static final int GAS_X = 154;
    private static final int GAS_Y = 18;
    private static final int ARROW_WIDTH = 22;
    private static final int BAR_X = 83;
    private static final int BAR_Y = 18;
    private static final int BAR_WIDTH = 6;
    private static final int BAR_HEIGHT = 52;
    private static final int HANDLE_HEIGHT = 10;

    private boolean scrolling;

    public DigesterScreen(DigesterMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, "digester");
        imageHeight = 184;
        inventoryLabelY = DigesterMenu.PLAYER_TOP - 11;
    }

    @Override
    protected void init() {
        super.init();
        addRenderableWidget(new Switch(leftPos + 122, topPos + 72, DigesterMenu.BUTTON_DESTROY_COMPOST,
                "gui.biogenic.destroy_compost", menu::destroysCompost));
        addRenderableWidget(new Switch(leftPos + 153, topPos + 72, DigesterMenu.BUTTON_DESTROY_GAS,
                "gui.biogenic.destroy_gas", menu::destroysGas));
    }

    private void press(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    // --- Scrolling ---

    private void scrollTo(int row) {
        int target = Math.clamp(row, 0, menu.lastRow());
        if (target != menu.firstRow()) {
            press(DigesterMenu.BUTTON_SCROLL + target);
        }
    }

    private void scrollToMouse(double mouseY) {
        double share = (mouseY - topPos - BAR_Y - HANDLE_HEIGHT / 2.0) / (BAR_HEIGHT - HANDLE_HEIGHT);
        scrollTo((int) Math.round(share * menu.lastRow()));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (menu.lastRow() > 0 && scrollY != 0) {
            scrollTo(menu.firstRow() - (int) Math.signum(scrollY));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && isHovering(BAR_X, BAR_Y, BAR_WIDTH, BAR_HEIGHT, mouseX, mouseY)) {
            scrolling = true;
            scrollToMouse(mouseY);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (scrolling) {
            scrollToMouse(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        scrolling = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    // --- Drawing ---

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        gauge(graphics, GAS_X, GAS_Y, GAS_U, menu.gas(), DigesterBlockEntity.gasCapacity(menu.volume()));
        graphics.blit(texture, leftPos + 94, topPos + 36, 176, 52, menu.progress() * ARROW_WIDTH / 100, 16);
        for (int slot = 0; slot < DigesterMenu.COLUMNS * DigesterMenu.ROWS; slot++) {
            if (menu.isLocked(slot)) {
                int x = leftPos + 8 + slot % DigesterMenu.COLUMNS * 18;
                int y = topPos + 18 + slot / DigesterMenu.COLUMNS * 18;
                graphics.fill(x, y, x + 16, y + 16, 0xFF5A5F5A);
            }
        }
        if (menu.lastRow() > 0) {
            int x = leftPos + BAR_X;
            int y = topPos + BAR_Y + (BAR_HEIGHT - HANDLE_HEIGHT) * menu.firstRow() / menu.lastRow();
            graphics.fill(x, y, x + BAR_WIDTH, y + HANDLE_HEIGHT, 0xFF555555);
            graphics.fill(x, y, x + BAR_WIDTH - 1, y + HANDLE_HEIGHT - 1, 0xFFFFFFFF);
            graphics.fill(x + 1, y + 1, x + BAR_WIDTH - 1, y + HANDLE_HEIGHT - 1, 0xFFC6C6C6);
        }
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
