package dev.grafingl.voidgrave.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.grafingl.voidgrave.VoidGrave;
import dev.grafingl.voidgrave.grave.ChestPose;
import dev.grafingl.voidgrave.grave.GraveAnimation;
import dev.grafingl.voidgrave.grave.GraveEntity;
import dev.grafingl.voidgrave.grave.RopeSimulation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Draws the balloon chest: the chest and the balloon each where the physics has them, the rope
 * between them, the ageing, the fading in and out, and the owner's name while it is aimed at.
 */
public final class GraveRenderer extends EntityRenderer<GraveEntity> {
    /** One texture per stage of ageing, from new to as dark as it gets. */
    private static final ResourceLocation[] STAGES = {
        VoidGrave.id("textures/entity/grave_0.png"), VoidGrave.id("textures/entity/grave_1.png"),
        VoidGrave.id("textures/entity/grave_2.png"), VoidGrave.id("textures/entity/grave_3.png"),
        VoidGrave.id("textures/entity/grave_4.png")
    };
    private static final ResourceLocation GLOW = VoidGrave.id("textures/entity/grave_glow.png");
    private static final int MIN_BLOCK_LIGHT = 7;
    private static final float PULSE_PERIOD = 120.0F;
    private static final float ROPE_HALF_WIDTH = 0.03F;
    /** The rope's strip in the texture: four columns, one per side, eight rows that repeat along it. */
    private static final float ROPE_U = 112.0F;
    private static final float ROPE_V = 12.0F;
    private static final int ROPE_ROWS = 8;
    private static final float NAME_HEIGHT = 1.0F;
    /** How far behind the letters their plate sits, in the label's own small units. */
    private static final float NAME_PLATE_DEPTH = -0.08F;

    private final GraveModel model;
    private final ChestPose pose = new ChestPose();
    private final float[] ringX = new float[4];
    private final float[] ringY = new float[4];
    private final float[] ringZ = new float[4];
    private final float[] lastRingX = new float[4];
    private final float[] lastRingY = new float[4];
    private final float[] lastRingZ = new float[4];

