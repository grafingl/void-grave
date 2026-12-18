package dev.grafingl.voidgrave.building;

import dev.grafingl.voidgrave.VoidGrave;
import dev.grafingl.voidgrave.grave.GraveEntity;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

/** Only the local point travels, never an arbitrary world coordinate or target block. */
public record BuildOnChestPayload(int entity, InteractionHand hand, float x, float y, float z) implements CustomPacketPayload {
    public static final Type<BuildOnChestPayload> TYPE = new Type<>(VoidGrave.id("build_on_chest"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BuildOnChestPayload> STREAM_CODEC = StreamCodec.of(
            (buf, hit) -> {
                buf.writeVarInt(hit.entity);
                buf.writeEnum(hit.hand);
                buf.writeFloat(hit.x);
                buf.writeFloat(hit.y);
                buf.writeFloat(hit.z);
            },
            buf -> new BuildOnChestPayload(buf.readVarInt(), buf.readEnum(InteractionHand.class),
                    buf.readFloat(), buf.readFloat(), buf.readFloat()));

    public static BuildOnChestPayload fromClick(GraveEntity chest, InteractionHand hand, Vec3 relative) {
        // Vanilla's INTERACT_AT Y includes the current animation lift. Remove it where the hit was observed.
        return new BuildOnChestPayload(chest.getId(), hand, (float) relative.x,
                (float) (relative.y - (chest.getBoundingBox().minY - chest.getY())), (float) relative.z);
    }

    public boolean place(ServerPlayer player) {
        if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)
                || Math.abs(x) > GraveEntity.WIDTH / 2 + 0.15 || Math.abs(z) > GraveEntity.WIDTH / 2 + 0.15
                || y < -0.15 || y > GraveEntity.HEIGHT + 0.15) return false;
        if (!(player.serverLevel().getEntity(entity) instanceof GraveEntity chest)) return false;
        return chest.consumeBuildClick(player, hand, x, z) && ChestBuilding.place(chest, player, hand, new Vec3(x, y, z));
    }

    @Override public Type<BuildOnChestPayload> type() { return TYPE; }
}
