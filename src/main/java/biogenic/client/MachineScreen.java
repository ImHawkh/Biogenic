package biogenic.client;

import biogenic.InfoSource;
import biogenic.machine.DiamondPressBlockEntity;
import biogenic.machine.GrowthChamberBlockEntity;
import biogenic.machine.MachineBlockEntity;
import biogenic.menu.MachineMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public abstract class MachineScreen extends PlantScreen<MachineMenu> {
    public static final int ARROW_X = 88;
    public static final int ARROW_Y = 36;
    public static final int ARROW_WIDTH = 22;
    public static final int ARROW_HEIGHT = 16;
    private static final int GAUGE_X = 154;
    private static final int GAUGE_Y = 18;

    protected MachineScreen(MachineMenu menu, Inventory inventory, Component title) {
        this(menu, inventory, title, "machine");
    }

    protected MachineScreen(MachineMenu menu, Inventory inventory, Component title, String texture) {
        super(menu, inventory, title, texture);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        gauge(graphics, GAUGE_X, GAUGE_Y, ENERGY_U, menu.energy(), MachineBlockEntity.energyCapacity());
        graphics.blit(texture, leftPos + ARROW_X, topPos + ARROW_Y, 176, 52, ARROW_WIDTH * menu.progress() / 100, ARROW_HEIGHT);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        if (menu.status() != MachineBlockEntity.Status.WORKING) {
            Component text = menu.status().text();
            graphics.drawString(font, text, imageWidth - 8 - font.width(text), titleLabelY, TEXT_COLOR, false);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        gaugeTooltip(graphics, GAUGE_X, GAUGE_Y, mouseX, mouseY,
                InfoSource.energy(menu.energy(), MachineBlockEntity.energyCapacity()));
    }

    // Own classes, so JEI knows which recipes belong to which machine.
    public static class Shredder extends MachineScreen {
        public Shredder(MachineMenu menu, Inventory inventory, Component title) {
            super(menu, inventory, title);
        }
    }

    public static class Dismantler extends MachineScreen {
        public Dismantler(MachineMenu menu, Inventory inventory, Component title) {
            super(menu, inventory, title);
        }
    }

    /** Has a gauge for gas on the left. */
    private abstract static class GasMachine extends MachineScreen {
        private static final int GAS_X = 8;

        GasMachine(MachineMenu menu, Inventory inventory, Component title, String texture) {
            super(menu, inventory, title, texture);
        }

        abstract int capacity();

        abstract Component gasText(long amount, long capacity);

        @Override
        protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
            super.renderBg(graphics, partialTick, mouseX, mouseY);
            gauge(graphics, GAS_X, GAUGE_Y, GAS_U, menu.gas(), capacity());
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            super.render(graphics, mouseX, mouseY, partialTick);
            gaugeTooltip(graphics, GAS_X, GAUGE_Y, mouseX, mouseY, gasText(menu.gas(), capacity()));
        }
    }

    public static class DiamondPress extends GasMachine {
        public DiamondPress(MachineMenu menu, Inventory inventory, Component title) {
            super(menu, inventory, title, "diamond_press");
        }

        @Override
        int capacity() {
            return DiamondPressBlockEntity.gasCapacity();
        }

        @Override
        Component gasText(long amount, long capacity) {
            return InfoSource.carbonDioxide(amount, capacity);
        }
    }

    public static class GrowthChamber extends GasMachine {
        public GrowthChamber(MachineMenu menu, Inventory inventory, Component title) {
            super(menu, inventory, title, "growth_chamber");
        }

        @Override
        int capacity() {
            return GrowthChamberBlockEntity.gasCapacity();
        }

        @Override
        Component gasText(long amount, long capacity) {
            return InfoSource.gas(amount, capacity);
        }
    }

    public static class MetalRecycler extends MachineScreen {
        public MetalRecycler(MachineMenu menu, Inventory inventory, Component title) {
            super(menu, inventory, title);
        }
    }
}
