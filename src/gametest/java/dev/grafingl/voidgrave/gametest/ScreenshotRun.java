package dev.grafingl.voidgrave.gametest;

import com.mojang.logging.LogUtils;
import dev.grafingl.voidgrave.ModContent;
import dev.grafingl.voidgrave.VoidGrave;
import dev.grafingl.voidgrave.client.GraveScreen;
import dev.grafingl.voidgrave.grave.GraveEntity;
import dev.grafingl.voidgrave.grave.GraveSlots;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorPresets;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;

/**
 * Plays the whole story in a real client without a human: fall into the void, come back, watch the
 * chest rise, knock it about, open it, take everything. Saves screenshots along the way. Only runs when asked for
 * with -Dvoidgrave.screenshotRun=true and is not part of the released mod.
 */
@EventBusSubscriber(modid = VoidGrave.MOD_ID, value = Dist.CLIENT)
public final class ScreenshotRun {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final boolean ENABLED = Boolean.getBoolean("voidgrave.screenshotRun");
    private static final int FAR_AWAY = 300;
    private static final float SLOW_TICK_RATE = 4.0F;
    private static final int ISLAND_X = -10;
    private static final int ISLAND_UP = 12;
    private static final int WIDE_VIEW_UP = 6;
    private static final int WIDE_VIEW_BACK = 18;
    private static final int CLOSE_VIEW_BACK = 6;

    private static int step;
    private static int wait;
    private static int totalTicks;
    private static boolean worldRequested;
    private static String framesName = "";
    private static int framesTotal;
    private static int framesLeft;
    private static BlockPos base = BlockPos.ZERO;
    private static int bottom;
    private static final List<ItemStack> expected = new ArrayList<>();

