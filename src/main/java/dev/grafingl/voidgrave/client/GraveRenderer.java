package dev.grafingl.voidgrave.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.grafingl.voidgrave.VoidGrave;
import dev.grafingl.voidgrave.grave.GraveAnimation;
import dev.grafingl.voidgrave.grave.GraveEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

/** Draws the balloon chest: the hover, the swing, the string, the rise out of the void and the fading. */
public final class GraveRenderer extends EntityRenderer<GraveEntity> {
    private static final ResourceLocation TEXTURE = VoidGrave.id("textures/entity/grave.png");
    private static final ResourceLocation GLOW = VoidGrave.id("textures/entity/grave_glow.png");
    private static final int MIN_BLOCK_LIGHT = 7;
    private static final float PULSE_PERIOD = 120.0F;
    private static final double NAME_DISTANCE_SQR = 24.0 * 24.0;
    private static final int STRING_SEGMENTS = 8;
    private static final float STRING_HALF_WIDTH = 0.3F;

    private final GraveModel model;

    public GraveRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new GraveModel(context.bakeLayer(GraveModel.LAYER));
        this.shadowRadius = 0.35F;
    }

    @Override
    public void render(GraveEntity grave, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        float sinceRise = grave.ticksSinceRise(partialTick);
        if (sinceRise < 0.0F) {
            return;
        }
        float age = grave.tickCount + partialTick;
        float appear = GraveAnimation.materialize(sinceRise);
        float fade = GraveAnimation.dissolve(Math.max(0.0F, grave.ticksSinceDissolve(partialTick)));
        float alpha = appear * (1.0F - fade);
        if (alpha <= 0.01F) {
            return;
        }
        float y = GraveAnimation.HOVER_BASE + GraveAnimation.hover(age, sinceRise)
                + GraveAnimation.riseOffset(sinceRise, grave.riseDistance()) + GraveAnimation.floatAway(fade);
        float scale = 0.6F + 0.4F * appear;

        poseStack.pushPose();
        poseStack.translate(GraveAnimation.driftX(age), y, GraveAnimation.driftZ(age));
        poseStack.mulPose(Axis.YP.rotationDegrees(GraveAnimation.yawDegrees(age)));
        poseStack.scale(-scale, -scale, scale);
        this.model.pose(age, GraveAnimation.swingScale(sinceRise), GraveAnimation.lidAngle(grave.lidOpen(partialTick)), appear);

        int light = LightTexture.pack(Math.max(LightTexture.block(packedLight), MIN_BLOCK_LIGHT), LightTexture.sky(packedLight));
        RenderType bodyType = alpha >= 1.0F ? this.model.renderType(TEXTURE) : RenderType.entityTranslucent(TEXTURE);
        this.model.renderToBuffer(poseStack, buffers.getBuffer(bodyType), light, OverlayTexture.NO_OVERLAY,
                FastColor.ARGB32.colorFromFloat(alpha, 1.0F, 1.0F, 1.0F));

        float glow = Mth.clamp(glowStrength(age) * alpha + fade * (1.0F - fade) * 2.0F, 0.0F, 1.0F);
        this.model.renderToBuffer(poseStack, buffers.getBuffer(RenderType.eyes(GLOW)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                FastColor.ARGB32.colorFromFloat(1.0F, glow, glow, glow));

        if (alpha > 0.5F) {
            this.renderString(poseStack, buffers, light, age);
        }
        poseStack.popPose();

        super.render(grave, entityYaw, partialTick, poseStack, buffers, packedLight);
    }

    /**
     * The string from the ring on the lid to the balloon's knot: two thin crossed ribbons, bowed
     * a little so it does not look like a rod.
     */
    private void renderString(PoseStack poseStack, MultiBufferSource buffers, int light, float age) {
        poseStack.pushPose();
        poseStack.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
        PoseStack.Pose pose = poseStack.last();
        float bowX = 0.45F * Mth.sin(age * 0.13F);
        float bowZ = 0.45F * Mth.cos(age * 0.11F);
        for (int ribbon = 0; ribbon < 2; ribbon++) {
            VertexConsumer consumer = buffers.getBuffer(RenderType.leash());
            float offsetX = ribbon == 0 ? STRING_HALF_WIDTH : 0.0F;
            float offsetZ = ribbon == 0 ? 0.0F : STRING_HALF_WIDTH;
            for (int i = 0; i <= STRING_SEGMENTS; i++) {
                float t = i / (float) STRING_SEGMENTS;
                float bow = 4.0F * t * (1.0F - t);
                float x = Mth.lerp(t, this.model.stringStartX(), this.model.stringEndX()) + bowX * bow;
                float y = Mth.lerp(t, this.model.stringStartY(), this.model.stringEndY());
                float z = Mth.lerp(t, this.model.stringStartZ(), this.model.stringEndZ()) + bowZ * bow;
                int shade = i % 2 == 0 ? 230 : 200;
                consumer.addVertex(pose, x - offsetX, y, z - offsetZ).setColor(shade, shade - 10, shade - 40, 255).setLight(light);
                consumer.addVertex(pose, x + offsetX, y, z + offsetZ).setColor(shade, shade - 10, shade - 40, 255).setLight(light);
            }
        }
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
        return !grave.isDissolving() && grave.ticksSinceRise(0.0F) >= GraveAnimation.RISE_TICKS
                && this.entityRenderDispatcher.distanceToSqr(grave) < NAME_DISTANCE_SQR;
    }

    @Override
    public ResourceLocation getTextureLocation(GraveEntity grave) {
        return TEXTURE;
    }
}
