package dev.grafingl.voidgrave.gametest;

import dev.grafingl.voidgrave.ModContent;
import dev.grafingl.voidgrave.VoidGrave;
import dev.grafingl.voidgrave.building.BuildOnChestPayload;
import dev.grafingl.voidgrave.death.PendingGraves;
import dev.grafingl.voidgrave.grave.BalloonPart;
import dev.grafingl.voidgrave.grave.GraveEntity;
import dev.grafingl.voidgrave.grave.TetherPhysics;
import dev.grafingl.voidgrave.journal.ChestStatus;
import dev.grafingl.voidgrave.journal.DeathLog;
import dev.grafingl.voidgrave.journal.DeathLogData;
import dev.grafingl.voidgrave.journal.DeathRecord;
import dev.grafingl.voidgrave.menu.GraveMenu;
import dev.grafingl.voidgrave.placement.GravePlacement;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(VoidGrave.MOD_ID)
@PrefixGameTestTemplate(false)
public class RepairGameTests {
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void blockedDeathSurvivesSaveUntilSafeAndKeepsOriginalJournalEntry(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer owner = h.makeMockServerPlayerInLevel();
        Vec3 death = h.absoluteVec(new Vec3(.5, 65, .5));
        GraveGameTests.keepTicking(level, death);
        BlockPos first = BlockPos.containing(GravePlacement.column(level, death));
        List<BlockPos> blocks = new ArrayList<>();
        for (int i = 0; i <= 25; i++) {
            BlockPos pos = first.above(i);
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            blocks.add(pos);
        }
        try {
            owner.moveTo(death.x, death.y, death.z);
            owner.getInventory().setItem(4, new ItemStack(Items.DIAMOND, 7));
            owner.hurt(owner.damageSources().fellOutOfWorld(), Float.MAX_VALUE);
            h.assertTrue(GraveGameTests.gravesOf(h, owner).isEmpty(), "solid column must never receive a chest");
            DeathLogData log = DeathLogData.of(level.getServer());
            DeathRecord original = log.latestOf(owner.getUUID());
            h.assertTrue(original != null && original.status() == ChestStatus.PENDING, "items must be marked saved and waiting");
            CompoundTag saved = PendingGraves.of(level).save(new CompoundTag(), level.registryAccess());
            DeathLog.recordDeath(owner, owner.damageSources().generic());
            blocks.forEach(p -> level.removeBlock(p, false));
            h.succeedWhen(() -> {
                PendingGraves.load(saved, level.registryAccess()).retry(level);
                GraveEntity grave = GraveGameTests.onlyGraveOf(h, owner);
                h.assertTrue(grave.contents().getItem(4).is(Items.DIAMOND) && grave.contents().getItem(4).getCount() == 7, "slot and count lost in pending save");
                h.assertTrue(original.chest() != null && original.chest().id().equals(grave.getUUID()) && original.status() == ChestStatus.WAITING, "original death not linked");
                h.assertTrue(log.latestOf(owner.getUUID()).chest() == null, "retry attached to a later death");
                PendingGraves.of(level).retry(level);
                h.assertTrue(GraveGameTests.gravesOf(h, owner).size() == 1, "stale queue duplicated a chest");
                grave.discard();
                PendingGraves.load(saved, level.registryAccess()).retry(level);
                h.assertTrue(GraveGameTests.gravesOf(h, owner).isEmpty(), "terminal journal record resurrected the stale pending copy");
            });
        } finally {
            blocks.forEach(p -> level.removeBlock(p, false));
        }
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void spawnClearanceIncludesBalloonAtColumnEdge(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos cell = h.absolutePos(new BlockPos(0, 55, 0));
        Vec3 centre = new Vec3(cell.getX()+.575, cell.getY(), cell.getZ()+.5);
        BlockPos obstacle = cell.east().above(2);
        level.setBlockAndUpdate(obstacle, Blocks.STONE.defaultBlockState());
        try {
            h.assertTrue(!level.noCollision(GraveEntity.boundsAt(centre)), "the wider balloon clips the neighbouring cell");
            h.assertTrue(centre.x + GraveEntity.WIDTH/2 < obstacle.getX(), "the chest itself would fit");
        } finally { level.removeBlock(obstacle, false); }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void lowCeilingNeverRelocatesTheChestOntoItsSurface(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Vec3 death = h.absoluteVec(new Vec3(.5, 65, .5));
        Vec3 first = GravePlacement.column(level, death);
        BlockPos shelf = BlockPos.containing(first).above(2);
        level.setBlockAndUpdate(shelf, Blocks.STONE.defaultBlockState());
        try {
            Vec3 spot = GravePlacement.lowestPlace(level, death).orElseThrow();
            h.assertTrue(GraveEntity.boundsAt(spot).maxY <= shelf.getY(), "chest skipped through a shelf to its surface");
        } finally { level.removeBlock(shelf, false); }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 250)
    public static void riseWaitsBelowNewObstacleAndContinuesWhenCleared(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = h.makeMockServerPlayerInLevel();
        Vec3 home = h.absoluteVec(new Vec3(.5, 78, .5));
        GraveGameTests.keepTicking(level, home);
        GraveEntity chest = BuildingGameTests.hang(level, player, home);
        player.moveTo(home.x+2, home.y, home.z);
        BlockPos wall = BlockPos.containing(home).below(8);
        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());

        h.runAfterDelay(115, () -> {
            h.assertTrue(chest.getBoundingBox().maxY <= wall.getY() + 1e-5, "chest crossed a newly built wall");
            h.assertTrue(chest.balloonPart().getBoundingBox().maxY <= wall.getY() + 1e-5, "balloon crossed a newly built wall");
            level.removeBlock(wall, false);
        });
        h.runAfterDelay(130, () -> {
            h.assertTrue(Math.abs(chest.currentLift()) <= .51, "rise did not resume after clearing the path");
            chest.discard();
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void menuAndDelayedTopClickTrackMovingChest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = h.makeMockServerPlayerInLevel();
        Vec3 home = h.absoluteVec(new Vec3(.5, 120, .5));
        GraveGameTests.keepTicking(level, home);
        GraveEntity chest = new GraveEntity(ModContent.GRAVE.get(), level);
        chest.setPos(home);
        chest.setUp(player, home.subtract(0,100,0), 0, 80);
        chest.contents().setOriginal(0, new ItemStack(Items.DIAMOND));
        level.addFreshEntity(chest);
        player.moveTo(home.x+2, home.y, home.z); // proximity starts the normal rise
        player.setShiftKeyDown(true);
        player.getInventory().setItem(0, new ItemStack(Items.STONE, 2));
        player.getInventory().selected = 0;
        h.runAfterDelay(20, () -> {
            AABB seen = chest.getBoundingBox();
            Vec3 hit = new Vec3(0, seen.maxY - chest.getY(), 0);
            BuildOnChestPayload click = BuildOnChestPayload.fromClick(chest, InteractionHand.MAIN_HAND, hit);
            h.runAfterDelay(2, () -> {
                AABB now = chest.getBoundingBox();
                h.assertTrue(now.minY - seen.minY > GraveEntity.HEIGHT, "test needs at least one full chest of latency");
                player.moveTo(chest.getX()+1.5, now.maxY+.5, chest.getZ());
                GraveMenu menu = new GraveMenu(9, player.getInventory(), chest);
                h.assertTrue(player.distanceToSqr(chest) > 64 && menu.stillValid(player), "menu checked the distant home instead of the visible chest");
                h.assertTrue(!click.place(player), "standalone payload must not bypass the ordinary interaction hook");
                chest.interactAt(player, hit, InteractionHand.MAIN_HAND);
                h.assertTrue(click.place(player), "delayed reachable top click refused");
                h.assertTrue(!click.place(player), "a single vanilla use can only place once");
                BlockPos placed = BlockPos.containing(chest.getX(), Math.ceil(now.maxY-1e-6), chest.getZ());
                h.assertTrue(level.getBlockState(placed).is(Blocks.STONE), "delayed click flipped to the bottom or placed near home");
                player.moveTo(home.x+20, home.y, home.z);
                h.assertTrue(!menu.stillValid(player), "range check must still reject distant players");
                menu.removed(player);
                level.removeBlock(placed, false);
                chest.discard();
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void balloonDebugHitboxUsesPreviousAndCurrentPositions(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer owner = h.makeMockServerPlayerInLevel();
        Vec3 home = h.absoluteVec(new Vec3(.5, 65, .5));
        owner.moveTo(home.x + 100, home.y, home.z);
        GraveEntity chest = new GraveEntity(ModContent.GRAVE.get(), level);
        chest.setPos(home);
        chest.setUp(owner, home.subtract(0, 30, 0), 0, 20);
        chest.contents().setOriginal(0, new ItemStack(Items.DIAMOND));
        // Never start the rise while manually ticking this unspawned test entity.
        chest.tickCount = 1;

        BalloonPart balloon = chest.balloonPart();
        Vec3 previous = balloon.position();
        h.assertTrue(previous.lengthSqr() > 1, "test must initialize the part away from the origin");
        h.assertTrue(previous.equals(new Vec3(balloon.xOld, balloon.yOld, balloon.zOld)),
                "first frame must start at the actual balloon, not at the world origin");

        for (int step = 0; step < 2; step++) {
            chest.setPos(chest.getX() + 1.25, chest.getY() + 0.5, chest.getZ() - 0.75);
            chest.tick(); // the parent, not the multipart balloon, is actually ticked
            Vec3 current = balloon.position();
            Vec3 old = new Vec3(balloon.xOld, balloon.yOld, balloon.zOld);
            h.assertTrue(current.distanceToSqr(previous) > 1 && old.equals(previous), "must retain precisely one previous tick");
            Vec3 expectedPosition = chest.position().add(0, chest.currentLift() + TetherPhysics.REST_HEIGHT - .75, 0);
            h.assertTrue(current.distanceToSqr(expectedPosition) < 1e-12,
                    "part position changed: expected " + expectedPosition + ", got " + current);

            // Same contract as EntityRenderDispatcher: interpolate the part origin, then offset its current AABB.
            double frame = .25;
            Vec3 rendered = new Vec3(Mth.lerp(frame, old.x, current.x),
                    Mth.lerp(frame, old.y, current.y), Mth.lerp(frame, old.z, current.z));
            AABB drawn = balloon.getBoundingBox().move(rendered.subtract(current));
            h.assertTrue(drawn.getCenter().distanceToSqr(balloon.getBoundingBox().getCenter().add(previous.subtract(current).scale(1 - frame))) < 1e-12,
                    "the debug outline must lie between consecutive current hitboxes");
            previous = current;
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void emptyChestKeepsOriginalDissolveClock(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = h.makeMockServerPlayerInLevel();
        Vec3 home = h.absoluteVec(new Vec3(.5,65,.5));
        GraveGameTests.keepTicking(level, home);
        GraveEntity chest = BuildingGameTests.hang(level, player, home);
        chest.contents().clearContent();
        h.runAfterDelay(10, () -> {
            h.assertTrue(chest.isDissolving(), "chest should already be fading");
            CompoundTag saved = new CompoundTag();
            chest.save(saved);
            GraveEntity reloaded = (GraveEntity)EntityType.create(saved, level).orElseThrow();
            h.assertTrue(reloaded.isDissolving() && reloaded.ticksSinceDissolve(0) == chest.ticksSinceDissolve(0), "reloading restarted the fade");
            h.assertTrue(reloaded.contents().isEmpty(), "fade reload returned items");
            chest.discard();
            h.succeed();
        });
    }
}