    private ScreenshotRun() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!ENABLED) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        try {
            if (++totalTicks > 6000) {
                finish(minecraft, "FAIL: timed out in step " + step);
                return;
            }
            if (minecraft.level == null || minecraft.player == null) {
                if (!worldRequested && minecraft.screen instanceof TitleScreen && minecraft.getOverlay() == null) {
                    worldRequested = true;
                    createWorld(minecraft);
                }
                return;
            }
            if (wait > 0) {
                wait--;
                return;
            }
            advance(minecraft);
        } catch (RuntimeException e) {
            LOGGER.error("HARNESS crashed in step {}", step, e);
            finish(minecraft, "FAIL: exception in step " + step);
        }
    }

    private static void createWorld(Minecraft minecraft) {
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings("voidgrave-test", GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT);
        // An empty world: nothing but void, like the space under floating islands.
        minecraft.createWorldOpenFlows().createFreshLevel("voidgrave-test", settings, new WorldOptions(1217L, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions()
                        .replaceOverworldGenerator(registries, new FlatLevelSource(registries.registryOrThrow(Registries.FLAT_LEVEL_GENERATOR_PRESET)
                                .getHolderOrThrow(FlatLevelGeneratorPresets.THE_VOID).value().settings())),
                minecraft.screen);
    }

    private static void advance(Minecraft minecraft) {
        IntegratedServer server = minecraft.getSingleplayerServer();
        if (server == null) {
            return;
        }
        if (framesLeft > 0) {
            shot(minecraft, String.format("%s_%03d", framesName, framesTotal - framesLeft));
            framesLeft--;
            return;
        }
        switch (step) {
            case 0 -> {
                onServer(server, player -> {
                    ServerLevel level = player.serverLevel();
                    level.setDayTime(6000L);
                    bottom = level.getMinBuildHeight();
                    base = new BlockPos(player.blockPosition().getX() + FAR_AWAY, bottom, player.blockPosition().getZ());
                    buildScene(level);
                    toIsland(player);
                    giveKit(player);
                });
                next(60);
            }
            case 1 -> {
                onServer(server, player -> {
                    expected.clear();
                    for (int slot = 0; slot < GraveSlots.PLAYER_SLOTS; slot++) {
                        expected.add(player.getInventory().getItem(slot).copy());
                    }
                });
                minecraft.setScreen(new InventoryScreen(minecraft.player));
                next(10);
            }
            case 2 -> {
                shot(minecraft, "01_inventory_before_death");
                next(5);
            }
            case 3 -> {
                minecraft.setScreen(null);
                onServer(server, player -> player.teleportTo(player.serverLevel(), base.getX() + 0.5, bottom - 66.0, base.getZ() + 0.5, 0.0F, 0.0F));
                next(20);
            }
            case 4 -> {
                if (minecraft.screen instanceof DeathScreen) {
                    next(25);
                }
            }
            case 5 -> {
                shot(minecraft, "02_death_screen");
                next(5);
            }
            case 6 -> {
                minecraft.player.respawn();
                next(40);
            }
            case 7 -> {
                if (minecraft.player.isAlive() && minecraft.screen == null) {
                    // Watch the balloon pull the chest up from a distance, in slow motion so that
                    // every game tick gets its own frame.
                    minecraft.options.hideGui = true;
                    onServer(server, player -> {
                        server.tickRateManager().setTickRate(SLOW_TICK_RATE);
                        toWideView(player, 4.0F);
                    });
                    next(3);
                }
            }
            case 8 -> {
                frames("rise", 125);
                next(0);
            }
            case 9 -> {
                onServer(server, player -> server.tickRateManager().setTickRate(20.0F));
                next(40);
            }
            case 10 -> {
                shot(minecraft, "readme_island");
                onServer(server, player -> {
                    GraveEntity grave = grave(player);
                    LOGGER.info("HARNESS chest home {} (world bottom {}), death column {} {}", grave.home(), bottom, base.getX() + 0.5, base.getZ() + 0.5);
                    toCloseView(player, -4.0F);
                });
                next(40);
            }
            case 11 -> {
                onServer(server, player -> server.tickRateManager().setTickRate(SLOW_TICK_RATE));
                next(3);
            }
            case 12 -> {
                frames("hover", 90);
                next(0);
            }
            case 13 -> {
                shot(minecraft, "readme_closeup");
                onServer(server, player -> grave(player).push(0.75, 0.15, 0.0));
                next(1);
            }
            case 14 -> {
                frames("hit", 120);
                next(0);
            }
            case 15 -> {
                minecraft.options.hideGui = false;
                onServer(server, player -> {
                    server.tickRateManager().setTickRate(20.0F);
                    toCloseView(player, -5.0F);
                });
                next(60);
            }
            case 16 -> {
                shot(minecraft, "07_name_when_aimed");
                LOGGER.info("HARNESS name shown while aiming at the balloon: {}", clientNameShown(minecraft));
                onServer(server, player -> toCloseView(player, -60.0F));
                next(25);
            }
            case 17 -> {
                shot(minecraft, "08_no_name_when_looking_away");
                LOGGER.info("HARNESS name shown while looking away: {}", clientNameShown(minecraft));
                onServer(server, player -> {
                    toCloseView(player, -4.0F);
                    GraveEntity grave = grave(player);
                    boolean felt = grave.hurt(player.damageSources().playerAttack(player), 6.0F);
                    LOGGER.info("HARNESS a hit was felt: {}", felt);
                });
                next(8);
            }
            case 18 -> {
                onServer(server, player -> {
                    GraveEntity grave = grave(player);
                    LOGGER.info("HARNESS after a hit the chest is {} blocks from home, the balloon box is at {}",
                            String.format("%.2f", grave.position().distanceTo(grave.home())), grave.balloonPart().getBoundingBox().getCenter());
                });
                next(300);
            }
            case 19 -> {
                onServer(server, player -> {
                    GraveEntity grave = grave(player);
                    LOGGER.info("HARNESS back home after the hit: {}", grave.position().equals(grave.home()));
                    Inventory inventory = player.getInventory();
                    inventory.setItem(0, new ItemStack(Items.WOODEN_PICKAXE));
                    inventory.setItem(GraveSlots.ARMOR_START + 3, new ItemStack(Items.LEATHER_HELMET));
                    for (int slot = 1; slot < GraveSlots.STORAGE_SLOTS; slot++) {
                        inventory.setItem(slot, new ItemStack(Items.DIRT, 64));
                    }
                    grave.interact(player, InteractionHand.MAIN_HAND);
                });
                next(15);
            }
            case 20 -> {
                shot(minecraft, "09_window_with_full_inventory");
                pressTakeAll(minecraft);
                next(10);
            }
            case 21 -> {
                shot(minecraft, "10_window_not_enough_room");
                onServer(server, player -> {
                    player.closeContainer();
                    Inventory inventory = player.getInventory();
                    for (int slot = 0; slot < GraveSlots.PLAYER_SLOTS; slot++) {
                        inventory.setItem(slot, ItemStack.EMPTY);
                    }
                    inventory.setItem(0, new ItemStack(Items.WOODEN_PICKAXE));
                    inventory.setItem(GraveSlots.ARMOR_START + 3, new ItemStack(Items.LEATHER_HELMET));
                    player.inventoryMenu.broadcastChanges();
                    // What the first try already handed over goes back, so the window shows the full set.
                    GraveEntity grave = grave(player);
                    for (int slot = GraveSlots.ARMOR_START; slot <= GraveSlots.OFFHAND; slot++) {
                        if (grave.contents().getItem(slot).isEmpty()) {
                            grave.contents().setOriginal(slot, expected.get(slot).copy());
                        }
                    }
                    grave.interact(player, InteractionHand.MAIN_HAND);
                });
                minecraft.options.hideGui = true;
                next(15);
            }
            case 22 -> {
                shot(minecraft, "readme_window");
                // Hide the window on this side only: the server still has it open, so the lid stays up.
                minecraft.setScreen(null);
                next(8);
            }
            case 23 -> {
                shot(minecraft, "readme_lid_open");
                minecraft.player.closeContainer();
                next(15);
            }
            case 24 -> {
                onServer(server, player -> age(player, 36000L));
                next(45);
            }
            case 25 -> {
                shot(minecraft, "readme_age_half");
                onServer(server, player -> age(player, 36000L));
                next(45);
            }
            case 26 -> {
                shot(minecraft, "readme_age_full");
                minecraft.options.hideGui = false;
                onServer(server, player -> {
                    GraveEntity grave = grave(player);
                    LOGGER.info("HARNESS ageing after an hour of game time: {}", grave.ageing());
                    grave.interact(player, InteractionHand.MAIN_HAND);
                });
                next(12);
            }
            case 27 -> {
                pressTakeAll(minecraft);
                next(3);
            }
            case 28 -> {
                shot(minecraft, "13_right_after_take_all");
                next(12);
            }
            case 29 -> {
                shot(minecraft, "14_chest_fading");
                next(40);
            }
            case 30 -> {
                shot(minecraft, "15_chest_gone");
                minecraft.setScreen(new InventoryScreen(minecraft.player));
                next(10);
            }
            case 31 -> {
                shot(minecraft, "16_inventory_restored");
                onServer(server, ScreenshotRun::verify);
                next(20);
            }
            default -> finish(minecraft, "DONE");
        }
    }

    /**
     * A little floating island above the place where the chest will hang, and two single blocks to
     * stand on while looking at it: one far off, one close by at the very bottom of the world.
     */
    private static void buildScene(ServerLevel level) {
        BlockPos island = base.offset(ISLAND_X, ISLAND_UP, -2);
        for (int x = 0; x < 7; x++) {
            for (int z = 0; z < 5; z++) {
                level.setBlockAndUpdate(island.offset(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState());
                if (x >= 1 && x <= 5 && z >= 1 && z <= 3) {
                    level.setBlockAndUpdate(island.offset(x, -1, z), Blocks.DIRT.defaultBlockState());
                }
                if (x >= 2 && x <= 4 && z == 2) {
                    level.setBlockAndUpdate(island.offset(x, -2, z), Blocks.STONE.defaultBlockState());
                }
            }
        }
        level.setBlockAndUpdate(island.offset(3, -3, 2), Blocks.COBBLESTONE.defaultBlockState());
        level.setBlockAndUpdate(island.offset(5, 1, 0), Blocks.POPPY.defaultBlockState());
        level.setBlockAndUpdate(island.offset(4, 1, 4), Blocks.DANDELION.defaultBlockState());
        level.setBlockAndUpdate(island.offset(6, 1, 4), Blocks.SHORT_GRASS.defaultBlockState());
        level.setBlockAndUpdate(island.offset(3, 1, 0), Blocks.SHORT_GRASS.defaultBlockState());
        level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getHolder(TreeFeatures.OAK).ifPresent(tree ->
                tree.value().place(level, level.getChunkSource().getGenerator(), level.getRandom(), island.offset(1, 1, 1)));
        level.setBlockAndUpdate(base.offset(0, WIDE_VIEW_UP, -WIDE_VIEW_BACK), Blocks.BARRIER.defaultBlockState());
        level.setBlockAndUpdate(base.offset(0, 0, -CLOSE_VIEW_BACK), Blocks.BARRIER.defaultBlockState());
    }

    private static void toIsland(ServerPlayer player) {
        player.teleportTo(player.serverLevel(), base.getX() + ISLAND_X + 4.5, bottom + ISLAND_UP + 1.0, base.getZ() + 0.5, -90.0F, 0.0F);
    }

    private static void toWideView(ServerPlayer player, float pitch) {
        player.teleportTo(player.serverLevel(), base.getX() + 0.5, bottom + WIDE_VIEW_UP + 1.0, base.getZ() - WIDE_VIEW_BACK + 0.95, 0.0F, pitch);
    }

    private static void toCloseView(ServerPlayer player, float pitch) {
        player.teleportTo(player.serverLevel(), base.getX() + 0.5, bottom + 1.0, base.getZ() - CLOSE_VIEW_BACK + 0.95, 0.0F, pitch);
    }

    /** Lets game time run ahead, which is what makes a chest look older. */
    private static void age(ServerPlayer player, long ticks) {
        ServerLevel level = player.serverLevel();
        if (level.getLevelData() instanceof ServerLevelData data) {
            data.setGameTime(level.getGameTime() + ticks);
        }
    }

    private static float clientNameShown(Minecraft minecraft) {
        for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (entity instanceof GraveEntity grave) {
                return grave.nameShown(1.0F);
            }
        }
        return -1.0F;
    }

    private static void verify(ServerPlayer player) {
        boolean ok = true;
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < GraveSlots.PLAYER_SLOTS; slot++) {
            ItemStack want = expected.get(slot);
            ItemStack have = inventory.getItem(slot);
            if (!want.isEmpty() && !ItemStack.matches(want, have)) {
                ok = false;
                LOGGER.info("HARNESS slot {} wanted {} but has {}", slot, want, have);
            }
        }
        int pickaxes = 0;
        int caps = 0;
        for (int slot = 0; slot < GraveSlots.PLAYER_SLOTS; slot++) {
            pickaxes += inventory.getItem(slot).is(Items.WOODEN_PICKAXE) ? 1 : 0;
            caps += inventory.getItem(slot).is(Items.LEATHER_HELMET) ? 1 : 0;
        }
        ok &= pickaxes == 1 && caps == 1;
        boolean gravesLeft = !player.serverLevel().getEntities(ModContent.GRAVE.get(), grave -> true).isEmpty();
        LOGGER.info("HARNESS RESULT: {} (own pickaxe kept: {}, own cap kept: {}, selected slot: {}, graves left: {})",
                ok && !gravesLeft ? "PASS" : "FAIL", pickaxes, caps, inventory.selected, gravesLeft);
    }

    private static void giveKit(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.enchant(player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 5);
        inventory.setItem(0, sword);
        inventory.setItem(1, new ItemStack(Items.DIAMOND_PICKAXE));
        inventory.setItem(2, new ItemStack(Items.DIAMOND_AXE));
        inventory.setItem(3, new ItemStack(Items.DIAMOND_SHOVEL));
        inventory.setItem(4, new ItemStack(Items.COOKED_BEEF, 23));
        inventory.setItem(5, new ItemStack(Items.TORCH, 48));
        inventory.setItem(6, new ItemStack(Items.COBBLESTONE, 64));
        inventory.setItem(7, new ItemStack(Items.WATER_BUCKET));
        inventory.setItem(8, new ItemStack(Items.BOW));
        inventory.setItem(9, new ItemStack(Items.ARROW, 64));
        inventory.setItem(13, new ItemStack(Items.ENDER_PEARL, 9));
        inventory.setItem(22, new ItemStack(Items.GOLDEN_APPLE, 3));
        inventory.setItem(35, new ItemStack(Items.OAK_LOG, 31));
        inventory.setItem(GraveSlots.ARMOR_START + 3, new ItemStack(Items.DIAMOND_HELMET));
        inventory.setItem(GraveSlots.ARMOR_START + 2, new ItemStack(Items.ELYTRA));
        inventory.setItem(GraveSlots.ARMOR_START + 1, new ItemStack(Items.DIAMOND_LEGGINGS));
        inventory.setItem(GraveSlots.ARMOR_START, new ItemStack(Items.DIAMOND_BOOTS));
        inventory.setItem(GraveSlots.OFFHAND, new ItemStack(Items.SHIELD));
        inventory.selected = 4;
        player.connection.send(new ClientboundSetCarriedItemPacket(4));
        player.inventoryMenu.broadcastChanges();
    }

    /** Takes one screenshot per tick for the next {@code count} ticks. */
    private static void frames(String name, int count) {
        framesName = name;
        framesTotal = count;
        framesLeft = count;
    }

    private static GraveEntity grave(ServerPlayer player) {
        List<? extends GraveEntity> graves = player.serverLevel().getEntities(ModContent.GRAVE.get(), grave -> true);
        if (graves.isEmpty()) {
            throw new IllegalStateException("no grave was created");
        }
        GraveEntity grave = graves.get(0);
        LOGGER.info("HARNESS grave at {} for {}, player at {}", grave.position(), grave.getOwnerName(), player.position());
        return grave;
    }

    private static void pressTakeAll(Minecraft minecraft) {
        if (!(minecraft.screen instanceof GraveScreen screen)) {
            throw new IllegalStateException("the grave window is not open, screen is " + minecraft.screen);
        }
        for (GuiEventListener child : screen.children()) {
            if (child instanceof Button button) {
                button.onPress();
                return;
            }
        }
        throw new IllegalStateException("the grave window has no button");
    }

    private static void onServer(IntegratedServer server, Consumer<ServerPlayer> task) {
        server.execute(() -> {
            List<ServerPlayer> players = server.getPlayerList().getPlayers();
            if (!players.isEmpty()) {
                try {
                    task.accept(players.get(0));
                } catch (RuntimeException e) {
                    LOGGER.error("HARNESS server task failed in step {}", step, e);
                }
            }
        });
    }

    private static void shot(Minecraft minecraft, String name) {
        Screenshot.grab(minecraft.gameDirectory, name + ".png", minecraft.getMainRenderTarget(), message -> {});
        LOGGER.info("HARNESS screenshot {} (screen: {})", name, minecraft.screen == null ? "none" : minecraft.screen.getClass().getSimpleName());
    }

    private static void next(int ticksToWait) {
        step++;
        wait = ticksToWait;
    }

    private static void finish(Minecraft minecraft, String message) {
        LOGGER.info("HARNESS {}", message);
        minecraft.stop();
    }
}
