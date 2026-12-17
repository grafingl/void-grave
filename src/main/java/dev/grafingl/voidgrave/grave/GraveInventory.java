package dev.grafingl.voidgrave.grave;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * The items kept in a grave. This is the only copy of them: the menu, the restore logic and the
 * save file all read and write this object.
 *
 * <p>Slots 0..40 mirror the dead player's inventory. The slots after that show stacks that had no
 * inventory slot; if there are more of those than fit, the rest wait in a queue and move up as
 * slots are emptied.
 */
public final class GraveInventory implements Container {
    private static final String TAG_SLOT = "Slot";
    private static final String TAG_TYPE = "Type";
    private static final String TAG_ITEM = "Item";

    private final NonNullList<ItemStack> slots = NonNullList.withSize(GraveSlots.CONTAINER_SIZE, ItemStack.EMPTY);
    private final List<ItemStack> queuedExtras = new ArrayList<>();
    private Runnable changeListener = () -> {};

    public void setChangeListener(Runnable listener) {
        this.changeListener = listener;
    }

    public void setOriginal(int slot, ItemStack stack) {
        this.slots.set(slot, stack);
    }

    public void addExtra(ItemStack stack) {
        if (!stack.isEmpty()) {
            this.queuedExtras.add(stack);
            this.setChanged();
        }
    }

    /** Copies of the stacks that came from inventory slots, indexed by that slot. */
    public List<ItemStack> originals() {
        return new ArrayList<>(this.slots.subList(0, GraveSlots.PLAYER_SLOTS));
    }

    /** All stacks without an inventory slot, the visible ones first. */
    public List<ItemStack> extras() {
        List<ItemStack> extras = new ArrayList<>(this.slots.subList(GraveSlots.EXTRA_START, GraveSlots.CONTAINER_SIZE));
        extras.addAll(this.queuedExtras);
        return extras;
    }

    /** Replaces the whole content in one step. */
    public void replaceAll(List<ItemStack> originals, List<ItemStack> extras) {
        this.slots.clear();
        this.queuedExtras.clear();
        for (int slot = 0; slot < GraveSlots.PLAYER_SLOTS; slot++) {
            this.slots.set(slot, originals.get(slot));
        }
        for (ItemStack extra : extras) {
            if (!extra.isEmpty()) {
                this.queuedExtras.add(extra);
            }
        }
        this.setChanged();
    }

    public ListTag save(HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (int slot = 0; slot < GraveSlots.PLAYER_SLOTS; slot++) {
            saveStack(list, slot, this.slots.get(slot), registries);
        }
        for (ItemStack extra : this.extras()) {
            saveStack(list, GraveSlots.EXTRA_START, extra, registries);
        }
        return list;
    }

    public void load(ListTag list, HolderLookup.Provider registries) {
        this.slots.clear();
        this.queuedExtras.clear();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            ItemStack stack = ItemStack.parse(registries, entry.getCompound(TAG_ITEM)).orElse(ItemStack.EMPTY);
            if (stack.isEmpty()) {
                continue;
            }
            int slot = entry.getInt(TAG_SLOT);
            if (slot >= 0 && slot < GraveSlots.PLAYER_SLOTS && this.slots.get(slot).isEmpty()) {
                this.slots.set(slot, stack);
            } else {
                this.queuedExtras.add(stack);
            }
        }
        this.showQueuedExtras();
    }

    private static void saveStack(ListTag list, int slot, ItemStack stack, HolderLookup.Provider registries) {
        if (stack.isEmpty()) {
            return;
        }
        CompoundTag entry = new CompoundTag();
        entry.putInt(TAG_SLOT, slot);
        entry.putString(TAG_TYPE, GraveSlots.typeName(slot));
        entry.put(TAG_ITEM, stack.save(registries));
        list.add(entry);
    }

    private void showQueuedExtras() {
        for (int slot = GraveSlots.EXTRA_START; slot < GraveSlots.CONTAINER_SIZE && !this.queuedExtras.isEmpty(); slot++) {
            if (this.slots.get(slot).isEmpty()) {
                this.slots.set(slot, this.queuedExtras.remove(0));
            }
        }
    }

    /** How many items are inside in total, counting every stack in full. */
    public int countItems() {
        int total = 0;
        for (ItemStack stack : this.slots) {
            total += stack.getCount();
        }
        for (ItemStack stack : this.queuedExtras) {
            total += stack.getCount();
        }
        return total;
    }

    @Override
    public int getContainerSize() {
        return GraveSlots.CONTAINER_SIZE;
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack stack : this.slots) {
            if (!stack.isEmpty()) {
                return false;
            }
        }
        return this.queuedExtras.isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        return this.slots.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack removed = ContainerHelper.removeItem(this.slots, slot, amount);
        if (!removed.isEmpty()) {
            this.setChanged();
        }
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        ItemStack removed = ContainerHelper.takeItem(this.slots, slot);
        if (!removed.isEmpty()) {
            this.setChanged();
        }
        return removed;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        this.slots.set(slot, stack);
        this.setChanged();
    }

    @Override
    public void setChanged() {
        this.showQueuedExtras();
        this.changeListener.run();
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return false;
    }

    @Override
    public void clearContent() {
        this.slots.clear();
        this.queuedExtras.clear();
        this.setChanged();
    }
}
