package dev.grafingl.voidgrave.grave;

import dev.grafingl.voidgrave.GraveConfig;
import dev.grafingl.voidgrave.ModContent;
import dev.grafingl.voidgrave.building.ChestBuilding;
import dev.grafingl.voidgrave.building.BuildOnChestPayload;
import dev.grafingl.voidgrave.client.GraveAim;
import dev.grafingl.voidgrave.client.GraveEffects;
import dev.grafingl.voidgrave.journal.ChestStatus;
import dev.grafingl.voidgrave.journal.DeathLog;
import dev.grafingl.voidgrave.menu.GraveMenu;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The grave in the world: a small chest hanging from a balloon. It holds the items and cannot be
 * destroyed, but it is a physical thing: hits, pushes and blasts knock it about, and it swings back
 * to the place where it settled.
 *
 * <p>The server owns everything that matters: the contents, where the chest and the balloon are,
 * what knocked them. Clients add what is only for the eye: the rope between the two, the gentle
 * turning, particles. The hover and the rise out of the void follow game time, so both sides know
 * where the chest is without a single packet while it is left alone.
 */
public class GraveEntity extends Entity {
    public static final float WIDTH = 0.8F;
    public static final float HEIGHT = 0.85F;
    public static final float BALLOON_WIDTH = 0.9F;
    public static final float PLACEMENT_WIDTH = Math.max(WIDTH, BALLOON_WIDTH);
    public static final float BALLOON_HEIGHT = 1.3F;
    /** Room the chest, the rope, the balloon and the hover take up above the resting place. */
    public static final double CLEARANCE = 3.6;

    /** Entity event: items were just taken out. */
    public static final byte EVENT_ITEMS_TAKEN = 70;
    /** Entity event: something hit the chest hard. */
    public static final byte EVENT_KNOCKED = 71;

    private static final int DATA_VERSION = 2;
    private static final long NOT_STARTED = -1L;
    private static final double WAKE_DISTANCE = 48.0;
    /** A chest that has been away from home this long stops caring about walls on its way back. */
    private static final int RESCUE_TICKS = 400;
    /** Entity.move() does nothing for a step whose length squared is not above this. */
    private static final double SMALLEST_MOVE_SQR = 1.0E-7;
    /** From the middle of the balloon down to the bottom of its hit box. */
    private static final double BALLOON_BOX_DROP = 0.75;

