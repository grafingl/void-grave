package dev.grafingl.voidgrave.restore;

import dev.grafingl.voidgrave.ModContent;
import dev.grafingl.voidgrave.grave.GraveEntity;
import dev.grafingl.voidgrave.grave.GraveInventory;
import dev.grafingl.voidgrave.grave.GraveSlots;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/** Carries out "take all" on the server: plans the new inventory, then applies it in one go. */
public final class GraveRestorer {
    /** What a "take all" achieved; the menu shows it to the player. */
    public enum Outcome {
        NOTHING_TO_TAKE,
        ALL_RESTORED,
        SOME_LEFT,
        INVENTORY_FULL
    }

    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};

    private GraveRestorer() {}

    public static Outcome takeAll(GraveEntity grave, ServerPlayer player) {
        GraveInventory contents = grave.contents();
        if (contents.isEmpty()) {
            return Outcome.NOTHING_TO_TAKE;
        }
        Inventory inventory = player.getInventory();
        List<ItemStack> current = new ArrayList<>(GraveSlots.PLAYER_SLOTS);
        for (int slot = 0; slot < GraveSlots.PLAYER_SLOTS; slot++) {
            current.add(inventory.getItem(slot));
        }

        RestorePlanner<ItemStack> planner = new RestorePlanner<>(ItemStackOps.INSTANCE, rulesFor(player),
                GraveSlots.RESTORE_ORDER, GraveSlots.STORAGE_ORDER);
        RestorePlan<ItemStack> plan = planner.plan(current, contents.originals(), contents.extras());

        if (plan.movedAnything()) {
            for (int slot = 0; slot < GraveSlots.PLAYER_SLOTS; slot++) {
                ItemStack planned = plan.player().get(slot);
                if (ItemStack.matches(planned, current.get(slot))) {
                    continue;
                }
                inventory.setItem(slot, planned);
                if (slot >= GraveSlots.STORAGE_SLOTS) {
                    // Armor and the off hand are not part of the grave menu, so they are synced directly.
                    player.connection.send(new ClientboundContainerSetSlotPacket(-2, 0, slot, planned.copy()));
                }
            }
            contents.replaceAll(plan.grave(), plan.extras());
            grave.showItemsTaken();
            if (plan.complete() && grave.isOwner(player)) {
                restoreSelectedSlot(player, grave.selectedSlot());
            }
        }

        Outcome outcome = plan.complete() ? Outcome.ALL_RESTORED : plan.movedAnything() ? Outcome.SOME_LEFT : Outcome.INVENTORY_FULL;
        announce(player, outcome);
        return outcome;
    }

    private static void restoreSelectedSlot(ServerPlayer player, int slot) {
        if (Inventory.isHotbarSlot(slot) && player.getInventory().selected != slot) {
            player.getInventory().selected = slot;
            player.connection.send(new ClientboundSetCarriedItemPacket(slot));
        }
    }

    private static void announce(ServerPlayer player, Outcome outcome) {
        String key = switch (outcome) {
            case ALL_RESTORED -> "message.voidgrave.restored";
            case SOME_LEFT -> "message.voidgrave.partial";
            default -> "message.voidgrave.inventory_full";
        };
        player.sendSystemMessage(Component.translatable(key));
        SoundEvent sound = outcome == Outcome.ALL_RESTORED ? ModContent.SOUND_RESTORE.get() : ModContent.SOUND_PARTIAL.get();
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 0.7F, 1.0F);
    }

    private static SlotRules<ItemStack> rulesFor(ServerPlayer player) {
        return new SlotRules<>() {
            @Override
            public boolean isLocked(int slot, ItemStack current) {
                return isArmor(slot) && !player.isCreative()
                        && EnchantmentHelper.has(current, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE);
            }

            @Override
            public boolean accepts(int slot, ItemStack stack) {
                return !isArmor(slot) || stack.canEquip(ARMOR[slot - GraveSlots.ARMOR_START], player);
            }
        };
    }

    private static boolean isArmor(int slot) {
        return slot >= GraveSlots.ARMOR_START && slot < GraveSlots.OFFHAND;
    }
}
