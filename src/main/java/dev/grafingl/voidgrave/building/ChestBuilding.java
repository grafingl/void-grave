package dev.grafingl.voidgrave.building;

import dev.grafingl.voidgrave.grave.GraveEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * Lets a player build off the floating chest: sneaking and using a block on one of its sides puts
 * the block into the world next to that side, with nothing else around to build on. The block is
 * an ordinary block from then on; the chest stays a moving thing and simply bumps into it.
 */
public final class ChestBuilding {
    /** Chests further than this from a new block are not asked whether it is in their way. */
    private static final double HOME_REACH = 16.0;

    private ChestBuilding() {}

    /** Whether using this hand on the chest means "build here" rather than "open". */
    public static boolean wantsToBuild(Player player, InteractionHand hand) {
        return player.isSecondaryUseActive() && player.getItemInHand(hand).getItem() instanceof BlockItem;
    }

    /**
     * Places the block the player holds next to the side of the chest that was aimed at.
     *
     * @param aimedAt the aimed spot, relative to the bottom centre of the moving box, independent of lift
     * @return whether a block was placed
     */
    public static boolean place(GraveEntity chest, ServerPlayer player, InteractionHand hand, Vec3 aimedAt) {
        ServerLevel level = player.serverLevel();
        ItemStack stack = player.getItemInHand(hand);
        AABB box = chest.getBoundingBox();
        double half = GraveEntity.WIDTH / 2.0;
        int side = ChestFaces.side(aimedAt.x, aimedAt.y, aimedAt.z, half, GraveEntity.HEIGHT);
        Direction face = Direction.from3DDataValue(side);
        double x = Mth.clamp(chest.getX() + aimedAt.x, box.minX, box.maxX);
        double y = Mth.clamp(box.minY + aimedAt.y, box.minY, box.maxY);
        double z = Mth.clamp(chest.getZ() + aimedAt.z, box.minZ, box.maxZ);
        if (!chest.isPickable() || player.isSpectator() || !wantsToBuild(player, hand)) return false;
        Vec3 eye = player.getEyePosition();
        Vec3 clicked = new Vec3(x, y, z);
        double reach = player.entityInteractionRange() + 1.0; // same small motion allowance as a vanilla interaction
        if (eye.distanceToSqr(clicked) > reach * reach
                || level.clip(new ClipContext(eye, clicked, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) {
            return false;
        }
        // Above and below, the block also has to clear the middle of the hover: the chest's resting
        // place is kept free, so a block that reached into it would be refused.
        AABB resting = chest.restingBox();
        boolean atHome = box.minY < resting.maxY + 0.5 && box.maxY > resting.minY - 0.5 && box.minX < resting.maxX && box.maxX > resting.minX && box.minZ < resting.maxZ && box.maxZ > resting.minZ;
        double bottom = atHome ? Math.min(box.minY, resting.minY) : box.minY;
        double top = atHome ? Math.max(box.maxY, resting.maxY) : box.maxY;
        BlockPos target = switch (side) {
            case ChestFaces.DOWN -> new BlockPos(ChestFaces.cellAt(x), ChestFaces.cellBefore(bottom), ChestFaces.cellAt(z));
            case ChestFaces.UP -> new BlockPos(ChestFaces.cellAt(x), ChestFaces.cellBeyond(top), ChestFaces.cellAt(z));
            case ChestFaces.NORTH -> new BlockPos(ChestFaces.cellAt(x), ChestFaces.cellAt(y), ChestFaces.cellBefore(box.minZ));
            case ChestFaces.SOUTH -> new BlockPos(ChestFaces.cellAt(x), ChestFaces.cellAt(y), ChestFaces.cellBeyond(box.maxZ));
            case ChestFaces.WEST -> new BlockPos(ChestFaces.cellBefore(box.minX), ChestFaces.cellAt(y), ChestFaces.cellAt(z));
            default -> new BlockPos(ChestFaces.cellBeyond(box.maxX), ChestFaces.cellAt(y), ChestFaces.cellAt(z));
        };

        if (target.getY() < level.getMinBuildHeight() || target.getY() >= level.getMaxBuildHeight()
                || !level.getWorldBorder().isWithinBounds(target)
                || !player.canInteractWithBlock(target, 1.0)
                || !level.mayInteract(player, target)
                || !player.mayUseItemAt(target, face, stack)
                || !level.getBlockState(target).canBeReplaced()) {
            return false;
        }

        // The spot where a click on a real block would have landed: on the edge of the new block
        // that faces the chest. Slabs, logs and the like read it to decide how to sit.
        Vec3 spot = new Vec3(
                Mth.clamp(x, target.getX(), target.getX() + 1.0),
                Mth.clamp(y, target.getY(), target.getY() + 1.0),
                Mth.clamp(z, target.getZ(), target.getZ() + 1.0));
        UseOnContext context = new UseOnContext(player, hand, new BlockHitResult(spot, face, target, false));
        int count = stack.getCount();
        boolean placed = stack.useOn(context).consumesAction();
        if (player.hasInfiniteMaterials()) {
            stack.setCount(count);
        }
        if (placed) {
            // Everyone else heard the block being placed; the one who placed it is told separately.
            BlockState state = level.getBlockState(target);
            SoundType sound = state.getSoundType(level, target, player);
            player.playNotifySound(sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
        }
        return placed;
    }

    /**
     * A block may not be put where a chest rests: it has to be able to come home. Anywhere around
     * that spot is fine, and the chest's hover gives way to what is built there.
     */
    @SubscribeEvent
    public static void onBlockPlaced(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockPos pos = event.getPos();
        VoxelShape shape = event.getPlacedBlock().getCollisionShape(level, pos);
        if (shape.isEmpty()) {
            return;
        }
        AABB block = shape.bounds().move(pos);
        for (GraveEntity chest : level.getEntitiesOfClass(GraveEntity.class, block.inflate(HOME_REACH))) {
            if (chest.restingBox().intersects(block)) {
                event.setCanceled(true);
                return;
            }
        }
    }
}
