package dev.grafingl.voidgrave.gametest;

import com.mojang.authlib.GameProfile;
import dev.grafingl.voidgrave.ModContent;
import dev.grafingl.voidgrave.VoidGrave;
import dev.grafingl.voidgrave.grave.GraveEntity;
import dev.grafingl.voidgrave.grave.GraveSlots;
import dev.grafingl.voidgrave.journal.ChestStatus;
import dev.grafingl.voidgrave.journal.DeathCauses;
import dev.grafingl.voidgrave.journal.DeathLog;
import dev.grafingl.voidgrave.journal.DeathLogData;
import dev.grafingl.voidgrave.journal.DeathRecord;
import dev.grafingl.voidgrave.journal.JournalEntry;
import dev.grafingl.voidgrave.journal.TeleportCommand;
import dev.grafingl.voidgrave.restore.GraveRestorer;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** In-game checks of the death log on a real server. Not part of the released mod. */
@GameTestHolder(VoidGrave.MOD_ID)
@PrefixGameTestTemplate(false)
public class JournalGameTests {
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void everyDeathIsWrittenDownWithItsOwnPlaces(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 ground = helper.absoluteVec(new Vec3(0.5, 1.0, 0.5));
        GraveGameTests.keepTicking(helper.getLevel(), ground);
        GraveGameTests.standOn(player, ground);
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 3));
        Vec3 death = GraveGameTests.fallIntoVoid(player, ground);
        GraveEntity chest = GraveGameTests.onlyGraveOf(helper, player);

        DeathLogData log = DeathLogData.of(server);
        List<DeathRecord> deaths = log.deathsOf(player.getUUID());
        helper.assertTrue(deaths.size() == 1, "one death should be written down, found " + deaths.size());
        DeathRecord first = deaths.get(0);
        helper.assertTrue(first.number() == 1, "the first death is number 1");
        helper.assertTrue(isCause(first.cause(), "voidgrave.cause.outOfWorld"), "the cause should be the fall into the void, got " + first.cause());
        helper.assertTrue(first.dimension().equals(Level.OVERWORLD.location()), "the dimension is kept by its identifier");
        helper.assertTrue(first.place().equals(BlockPos.containing(death)), "the place of death should be " + BlockPos.containing(death) + ", got " + first.place());
        helper.assertTrue(first.chest() != null && first.status() == ChestStatus.WAITING, "the death left a chest that waits");
        helper.assertTrue(first.chest().id().equals(chest.getUUID()), "the record should name its chest");
        helper.assertTrue(first.chest().restingPlace().equals(BlockPos.containing(chest.home())), "the chest's resting place should be written down");
        helper.assertTrue(!first.chest().restingPlace().equals(first.place()), "the place of death and the chest's place are two different places");
        helper.assertTrue(first.chest().createdGameTime() == chest.createdGameTime() && first.chest().ageingTicks() == chest.ageingTicks(),
                "the chest's age must be counted from the chest's own start");

        // A chest that swings about must not move in the log.
        chest.setPos(chest.getX() + 2.0, chest.getY() + 1.0, chest.getZ());
        helper.assertTrue(DeathLog.view(server, first).chest().orElseThrow().restingPlace().equals(BlockPos.containing(chest.home())), "the log shows where the chest rests, not where it swings");

        ServerPlayer again = respawn(helper, player);
        again.hurt(again.damageSources().genericKill(), Float.MAX_VALUE);
        deaths = log.deathsOf(again.getUUID());
        helper.assertTrue(deaths.size() == 2 && deaths.get(1).number() == 2, "the second death is added after the first");
        helper.assertTrue(deaths.get(1).chest() == null && deaths.get(1).status() == ChestStatus.NONE, "an ordinary death leaves no chest");
        helper.assertTrue(deaths.get(0) == first && first.status() == ChestStatus.WAITING, "the earlier death stays as it was");

        ServerPlayer stranger = helper.makeMockServerPlayerInLevel();
        helper.assertTrue(log.deathsOf(stranger.getUUID()).isEmpty(), "another player's log holds none of this");

        Creeper creeper = EntityType.CREEPER.create(helper.getLevel());
        Component blast = DeathCauses.describe(stranger, stranger.damageSources().explosion(creeper, creeper));
        helper.assertTrue(isCause(blast, "voidgrave.cause.with_killer"), "a death by a creeper should name the creeper, got " + blast);
        chest.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void theSheetIsHandedOutOnceAndTheLogOutlivesIt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 ground = helper.absoluteVec(new Vec3(0.5, 1.0, 0.5));
        GraveGameTests.keepTicking(helper.getLevel(), ground);
        GraveGameTests.standOn(player, ground);
        // Come back to life right here, where the test can see what lies on the ground.
        player.setRespawnPosition(Level.OVERWORLD, BlockPos.containing(ground), 0.0F, true, false);
        // The test world hands out creative mode, where an item that does not fit simply vanishes.
        player.setGameMode(GameType.SURVIVAL);
        helper.assertTrue(sheets(player) == 0, "nobody starts with a death log");

        player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE);
        ServerPlayer second = respawn(helper, player);
        helper.assertTrue(sheets(second) == 1, "the first death should hand out one death log, got " + sheets(second));

        // The sheet is carried into the next death. It must not drop, and exactly one comes back.
        second.getInventory().setItem(5, new ItemStack(Items.EMERALD, 4));
        GraveGameTests.standOn(second, ground);
        second.hurt(second.damageSources().genericKill(), Float.MAX_VALUE);
        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(ground, ground).inflate(6.0));
        helper.assertTrue(drops.stream().noneMatch(drop -> drop.getItem().is(ModContent.DEATH_LOG.get())), "the death log must not drop on death");
        helper.assertTrue(drops.stream().anyMatch(drop -> drop.getItem().is(Items.EMERALD)), "other items drop as usual");
        drops.forEach(Entity::discard);
        ServerPlayer third = respawn(helper, second);
        helper.assertTrue(sheets(third) == 1, "a second death must not add a second death log, got " + sheets(third));

        // Into the void with the sheet: it is not kept in the chest either.
        third.getInventory().setItem(2, new ItemStack(Items.GOLD_INGOT, 2));
        GraveGameTests.fallIntoVoid(third, ground);
        GraveEntity chest = GraveGameTests.onlyGraveOf(helper, third);
        for (int slot = 0; slot < chest.contents().getContainerSize(); slot++) {
            helper.assertTrue(!chest.contents().getItem(slot).is(ModContent.DEATH_LOG.get()), "the death log must not take up room in the chest");
        }
        helper.assertTrue(chest.contents().extras().stream().noneMatch(stack -> stack.is(ModContent.DEATH_LOG.get())), "the death log must not be among the chest's extra stacks");
        helper.assertTrue(chest.contents().getItem(2).is(Items.GOLD_INGOT), "the other items are kept by the chest");
        chest.discard();
        ServerPlayer fourth = respawn(helper, third);
        helper.assertTrue(sheets(fourth) == 1, "one death log after the void as well");

        // Thrown away: the log itself is on the server and the next death brings a new sheet.
        fourth.getInventory().clearContent();
        helper.assertTrue(DeathLogData.of(level.getServer()).deathsOf(fourth.getUUID()).size() == 3, "losing the sheet must not lose the log");
        fourth.hurt(fourth.damageSources().genericKill(), Float.MAX_VALUE);
        ServerPlayer fifth = respawn(helper, fourth);
        helper.assertTrue(sheets(fifth) == 1, "a lost death log is handed out again after the next death");
        helper.assertTrue(DeathLogData.of(level.getServer()).deathsOf(fifth.getUUID()).size() == 4, "all four deaths should be in the log");

        // keepInventory: the sheet stays with the player and is not doubled.
        ServerPlayer sixth;
        level.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(true, level.getServer());
        try {
            fifth.hurt(fifth.damageSources().genericKill(), Float.MAX_VALUE);
            sixth = respawn(helper, fifth);
            helper.assertTrue(sheets(sixth) == 1, "keepInventory must not double the death log, got " + sheets(sixth));

            // A full inventory without a sheet: nothing is overwritten, the sheet lies at the player's feet.
            for (int slot = 0; slot < GraveSlots.PLAYER_SLOTS; slot++) {
                sixth.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
            }
            sixth.hurt(sixth.damageSources().genericKill(), Float.MAX_VALUE);
            ServerPlayer seventh = respawn(helper, sixth);
            for (int slot = 0; slot < GraveSlots.PLAYER_SLOTS; slot++) {
                helper.assertTrue(seventh.getInventory().getItem(slot).is(Items.DIRT) && seventh.getInventory().getItem(slot).getCount() == 64, "slot " + slot + " of a full inventory was touched");
            }
            List<ItemEntity> atFeet = seventh.level().getEntitiesOfClass(ItemEntity.class, seventh.getBoundingBox().inflate(3.0), drop -> drop.getItem().is(ModContent.DEATH_LOG.get()));
            helper.assertTrue(atFeet.size() == 1, "with a full inventory the death log should lie at the player's feet, found " + atFeet.size());
            atFeet.forEach(Entity::discard);
            seventh.getInventory().clearContent();
        } finally {
            level.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(false, level.getServer());
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void theLogFollowsWhatHappensToTheChest(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Vec3 ground = helper.absoluteVec(new Vec3(0.5, 1.0, 0.5));
        GraveGameTests.keepTicking(helper.getLevel(), ground);
        GraveGameTests.standOn(owner, ground);
        owner.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 3));
        owner.getInventory().setItem(1, new ItemStack(Items.IRON_INGOT, 5));
        GraveGameTests.fallIntoVoid(owner, ground);
        GraveEntity chest = GraveGameTests.onlyGraveOf(helper, owner);
        DeathRecord death = DeathLogData.of(server).latestOf(owner.getUUID());
        helper.assertTrue(death != null && death.status() == ChestStatus.WAITING, "a fresh chest waits");

        // A second death whose chest is destroyed outright.
        ServerPlayer other = helper.makeMockServerPlayerInLevel();
        GraveGameTests.standOn(other, ground);
        other.getInventory().setItem(0, new ItemStack(Items.COAL, 1));
        GraveGameTests.fallIntoVoid(other, ground);
        GraveEntity doomed = GraveGameTests.onlyGraveOf(helper, other);
        DeathRecord lost = DeathLogData.of(server).latestOf(other.getUUID());

        helper.runAfterDelay(3, () -> {
            helper.assertTrue(death.status() == ChestStatus.WAITING, "nothing was taken yet");
            JournalEntry view = DeathLog.view(server, death);
            helper.assertTrue(view.chest().orElseThrow().ageTicks() >= 0L && view.chest().orElseThrow().darkness() == chest.ageing(),
                    "the log should show the chest's own age and darkening");
            chest.contents().removeItemNoUpdate(1);
            chest.contents().setChanged();
            doomed.discard();
        });
        helper.runAfterDelay(6, () -> {
            helper.assertTrue(death.status() == ChestStatus.PARTIAL, "after taking one stack the status should be partial, it is " + death.status());
            helper.assertTrue(lost != null && lost.status() == ChestStatus.MISSING, "a destroyed chest is reported missing, got " + (lost == null ? null : lost.status()));
            helper.assertTrue(DeathLog.view(server, lost).chest().orElseThrow().ageTicks() < 0L, "a chest that is gone has no age to show");
            ServerPlayer finder = helper.makeMockServerPlayerInLevel();
            finder.moveTo(chest.getX() + 1.0, chest.getY(), chest.getZ());
            helper.assertTrue(GraveRestorer.takeAll(chest, finder) == GraveRestorer.Outcome.ALL_RESTORED, "the rest should be handed over");
        });
        helper.runAfterDelay(8, () -> helper.succeedWhen(() -> {
            helper.assertTrue(chest.isRemoved(), "the emptied chest should fade away");
            helper.assertTrue(death.status() == ChestStatus.RETURNED, "an emptied chest is reported as returned, got " + death.status());
            helper.assertTrue(DeathLogData.of(server).deathsOf(owner.getUUID()).contains(death), "the death stays in the log after the chest is gone");
        }));
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void aLongLogSurvivesSavingAndStaysWithItsOwner(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        DeathLogData log = new DeathLogData();
        UUID one = UUID.randomUUID();
        UUID two = UUID.randomUUID();
        ResourceLocation pocket = ResourceLocation.fromNamespaceAndPath("somemod", "pocket/world_3");
        for (int i = 1; i <= 300; i++) {
            DeathRecord record = new DeathRecord(i, 1_700_000_000_000L + i * 1000L, Component.translatable("voidgrave.cause.fall"),
                    i % 3 == 0 ? pocket : Level.NETHER.location(), new BlockPos(i, -i, 2 * i));
            log.add(one, record);
            if (i % 2 == 0) {
                UUID chest = new UUID(7L, i);
                log.attachChest(one, new DeathRecord.Chest(chest, record.dimension(), new BlockPos(i, 5, 2 * i), 1000L + i, 72000));
                log.setChestStatus(one, chest, i % 4 == 0 ? ChestStatus.PARTIAL : ChestStatus.RETURNED);
            }
        }
        log.add(two, new DeathRecord(1, 5L, Component.literal("x"), Level.END.location(), BlockPos.ZERO));

        DeathLogData loaded = DeathLogData.load(log.save(new CompoundTag(), server.registryAccess()), server.registryAccess());
        List<DeathRecord> deaths = loaded.deathsOf(one);
        helper.assertTrue(deaths.size() == 300, "all 300 deaths should come back, got " + deaths.size());
        helper.assertTrue(loaded.deathsOf(two).size() == 1 && loaded.deathsOf(UUID.randomUUID()).isEmpty(), "every player has a log of their own");
        for (int i = 1; i <= 300; i++) {
            DeathRecord record = deaths.get(i - 1);
            helper.assertTrue(record.number() == i && record.time() == 1_700_000_000_000L + i * 1000L && record.place().equals(new BlockPos(i, -i, 2 * i)), "death " + i + " changed in saving");
            helper.assertTrue(record.dimension().equals(i % 3 == 0 ? pocket : Level.NETHER.location()), "death " + i + " lost its dimension");
            helper.assertTrue(isCause(record.cause(), "voidgrave.cause.fall"), "death " + i + " lost its cause");
            if (i % 2 == 0) {
                helper.assertTrue(record.chest() != null && record.chest().id().equals(new UUID(7L, i)) && record.chest().restingPlace().equals(new BlockPos(i, 5, 2 * i))
                        && record.chest().createdGameTime() == 1000L + i && record.chest().ageingTicks() == 72000, "death " + i + " lost its chest");
                helper.assertTrue(record.status() == (i % 4 == 0 ? ChestStatus.PARTIAL : ChestStatus.RETURNED), "death " + i + " lost its status");
            } else {
                helper.assertTrue(record.chest() == null && record.status() == ChestStatus.NONE, "death " + i + " gained a chest");
            }
        }
        // A chest waiting in a dimension this server does not have is out of reach, and asking about it loads nothing.
        JournalEntry outOfReach = DeathLog.view(server, deaths.get(11));
        helper.assertTrue(outOfReach.status() == ChestStatus.MISSING, "a chest in a missing dimension should be shown as out of reach, got " + outOfReach.status());
        helper.assertTrue(DeathLog.view(server, deaths.get(3)).status() == ChestStatus.PARTIAL, "a chest in a dimension that exists keeps its status");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void coordinatesOnlySuggestACommandAndTheGameDecidesWhoMayUseIt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 ground = helper.absoluteVec(new Vec3(0.5, 1.0, 0.5));
        GraveGameTests.keepTicking(helper.getLevel(), ground);
        GraveGameTests.standOn(player, ground);
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 1));
        GraveGameTests.fallIntoVoid(player, ground);
        GraveEntity chest = GraveGameTests.onlyGraveOf(helper, player);
        DeathRecord death = DeathLogData.of(server).latestOf(player.getUUID());
        BlockPos rest = death.chest().restingPlace();

        List<String> suggested = new ArrayList<>();
        for (Component line : DeathLog.afterDeathMessage(death)) {
            line.visit((style, text) -> {
                ClickEvent click = style.getClickEvent();
                if (click != null) {
                    helper.assertTrue(click.getAction() == ClickEvent.Action.SUGGEST_COMMAND, "a click may only suggest a command, never run one");
                    helper.assertTrue(style.getHoverEvent() != null, "clickable coordinates need a hint");
                    suggested.add(click.getValue());
                }
                return java.util.Optional.empty();
            }, Style.EMPTY);
        }
        String toChest = TeleportCommand.anywhere("minecraft:overworld", rest.getX(), rest.getY(), rest.getZ());
        helper.assertTrue(suggested.size() == 2, "the place of death and the chest should both be clickable, found " + suggested);
        helper.assertTrue(suggested.get(1).equals(toChest), "the chest's coordinates should suggest " + toChest + ", got " + suggested.get(1));

        ServerPlayer walker = helper.makeMockServerPlayerInLevel();
        Vec3 start = new Vec3(ground.x + 2.0, ground.y, ground.z);
        walker.moveTo(start.x, start.y, start.z);
        server.getCommands().performPrefixedCommand(walker.createCommandSourceStack().withSuppressedOutput(), toChest);
        helper.assertTrue(walker.position().equals(start), "a player without the right to teleport must stay where they are");
        server.getCommands().performPrefixedCommand(walker.createCommandSourceStack().withPermission(2).withSuppressedOutput(), toChest);
        helper.assertTrue(walker.blockPosition().equals(rest), "with the right to teleport the command leads to the chest, the player is at " + walker.blockPosition());

        // Deaths in other dimensions are written down under the dimension's identifier.
        for (ServerLevel other : new ServerLevel[] {server.getLevel(Level.NETHER), server.getLevel(Level.END)}) {
            helper.assertTrue(other != null, "the test server should have the Nether and the End");
            FakePlayer visitor = FakePlayerFactory.get(other, new GameProfile(UUID.randomUUID(), "visitor"));
            visitor.setPos(245.5, 67.0, -380.5);
            DeathLog.recordDeath(visitor, visitor.damageSources().lava());
            DeathRecord there = DeathLogData.of(server).latestOf(visitor.getUUID());
            String id = other.dimension().location().toString();
            helper.assertTrue(there != null && there.dimension().toString().equals(id), "a death in " + id + " should be written down there");
            helper.assertTrue(DeathLog.coordinates(there.dimension(), there.place()).getStyle().getClickEvent().getValue()
                    .equals("/execute in " + id + " run tp @s 245 67 -381"), "the command for " + id + " should name that dimension");
        }
        chest.discard();
        helper.succeed();
    }

    /** Brings a dead player back the way the game does, which is what hands out the death log. */
    private static ServerPlayer respawn(GameTestHelper helper, ServerPlayer dead) {
        return helper.getLevel().getServer().getPlayerList().respawn(dead, false, Entity.RemovalReason.KILLED);
    }

    private static int sheets(ServerPlayer player) {
        int total = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(ModContent.DEATH_LOG.get())) {
                total += player.getInventory().getItem(slot).getCount();
            }
        }
        return total;
    }

    private static boolean isCause(Component cause, String key) {
        return cause.getContents() instanceof TranslatableContents contents && contents.getKey().equals(key);
    }
}
