package dev.grafingl.voidgrave.journal;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The death log: a worn sheet of paper. It stores nothing itself. Using it shows the deaths of
 * whoever holds it, so a sheet picked up from someone else still only shows one's own.
 */
public final class DeathLogItem extends Item {
    public DeathLogItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            DeathLog.sendPage(serverPlayer, 0, true);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
}
