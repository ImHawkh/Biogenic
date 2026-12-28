package biogenic.client;

import biogenic.menu.HollowPlantMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Slots with a scroll bar. */
public abstract class HollowPlantScreen<T extends HollowPlantMenu> extends PlantScreen<T> {
    private static final int BAR_X = 83;
    private static final int BAR_Y = 18;
    private static final int BAR_WIDTH = 6;
    private static final int BAR_HEIGHT = 52;
    private static final int HANDLE_HEIGHT = 10;

    private boolean scrolling;

    protected HollowPlantScreen(T menu, Inventory inventory, Component title, String texture) {
        super(menu, inventory, title, texture);
        imageHeight = 184;
        inventoryLabelY = HollowPlantMenu.PLAYER_TOP - 11;
    }

    protected void press(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    private void scrollTo(int row) {
        int target = Math.clamp(row, 0, menu.lastRow());
        if (target != menu.firstRow()) {
            press(HollowPlantMenu.BUTTON_SCROLL + target);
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

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        for (int slot = 0; slot < HollowPlantMenu.COLUMNS * HollowPlantMenu.ROWS; slot++) {
            if (menu.isLocked(slot)) {
                int x = leftPos + 8 + slot % HollowPlantMenu.COLUMNS * 18;
                int y = topPos + 18 + slot / HollowPlantMenu.COLUMNS * 18;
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
}
