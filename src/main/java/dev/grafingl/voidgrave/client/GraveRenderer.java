package dev.grafingl.voidgrave.client;

import com.mojang.blaze3d.vertex.PoseStack;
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

/** Draws the grave: the hover, the slow turn, the rise out of the void and the fading in and out. */
public final class GraveRenderer extends EntityRenderer<GraveEntity> {
    private static final ResourceLocation TEXTURE = VoidGrave.id("textures/entity/grave.png");
    private static final ResourceLocation GLOW = VoidGrave.id("textures/entity/grave_glow.png");
    private static final int MIN_BLOCK_LIGHT = 9;
    private static final float PULSE_PERIOD = 120.0F;
    private static final double NAME_DISTANCE_SQR = 24.0 * 24.0;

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
                + GraveAnimation.riseOffset(sinceRise, grave.riseDistance()) + fade * 0.8F;
        float scale = (0.55F + 0.45F * appear) * (1.0F + 0.2F * fade);

        poseStack.pushPose();
        poseStack.translate(0.0F, y, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(age * 1.2F));
        poseStack.scale(-scale, -scale, scale);
        this.model.animate(age);

        int light = LightTexture.pack(Math.max(LightTexture.block(packedLight), MIN_BLOCK_LIGHT), LightTexture.sky(packedLight));
        RenderType bodyType = alpha >= 1.0F ? this.model.renderType(TEXTURE) : RenderType.entityTranslucent(TEXTURE);
        this.model.renderToBuffer(poseStack, buffers.getBuffer(bodyType), light, OverlayTexture.NO_OVERLAY,
                FastColor.ARGB32.colorFromFloat(alpha, 1.0F, 1.0F, 1.0F));

        float glow = glowStrength(age) * alpha + fade * (1.0F - fade) * 2.0F;
        glow = Mth.clamp(glow, 0.0F, 1.0F);
        this.model.renderToBuffer(poseStack, buffers.getBuffer(RenderType.eyes(GLOW)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                FastColor.ARGB32.colorFromFloat(1.0F, glow, glow, glow));
        poseStack.popPose();

        super.render(grave, entityYaw, partialTick, poseStack, buffers, packedLight);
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
