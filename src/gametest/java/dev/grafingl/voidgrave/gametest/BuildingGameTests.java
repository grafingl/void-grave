package dev.grafingl.voidgrave.gametest;

import dev.grafingl.voidgrave.ModContent;
import dev.grafingl.voidgrave.building.BuildOnChestPayload;
import dev.grafingl.voidgrave.VoidGrave;
import dev.grafingl.voidgrave.grave.GraveAnimation;
import dev.grafingl.voidgrave.grave.GraveEntity;
import dev.grafingl.voidgrave.journal.DeathLogData;
import dev.grafingl.voidgrave.journal.DeathRecord;
import dev.grafingl.voidgrave.placement.GravePlacement;
import dev.grafingl.voidgrave.restore.GraveRestorer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** In-game checks of building off the floating chest and of where chests appear. Not part of the released mod. */
@GameTestHolder(VoidGrave.MOD_ID)
@PrefixGameTestTemplate(false)
public class BuildingGameTests {
    private static final int RISEN = 110;
    private static final int WATCH_UNTIL = 300;

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void blocksCanBeBuiltOffEverySideOfAChestHangingOverNothing(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer builder = helper.makeMockServerPlayerInLevel();
        // High above everything and off the block grid on purpose.
        Vec3 spot = helper.absoluteVec(new Vec3(0.37, 30.3, 0.61));
        GraveGameTests.keepTicking(level, spot);
        GraveEntity chest = hang(level, builder, spot);
        builder.moveTo(spot.x + 3.0, spot.y, spot.z + 3.0);
        builder.getInventory().setItem(0, new ItemStack(Items.STONE, 16));
        builder.getInventory().selected = 0;
        helper.assertTrue(level.noCollision(chest.restingBox().inflate(4.0)), "the test needs a chest with nothing at all around it");
        List<BlockPos> built = new ArrayList<>();

        helper.runAfterDelay(RISEN, () -> {
            helper.assertTrue(chest.isPickable(), "the chest should have risen by now");
            ItemStack stone = builder.getMainHandItem();

            helper.assertTrue(chest.interactAt(builder, aimAt(chest, Direction.EAST), InteractionHand.MAIN_HAND) == InteractionResult.PASS,
                    "without sneaking the chest is opened, not built on");
            helper.assertTrue(level.getBlockState(cellNextTo(chest, Direction.EAST)).isAir(), "nothing may be placed without sneaking");

            builder.setShiftKeyDown(true);
            builder.getAbilities().instabuild = true;
            build(helper, chest, builder, Direction.EAST, built);
            helper.assertTrue(stone.getCount() == 16, "building in creative mode must not use up blocks");
            builder.getAbilities().instabuild = false;
            for (Direction side : new Direction[] {Direction.WEST, Direction.NORTH, Direction.SOUTH, Direction.UP, Direction.DOWN}) {
                build(helper, chest, builder, side, built);
            }
            helper.assertTrue(stone.getCount() == 11, "each block built in survival uses up one item, left: " + stone.getCount());

            // The side is taken now; a second try there changes nothing.
            chest.interactAt(builder, aimAt(chest, Direction.WEST), InteractionHand.MAIN_HAND);
            BuildOnChestPayload.fromClick(chest, InteractionHand.MAIN_HAND, aimAt(chest, Direction.WEST)).place(builder);
            helper.assertTrue(stone.getCount() == 11, "nothing can be built where a block already is");
        });

        // Hemmed in on every side, the hovering chest must never end up inside a block.
        for (int tick = RISEN + 1; tick < WATCH_UNTIL; tick += 3) {
            boolean knock = tick == RISEN + 61;
            helper.runAfterDelay(tick, () -> {
                helper.assertTrue(level.noCollision(chest, chest.getBoundingBox().deflate(1.0E-4)), "the chest is inside a block at " + chest.getBoundingBox());
                if (knock) {
                    chest.hurt(builder.damageSources().playerAttack(builder), 8.0F);
                }
            });
        }
        helper.runAfterDelay(WATCH_UNTIL, () -> {
            for (BlockPos pos : built) {
                helper.assertTrue(level.getBlockState(pos).is(Blocks.STONE), "a built block moved or vanished at " + pos);
            }
            helper.assertTrue(chest.home().equals(spot), "building must not change where the chest's home is");
            builder.moveTo(chest.getX() + 1.0, chest.getY(), chest.getZ());
            helper.assertTrue(GraveRestorer.takeAll(chest, builder) == GraveRestorer.Outcome.ALL_RESTORED, "the items should still be there to take");
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(chest.isRemoved(), "the emptied chest should fade away (fading: " + chest.isDissolving() + ", empty: " + chest.contents().isEmpty()
                    + ", ticks lived: " + chest.tickCount + ", at " + chest.position() + ", ticking there: " + level.isPositionEntityTicking(chest.blockPosition()) + ")");
            for (BlockPos pos : built) {
                helper.assertTrue(level.getBlockState(pos).is(Blocks.STONE), "blocks must stay when the chest is gone, missing at " + pos);
            }
            built.forEach(pos -> level.removeBlock(pos, false));
        });
    }

