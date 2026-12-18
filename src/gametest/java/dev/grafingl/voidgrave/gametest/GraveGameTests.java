package dev.grafingl.voidgrave.gametest;

import dev.grafingl.voidgrave.ModContent;
import dev.grafingl.voidgrave.VoidGrave;
import dev.grafingl.voidgrave.grave.GraveEntity;
import dev.grafingl.voidgrave.grave.GraveSlots;
import dev.grafingl.voidgrave.menu.GraveMenu;
import dev.grafingl.voidgrave.restore.GraveRestorer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** In-game checks on a real server: deaths, graves, restoring, saving. Not part of the released mod. */
@GameTestHolder(VoidGrave.MOD_ID)
@PrefixGameTestTemplate(false)
public class GraveGameTests {
    private static final int HEAD = GraveSlots.ARMOR_START + 3;
    private static final int CHEST = GraveSlots.ARMOR_START + 2;
    private static final int STAY_CHECK_TICKS = 50;
    private static final TicketType<ChunkPos> KEEP_TICKING = TicketType.create("voidgrave_test", Comparator.comparingLong(ChunkPos::toLong));

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void voidDeathKeepsEverySlotAndTakeAllRestoresIt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Vec3 ground = helper.absoluteVec(new Vec3(0.5, 1.0, 0.5));
        keepTicking(helper.getLevel(), ground);
        standOn(owner, ground);

