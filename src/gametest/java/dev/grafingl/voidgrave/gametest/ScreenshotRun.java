package dev.grafingl.voidgrave.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import dev.grafingl.voidgrave.ModContent;
import dev.grafingl.voidgrave.VoidGrave;
import dev.grafingl.voidgrave.client.GraveScreen;
import dev.grafingl.voidgrave.client.journal.DeathLogScreen;
import dev.grafingl.voidgrave.grave.GraveEntity;
import dev.grafingl.voidgrave.grave.GraveSlots;
import dev.grafingl.voidgrave.journal.DeathLog;
import dev.grafingl.voidgrave.journal.DeathLogData;
import dev.grafingl.voidgrave.journal.DeathRecord;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Creeper;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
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
    private static final int BUILD_VIEW_BACK = 2;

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
    private static Vec3 stoodAt = Vec3.ZERO;
    private static String offered = "";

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
                    // A few earlier deaths, so that the log has more than one page to show.
                    Creeper creeper = EntityType.CREEPER.create(level);
                    DeathLog.recordDeath(player, player.damageSources().fall());
                    DeathLog.recordDeath(player, player.damageSources().lava());
                    DeathLog.recordDeath(player, player.damageSources().explosion(creeper, creeper));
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
                step = 99;
                next(40);
            }
            // ---- the death log, right after coming back to life
            case 100 -> {
                if (minecraft.player.isAlive() && minecraft.screen == null) {
                    LOGGER.info("HARNESS death logs in the inventory after respawning: {}", minecraft.player.getInventory().countItem(ModContent.DEATH_LOG.get()));
                    minecraft.setScreen(new ChatScreen(""));
                    next(5);
                }
            }
            case 101 -> {
                shot(minecraft, "20_chat_after_respawn");
                List<Style> links = chatLinks(minecraft);
                LOGGER.info("HARNESS clickable coordinates in chat: {}", links.size());
                stoodAt = minecraft.player.position();
                if (!links.isEmpty()) {
                    ClickEvent click = links.get(links.size() - 1).getClickEvent();
                    LOGGER.info("HARNESS the chest's coordinates in chat do this when clicked: {} '{}'", click.getAction(), click.getValue());
                    minecraft.screen.handleComponentClicked(links.get(links.size() - 1));
                }
                next(3);
            }
            case 102 -> {
                LOGGER.info("HARNESS after the click in chat the chat box holds: '{}'", chatBox(minecraft));
                shot(minecraft, "21_chat_click_fills_command");
                minecraft.setScreen(null);
                next(10);
            }
            case 103 -> {
                LOGGER.info("HARNESS the player stayed in place after the click in chat: {}", minecraft.player.position().distanceTo(stoodAt) < 0.01);
                Inventory inventory = minecraft.player.getInventory();
                for (int slot = 0; slot < 9; slot++) {
                    if (inventory.getItem(slot).is(ModContent.DEATH_LOG.get())) {
                        inventory.selected = slot;
                    }
                }
                minecraft.gameMode.useItem(minecraft.player, InteractionHand.MAIN_HAND);
                next(10);
            }
            case 104 -> {
                DeathLogScreen log = deathLog(minecraft);
                shot(minecraft, "22_death_log");
                LOGGER.info("HARNESS the death log shows page {} with {} clickable places", log.page() + 1, log.links().size());
                pointAt(minecraft, log.links().get(1));
                next(3);
            }
            case 105 -> {
                shot(minecraft, "readme_death_log");
                deathLog(minecraft).keyPressed(InputConstants.KEY_RIGHT, 0, 0);
                pointAt(minecraft, null);
                next(8);
            }
            case 106 -> {
                shot(minecraft, "23_death_log_second_page");
                LOGGER.info("HARNESS after turning the page the death log shows page {}", deathLog(minecraft).page() + 1);
                deathLog(minecraft).keyPressed(InputConstants.KEY_LEFT, 0, 0);
                minecraft.options.guiScale().set(2);
                minecraft.resizeDisplay();
                next(8);
            }
            case 107 -> {
                shot(minecraft, "24_death_log_gui_scale_2");
                minecraft.options.guiScale().set(1);
                minecraft.resizeDisplay();
                next(5);
            }
            case 108 -> {
                shot(minecraft, "25_death_log_gui_scale_1");
                minecraft.options.guiScale().set(3);
                minecraft.resizeDisplay();
                next(5);
            }
            case 109 -> {
                DeathLogScreen log = deathLog(minecraft);
                DeathLogScreen.Link chest = log.links().get(1);
                offered = chest.command();
                stoodAt = minecraft.player.position();
                log.mouseClicked(chest.x() + 2.0, chest.y() + 2.0, InputConstants.MOUSE_BUTTON_LEFT);
                next(3);
            }
            case 110 -> {
                LOGGER.info("HARNESS a click on the chest's coordinates in the death log opened {} holding '{}' (offered: '{}')",
                        minecraft.screen == null ? "nothing" : minecraft.screen.getClass().getSimpleName(), chatBox(minecraft), offered);
                shot(minecraft, "26_death_log_click_fills_command");
                minecraft.setScreen(null);
                next(10);
            }
            case 111 -> {
                LOGGER.info("HARNESS the player stayed in place after the click in the death log: {}", minecraft.player.position().distanceTo(stoodAt) < 0.01);
                step = 6;
                next(2);
            }
            // ---- building off the chest
            case 200 -> {
                onServer(server, player -> {
                    // Close enough for the server to accept a click on the chest.
                    toBuildView(player);
                    player.getInventory().setItem(0, new ItemStack(Items.STONE, 8));
                    player.getInventory().selected = 0;
                    player.connection.send(new ClientboundSetCarriedItemPacket(0));
                    player.inventoryMenu.broadcastChanges();
                });
                minecraft.options.keyShift.setDown(true);
                next(12);
            }
            case 201 -> {
                buildOn(minecraft, -1.0, 0.45, 0.0);
                buildOn(minecraft, 1.0, 0.45, 0.0);
                buildOn(minecraft, 0.0, 0.0, 0.0);
                next(6);
            }
            case 202 -> {
                onServer(server, player -> toCloseView(player, -4.0F));
                next(14);
            }
            case 203 -> {
                shot(minecraft, "readme_build");
                onServer(server, player -> {
                    LOGGER.info("HARNESS blocks built off the sides and the bottom of the chest: {}, stone left in hand: {}, chest clear of blocks: {}",
                            stoneAround(player), player.getInventory().getItem(0).getCount(), clearOfBlocks(grave(player)));
                    toBuildView(player);
                });
                next(12);
            }
            case 204 -> {
                buildOn(minecraft, 0.0, 1.0, 0.0);
                next(6);
            }
            case 205 -> {
                onServer(server, player -> toCloseView(player, -4.0F));
                next(40);
            }
            case 206 -> {
                shot(minecraft, "31_block_above_the_chest");
                onServer(server, player -> {
                    GraveEntity grave = grave(player);
                    LOGGER.info("HARNESS with a block above as well: {} blocks, stone left: {}, chest clear of blocks: {}",
                            stoneAround(player), player.getInventory().getItem(0).getCount(), clearOfBlocks(grave));
                    grave.hurt(player.damageSources().playerAttack(player), 6.0F);
                });
                next(60);
            }
            case 207 -> {
                shot(minecraft, "32_knocked_between_blocks");
                minecraft.options.keyShift.setDown(false);
                onServer(server, player -> {
                    GraveEntity grave = grave(player);
                    LOGGER.info("HARNESS after a hit between the blocks the chest is clear of blocks: {}, {} from home", clearOfBlocks(grave),
                            String.format("%.2f", grave.position().distanceTo(grave.home())));
                    BlockPos middle = BlockPos.containing(grave.home());
                    for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-3, -3, -3), middle.offset(3, 5, 3))) {
                        if (player.serverLevel().getBlockState(pos).is(Blocks.STONE)) {
                            player.serverLevel().removeBlock(pos, false);
                        }
                    }
                    player.getInventory().setItem(0, ItemStack.EMPTY);
                });
                step = 18;
                next(260);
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
                step = 199;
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
                    DeathRecord death = DeathLogData.of(server).latestOf(player.getUUID());
                    LOGGER.info("HARNESS the death log's status after taking only a part: {}", death == null ? null : death.status());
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
            case 32 -> {
                minecraft.setScreen(null);
                onServer(server, player -> {
                    DeathLogData log = DeathLogData.of(server);
                    DeathRecord death = log.latestOf(player.getUUID());
                    LOGGER.info("HARNESS the death log at the end: {} deaths, the latest is number {} with status {}",
                            log.deathsOf(player.getUUID()).size(), death == null ? null : death.number(), death == null ? null : death.status());
                    DeathLog.sendPage(player, 0, true);
                });
                next(10);
            }
            case 33 -> {
                shot(minecraft, "27_death_log_after_everything_was_returned");
                next(5);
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
        level.setBlockAndUpdate(base.offset(0, 0, -BUILD_VIEW_BACK), Blocks.BARRIER.defaultBlockState());
    }

    private static void toIsland(ServerPlayer player) {
        player.teleportTo(player.serverLevel(), base.getX() + ISLAND_X + 4.5, bottom + ISLAND_UP + 1.0, base.getZ() + 0.5, -90.0F, 0.0F);
    }

    private static void toWideView(ServerPlayer player, float pitch) {
        player.teleportTo(player.serverLevel(), base.getX() + 0.5, bottom + WIDE_VIEW_UP + 1.0, base.getZ() - WIDE_VIEW_BACK + 0.95, 0.0F, pitch);
    }

    private static void toBuildView(ServerPlayer player) {
        player.teleportTo(player.serverLevel(), base.getX() + 0.5, bottom + 1.0, base.getZ() - BUILD_VIEW_BACK + 0.95, 0.0F, 10.0F);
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

    private static DeathLogScreen deathLog(Minecraft minecraft) {
        if (!(minecraft.screen instanceof DeathLogScreen screen)) {
            throw new IllegalStateException("the death log is not open, screen is " + minecraft.screen);
        }
        return screen;
    }

    /** Every piece of chat text that does something when clicked, oldest first. */
    private static List<Style> chatLinks(Minecraft minecraft) {
        List<Style> links = new ArrayList<>();
        List<?> messages = new ArrayList<>((List<?>) readField(minecraft.gui.getChat(), "allMessages"));
        for (int i = messages.size() - 1; i >= 0; i--) {
            ((GuiMessage) messages.get(i)).content().visit((style, text) -> {
                if (style.getClickEvent() != null) {
                    links.add(style);
                }
                return java.util.Optional.empty();
            }, Style.EMPTY);
        }
        return links;
    }

    /** What the chat box holds right now, or a note that it is not open. */
    private static String chatBox(Minecraft minecraft) {
        if (!(minecraft.screen instanceof ChatScreen chat)) {
            return "(the chat is not open)";
        }
        return ((EditBox) readField(chat, "input")).getValue();
    }

    /** Moves the pointer over a link of the death log, or out of the way. */
    private static void pointAt(Minecraft minecraft, DeathLogScreen.Link link) {
        double scale = (double) minecraft.getWindow().getScreenWidth() / minecraft.getWindow().getGuiScaledWidth();
        writeField(minecraft.mouseHandler, "xpos", link == null ? 2.0 : (link.x() + link.width() / 2.0) * scale);
        writeField(minecraft.mouseHandler, "ypos", link == null ? 2.0 : (link.y() + link.height() / 2.0) * scale);
    }

    private static Object readField(Object target, String name) {
        try {
            Field field = findField(target.getClass(), name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot read " + name, e);
        }
    }

    private static void writeField(Object target, String name, double value) {
        try {
            Field field = findField(target.getClass(), name);
            field.setAccessible(true);
            field.setDouble(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot write " + name, e);
        }
    }

    private static Field findField(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException notHere) {
                // look in the parent class
            }
        }
        throw new NoSuchFieldException(name);
    }

    /**
     * Uses the held block on the chest the way a sneaking player's click does, aimed at a spot of
     * the chest's box: -1..1 across its width and depth, 0..1 up its height.
     */
    private static void buildOn(Minecraft minecraft, double across, double up, double deep) {
        for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (entity instanceof GraveEntity chest) {
                AABB box = chest.getBoundingBox();
                Vec3 spot = new Vec3(
                        (box.minX + box.maxX) / 2.0 + across * box.getXsize() / 2.0,
                        box.minY + up * box.getYsize(),
                        (box.minZ + box.maxZ) / 2.0 + deep * box.getZsize() / 2.0);
                minecraft.gameMode.interactAt(minecraft.player, chest, new EntityHitResult(chest, spot), InteractionHand.MAIN_HAND);
                return;
            }
        }
        throw new IllegalStateException("the client does not see the chest");
    }

    private static int stoneAround(ServerPlayer player) {
        BlockPos middle = BlockPos.containing(grave(player).home());
        int count = 0;
        for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-3, -3, -3), middle.offset(3, 5, 3))) {
            if (player.serverLevel().getBlockState(pos).is(Blocks.STONE)) {
                count++;
            }
        }
        return count;
    }

    private static boolean clearOfBlocks(GraveEntity grave) {
        return grave.level().noCollision(grave, grave.getBoundingBox().deflate(1.0E-4));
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
