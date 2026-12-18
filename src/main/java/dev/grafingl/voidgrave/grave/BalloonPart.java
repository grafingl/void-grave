package dev.grafingl.voidgrave.grave;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * The balloon as something that can be aimed at, hit and clicked on its own. It has no life of
 * its own: the chest moves it every tick and receives everything that happens to it.
 */
public final class BalloonPart extends PartEntity<GraveEntity> {
    private static final EntityDimensions SIZE = EntityDimensions.fixed(GraveEntity.BALLOON_WIDTH, GraveEntity.BALLOON_HEIGHT);

    private boolean positioned;

    BalloonPart(GraveEntity chest) {
        super(chest);
        this.noPhysics = true;
        this.refreshDimensions();
    }

    /** A multipart entity has no separate tick to snapshot its previous position for F3+B. */
    void placeAt(double x, double y, double z) {
        if (this.positioned) {
            this.setOldPosAndRot();
        }
        this.setPos(x, y, z);
        if (!this.positioned) {
            // The first frame should be at the balloon, not interpolated from the world origin.
            this.setOldPosAndRot();
            this.positioned = true;
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return SIZE;
    }

    @Override
    public boolean isPickable() {
        return this.getParent().isPickable();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return this.getParent().hurtBalloon(source, amount);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        return this.getParent().interact(player, hand);
    }

    @Override
    public boolean is(Entity entity) {
        return this == entity || this.getParent() == entity;
    }

    @Override
    public boolean ignoreExplosion(Explosion explosion) {
        return true;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
