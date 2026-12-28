package biogenic.client;

import biogenic.Biogenic;
import biogenic.conveyor.ItemFilter;
import biogenic.conveyor.ScannerBlockEntity;
import biogenic.conveyor.Side;
import biogenic.menu.ScannerMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public class ScannerScreen extends AbstractContainerScreen<ScannerMenu> {
    private static final ResourceLocation TEXTURE = Biogenic.id("textures/gui/scanner.png");
    private static final int GRID_SIZE = 54;
    private static final int TEXT_COLOR = 0x404040;

    private Button waste;
    private Button custom;
    private Button rest;
    private Button overflow;

    public ScannerScreen(ScannerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 194;
        imageHeight = 222;
        inventoryLabelX = ScannerMenu.PLAYER_X - 1;
        inventoryLabelY = ScannerMenu.PLAYER_Y - 11;
    }

    @Override
    protected void init() {
        super.init();
        waste = button(8, 17, ScannerMenu.BUTTON_WASTE, "gui.biogenic.scanner.waste");
        custom = button(98, 17, ScannerMenu.BUTTON_CUSTOM, "gui.biogenic.scanner.custom");
        rest = addRenderableWidget(Button.builder(Component.empty(), button -> nextRest())
                .bounds(leftPos + 8, topPos + 108, 88, 16).build());
        overflow = button(98, 108, ScannerMenu.BUTTON_OVERFLOW, "gui.biogenic.scanner.overflow");
        update();
    }

    private Button button(int x, int y, int id, String key) {
        return addRenderableWidget(Button.builder(Component.translatable(key), button -> press(id))
                .bounds(leftPos + x, topPos + y, 88, 16).build());
    }

    private void press(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    private void nextRest() {
        Side next = switch (menu.rest()) {
            case LEFT -> menu.isCustom() ? Side.FRONT : Side.RIGHT;
            case FRONT -> Side.RIGHT;
            default -> Side.LEFT;
        };
        press(ScannerMenu.BUTTON_REST + next.ordinal());
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        update();
    }

    private void update() {
        waste.active = menu.isCustom();
        custom.active = !menu.isCustom();
        rest.setMessage(Component.translatable("gui.biogenic.scanner.rest", menu.rest().title()));
        overflow.setMessage(Component.translatable("gui.biogenic.scanner.overflow",
                menu.overflow() ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF));
    }

    /** Filter slot under the mouse, or -1. */
    private int hoveredFilter() {
        return hoveredSlot != null && hoveredSlot.index < ScannerBlockEntity.FILTERS && hoveredSlot.hasItem() ? hoveredSlot.index : -1;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int slot = hoveredFilter();
        if (slot >= 0 && scrollY != 0) {
            press(ScannerMenu.BUTTON_CYCLE + slot * 2 + (scrollY < 0 ? 1 : 0));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (!menu.isCustom()) {
            for (int column = 0; column < 3; column++) {
                Side side = ScannerBlockEntity.EXITS[column];
                boolean used = side == Side.FRONT || side == menu.rest();
                if (used && isHovering(ScannerMenu.GRID_X - 1 + column * ScannerMenu.GRID_WIDTH, ScannerMenu.GRID_Y - 1,
                        GRID_SIZE, GRID_SIZE, mouseX, mouseY)) {
                    graphics.renderTooltip(font, Component.translatable(side == Side.FRONT ? "gui.biogenic.scanner.trash"
                            : "gui.biogenic.scanner.other"), mouseX, mouseY);
                }
            }
        }
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        List<Component> lines = new ArrayList<>(super.getTooltipFromContainerItem(stack));
        if (hoveredFilter() >= 0) {
            lines.add(ItemFilter.describe(stack).copy().withStyle(ChatFormatting.GREEN));
            lines.add(Component.translatable("gui.biogenic.match.change").withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 512);
        for (int column = 0; column < 3; column++) {
            // Slots for own filters, otherwise a picture: trash, other items or unused.
            Side side = ScannerBlockEntity.EXITS[column];
            int picture = menu.isCustom() ? 0 : side == Side.FRONT ? 1 : side == menu.rest() ? 2 : 3;
            graphics.blit(TEXTURE, leftPos + ScannerMenu.GRID_X - 1 + column * ScannerMenu.GRID_WIDTH,
                    topPos + ScannerMenu.GRID_Y - 1, picture * GRID_SIZE, 256, GRID_SIZE, GRID_SIZE, 256, 512);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        for (int column = 0; column < 3; column++) {
            Component label = ScannerBlockEntity.EXITS[column].title();
            int center = ScannerMenu.GRID_X - 1 + column * ScannerMenu.GRID_WIDTH + GRID_SIZE / 2;
            graphics.drawString(font, label, center - font.width(label) / 2, ScannerMenu.GRID_Y - 11, TEXT_COLOR, false);
        }
    }
}
