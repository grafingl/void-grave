package dev.grafingl.voidgrave.client;

import dev.grafingl.voidgrave.VoidGrave;
import dev.grafingl.voidgrave.menu.GraveMenu;
import dev.grafingl.voidgrave.restore.GraveRestorer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** The grave's window. */
public final class GraveScreen extends AbstractContainerScreen<GraveMenu> {
    private static final ResourceLocation BACKGROUND = VoidGrave.id("textures/gui/grave.png");
    private static final int TEXT_COLOR = 0x404040;
    private static final int OWNER_COLOR = 0x5A5A5A;
    private static final int WARNING_COLOR = 0xA02828;
    private static final int BUTTON_WIDTH = 88;
    private static final int BUTTON_HEIGHT = 14;
    private static final int OWNER_Y = 21;

    private final Component ownerLine;

    public GraveScreen(GraveMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 202;
        this.imageHeight = 231;
        this.titleLabelX = 8;
        this.titleLabelY = 7;
        this.inventoryLabelX = GraveMenu.GRID_X;
        this.inventoryLabelY = GraveMenu.PLAYER_Y - 11;
        this.ownerLine = Component.translatable("gui.voidgrave.owner", menu.ownerName());
    }

    @Override
    protected void init() {
        super.init();
        this.addRenderableWidget(Button.builder(Component.translatable("gui.voidgrave.take_all"), button -> this.takeAll())
                .bounds(this.leftPos + this.imageWidth - 8 - BUTTON_WIDTH, this.topPos + 4, BUTTON_WIDTH, BUTTON_HEIGHT)
                .build());
    }

    private void takeAll() {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, GraveMenu.BUTTON_TAKE_ALL);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(BACKGROUND, this.leftPos, this.topPos, 0, 0, this.imageWidth, this.imageHeight);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, TEXT_COLOR, false);
        graphics.drawString(this.font, this.ownerLine, this.titleLabelX, OWNER_Y, OWNER_COLOR, false);

        Component warning = switch (this.menu.lastOutcome()) {
            case SOME_LEFT -> Component.translatable("message.voidgrave.partial");
            case INVENTORY_FULL -> Component.translatable("message.voidgrave.inventory_full");
            default -> null;
        };
        if (warning == null) {
            graphics.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, TEXT_COLOR, false);
        } else {
            int x = Math.max(4, (this.imageWidth - this.font.width(warning)) / 2);
            graphics.drawString(this.font, warning, x, this.inventoryLabelY, WARNING_COLOR, false);
        }
    }
}