    public GraveRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new GraveModel(context.bakeLayer(GraveModel.LAYER));
        this.shadowRadius = 0.3F;
    }

    @Override
    public void render(GraveEntity grave, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        float sinceRise = grave.ticksSinceRise(partialTick);
        if (sinceRise < 0.0F) {
            return;
        }
        float appear = GraveAnimation.materialize(sinceRise);
        float fade = GraveAnimation.dissolve(Math.max(0.0F, grave.ticksSinceDissolve(partialTick)));
        float alpha = appear * (1.0F - fade);
        if (alpha <= 0.01F) {
            return;
        }
        grave.pose(this.pose, partialTick);

        // The look slides from one stage of ageing to the next: the older stage is drawn over the newer one.
        float ageing = grave.ageing() * (STAGES.length - 1);
        int stage = Math.min((int) ageing, STAGES.length - 2);
        float older = ageing - stage;
        ResourceLocation texture = STAGES[stage];
        ResourceLocation olderTexture = STAGES[stage + 1];

        int light = LightTexture.pack(Math.max(LightTexture.block(packedLight), MIN_BLOCK_LIGHT), LightTexture.sky(packedLight));
        int color = FastColor.ARGB32.colorFromFloat(alpha, 1.0F, 1.0F, 1.0F);
        int olderColor = FastColor.ARGB32.colorFromFloat(alpha * older, 1.0F, 1.0F, 1.0F);
        RenderType solid = alpha >= 1.0F ? RenderType.entityCutoutNoCull(texture) : RenderType.entityTranslucent(texture);
        boolean drawOlder = older * alpha > 0.02F;
        float age = grave.tickCount + partialTick;

        poseStack.pushPose();
        poseStack.translate(0.0F, this.pose.pivotY, 0.0F);
        poseStack.mulPose(Axis.XP.rotation(this.pose.chestRotX));
        poseStack.mulPose(Axis.ZP.rotation(this.pose.chestRotZ));
        poseStack.mulPose(Axis.YP.rotation(this.pose.chestYaw));
        float chestScale = 0.6F + 0.4F * appear;
        poseStack.scale(-chestScale, -chestScale, chestScale);
        this.model.renderChest(poseStack, buffers.getBuffer(solid), light, OverlayTexture.NO_OVERLAY, color, this.pose.lidAngle);
        if (drawOlder) {
            this.model.renderChest(poseStack, buffers.getBuffer(RenderType.entityTranslucent(olderTexture)), light, OverlayTexture.NO_OVERLAY, olderColor, this.pose.lidAngle);
        }
        float glow = Mth.clamp((glowStrength(age) * alpha + fade * (1.0F - fade) * 2.0F) * (1.0F - 0.6F * grave.ageing()), 0.0F, 1.0F);
        this.model.renderChest(poseStack, buffers.getBuffer(RenderType.eyes(GLOW)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                FastColor.ARGB32.colorFromFloat(1.0F, glow, glow, glow), this.pose.lidAngle);
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.translate(this.pose.balloonX, this.pose.balloonY, this.pose.balloonZ);
        poseStack.mulPose(Axis.XP.rotation(this.pose.balloonRotX));
        poseStack.mulPose(Axis.ZP.rotation(this.pose.balloonRotZ));
        poseStack.scale(-this.pose.balloonScale, -this.pose.balloonScale, this.pose.balloonScale);
        this.model.renderBalloon(poseStack, buffers.getBuffer(solid), light, OverlayTexture.NO_OVERLAY, color);
        if (drawOlder) {
            this.model.renderBalloon(poseStack, buffers.getBuffer(RenderType.entityTranslucent(olderTexture)), light, OverlayTexture.NO_OVERLAY, olderColor);
        }
        poseStack.popPose();

        if (alpha > 0.2F) {
            this.renderRope(grave, partialTick, poseStack, buffers.getBuffer(RenderType.entityCutoutNoCull(older > 0.5F ? olderTexture : texture)), light);
        }
        float nameShown = grave.nameShown(partialTick) * (alpha >= 1.0F ? 1.0F : 0.0F);
        if (nameShown > 0.02F) {
            this.renderName(grave.getDisplayName(), nameShown, poseStack, buffers);
        }
    }

    /**
     * The rope as a thin square tube through the simulated points. Its two ends are put exactly on
     * the ring and the knot as they are in this very frame, so it never comes loose from either.
     */
    private void renderRope(GraveEntity grave, float partialTick, PoseStack poseStack, VertexConsumer buffer, int light) {
        RopeSimulation rope = grave.rope();
        Vec3 origin = grave.ropeOrigin();
        if (origin == null || !rope.isStarted()) {
            return;
        }
        PoseStack.Pose pose = poseStack.last();
        float shiftX = (float) (origin.x - Mth.lerp(partialTick, grave.xOld, grave.getX()));
        float shiftY = (float) (origin.y - Mth.lerp(partialTick, grave.yOld, grave.getY()));
        float shiftZ = (float) (origin.z - Mth.lerp(partialTick, grave.zOld, grave.getZ()));
        int last = RopeSimulation.SEGMENTS;
        for (int point = 0; point <= last; point++) {
            float x = point == 0 ? this.pose.ringX : point == last ? this.pose.knotX : rope.x(point, partialTick) + shiftX;
            float y = point == 0 ? this.pose.ringY : point == last ? this.pose.knotY : rope.y(point, partialTick) + shiftY;
            float z = point == 0 ? this.pose.ringZ : point == last ? this.pose.knotZ : rope.z(point, partialTick) + shiftZ;
            int before = Math.max(point - 1, 0);
            int after = Math.min(point + 1, last);
            float tx = this.ropeX(rope, after, last, partialTick, shiftX) - this.ropeX(rope, before, last, partialTick, shiftX);
            float ty = this.ropeY(rope, after, last, partialTick, shiftY) - this.ropeY(rope, before, last, partialTick, shiftY);
            float tz = this.ropeZ(rope, after, last, partialTick, shiftZ) - this.ropeZ(rope, before, last, partialTick, shiftZ);
            float length = Mth.sqrt(tx * tx + ty * ty + tz * tz);
            if (length < 1.0E-5F) {
                tx = 0.0F;
                ty = 1.0F;
                tz = 0.0F;
            } else {
                tx /= length;
                ty /= length;
                tz /= length;
            }
            // Two directions across the rope: the first square to the rope and to a fixed axis
            // (X, or Z where the rope runs along X), the second square to both.
            float ax;
            float ay;
            float az;
            if (Math.abs(tx) > 0.9F) {
                ax = ty;
                ay = -tx;
                az = 0.0F;
            } else {
                ax = 0.0F;
                ay = tz;
                az = -ty;
            }
            float aLength = Mth.sqrt(ax * ax + ay * ay + az * az);
            ax /= aLength;
            ay /= aLength;
            az /= aLength;
            float bx = ty * az - tz * ay;
            float by = tz * ax - tx * az;
            float bz = tx * ay - ty * ax;
            for (int corner = 0; corner < 4; corner++) {
                float sa = (corner == 0 || corner == 3 ? 1.0F : -1.0F) * ROPE_HALF_WIDTH;
                float sb = (corner < 2 ? 1.0F : -1.0F) * ROPE_HALF_WIDTH;
                this.lastRingX[corner] = this.ringX[corner];
                this.lastRingY[corner] = this.ringY[corner];
                this.lastRingZ[corner] = this.ringZ[corner];
                this.ringX[corner] = x + ax * sa + bx * sb;
                this.ringY[corner] = y + ay * sa + by * sb;
                this.ringZ[corner] = z + az * sa + bz * sb;
            }
            if (point == 0) {
                continue;
            }
            float v0 = (ROPE_V + (point - 1) % ROPE_ROWS) / GraveModel.TEXTURE_HEIGHT;
            float v1 = v0 + 1.0F / GraveModel.TEXTURE_HEIGHT;
            for (int side = 0; side < 4; side++) {
                int next = (side + 1) & 3;
                float u0 = (ROPE_U + side) / GraveModel.TEXTURE_WIDTH;
                float u1 = u0 + 1.0F / GraveModel.TEXTURE_WIDTH;
                float nx = this.ringX[side] + this.ringX[next] - 2.0F * x;
                float ny = this.ringY[side] + this.ringY[next] - 2.0F * y;
                float nz = this.ringZ[side] + this.ringZ[next] - 2.0F * z;
                float nLength = Math.max(1.0E-5F, Mth.sqrt(nx * nx + ny * ny + nz * nz));
                nx /= nLength;
                ny /= nLength;
                nz /= nLength;
                vertex(buffer, pose, this.lastRingX[side], this.lastRingY[side], this.lastRingZ[side], u0, v0, nx, ny, nz, light);
                vertex(buffer, pose, this.lastRingX[next], this.lastRingY[next], this.lastRingZ[next], u1, v0, nx, ny, nz, light);
                vertex(buffer, pose, this.ringX[next], this.ringY[next], this.ringZ[next], u1, v1, nx, ny, nz, light);
                vertex(buffer, pose, this.ringX[side], this.ringY[side], this.ringZ[side], u0, v1, nx, ny, nz, light);
            }
        }
    }

    private float ropeX(RopeSimulation rope, int point, int last, float partialTick, float shift) {
        return point == 0 ? this.pose.ringX : point == last ? this.pose.knotX : rope.x(point, partialTick) + shift;
    }

    private float ropeY(RopeSimulation rope, int point, int last, float partialTick, float shift) {
        return point == 0 ? this.pose.ringY : point == last ? this.pose.knotY : rope.y(point, partialTick) + shift;
    }

    private float ropeZ(RopeSimulation rope, int point, int last, float partialTick, float shift) {
        return point == 0 ? this.pose.ringZ : point == last ? this.pose.knotZ : rope.z(point, partialTick) + shift;
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z, float u, float v, float nx, float ny, float nz, int light) {
        buffer.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }

    /**
     * The owner's name above the balloon. Unlike ordinary name tags it is hidden by walls and can
     * fade; the plate behind the letters is drawn a little further back so the two never fight.
     */
    private void renderName(Component name, float shown, PoseStack poseStack, MultiBufferSource buffers) {
        int textAlpha = (int) (shown * 255.0F);
        if (textAlpha < 8) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(this.pose.balloonX, this.pose.balloonY + NAME_HEIGHT, this.pose.balloonZ);
        poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
        poseStack.scale(0.025F, -0.025F, 0.025F);
        Matrix4f matrix = poseStack.last().pose();
        Font font = this.getFont();
        float left = -font.width(name) / 2.0F;
        float right = -left;
        int plateAlpha = (int) (Minecraft.getInstance().options.getBackgroundOpacity(0.25F) * shown * 255.0F);
        VertexConsumer plate = buffers.getBuffer(RenderType.textBackground());
        plate.addVertex(matrix, left - 1.0F, -1.0F, NAME_PLATE_DEPTH).setColor(0, 0, 0, plateAlpha).setLight(LightTexture.FULL_BRIGHT);
        plate.addVertex(matrix, left - 1.0F, 9.0F, NAME_PLATE_DEPTH).setColor(0, 0, 0, plateAlpha).setLight(LightTexture.FULL_BRIGHT);
        plate.addVertex(matrix, right + 1.0F, 9.0F, NAME_PLATE_DEPTH).setColor(0, 0, 0, plateAlpha).setLight(LightTexture.FULL_BRIGHT);
        plate.addVertex(matrix, right + 1.0F, -1.0F, NAME_PLATE_DEPTH).setColor(0, 0, 0, plateAlpha).setLight(LightTexture.FULL_BRIGHT);
        font.drawInBatch(name, left, 0.0F, textAlpha << 24 | 0xFFFFFF, false, matrix, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        poseStack.popPose();
    }

    /** A slow breathing glow with a short brighter pulse every few seconds. */
    private static float glowStrength(float age) {
        float breathing = 0.7F + 0.15F * Mth.sin(age * 0.1F);
        float phase = (age % PULSE_PERIOD) / PULSE_PERIOD;
        float pulse = phase < 0.08F ? 1.0F - phase / 0.08F : 0.0F;
        return breathing + 0.3F * pulse;
    }

    @Override
    protected boolean shouldShowName(GraveEntity grave) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(GraveEntity grave) {
        return STAGES[0];
    }
}