    @GameTest(template = "empty", timeoutTicks = 900)
    public static void nothingCanBeBuiltWhereAChestRestsAndItComesHome(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer builder = helper.makeMockServerPlayerInLevel();
        Vec3 spot = helper.absoluteVec(new Vec3(0.5, 40.0, 0.5));
        GraveGameTests.keepTicking(level, spot);
        GraveEntity chest = hang(level, builder, spot);
        builder.moveTo(spot.x + 3.0, spot.y, spot.z + 3.0);
        builder.getInventory().setItem(0, new ItemStack(Items.STONE, 8));
        builder.getInventory().selected = 0;
        BlockPos homeCell = BlockPos.containing(spot.x, spot.y + 0.4, spot.z);
        BlockPos elsewhere = homeCell.above(4);

        helper.runAfterDelay(RISEN, () -> {
            // Something shoves the chest aside; its resting place is free for a moment.
            chest.setPos(spot.x + 3.0, spot.y, spot.z - 1.0);
            ItemStack stone = builder.getMainHandItem();
            stone.useOn(new UseOnContext(builder, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(homeCell), Direction.UP, homeCell, false)));
            helper.assertTrue(level.getBlockState(homeCell).isAir(), "a block was put where the chest rests");
            helper.assertTrue(stone.getCount() == 8, "the refused block must not be used up");
            stone.useOn(new UseOnContext(builder, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(elsewhere), Direction.UP, elsewhere, false)));
            helper.assertTrue(level.getBlockState(elsewhere).is(Blocks.STONE), "building away from the resting place must work as usual");
            level.removeBlock(elsewhere, false);
        });
        helper.runAfterDelay(RISEN + 2, () -> helper.succeedWhen(() -> {
            helper.assertTrue(chest.position().distanceTo(spot) < 0.01, "the chest should come back home, it is at " + chest.position());
            chest.discard();
        }));
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void chestsAppearAtRandomHeightsBelowTheLandAbove(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 column = helper.absoluteVec(new Vec3(0.5, 60.0, 0.5));
        Vec3 lowest = new Vec3(column.x, column.y, column.z);
        BlockPos land = BlockPos.containing(column.x, column.y + 40.0, column.z);
        level.setBlockAndUpdate(land, Blocks.STONE.defaultBlockState());
        try {
            RandomSource random = RandomSource.create(1122L);
            double highestAllowed = land.getY() - GraveEntity.CLEARANCE - 1.0;
            double lowestSeen = Double.MAX_VALUE;
            double highestSeen = -Double.MAX_VALUE;
            for (int i = 0; i < 200; i++) {
                Vec3 place = GravePlacement.randomAbove(level, lowest, 48, random);
                helper.assertTrue(place.x == lowest.x && place.z == lowest.z, "a random spot must stay in the column of the death");
                helper.assertTrue(place.y >= lowest.y && place.y <= highestAllowed + 1.0E-9, "a chest at " + place.y + " is outside " + lowest.y + ".." + highestAllowed);
                helper.assertTrue(level.noCollision(GraveEntity.boundsAt(place)), "a random spot must be free");
                lowestSeen = Math.min(lowestSeen, place.y);
                highestSeen = Math.max(highestSeen, place.y);
            }
            helper.assertTrue(highestSeen - lowestSeen > 25.0, "200 chests should spread over most of the 35 blocks, they spread over " + (highestSeen - lowestSeen));

            // With no land above or anywhere near, the setting for an open sky decides.
            level.removeBlock(land, false);
            for (int i = 0; i < 100; i++) {
                double y = GravePlacement.randomAbove(level, lowest, 12, random).y;
                helper.assertTrue(y >= lowest.y && y <= lowest.y + 12.0 + 1.0E-9, "under an open sky the chest must stay within the set range, got " + (y - lowest.y));
            }
            helper.assertTrue(GravePlacement.randomAbove(level, lowest, 0, random).equals(lowest), "a range of zero leaves the chest at the lowest spot");
        } finally {
            level.removeBlock(land, false);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void deathsInOneSpotLeaveChestsAtDifferentHeights(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 ground = helper.absoluteVec(new Vec3(0.5, 1.0, 0.5));
        // Land well above the place of the falls, like the underside of an island.
        BlockPos land = BlockPos.containing(ground.x, ground.y + 60.0, ground.z);
        level.setBlockAndUpdate(land, Blocks.STONE.defaultBlockState());
        List<GraveEntity> chests = new ArrayList<>();
        try {
            double lowest = Double.NaN;
            double lowestSeen = Double.MAX_VALUE;
            double highestSeen = -Double.MAX_VALUE;
            for (int i = 0; i < 10; i++) {
                ServerPlayer player = helper.makeMockServerPlayerInLevel();
                GraveGameTests.standOn(player, ground);
                player.getInventory().setItem(0, new ItemStack(Items.DIAMOND, i + 1));
                Vec3 death = GraveGameTests.fallIntoVoid(player, ground);
                GraveEntity chest = GraveGameTests.onlyGraveOf(helper, player);
                chests.add(chest);
                if (Double.isNaN(lowest)) {
                    lowest = GravePlacement.lowestPlace(level, death).orElseThrow().y;
                }
                Vec3 home = chest.home();
                helper.assertTrue(home.x == death.x && home.z == death.z, "every chest stays in the column of the death");
                helper.assertTrue(home.y >= lowest && home.y <= land.getY() - GraveEntity.CLEARANCE - 1.0 + 1.0E-9,
                        "chest " + i + " hangs at " + home.y + ", outside " + lowest + ".." + (land.getY() - GraveEntity.CLEARANCE - 1.0));
                helper.assertTrue(level.noCollision(GraveEntity.boundsAt(home)), "chest " + i + " hangs inside blocks");
                helper.assertTrue(chest.riseDistance() >= 0.0 && chest.riseDistance() <= home.y - lowest + 20.0 + 1.0E-3, "the balloon should bring chest " + i + " up from the void to its own height, rise is " + chest.riseDistance());
                helper.assertTrue(chest.riseTicks() >= 90 && chest.riseTicks() <= 240, "the rise of chest " + i + " takes " + chest.riseTicks() + " ticks");
                DeathRecord death2 = DeathLogData.of(level.getServer()).latestOf(player.getUUID());
                helper.assertTrue(death2 != null && death2.chest() != null && death2.chest().restingPlace().equals(BlockPos.containing(home)), "the death log should name the height that was chosen for chest " + i);

                CompoundTag saved = new CompoundTag();
                chest.save(saved);
                GraveEntity loaded = (GraveEntity) EntityType.create(saved, level).orElseThrow();
                helper.assertTrue(loaded.home().equals(home) && loaded.riseDistance() == chest.riseDistance(), "the chosen height must survive saving, chest " + i);
                lowestSeen = Math.min(lowestSeen, home.y);
                highestSeen = Math.max(highestSeen, home.y);
            }
            helper.assertTrue(highestSeen - lowestSeen > 8.0, "ten deaths in one spot should leave chests at clearly different heights, they span " + (highestSeen - lowestSeen));
            helper.assertTrue(GraveAnimation.riseTicks(20.0F) == 90 && GraveAnimation.riseTicks(5.0F) == 90, "the shortest rise takes 90 ticks");
            helper.assertTrue(GraveAnimation.riseTicks(80.0F) == 180, "a rise four times as long takes twice the time");
            helper.assertTrue(GraveAnimation.riseTicks(400.0F) == 240, "no rise takes longer than 240 ticks");
        } finally {
            level.removeBlock(land, false);
            chests.forEach(GraveEntity::discard);
        }
        helper.succeed();
    }

    /** Puts a chest with a few items at a place, as if its owner had died below it. */
    static GraveEntity hang(ServerLevel level, ServerPlayer owner, Vec3 where) {
        GraveEntity chest = new GraveEntity(ModContent.GRAVE.get(), level);
        chest.setPos(where);
        chest.setUp(owner, where.subtract(0.0, 30.0, 0.0), 0, 20.0F);
        chest.contents().setOriginal(0, new ItemStack(Items.DIAMOND, 5));
        level.addFreshEntity(chest);
        return chest;
    }

    /** A spot in the middle of one side of the chest, relative to the chest's position, as a click would report it. */
    private static Vec3 aimAt(GraveEntity chest, Direction side) {
        double half = GraveEntity.WIDTH / 2.0;
        double lift = chest.currentLift();
        return switch (side) {
            case DOWN -> new Vec3(0.0, lift, 0.0);
            case UP -> new Vec3(0.0, lift + GraveEntity.HEIGHT, 0.0);
            default -> new Vec3(side.getStepX() * half, lift + 0.4, side.getStepZ() * half);
        };
    }

    /** The block the test expects next to a side, worked out here without the mod's own sums. */
    private static BlockPos cellNextTo(GraveEntity chest, Direction side) {
        AABB box = chest.getBoundingBox();
        int x = Mth.floor(chest.getX());
        int y = Mth.floor(box.minY + 0.4);
        int z = Mth.floor(chest.getZ());
        return switch (side) {
            // Above and below, the block also stays clear of the place where the chest rests.
            case DOWN -> new BlockPos(x, firstWholeBlockBelow(Math.min(box.minY, chest.restingBox().minY)), z);
            case UP -> new BlockPos(x, firstWholeBlockAbove(Math.max(box.maxY, chest.restingBox().maxY)), z);
            case NORTH -> new BlockPos(x, y, firstWholeBlockBelow(box.minZ));
            case SOUTH -> new BlockPos(x, y, firstWholeBlockAbove(box.maxZ));
            case WEST -> new BlockPos(firstWholeBlockBelow(box.minX), y, z);
            case EAST -> new BlockPos(firstWholeBlockAbove(box.maxX), y, z);
        };
    }

    private static int firstWholeBlockAbove(double edge) {
        int cell = Mth.floor(edge);
        while (cell < edge - 1.0E-6) {
            cell++;
        }
        return cell;
    }

    private static int firstWholeBlockBelow(double edge) {
        int cell = Mth.floor(edge);
        while (cell + 1 > edge + 1.0E-6) {
            cell--;
        }
        return cell;
    }

    private static void build(GameTestHelper helper, GraveEntity chest, ServerPlayer builder, Direction side, List<BlockPos> built) {
        ServerLevel level = helper.getLevel();
        BlockPos expected = cellNextTo(chest, side);
        helper.assertTrue(level.getBlockState(expected).isAir(), "the place next to the " + side + " side should be empty before building");
        // Observe the chosen face from outside, with an unobstructed ray and within reach.
        Vec3 centre = chest.getBoundingBox().getCenter();
        builder.moveTo(centre.x + side.getStepX() * 3.5 + Math.abs(side.getStepY()) * 1.4, centre.y + side.getStepY() * 3.5 - builder.getEyeHeight(),
                centre.z + side.getStepZ() * 3.5);
        chest.interactAt(builder, aimAt(chest, side), InteractionHand.MAIN_HAND);
        BuildOnChestPayload.fromClick(chest, InteractionHand.MAIN_HAND, aimAt(chest, side)).place(builder);
        helper.assertTrue(level.getBlockState(expected).is(Blocks.STONE), "no block appeared next to the " + side + " side, at " + expected);
        helper.assertTrue(!chest.getBoundingBox().intersects(new AABB(expected)), "the block next to the " + side + " side reaches into the chest");
        built.add(expected);
    }
}
