package dev.grafingl.voidgrave.menu;

import dev.grafingl.voidgrave.ModContent;
import dev.grafingl.voidgrave.grave.GraveEntity;
import dev.grafingl.voidgrave.grave.GraveSlots;
import dev.grafingl.voidgrave.restore.GraveRestorer;
import javax.annotation.Nullable;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The grave's window: the dead player's inventory laid out as it was, plus the opener's own inventory.
 * The server owns every decision; the client only shows slots and sends clicks.
 */
public final class GraveMenu extends AbstractContainerMenu {
    public static final int BUTTON_TAKE_ALL = 0;

    public static final int GRID_X = 32;
    public static final int ARMOR_X = 8;
    public static final int MAIN_Y = 34;
    public static final int HOTBAR_Y = 92;
    public static final int EXTRA_Y = 114;
    public static final int PLAYER_Y = 148;
    public static final int PLAYER_HOTBAR_Y = 206;
    private static final int MAX_REACH_SQR = 64;

    private static final ResourceLocation[] ARMOR_ICONS = {
        InventoryMenu.EMPTY_ARMOR_SLOT_BOOTS, InventoryMenu.EMPTY_ARMOR_SLOT_LEGGINGS,
        InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE, InventoryMenu.EMPTY_ARMOR_SLOT_HELMET
    };
    private static final int[] ARMOR_Y = {HOTBAR_Y, MAIN_Y + 36, MAIN_Y + 18, MAIN_Y};

    @Nullable
    private final GraveEntity grave;
    private final String ownerName;
    private final DataSlot lastOutcome = DataSlot.standalone();

    /** Client side: a stand-in container that the server fills through the usual slot sync. */
    public static GraveMenu fromNetwork(int containerId, Inventory inventory, RegistryFriendlyByteBuf data) {
        return new GraveMenu(containerId, inventory, new SimpleContainer(GraveSlots.CONTAINER_SIZE), null, data.readUtf());
    }

    /** Server side. */
    public GraveMenu(int containerId, Inventory inventory, GraveEntity grave) {
        this(containerId, inventory, grave.contents(), grave, grave.getOwnerName());
        if (inventory.player instanceof ServerPlayer player) {
            grave.addViewer(player);
        }
    }

    private GraveMenu(int containerId, Inventory inventory, Container graveItems, @Nullable GraveEntity grave, String ownerName) {
        super(ModContent.GRAVE_MENU.get(), containerId);
        checkContainerSize(graveItems, GraveSlots.CONTAINER_SIZE);
        this.grave = grave;
        this.ownerName = ownerName;

        for (int slot = 0; slot < GraveSlots.HOTBAR_SLOTS; slot++) {
            this.addSlot(new GraveSlot(graveItems, slot, GRID_X + slot * 18, HOTBAR_Y, null));
        }
        for (int slot = GraveSlots.HOTBAR_SLOTS; slot < GraveSlots.STORAGE_SLOTS; slot++) {
            int row = slot / 9 - 1;
            this.addSlot(new GraveSlot(graveItems, slot, GRID_X + (slot % 9) * 18, MAIN_Y + row * 18, null));
        }
        for (int piece = 0; piece < GraveSlots.ARMOR_SLOTS; piece++) {
            this.addSlot(new GraveSlot(graveItems, GraveSlots.ARMOR_START + piece, ARMOR_X, ARMOR_Y[piece], ARMOR_ICONS[piece]));
        }
        this.addSlot(new GraveSlot(graveItems, GraveSlots.OFFHAND, ARMOR_X, EXTRA_Y, InventoryMenu.EMPTY_ARMOR_SLOT_SHIELD));
        for (int extra = 0; extra < GraveSlots.EXTRA_VISIBLE; extra++) {
            this.addSlot(new GraveSlot(graveItems, GraveSlots.EXTRA_START + extra, GRID_X + extra * 18, EXTRA_Y, null));
        }

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                this.addSlot(new Slot(inventory, 9 + row * 9 + column, GRID_X + column * 18, PLAYER_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            this.addSlot(new Slot(inventory, column, GRID_X + column * 18, PLAYER_HOTBAR_Y));
        }
        this.addDataSlot(this.lastOutcome);
    }

    public String ownerName() {
        return this.ownerName;
    }

    /** Result of the latest "take all", synced from the server so the window can show it. */
    public GraveRestorer.Outcome lastOutcome() {
        GraveRestorer.Outcome[] outcomes = GraveRestorer.Outcome.values();
        int index = this.lastOutcome.get();
        return index >= 0 && index < outcomes.length ? outcomes[index] : GraveRestorer.Outcome.NOTHING_TO_TAKE;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id != BUTTON_TAKE_ALL || this.grave == null || !(player instanceof ServerPlayer serverPlayer)) {
            return false;
        }
        this.lastOutcome.set(GraveRestorer.takeAll(this.grave, serverPlayer).ordinal());
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (index >= GraveSlots.CONTAINER_SIZE || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        if (!this.moveItemStackTo(stack, GraveSlots.CONTAINER_SIZE, this.slots.size(), false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, stack);
        return before;
    }

    @Override
    public boolean stillValid(Player player) {
        return this.grave == null
                || this.grave.isAlive() && !this.grave.isDissolving() && player.level() == this.grave.level()
                        && this.grave.getBoundingBox().distanceToSqr(player.getEyePosition()) <= MAX_REACH_SQR;
    }

    @Override
    public void removed(Player player) {
        if (this.grave != null && player instanceof ServerPlayer serverPlayer) {
            ItemStack carried = this.getCarried();
            if (!carried.isEmpty() && this.grave.isAlive() && !this.grave.isDissolving()) {
                // Whatever is still on the cursor must not be thrown into the void: it goes to the
                // player's inventory if there is room and back into the grave otherwise.
                if (player.isAlive() && !serverPlayer.hasDisconnected()) {
                    player.getInventory().add(carried);
                }
                if (!carried.isEmpty()) {
                    this.grave.contents().addExtra(carried.copy());
                }
                this.setCarried(ItemStack.EMPTY);
            }
            this.grave.removeViewer(serverPlayer);
        }
        super.removed(player);
    }
}
