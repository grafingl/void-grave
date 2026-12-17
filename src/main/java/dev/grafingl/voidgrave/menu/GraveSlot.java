package dev.grafingl.voidgrave.menu;

import com.mojang.datafixers.util.Pair;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** A slot of the grave: items can be taken out but never put in. */
public final class GraveSlot extends Slot {
    @Nullable
    private final ResourceLocation emptyIcon;

    public GraveSlot(Container container, int slot, int x, int y, @Nullable ResourceLocation emptyIcon) {
        super(container, slot, x, y);
        this.emptyIcon = emptyIcon;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return false;
    }

    @Nullable
    @Override
    public Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
        return this.emptyIcon == null ? null : Pair.of(InventoryMenu.BLOCK_ATLAS, this.emptyIcon);
    }
}