    private static final EntityDataAccessor<String> OWNER_NAME = SynchedEntityData.defineId(GraveEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> RISE_DISTANCE = SynchedEntityData.defineId(GraveEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Long> RISE_START = SynchedEntityData.defineId(GraveEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> BLOCKED_LIFT = SynchedEntityData.defineId(GraveEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Long> DISSOLVE_START = SynchedEntityData.defineId(GraveEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Boolean> LID_OPEN = SynchedEntityData.defineId(GraveEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Long> CREATED_TIME = SynchedEntityData.defineId(GraveEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> AGEING_TICKS = SynchedEntityData.defineId(GraveEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> BALLOON_X = SynchedEntityData.defineId(GraveEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> BALLOON_Y = SynchedEntityData.defineId(GraveEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> BALLOON_Z = SynchedEntityData.defineId(GraveEntity.class, EntityDataSerializers.FLOAT);

    private final GraveInventory contents = new GraveInventory();
    private final TetherPhysics physics = new TetherPhysics();
    private final BalloonPart balloon;
    private final PartEntity<?>[] parts;
    private final Set<ServerPlayer> viewers = new HashSet<>();
    private record BuildClick(InteractionHand hand, long tick, double x, double z) {}
    private final Map<UUID, BuildClick> buildClicks = new HashMap<>();
    @Nullable
    private UUID ownerId;
    @Nullable
    private Vec3 home;
    private Vec3 deathPosition = Vec3.ZERO;
    private String deathDimension = "";
    private long createdAt;
    private int selectedSlot = -1;
    private boolean settled;
    private boolean contentsChanged = true;
    private int ticksAway;
    /** How many items the chest held when it was made, or -1 until that has been counted. */
    private int itemsAtFirst = -1;
    private ChestStatus reportedStatus = ChestStatus.WAITING;
    /** The hover as it really is: the height the timing asks for, held back by blocks in the way. */
    private float liftNow;
    private float liftBefore;
    private boolean liftKnown;

    // What follows is only used where the chest is drawn.
    private final RopeSimulation rope = new RopeSimulation();
    private final ChestPose tickPose = new ChestPose();
    private final float[] balloonNow = {0.0F, (float) TetherPhysics.REST_HEIGHT, 0.0F};
    private final float[] balloonBefore = {0.0F, (float) TetherPhysics.REST_HEIGHT, 0.0F};
    @Nullable
    private Vec3 ropeOrigin;
    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private boolean arrivalShown;
    private float lidOpen;
    private float lidOpenBefore;
    private float nameShown;
    private float nameShownBefore;

    public GraveEntity(EntityType<? extends GraveEntity> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.blocksBuilding = true;
        this.balloon = new BalloonPart(this);
        this.parts = new PartEntity<?>[] {this.balloon};
        // The balloon's id must follow the chest's, on the server and on every client alike.
        this.setId(ENTITY_COUNTER.getAndAdd(this.parts.length + 1) + 1);
        this.contents.setChangeListener(() -> this.contentsChanged = true);
    }

    /** The conservative envelope of the chest, balloon and idle hover at a resting place. */
    public static AABB boundsAt(Vec3 position) {
        double half = PLACEMENT_WIDTH / 2.0;
        return new AABB(position.x - half, position.y - 0.5, position.z - half, position.x + half, position.y + CLEARANCE, position.z + half);
    }

    /**
     * Fills in who died and where. Called once, before the chest is added to the world.
     *
     * @param riseBlocks how far below its resting place the balloon starts to pull the chest up
     */
    public void setUp(ServerPlayer owner, Vec3 deathPosition, int selectedSlot, float riseBlocks) {
        setUp(owner.getUUID(), owner.getScoreboardName(), deathPosition, selectedSlot, riseBlocks);
    }

    /** Also used when a saved, deferred chest can finally be placed while its owner is offline. */
    public void setUp(UUID owner, String name, Vec3 deathPosition, int selectedSlot, float riseBlocks) {
        this.ownerId = owner;
        this.home = this.position();
        this.entityData.set(OWNER_NAME, name);
        // Trace backwards from the verified endpoint: never begin on the other side of a floor.
        double down = Entity.collideBoundingBox(this, new Vec3(0, -riseBlocks, 0), boundsAt(this.position()), this.level(), List.of()).y;
        float allowed = (float) Math.max(0, -down);
        if (allowed > -down) allowed = Math.nextDown(allowed);
        this.entityData.set(RISE_DISTANCE, Math.max(0, allowed));
        this.liftKnown = true;
        this.liftBefore = this.liftNow = -this.riseDistance();
        this.refreshBoxes(0, (float) TetherPhysics.REST_HEIGHT, 0);
        this.entityData.set(CREATED_TIME, this.level().getGameTime());
        this.entityData.set(AGEING_TICKS, GraveConfig.ageingTicks());
        this.deathPosition = deathPosition;
        this.deathDimension = this.level().dimension().location().toString();
        this.createdAt = System.currentTimeMillis();
        this.selectedSlot = selectedSlot;
    }

    public GraveInventory contents() {
        return this.contents;
    }

    public String getOwnerName() {
        return this.entityData.get(OWNER_NAME);
    }

    public boolean isOwner(Player player) {
        return player.getUUID().equals(this.ownerId);
    }

    /** Hotbar slot the owner had selected when dying, or -1 if unknown. */
    public int selectedSlot() {
        return this.selectedSlot;
    }

    /** The place the chest settled at and always returns to. */
    public Vec3 home() {
        return this.home == null ? this.position() : this.home;
    }

    public BalloonPart balloonPart() {
        return this.balloon;
    }

    public boolean isDissolving() {
        return this.entityData.get(DISSOLVE_START) != NOT_STARTED;
    }

    public float riseDistance() {
        return this.entityData.get(RISE_DISTANCE);
    }

    /** How many ticks this chest's rise takes; it depends on how far the chest has to come. */
    public int riseTicks() {
        return GraveAnimation.riseTicks(this.riseDistance());
    }

    /** Ticks since the chest started to rise, or a negative number while it still waits below. */
    public float ticksSinceRise(float partialTick) {
        long start = this.entityData.get(RISE_START);
        return start == NOT_STARTED ? -1.0F : (float) (this.level().getGameTime() - start) + partialTick;
    }

    /** Ticks since the emptied chest started to fade, or a negative number if it has not. */
    public float ticksSinceDissolve(float partialTick) {
        long start = this.entityData.get(DISSOLVE_START);
        return start == NOT_STARTED ? -1.0F : (float) (this.level().getGameTime() - start) + partialTick;
    }

    /** How far above its position the chest is drawn because of the hover or the rise. */
    public float lift(float partialTick) {
        return this.liftKnown ? Mth.lerp(partialTick, this.liftBefore, this.liftNow) : this.wantedLift();
    }

    /** How far above its position the chest is at this tick. Its hit box sits there. */
    public float currentLift() {
        return this.liftKnown ? this.liftNow : this.wantedLift();
    }

    private float wantedLift() {
        return GraveAnimation.lift(this.ticksSinceRise(0.0F), this.level().getGameTime(), this.riseDistance());
    }

    /**
     * Follows the hover, but not into blocks: where something was built above or below, the chest
     * stops against it and waits for the hover to come back.
     */
    private void updateLift() {
        float wanted = this.wantedLift();
        this.liftBefore = this.liftKnown ? this.liftNow : wanted;
        float correction = this.entityData.get(BLOCKED_LIFT);
        if (this.level().isClientSide && Float.isFinite(correction)) {
            this.liftNow = correction;
        } else if (!this.liftKnown) {
            this.liftNow = wanted;
        } else {
            double step = wanted - this.liftNow;
            if (Math.abs(step) > 1.0E-6) {
                Vec3 movement = new Vec3(0.0, step, 0.0);
                AABB body = super.makeBoundingBox().move(0.0, this.liftNow, 0.0);
                // The balloon shares the lift, even when its own spring is resting.
                AABB envelope = balloonBoxAt(this.getX() + this.entityData.get(BALLOON_X),
                        this.getY() + this.liftNow + this.entityData.get(BALLOON_Y),
                        this.getZ() + this.entityData.get(BALLOON_Z));
                double bodyStep = Entity.collideBoundingBox(this, movement, body, this.level(), List.of()).y;
                double balloonStep = Entity.collideBoundingBox(this, movement, envelope, this.level(), List.of()).y;
                this.liftNow += (float) (Math.abs(bodyStep) <= Math.abs(balloonStep) ? bodyStep : balloonStep);
            }
        }
        if (!this.level().isClientSide) {
            this.entityData.set(BLOCKED_LIFT, Math.abs(wanted - this.liftNow) > 1.0E-5F ? this.liftNow : Float.NaN);
        }
        this.liftKnown = true;
    }

    /** The space the chest takes up when it rests at home, in the middle of its hover. */
    public AABB restingBox() {
        Vec3 home = this.home();
        double half = WIDTH / 2.0;
        return new AABB(home.x - half, home.y, home.z - half, home.x + half, home.y + HEIGHT, home.z + half);
    }

    /** Game time at which the chest was made; its age and its darkening are counted from here. */
    public long createdGameTime() {
        return this.entityData.get(CREATED_TIME);
    }

    /** Ticks of game time until the chest is as dark as it gets, or 0 if it does not age. */
    public int ageingTicks() {
        return this.entityData.get(AGEING_TICKS);
    }

    @Nullable
    public UUID ownerId() {
        return this.ownerId;
    }

    /** How aged the chest looks, 0 for new to 1 for as dark as it gets. */
    public float ageing() {
        return GraveAnimation.ageing(this.entityData.get(CREATED_TIME), this.level().getGameTime(), this.entityData.get(AGEING_TICKS));
    }

    public void addViewer(ServerPlayer player) {
        this.viewers.add(player);
        this.entityData.set(LID_OPEN, true);
    }

    public void removeViewer(ServerPlayer player) {
        this.viewers.remove(player);
        this.contentsChanged = true;
        this.closeLidIfUnwatched();
    }

    /** Tells nearby clients that items were just taken out. */
    public void showItemsTaken() {
        this.level().broadcastEntityEvent(this, EVENT_ITEMS_TAKEN);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER_NAME, "");
        builder.define(RISE_DISTANCE, 0.0F);
        builder.define(RISE_START, NOT_STARTED);
        builder.define(BLOCKED_LIFT, Float.NaN);
        builder.define(DISSOLVE_START, NOT_STARTED);
        builder.define(LID_OPEN, false);
        builder.define(CREATED_TIME, 0L);
        builder.define(AGEING_TICKS, 0);
        builder.define(BALLOON_X, 0.0F);
        builder.define(BALLOON_Y, (float) TetherPhysics.REST_HEIGHT);
        builder.define(BALLOON_Z, 0.0F);
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return this.parts;
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        if (this.parts != null) {
            for (int i = 0; i < this.parts.length; i++) {
                this.parts[i].setId(id + i + 1);
            }
        }
    }

    /** The hit box follows the hover and the rise, so aiming and hitting match what is seen. */
    @Override
    protected AABB makeBoundingBox() {
        return super.makeBoundingBox().move(0.0, this.currentLift(), 0.0);
    }

    @Override
    public void tick() {
        if (this.level().isClientSide) {
            this.tickClient();
        } else {
            this.tickServer();
        }
    }

    // ---------------------------------------------------------------- server

    private void tickServer() {
        if (this.home == null) {
            this.home = this.position();
        }
        this.updateLift();
        // The hit box takes the new height before anything moves the chest sideways, so that a
        // sideways move is checked against where the chest really is.
        this.setBoundingBox(this.makeBoundingBox());
        long now = this.level().getGameTime();
        if (!this.buildClicks.isEmpty()) this.buildClicks.values().removeIf(click -> now - click.tick() > 10);
        long dissolveStart = this.entityData.get(DISSOLVE_START);
        if (dissolveStart != NOT_STARTED) {
            if (now - dissolveStart >= GraveAnimation.DISSOLVE_TICKS) {
                this.discard();
            }
            return;
        }
        long riseStart = this.entityData.get(RISE_START);
        if (riseStart == NOT_STARTED) {
            if ((this.tickCount & 7) == 0 && this.isSomeoneNear()) {
                this.startRise();
            }
        } else {
            if (!this.settled && now - riseStart >= this.riseTicks()) {
                this.settled = true;
                this.playSound(ModContent.SOUND_SETTLE.get(), 0.7F, 1.0F);
            }
            this.tickPhysics();
        }
        this.refreshBoxes((float) this.physics.balloonOffsetX(), (float) this.physics.balloonOffsetY(), (float) this.physics.balloonOffsetZ());

        if (this.entityData.get(LID_OPEN)) {
            this.closeLidIfUnwatched();
        }
        if (this.contentsChanged) {
            this.contentsChanged = false;
            int items = this.contents.countItems();
            if (this.itemsAtFirst < 0) {
                this.itemsAtFirst = items;
            }
            this.report(items < this.itemsAtFirst ? ChestStatus.PARTIAL : ChestStatus.WAITING);
            if (this.contents.isEmpty()) {
                if (this.isAnyViewerHoldingItems()) {
                    this.contentsChanged = true;
                } else {
                    this.startDissolve();
                }
            }
        }
    }

    /**
     * Moves the chest and the balloon. Anything that set this entity in motion in the usual way
     * (a blast, a fishing rod, another mod) is picked up here and handed to the physics, as is
     * anything that simply put the chest somewhere else (a piston, a teleport).
     */
    private void tickPhysics() {
        Vec3 home = this.home();
        Vec3 motion = this.getDeltaMovement();
        if (motion.lengthSqr() > 1.0E-8) {
            this.physics.pushChest(motion.x, motion.y, motion.z);
            this.setDeltaMovement(Vec3.ZERO);
        }
        Vec3 offset = this.position().subtract(home);
        if (Math.abs(offset.x - this.physics.chestX()) + Math.abs(offset.y - this.physics.chestY()) + Math.abs(offset.z - this.physics.chestZ()) > 1.0E-6) {
            this.physics.placeChest(offset.x, offset.y, offset.z);
        }
        if (this.physics.isResting()) {
            this.ticksAway = 0;
            this.noPhysics = false;
            return;
        }

        this.physics.accelerate();
        Vec3 wanted = new Vec3(this.physics.chestVx(), this.physics.chestVy(), this.physics.chestVz());
        Vec3 before = this.position();
        this.noPhysics = this.ticksAway > RESCUE_TICKS;
        if (!this.noPhysics && wanted.lengthSqr() <= SMALLEST_MOVE_SQR) {
            // The game drops moves this small, which would leave the chest a hair's breadth from
            // home for good. The last creep home is done here, still not into blocks.
            if (this.level().noCollision(this, this.getBoundingBox().move(wanted))) {
                this.setPos(before.add(wanted));
            }
        } else {
            this.move(MoverType.SELF, wanted);
        }
        this.setDeltaMovement(Vec3.ZERO);
        Vec3 moved = this.position().subtract(before);
        this.physics.chestMoved(moved.x, moved.y, moved.z,
                Math.abs(moved.x - wanted.x) > 1.0E-6, Math.abs(moved.y - wanted.y) > 1.0E-6, Math.abs(moved.z - wanted.z) > 1.0E-6);

        AABB balloonBox = balloonBoxAt(this.getX() + this.physics.balloonOffsetX(),
                this.getY() + this.currentLift() + this.physics.balloonOffsetY(), this.getZ() + this.physics.balloonOffsetZ());
        this.physics.advanceBalloon((dx, dy, dz) -> {
            Vec3 delta = new Vec3(dx, dy, dz);
            Vec3 allowed = Entity.collideBoundingBox(this, delta, balloonBox, this.level(), List.of());
            return allowed.distanceToSqr(delta) < 1.0E-12;
        });

        if (this.physics.isResting()) {
            // The last hair's breadth home is not a move that could bump into anything: the hover
            // gives way by the same amount, so the chest stays where it is and the hover catches up.
            this.liftNow += (float) (this.getY() - home.y);
            this.setPos(home);
            this.ticksAway = 0;
            this.noPhysics = false;
        } else {
            this.ticksAway = this.position().distanceToSqr(home) > 1.0 ? this.ticksAway + 1 : 0;
        }
        this.entityData.set(BALLOON_X, (float) this.physics.balloonOffsetX());
        this.entityData.set(BALLOON_Y, (float) this.physics.balloonOffsetY());
        this.entityData.set(BALLOON_Z, (float) this.physics.balloonOffsetZ());
    }

    /** Puts both hit boxes where the chest and the balloon are at this moment. */
    private void refreshBoxes(float balloonX, float balloonY, float balloonZ) {
        this.setBoundingBox(this.makeBoundingBox());
        this.balloon.placeAt(this.getX() + balloonX, this.getY() + this.currentLift() + balloonY - BALLOON_BOX_DROP, this.getZ() + balloonZ);
    }

    private static AABB balloonBoxAt(double x, double y, double z) {
        double half = BALLOON_WIDTH / 2.0;
        return new AABB(x - half, y - BALLOON_BOX_DROP, z - half, x + half, y - BALLOON_BOX_DROP + BALLOON_HEIGHT, z + half);
    }

    private boolean canBeKnocked() {
        return !this.level().isClientSide && !this.isDissolving() && this.entityData.get(RISE_START) != NOT_STARTED;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return this.knock(false, source, amount);
    }

    boolean hurtBalloon(DamageSource source, float amount) {
        return this.knock(true, source, amount);
    }

    /**
     * Nothing damages the chest; a hit only shoves it. How hard and which way depends on what hit
     * it, and whether the chest or the balloon takes the shove depends on which of the two was hit.
     */
    private boolean knock(boolean onBalloon, DamageSource source, float amount) {
        if (!this.canBeKnocked()) {
            return false;
        }
        if (source.is(DamageTypeTags.IS_EXPLOSION)) {
            // The blast itself throws the chest; the balloon, being light, gets a shove of its own.
            Vec3 from = source.getSourcePosition();
            if (from != null) {
                Vec3 away = this.balloon.getBoundingBox().getCenter().subtract(from);
                double distance = away.length();
                if (distance > 1.0E-3) {
                    double strength = Mth.clamp(4.0 / (distance + 1.0), 0.3, 2.0);
                    this.physics.pushBalloon(away.x / distance * strength, away.y / distance * strength, away.z / distance * strength);
                }
            }
            this.level().broadcastEntityEvent(this, EVENT_KNOCKED);
            return true;
        }

        Entity direct = source.getDirectEntity();
        Vec3 direction;
        double strength;
        if (direct instanceof LivingEntity) {
            Vec3 look = direct.getLookAngle();
            direction = new Vec3(look.x, look.y * 0.6 + 0.12, look.z);
            strength = Mth.clamp(0.35 + amount * 0.05, 0.35, 0.95);
        } else if (direct != null) {
            Vec3 flight = direct.getDeltaMovement();
            direction = flight;
            strength = Mth.clamp(flight.length() * 0.25, 0.15, 1.0);
        } else {
            Vec3 from = source.getSourcePosition();
            if (from == null) {
                return false;
            }
            direction = this.getBoundingBox().getCenter().subtract(from);
            strength = Mth.clamp(0.2 + amount * 0.04, 0.2, 0.8);
        }
        double length = direction.length();
        if (length < 1.0E-4) {
            return false;
        }
        Vec3 shove = direction.scale(strength / length);
        if (onBalloon) {
            this.physics.pushBalloon(shove.x * 2.2, shove.y * 2.2, shove.z * 2.2);
            this.playSound(ModContent.SOUND_BALLOON_HIT.get(), 0.7F, 0.9F + this.random.nextFloat() * 0.3F);
        } else {
            this.physics.pushChest(shove.x, shove.y, shove.z);
            this.playSound(ModContent.SOUND_CHEST_HIT.get(), 0.8F, 0.9F + this.random.nextFloat() * 0.2F);
        }
        if (strength > 0.6) {
            this.level().broadcastEntityEvent(this, EVENT_KNOCKED);
        }
        return true;
    }

    @Override
    public void push(double x, double y, double z) {
        if (this.canBeKnocked()) {
            this.physics.pushChest(x, y, z);
        }
    }

    private boolean isSomeoneNear() {
        for (Player player : this.level().players()) {
            if (player.isAlive() && !player.isSpectator() && (player.distanceToSqr(this) < WAKE_DISTANCE * WAKE_DISTANCE
                    || this.getBoundingBox().distanceToSqr(player.getEyePosition()) < WAKE_DISTANCE * WAKE_DISTANCE)) {
                return true;
            }
        }
        return false;
    }

    private void closeLidIfUnwatched() {
        this.viewers.removeIf(viewer -> viewer.isRemoved() || viewer.hasDisconnected());
        if (this.viewers.isEmpty() && this.entityData.get(LID_OPEN) && !this.isDissolving()) {
            this.entityData.set(LID_OPEN, false);
            this.playSound(ModContent.SOUND_CLOSE.get(), 0.5F, 1.0F);
        }
    }

    private boolean isAnyViewerHoldingItems() {
        for (ServerPlayer viewer : this.viewers) {
            if (!viewer.containerMenu.getCarried().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private void startRise() {
        this.entityData.set(RISE_START, this.level().getGameTime());
        this.playSound(ModContent.SOUND_INFLATE.get(), 0.8F, 1.0F);
        this.playSound(ModContent.SOUND_RISE.get(), 0.6F, 1.0F);
    }

    /** Tells the owner's death log what has become of the chest, if that has changed. */
    private void report(ChestStatus status) {
        if (status != this.reportedStatus && this.ownerId != null && this.level() instanceof ServerLevel level) {
            this.reportedStatus = status;
            DeathLog.chestChanged(level.getServer(), this.ownerId, this.getUUID(), status);
        }
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        if (reason.shouldDestroy() && !this.isDissolving()) {
            this.report(ChestStatus.MISSING);
        }
        super.remove(reason);
    }

    private void startDissolve() {
        this.report(ChestStatus.RETURNED);
        this.entityData.set(DISSOLVE_START, this.level().getGameTime());
        this.playSound(ModContent.SOUND_DISSOLVE.get(), 0.8F, 1.0F);
    }

    /** Sneaking with a block in hand builds off the side that was aimed at instead of opening the chest. */
    @Override
    public InteractionResult interactAt(Player player, Vec3 aimedAt, InteractionHand hand) {
        if (!this.isPickable() || !ChestBuilding.wantsToBuild(player, hand)) {
            return InteractionResult.PASS;
        }
        if (this.level().isClientSide) {
            PacketDistributor.sendToServer(BuildOnChestPayload.fromClick(this, hand, aimedAt));
        } else if (player instanceof ServerPlayer serverPlayer) {
            // Vanilla dispatched the real click and NeoForge's server-side interact hook permitted it.
            this.buildClicks.put(serverPlayer.getUUID(), new BuildClick(hand, this.level().getGameTime(), aimedAt.x, aimedAt.z));
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide);
    }

    /** A local hit may complete only its own recent, unconsumed vanilla interact-at. */
    public boolean consumeBuildClick(ServerPlayer player, InteractionHand hand, float x, float z) {
        BuildClick click = this.buildClicks.remove(player.getUUID());
        return click != null && click.hand() == hand && this.level().getGameTime() - click.tick() <= 10
                && Math.abs(click.x() - x) < 1e-4 && Math.abs(click.z() - z) < 1e-4;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (this.isDissolving()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            if (this.entityData.get(RISE_START) == NOT_STARTED) {
                this.startRise();
            }
            serverPlayer.openMenu(
                    new SimpleMenuProvider((containerId, inventory, opener) -> new GraveMenu(containerId, inventory, this),
                            Component.translatable("container.voidgrave.grave")),
                    buffer -> buffer.writeUtf(this.getOwnerName()));
            this.playSound(ModContent.SOUND_OPEN.get(), 0.5F, 1.0F);
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide);
    }

    // ---------------------------------------------------------------- client

    private void tickClient() {
        if (this.lerpSteps > 0) {
            this.lerpPositionAndRotationStep(this.lerpSteps, this.lerpX, this.lerpY, this.lerpZ, this.getYRot(), this.getXRot());
            this.lerpSteps--;
        }
        this.updateLift();
        this.balloonBefore[0] = this.balloonNow[0];
        this.balloonBefore[1] = this.balloonNow[1];
        this.balloonBefore[2] = this.balloonNow[2];
        this.balloonNow[0] += (this.entityData.get(BALLOON_X) - this.balloonNow[0]) * 0.6F;
        this.balloonNow[1] += (this.entityData.get(BALLOON_Y) - this.balloonNow[1]) * 0.6F;
        this.balloonNow[2] += (this.entityData.get(BALLOON_Z) - this.balloonNow[2]) * 0.6F;
        this.refreshBoxes(this.balloonNow[0], this.balloonNow[1], this.balloonNow[2]);

        this.lidOpenBefore = this.lidOpen;
        float lidTarget = this.entityData.get(LID_OPEN) ? 1.0F : 0.0F;
        this.lidOpen += (lidTarget - this.lidOpen) * 0.25F;
        if (Math.abs(lidTarget - this.lidOpen) < 0.005F) {
            this.lidOpen = lidTarget;
        }

        // The rope lives in a frame that does not move with the chest, so a moving chest drags it.
        if (this.ropeOrigin == null) {
            this.ropeOrigin = this.position();
        }
        this.pose(this.tickPose, 1.0F);
        float shiftX = (float) (this.getX() - this.ropeOrigin.x);
        float shiftY = (float) (this.getY() - this.ropeOrigin.y);
        float shiftZ = (float) (this.getZ() - this.ropeOrigin.z);
        this.rope.step(shiftX + this.tickPose.ringX, shiftY + this.tickPose.ringY, shiftZ + this.tickPose.ringZ,
                shiftX + this.tickPose.knotX, shiftY + this.tickPose.knotY, shiftZ + this.tickPose.knotZ);

        this.nameShownBefore = this.nameShown;
        this.nameShown = Mth.clamp(this.nameShown + (GraveAim.isAimedAt(this) ? 0.34F : -0.34F), 0.0F, 1.0F);
        GraveEffects.tick(this);
    }

    /** Works out where every part is at this moment of this tick. */
    public void pose(ChestPose pose, float partialTick) {
        float age = this.tickCount + partialTick - 1.0F;
        float sinceRise = this.ticksSinceRise(partialTick);
        float fade = GraveAnimation.dissolve(Math.max(0.0F, this.ticksSinceDissolve(partialTick)));
        float calm = GraveAnimation.riseProgress(sinceRise, this.riseDistance());
        pose.set(this.lift(partialTick) + GraveAnimation.floatAway(fade),
                GraveAnimation.yawDegrees(age),
                GraveAnimation.lidAngle(this.lidOpen(partialTick)),
                GraveAnimation.materialize(sinceRise),
                Mth.lerp(partialTick, this.balloonBefore[0], this.balloonNow[0]) + GraveAnimation.breezeX(age) * calm,
                Mth.lerp(partialTick, this.balloonBefore[1], this.balloonNow[1]),
                Mth.lerp(partialTick, this.balloonBefore[2], this.balloonNow[2]) + GraveAnimation.breezeZ(age) * calm);
    }

    public RopeSimulation rope() {
        return this.rope;
    }

    /** Where the rope's own frame sits, or null before the first tick. */
    @Nullable
    public Vec3 ropeOrigin() {
        return this.ropeOrigin;
    }

    /** How far the lid is open, 0..1, smoothed between ticks. */
    public float lidOpen(float partialTick) {
        return this.lidOpenBefore + (this.lidOpen - this.lidOpenBefore) * partialTick;
    }

    /** How visible the owner's name is, 0..1, smoothed between ticks. */
    public float nameShown(float partialTick) {
        return this.nameShownBefore + (this.nameShown - this.nameShownBefore) * partialTick;
    }

    /** True once the arrival burst has been shown, so it plays a single time. */
    public boolean markArrivalShown() {
        boolean first = !this.arrivalShown;
        this.arrivalShown = true;
        return first;
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        this.lerpX = x;
        this.lerpY = y;
        this.lerpZ = z;
        this.lerpSteps = steps;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_ITEMS_TAKEN) {
            GraveEffects.itemsTaken(this);
        } else if (id == EVENT_KNOCKED) {
            GraveEffects.knocked(this);
        } else {
            super.handleEntityEvent(id);
        }
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        AABB box = this.getBoundingBox().minmax(this.balloon.getBoundingBox()).inflate(1.0, 0.75, 1.0).expandTowards(0.0, 2.5, 0.0);
        if (this.ticksSinceRise(0.0F) < 0.0F) {
            return box.expandTowards(0.0, this.riseDistance(), 0.0);
        }
        return box;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double range = 128.0 * getViewScale();
        return distance < range * range;
    }

    // ---------------------------------------------------------------- both sides

    @Override
    protected Component getTypeName() {
        String owner = this.getOwnerName();
        return owner.isEmpty() ? super.getTypeName() : Component.translatable("entity.voidgrave.grave.named", owner);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        Vec3 home = this.home();
        tag.putInt("DataVersion", DATA_VERSION);
        if (this.ownerId != null) {
            tag.putUUID("Owner", this.ownerId);
        }
        tag.putString("OwnerName", this.getOwnerName());
        tag.putString("DeathDimension", this.deathDimension);
        tag.putDouble("DeathX", this.deathPosition.x);
        tag.putDouble("DeathY", this.deathPosition.y);
        tag.putDouble("DeathZ", this.deathPosition.z);
        tag.putDouble("HomeX", home.x);
        tag.putDouble("HomeY", home.y);
        tag.putDouble("HomeZ", home.z);
        tag.putLong("CreatedAt", this.createdAt);
        tag.putLong("CreatedGameTime", this.entityData.get(CREATED_TIME));
        tag.putInt("AgeingTicks", this.entityData.get(AGEING_TICKS));
        tag.putInt("SelectedSlot", this.selectedSlot);
        tag.putFloat("RiseDistance", this.riseDistance());
        tag.putLong("RiseStart", this.entityData.get(RISE_START));
        tag.putLong("DissolveStart", this.entityData.get(DISSOLVE_START));
        if (this.liftKnown) tag.putFloat("ActualLift", this.liftNow);
        tag.putBoolean("Settled", this.settled);
        tag.putInt("ItemsAtFirst", this.itemsAtFirst);
        tag.putString("Status", this.reportedStatus.name());
        tag.put("Items", this.contents.save(this.registryAccess()));
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) {
            this.ownerId = tag.getUUID("Owner");
        }
        this.entityData.set(OWNER_NAME, tag.getString("OwnerName"));
        this.deathDimension = tag.getString("DeathDimension");
        this.deathPosition = new Vec3(tag.getDouble("DeathX"), tag.getDouble("DeathY"), tag.getDouble("DeathZ"));
        this.home = tag.contains("HomeX", Tag.TAG_DOUBLE)
                ? new Vec3(tag.getDouble("HomeX"), tag.getDouble("HomeY"), tag.getDouble("HomeZ")) : this.position();
        this.createdAt = tag.getLong("CreatedAt");
        this.entityData.set(CREATED_TIME, tag.contains("CreatedGameTime", Tag.TAG_LONG) ? tag.getLong("CreatedGameTime") : this.level().getGameTime());
        this.entityData.set(AGEING_TICKS, tag.contains("AgeingTicks", Tag.TAG_INT) ? tag.getInt("AgeingTicks") : GraveConfig.ageingTicks());
        this.selectedSlot = tag.contains("SelectedSlot", Tag.TAG_INT) ? tag.getInt("SelectedSlot") : -1;
        this.entityData.set(RISE_DISTANCE, tag.getFloat("RiseDistance"));
        this.entityData.set(RISE_START, tag.contains("RiseStart", Tag.TAG_LONG) ? tag.getLong("RiseStart") : NOT_STARTED);
        this.entityData.set(DISSOLVE_START, tag.contains("DissolveStart", Tag.TAG_LONG) ? tag.getLong("DissolveStart") : NOT_STARTED);
        this.liftKnown = tag.contains("ActualLift", Tag.TAG_FLOAT) && Float.isFinite(tag.getFloat("ActualLift"));
        if (this.liftKnown) this.liftBefore = this.liftNow = tag.getFloat("ActualLift");
        this.settled = tag.getBoolean("Settled");
        this.itemsAtFirst = tag.contains("ItemsAtFirst", Tag.TAG_INT) ? tag.getInt("ItemsAtFirst") : -1;
        this.reportedStatus = ChestStatus.byName(tag.getString("Status"), ChestStatus.WAITING);
        this.contents.load(tag.getList("Items", Tag.TAG_COMPOUND), this.registryAccess());
        this.contentsChanged = true;
    }

    @Override
    public boolean isPickable() {
        return !this.isDissolving() && this.entityData.get(RISE_START) != NOT_STARTED;
    }

    @Override
    public boolean isPushable() {
        return this.isPickable();
    }

    @Override
    protected Entity.MovementEmission getMovementEmission() {
        return Entity.MovementEmission.NONE;
    }

    @Override
    public void kill() {}

    @Override
    protected void onBelowWorld() {}

    @Override
    public void thunderHit(ServerLevel level, LightningBolt lightning) {}

    @Override
    public boolean canChangeDimensions(Level oldLevel, Level newLevel) {
        return false;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return false;
    }

    @Override
    public boolean startRiding(Entity vehicle, boolean force) {
        return false;
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }

    @Override
    public boolean canFreeze() {
        return false;
    }

    @Override
    public boolean displayFireAnimation() {
        return false;
    }
}
