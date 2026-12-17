package dev.grafingl.voidgrave.grave;

import dev.grafingl.voidgrave.GraveConfig;
import dev.grafingl.voidgrave.ModContent;
import dev.grafingl.voidgrave.client.GraveEffects;
import dev.grafingl.voidgrave.menu.GraveMenu;
import java.util.HashSet;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The grave in the world, shown as a small chest hanging from a balloon. It holds the items, stays
 * where it was placed and cannot be damaged or moved. All motion the player sees (rise, hover,
 * swing, lid, fading) is drawn on the client from a few synced values.
 */
public class GraveEntity extends Entity {
    public static final float WIDTH = 1.0F;
    public static final float HEIGHT = 2.6F;
    /** Just above the balloon when the hover is at its highest. */
    public static final float NAME_TAG_HEIGHT = 4.05F;

    private static final int DATA_VERSION = 1;
    private static final long NOT_STARTED = -1L;
    private static final double WAKE_DISTANCE = 48.0;
    /** Entity event: items were just taken out, show the burst. */
    public static final byte EVENT_ITEMS_TAKEN = 70;

    private static final EntityDataAccessor<String> OWNER_NAME = SynchedEntityData.defineId(GraveEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> RISE_DISTANCE = SynchedEntityData.defineId(GraveEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Long> RISE_START = SynchedEntityData.defineId(GraveEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> DISSOLVE_START = SynchedEntityData.defineId(GraveEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Boolean> LID_OPEN = SynchedEntityData.defineId(GraveEntity.class, EntityDataSerializers.BOOLEAN);

    private final GraveInventory contents = new GraveInventory();
    private final Set<ServerPlayer> viewers = new HashSet<>();
    @Nullable
    private UUID ownerId;
    private Vec3 deathPosition = Vec3.ZERO;
    private String deathDimension = "";
    private long createdAt;
    private int selectedSlot = -1;
    private boolean settled;
    private boolean contentsChanged = true;
    private boolean arrivalShown;
    private float lidOpen;
    private float lidOpenBefore;

    public GraveEntity(EntityType<? extends GraveEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.contents.setChangeListener(() -> this.contentsChanged = true);
    }

    public static AABB boundsAt(Vec3 position) {
        double half = WIDTH / 2.0;
        return new AABB(position.x - half, position.y, position.z - half, position.x + half, position.y + HEIGHT, position.z + half);
    }

    /** Fills in who died and where. Called once, before the grave is added to the world. */
    public void setUp(ServerPlayer owner, Vec3 deathPosition, int selectedSlot) {
        this.ownerId = owner.getUUID();
        this.entityData.set(OWNER_NAME, owner.getScoreboardName());
        this.entityData.set(RISE_DISTANCE, (float) GraveConfig.voidRiseBlocks());
        this.deathPosition = deathPosition;
        this.deathDimension = owner.level().dimension().location().toString();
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

    public boolean isDissolving() {
        return this.entityData.get(DISSOLVE_START) != NOT_STARTED;
    }

    public float riseDistance() {
        return this.entityData.get(RISE_DISTANCE);
    }

    /** Ticks since the grave started to rise, or a negative number while it still waits below. */
    public float ticksSinceRise(float partialTick) {
        long start = this.entityData.get(RISE_START);
        return start == NOT_STARTED ? -1.0F : (float) (this.level().getGameTime() - start) + partialTick;
    }

    /** Ticks since the emptied grave started to fade, or a negative number if it has not. */
    public float ticksSinceDissolve(float partialTick) {
        long start = this.entityData.get(DISSOLVE_START);
        return start == NOT_STARTED ? -1.0F : (float) (this.level().getGameTime() - start) + partialTick;
    }

    /** Client only: true once the arrival burst has been shown, so it plays a single time. */
    public boolean markArrivalShown() {
        boolean first = !this.arrivalShown;
        this.arrivalShown = true;
        return first;
    }

    /** Client only: how far the lid is open, 0..1, smoothed between ticks. */
    public float lidOpen(float partialTick) {
        return this.lidOpenBefore + (this.lidOpen - this.lidOpenBefore) * partialTick;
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
        builder.define(DISSOLVE_START, NOT_STARTED);
        builder.define(LID_OPEN, false);
    }

    @Override
    public void tick() {
        if (this.level().isClientSide) {
            this.lidOpenBefore = this.lidOpen;
            float target = this.entityData.get(LID_OPEN) ? 1.0F : 0.0F;
            this.lidOpen += (target - this.lidOpen) * 0.25F;
            if (Math.abs(target - this.lidOpen) < 0.005F) {
                this.lidOpen = target;
            }
            GraveEffects.tick(this);
            return;
        }
        long now = this.level().getGameTime();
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
        } else if (!this.settled && now - riseStart >= GraveAnimation.RISE_TICKS) {
            this.settled = true;
            this.playSound(ModContent.SOUND_SETTLE.get(), 0.7F, 1.0F);
        }
        if (this.entityData.get(LID_OPEN)) {
            this.closeLidIfUnwatched();
        }
        if (this.contentsChanged) {
            this.contentsChanged = false;
            if (this.contents.isEmpty()) {
                if (this.isAnyViewerHoldingItems()) {
                    this.contentsChanged = true;
                } else {
                    this.startDissolve();
                }
            }
        }
    }

    private boolean isSomeoneNear() {
        for (Player player : this.level().players()) {
            if (player.isAlive() && !player.isSpectator() && player.distanceToSqr(this) < WAKE_DISTANCE * WAKE_DISTANCE) {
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

    private void startDissolve() {
        this.entityData.set(DISSOLVE_START, this.level().getGameTime());
        this.playSound(ModContent.SOUND_DISSOLVE.get(), 0.8F, 1.0F);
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

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_ITEMS_TAKEN) {
            GraveEffects.itemsTaken(this);
        } else {
            super.handleEntityEvent(id);
        }
    }

    @Override
    protected Component getTypeName() {
        String owner = this.getOwnerName();
        return owner.isEmpty() ? super.getTypeName() : Component.translatable("entity.voidgrave.grave.named", owner);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        AABB box = this.getBoundingBox().inflate(0.75, 0.25, 0.75).expandTowards(0.0, 1.5, 0.0);
        float sinceRise = this.ticksSinceRise(0.0F);
        if (sinceRise < GraveAnimation.RISE_TICKS) {
            return box.expandTowards(0.0, -this.riseDistance(), 0.0);
        }
        return box;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double range = 128.0 * getViewScale();
        return distance < range * range;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("DataVersion", DATA_VERSION);
        if (this.ownerId != null) {
            tag.putUUID("Owner", this.ownerId);
        }
        tag.putString("OwnerName", this.getOwnerName());
        tag.putString("DeathDimension", this.deathDimension);
        tag.putDouble("DeathX", this.deathPosition.x);
        tag.putDouble("DeathY", this.deathPosition.y);
        tag.putDouble("DeathZ", this.deathPosition.z);
        tag.putLong("CreatedAt", this.createdAt);
        tag.putInt("SelectedSlot", this.selectedSlot);
        tag.putFloat("RiseDistance", this.riseDistance());
        tag.putLong("RiseStart", this.entityData.get(RISE_START));
        tag.putBoolean("Settled", this.settled);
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
        this.createdAt = tag.getLong("CreatedAt");
        this.selectedSlot = tag.contains("SelectedSlot", Tag.TAG_INT) ? tag.getInt("SelectedSlot") : -1;
        this.entityData.set(RISE_DISTANCE, tag.getFloat("RiseDistance"));
        this.entityData.set(RISE_START, tag.contains("RiseStart", Tag.TAG_LONG) ? tag.getLong("RiseStart") : NOT_STARTED);
        this.settled = tag.getBoolean("Settled");
        this.contents.load(tag.getList("Items", Tag.TAG_COMPOUND), this.registryAccess());
        this.contentsChanged = true;
    }

    @Override
    public boolean isPickable() {
        return !this.isDissolving();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return true;
    }

    @Override
    public boolean ignoreExplosion(Explosion explosion) {
        return true;
    }

    @Override
    public void kill() {}

    @Override
    protected void onBelowWorld() {}

    @Override
    public void thunderHit(ServerLevel level, LightningBolt lightning) {}

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(Entity entity) {}

    @Override
    public void push(double x, double y, double z) {}

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE;
    }

    @Override
    public boolean canBeHitByProjectile() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        return true;
    }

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