        Inventory inventory = owner.getInventory();
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 4);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Old Friend"));
        sword.setDamageValue(123);
        inventory.setItem(0, sword);
        inventory.setItem(1, new ItemStack(Items.IRON_PICKAXE));
        inventory.setItem(5, new ItemStack(Items.TORCH, 37));
        inventory.setItem(8, new ItemStack(Items.BOW));
        inventory.setItem(9, new ItemStack(Items.COBBLESTONE, 64));
        inventory.setItem(22, new ItemStack(Items.ENDER_PEARL, 7));
        inventory.setItem(35, new ItemStack(Items.WATER_BUCKET));
        inventory.setItem(HEAD, new ItemStack(Items.DIAMOND_HELMET));
        inventory.setItem(CHEST, new ItemStack(Items.ELYTRA));
        inventory.setItem(GraveSlots.ARMOR_START, new ItemStack(Items.IRON_BOOTS));
        inventory.setItem(GraveSlots.OFFHAND, new ItemStack(Items.SHIELD));
        inventory.selected = 5;
        List<ItemStack> before = copyInventory(owner);

        Vec3 death = fallIntoVoid(owner, ground);

        helper.assertTrue(owner.isDeadOrDying(), "the player should have died");
        GraveEntity grave = onlyGraveOf(helper, owner);
        for (int slot = 0; slot < GraveSlots.PLAYER_SLOTS; slot++) {
            helper.assertTrue(ItemStack.matches(before.get(slot), grave.contents().getItem(slot)), "grave slot " + slot + " differs from the inventory before death");
            helper.assertTrue(inventory.getItem(slot).isEmpty(), "the dead player still has an item in slot " + slot);
        }
        helper.assertTrue(grave.contents().extras().stream().allMatch(ItemStack::isEmpty), "no extra stacks were expected");
        helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(death, death).inflate(16.0)).isEmpty(), "items were also dropped into the world");
        helper.assertTrue(grave.getX() == death.x && grave.getZ() == death.z, "the grave should keep the X and Z of the death");
        double lowest = level.getMinBuildHeight() + 1.0;
        // Above the flat test world there is no land, so the chest may hang anywhere in the open-sky range.
        helper.assertTrue(grave.getY() >= lowest && grave.getY() <= lowest + 24.0 + 48.0, "the chest should hang low over the bottom of the world (" + lowest + "), but is at " + grave.getY());
        helper.assertTrue(level.noCollision(GraveEntity.boundsAt(grave.position())), "the chest must not be inside blocks");
        helper.assertTrue(grave.home().equals(grave.position()), "a new chest rests at its home");
        helper.assertTrue(grave.selectedSlot() == 5, "the selected hotbar slot was not remembered");

        ServerPlayer finder = helper.makeMockServerPlayerInLevel();
        finder.moveTo(grave.getX() + 1.0, grave.getY(), grave.getZ());
        Inventory own = finder.getInventory();
        own.setItem(0, new ItemStack(Items.WOODEN_PICKAXE));
        own.setItem(HEAD, new ItemStack(Items.LEATHER_HELMET));
        own.setItem(GraveSlots.OFFHAND, new ItemStack(Items.TORCH, 3));
        own.setItem(9, new ItemStack(Items.COBBLESTONE, 10));

        GraveRestorer.Outcome outcome = GraveRestorer.takeAll(grave, finder);
        helper.assertTrue(outcome == GraveRestorer.Outcome.ALL_RESTORED, "take all should restore everything, got " + outcome);
        helper.assertTrue(grave.contents().isEmpty(), "the grave should be empty after take all");
        helper.assertTrue(ItemStack.matches(own.getItem(0), before.get(0)), "the sword did not return to the first hotbar slot");
        helper.assertTrue(own.getItem(0).getDamageValue() == 123 && own.getItem(0).has(DataComponents.CUSTOM_NAME), "the sword lost its damage or name");
        helper.assertTrue(own.getItem(HEAD).is(Items.DIAMOND_HELMET), "the helmet was not put back on");
        helper.assertTrue(own.getItem(CHEST).is(Items.ELYTRA), "the elytra was not put back on");
        helper.assertTrue(own.getItem(GraveSlots.OFFHAND).is(Items.SHIELD), "the shield did not return to the off hand");
        helper.assertTrue(own.getItem(5).is(Items.TORCH) && own.getItem(5).getCount() == 40, "the torches did not return to their slot and take in the finder's own three");
        helper.assertTrue(own.getItem(9).is(Items.COBBLESTONE) && own.getItem(9).getCount() == 64, "the cobblestone stack in slot 9 is wrong");
        helper.assertTrue(count(finder, Items.COBBLESTONE) == 74, "cobblestone was lost or duplicated");
        helper.assertTrue(count(finder, Items.WOODEN_PICKAXE) == 1, "the finder's own pickaxe was lost");
        helper.assertTrue(count(finder, Items.LEATHER_HELMET) == 1, "the finder's own helmet was lost");
        helper.assertTrue(count(finder, Items.TORCH) == 40, "torches were lost or duplicated");
        helper.assertTrue(finder.getInventory().selected == 0, "only the owner gets the selected slot back");

        helper.assertTrue(GraveRestorer.takeAll(grave, finder) == GraveRestorer.Outcome.NOTHING_TO_TAKE, "a second take all must not give anything");
        helper.succeedWhen(() -> helper.assertTrue(grave.isRemoved(), "the empty grave should fade away"));
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void fullInventoryLosesNothing(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Vec3 ground = helper.absoluteVec(new Vec3(0.5, 1.0, 0.5));
        keepTicking(helper.getLevel(), ground);
        standOn(owner, ground);
        for (int slot = 0; slot < GraveSlots.PLAYER_SLOTS; slot++) {
            owner.getInventory().setItem(slot, new ItemStack(Items.DIAMOND, slot + 1));
        }
        fallIntoVoid(owner, ground);
        GraveEntity grave = onlyGraveOf(helper, owner);

        ServerPlayer finder = helper.makeMockServerPlayerInLevel();
        for (int slot = 0; slot < GraveSlots.STORAGE_SLOTS; slot++) {
            finder.getInventory().setItem(slot, new ItemStack(Items.WOODEN_SWORD));
        }
        GraveRestorer.Outcome outcome = GraveRestorer.takeAll(grave, finder);
        helper.assertTrue(outcome == GraveRestorer.Outcome.SOME_LEFT, "only the off hand has room, the rest must stay: " + outcome);
        helper.assertTrue(count(finder, Items.WOODEN_SWORD) == 36, "the finder lost own items");
        int inGrave = 0;
        for (int slot = 0; slot < GraveSlots.PLAYER_SLOTS; slot++) {
            inGrave += grave.contents().getItem(slot).getCount();
        }
        helper.assertTrue(inGrave + count(finder, Items.DIAMOND) == 41 * 42 / 2, "diamonds were lost or duplicated");
        helper.assertTrue(grave.contents().getItem(0).getCount() == 1 && grave.contents().getItem(35).getCount() == 36, "left stacks must keep their original slots");
        helper.assertTrue(GraveRestorer.takeAll(grave, finder) == GraveRestorer.Outcome.INVENTORY_FULL, "nothing more fits");

        helper.runAfterDelay(STAY_CHECK_TICKS, () -> {
            helper.assertTrue(grave.isAlive() && !grave.isDissolving(), "a grave that still holds items must stay");
            grave.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void graveSurvivesSavingAndLoading(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Vec3 ground = helper.absoluteVec(new Vec3(0.5, 1.0, 0.5));
        keepTicking(helper.getLevel(), ground);
        standOn(owner, ground);
        owner.getInventory().setItem(3, new ItemStack(Items.GOLDEN_APPLE, 5));
        owner.getInventory().setItem(HEAD, new ItemStack(Items.TURTLE_HELMET));
        owner.getInventory().selected = 3;
        fallIntoVoid(owner, ground);
        GraveEntity grave = onlyGraveOf(helper, owner);

        CompoundTag saved = new CompoundTag();
        helper.assertTrue(grave.save(saved), "the grave must be saved with the world");
        Entity loaded = EntityType.create(saved, helper.getLevel()).orElse(null);
        helper.assertTrue(loaded instanceof GraveEntity, "the saved grave could not be loaded");
        GraveEntity copy = (GraveEntity) loaded;
        helper.assertTrue(copy.getUUID().equals(grave.getUUID()), "the grave lost its id");
        helper.assertTrue(copy.isOwner(owner) && copy.getOwnerName().equals(grave.getOwnerName()), "the grave lost its owner");
        helper.assertTrue(copy.selectedSlot() == 3, "the grave lost the selected slot");
        helper.assertTrue(copy.position().equals(grave.position()), "the grave moved");
        for (int slot = 0; slot < GraveSlots.CONTAINER_SIZE; slot++) {
            helper.assertTrue(ItemStack.matches(copy.contents().getItem(slot), grave.contents().getItem(slot)), "slot " + slot + " changed after loading");
        }
        grave.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void onlyVoidDeathsMakeGraves(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 ground = helper.absoluteVec(new Vec3(0.5, 1.0, 0.5));
        keepTicking(helper.getLevel(), ground);
        standOn(player, ground);
        player.getInventory().setItem(0, new ItemStack(Items.EMERALD, 9));
        player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE);
        helper.assertTrue(player.isDeadOrDying(), "the player should have died");
        helper.assertTrue(gravesOf(helper, player).isEmpty(), "an ordinary death must not make a grave");
        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(ground, ground).inflate(4.0), drop -> drop.getItem().is(Items.EMERALD));
        helper.assertTrue(drops.size() == 1, "an ordinary death should drop the items as usual");
        drops.forEach(Entity::discard);

        ServerPlayer keeper = helper.makeMockServerPlayerInLevel();
        standOn(keeper, ground);
        keeper.getInventory().setItem(0, new ItemStack(Items.EMERALD, 9));
        level.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(true, level.getServer());
        try {
            fallIntoVoid(keeper, ground);
        } finally {
            level.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(false, level.getServer());
        }
        helper.assertTrue(gravesOf(helper, keeper).isEmpty(), "keepInventory must not make a grave");
        helper.assertTrue(keeper.getInventory().getItem(0).getCount() == 9, "keepInventory must keep the items with the player");

        ServerPlayer empty = helper.makeMockServerPlayerInLevel();
        standOn(empty, ground);
        fallIntoVoid(empty, ground);
        helper.assertTrue(gravesOf(helper, empty).isEmpty(), "a player without items must not get an empty grave");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void vanishingItemsVanishAndEachDeathGetsItsOwnGrave(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 ground = helper.absoluteVec(new Vec3(0.5, 1.0, 0.5));
        keepTicking(helper.getLevel(), ground);
        standOn(player, ground);
        ItemStack cursed = new ItemStack(Items.GOLDEN_SWORD);
        cursed.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.VANISHING_CURSE), 1);
        player.getInventory().setItem(0, cursed);
        player.getInventory().setItem(1, new ItemStack(Items.APPLE, 2));
        fallIntoVoid(player, ground);
        GraveEntity first = onlyGraveOf(helper, player);
        helper.assertTrue(first.contents().getItem(0).isEmpty(), "an item with Curse of Vanishing must not be kept");
        helper.assertTrue(first.contents().getItem(1).is(Items.APPLE), "the apples should be in the grave");

        ServerPlayer again = level.getServer().getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
        standOn(again, ground);
        again.getInventory().setItem(4, new ItemStack(Items.BREAD, 6));
        fallIntoVoid(again, ground);
        List<GraveEntity> graves = gravesOf(helper, again);
        helper.assertTrue(graves.size() == 2, "a second death must add a second grave, found " + graves.size());
        GraveEntity second = graves.get(0) == first ? graves.get(1) : graves.get(0);
        helper.assertTrue(first.contents().getItem(1).is(Items.APPLE) && first.contents().getItem(4).isEmpty(), "the first grave changed");
        helper.assertTrue(second.contents().getItem(4).is(Items.BREAD) && second.contents().getItem(1).isEmpty(), "the second grave has the wrong items");
        helper.assertTrue(!first.getUUID().equals(second.getUUID()), "the graves must have their own ids");
        graves.forEach(Entity::discard);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void menuOnlyGivesItemsOut(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Vec3 ground = helper.absoluteVec(new Vec3(0.5, 1.0, 0.5));
        keepTicking(helper.getLevel(), ground);
        standOn(owner, ground);
        owner.getInventory().setItem(2, new ItemStack(Items.IRON_INGOT, 20));
        fallIntoVoid(owner, ground);
        GraveEntity grave = onlyGraveOf(helper, owner);

        ServerPlayer finder = helper.makeMockServerPlayerInLevel();
        finder.moveTo(grave.getX() + 1.0, grave.getBoundingBox().minY, grave.getZ());
        finder.getInventory().setItem(0, new ItemStack(Items.DIRT, 5));
        GraveMenu menu = new GraveMenu(1, finder.getInventory(), grave);
        helper.assertTrue(menu.stillValid(finder), "a player next to the grave may use it");
        for (int slot = 0; slot < GraveSlots.CONTAINER_SIZE; slot++) {
            helper.assertFalse(menu.getSlot(slot).mayPlace(new ItemStack(Items.DIRT)), "items must not be put into grave slot " + slot);
        }
        helper.assertTrue(menu.quickMoveStack(finder, menu.slots.size() - 1).isEmpty(), "shift-click must not move own items into the grave");
        helper.assertFalse(menu.quickMoveStack(finder, 2).isEmpty(), "shift-click should take the stack out of the grave");
        helper.assertTrue(count(finder, Items.IRON_INGOT) == 20 && grave.contents().isEmpty(), "the iron was not moved exactly once");

        finder.moveTo(grave.getX() + 30.0, grave.getY(), grave.getZ());
        helper.assertFalse(menu.stillValid(finder), "the grave must not be usable from far away");
        menu.removed(finder);
        helper.succeedWhen(() -> helper.assertTrue(grave.isRemoved(), "the emptied grave should fade away"));
    }

    @GameTest(template = "room", timeoutTicks = 700)
    public static void aHitKnocksTheChestAwayAndItComesHomeWithEverything(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Vec3 ground = helper.absoluteVec(new Vec3(4.5, 1.0, 4.5));
        keepTicking(helper.getLevel(), ground);
        standOn(owner, ground);
        owner.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 12));
        owner.getInventory().setItem(HEAD, new ItemStack(Items.GOLDEN_HELMET));
        fallIntoVoid(owner, ground);
        GraveEntity grave = onlyGraveOf(helper, owner);
        Vec3 home = grave.home();
        helper.assertTrue(grave.getParts() != null && grave.getParts().length == 1, "the balloon should be a part of its own");

        // The chest only wakes up once a living player is near.
        ServerPlayer visitor = helper.makeMockServerPlayerInLevel();
        visitor.moveTo(home.x + 2.0, home.y, home.z, 90.0F, 0.0F);
        helper.assertFalse(grave.hurt(visitor.damageSources().playerAttack(visitor), 6.0F), "a chest that has not risen yet cannot be hit");

        helper.runAfterDelay(12, () -> {
            helper.assertTrue(grave.isPickable(), "the chest should have started to rise");
            helper.assertTrue(grave.hurt(visitor.damageSources().playerAttack(visitor), 6.0F), "a hit should be felt");
        });
        helper.runAfterDelay(18, () -> {
            double moved = grave.position().distanceTo(home);
            helper.assertTrue(moved > 0.3, "the hit should have sent the chest away, it moved " + moved);
            helper.assertTrue(grave.home().equals(home), "being knocked about must not change where home is");
            helper.assertTrue(grave.isAlive() && grave.contents().getItem(0).getCount() == 12, "a hit must not harm the chest or its items");
            // Hit the balloon as well, and set off a blast right next to it.
            helper.assertTrue(grave.balloonPart().hurt(visitor.damageSources().playerAttack(visitor), 4.0F), "a hit on the balloon should be felt");
            helper.getLevel().explode(null, home.x + 1.5, home.y + 0.5, home.z, 3.0F, Level.ExplosionInteraction.NONE);
        });
        helper.runAfterDelay(26, () -> {
            double moved = grave.position().distanceTo(home);
            helper.assertTrue(moved > 0.3, "the blast should have thrown the chest, it is " + moved + " from home");
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(home, home).inflate(8.0), drop -> drop.getItem().is(Items.GOLDEN_HELMET)).isEmpty(), "nothing may fall out of the chest");

            CompoundTag saved = new CompoundTag();
            grave.save(saved);
            GraveEntity loaded = (GraveEntity) EntityType.create(saved, helper.getLevel()).orElseThrow();
            helper.assertTrue(loaded.home().equals(home), "home must survive saving while the chest is away from it");
            helper.assertTrue(!loaded.position().equals(home), "the chest is saved where it currently is");
        });
        helper.runAfterDelay(30, () -> helper.succeedWhen(() -> {
            helper.assertTrue(grave.position().equals(home), "the chest should come back to exactly where it settled, it is " + grave.position().distanceTo(home) + " away");
            helper.assertTrue(grave.isAlive() && grave.contents().getItem(0).getCount() == 12 && grave.contents().getItem(HEAD).is(Items.GOLDEN_HELMET), "everything must still be inside");
            GraveRestorer.Outcome outcome = GraveRestorer.takeAll(grave, visitor);
            helper.assertTrue(outcome == GraveRestorer.Outcome.ALL_RESTORED, "take all should still work after all that: " + outcome);
        }));
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void ageIsKeptAndOnlyChangesTheLook(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        Vec3 ground = helper.absoluteVec(new Vec3(0.5, 1.0, 0.5));
        keepTicking(helper.getLevel(), ground);
        standOn(owner, ground);
        ItemStack pickaxe = new ItemStack(Items.IRON_PICKAXE);
        pickaxe.setDamageValue(40);
        owner.getInventory().setItem(0, pickaxe);
        fallIntoVoid(owner, ground);
        GraveEntity grave = onlyGraveOf(helper, owner);
        helper.assertTrue(grave.ageing() < 0.01F, "a new chest should look new, ageing is " + grave.ageing());

        CompoundTag saved = new CompoundTag();
        grave.save(saved);
        int ticksUntilDark = saved.getInt("AgeingTicks");
        helper.assertTrue(ticksUntilDark > 0, "ageing should be on by default");
        saved.putLong("CreatedGameTime", helper.getLevel().getGameTime() - ticksUntilDark / 2);
        GraveEntity halfAged = (GraveEntity) EntityType.create(saved, helper.getLevel()).orElseThrow();
        helper.assertTrue(Math.abs(halfAged.ageing() - 0.5F) < 0.01F, "half the time should give half the ageing, got " + halfAged.ageing());
        saved.putLong("CreatedGameTime", helper.getLevel().getGameTime() - ticksUntilDark * 10L);
        GraveEntity old = (GraveEntity) EntityType.create(saved, helper.getLevel()).orElseThrow();
        helper.assertTrue(old.ageing() == 1.0F, "ageing stops at its darkest, got " + old.ageing());
        helper.assertTrue(ItemStack.matches(old.contents().getItem(0), pickaxe), "ageing must not touch the items");
        grave.discard();
        helper.succeed();
    }

    /**
     * Keeps the chunks around a spot running for the rest of the test run. The test server stops
     * a chunk as soon as any test in it has finished, and a chest in a stopped chunk freezes in
     * mid-air, whatever it was doing.
     */
    static void keepTicking(ServerLevel level, Vec3 spot) {
        ChunkPos chunk = new ChunkPos(BlockPos.containing(spot));
        level.getChunkSource().addRegionTicket(KEEP_TICKING, chunk, 3, chunk);
    }

    static void standOn(ServerPlayer player, Vec3 ground) {
        player.moveTo(ground.x, ground.y, ground.z);
        player.setOnGround(true);
    }

    /** Drops the player below the world and lets the void kill them. Returns the place of death. */
    static Vec3 fallIntoVoid(ServerPlayer player, Vec3 from) {
        Vec3 death = new Vec3(from.x, player.level().getMinBuildHeight() - 90.0, from.z);
        player.setOnGround(false);
        player.moveTo(death.x, death.y, death.z);
        player.hurt(player.damageSources().fellOutOfWorld(), Float.MAX_VALUE);
        return death;
    }

    static List<ItemStack> copyInventory(ServerPlayer player) {
        List<ItemStack> copies = new ArrayList<>();
        for (int slot = 0; slot < GraveSlots.PLAYER_SLOTS; slot++) {
            copies.add(player.getInventory().getItem(slot).copy());
        }
        return copies;
    }

    static int count(ServerPlayer player, Item item) {
        int total = 0;
        for (int slot = 0; slot < GraveSlots.PLAYER_SLOTS; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    static List<GraveEntity> gravesOf(GameTestHelper helper, ServerPlayer owner) {
        return new ArrayList<>(helper.getLevel().getEntities(ModContent.GRAVE.get(), grave -> grave.isOwner(owner)));
    }

    static GraveEntity onlyGraveOf(GameTestHelper helper, ServerPlayer owner) {
        List<GraveEntity> graves = gravesOf(helper, owner);
        helper.assertTrue(graves.size() == 1, "expected exactly one grave, found " + graves.size());
        return graves.get(0);
    }
}
