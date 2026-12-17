package dev.grafingl.voidgrave.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.grafingl.voidgrave.VoidGrave;
import dev.grafingl.voidgrave.grave.GraveAnimation;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;

/**
 * A small brass-bound chest hanging from a balloon. Sizes are in pixels, 16 to a block; up is
 * negative Y and the model's origin is the middle of the chest's underside.
 *
 * <p>The chest hangs from the ring on its lid, the balloon floats above that ring at the end of the
 * string. Everything is placed from the same two swing angles, so the parts always move together
 * and the string's ends can be read from here.
 */
public final class GraveModel extends Model {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(VoidGrave.id("grave"), "main");

    /** Top of the ring on the closed lid, measured from the origin. */
    private static final float RING_HEIGHT = -12.0F;
    /** The lid's hinge, measured from the ring. */
    private static final float HINGE_Y = 5.0F;
    private static final float HINGE_Z = 5.0F;
    private static final float STRING_LENGTH = 11.0F;
    /** From the middle of the balloon down to the tip of its knot, at scale 1. */
    private static final float KNOT_DROP = 9.0F;
    private static final float BALLOON_SCALE = 1.45F;

    private final ModelPart root;
    private final ModelPart chest;
    private final ModelPart lid;
    private final ModelPart balloon;

    private float stringStartX;
    private float stringStartY;
    private float stringStartZ;
    private float stringEndX;
    private float stringEndY;
    private float stringEndZ;

    public GraveModel(ModelPart root) {
        super(RenderType::entityCutoutNoCull);
        this.root = root;
        this.chest = root.getChild("chest");
        this.lid = this.chest.getChild("lid");
        this.balloon = root.getChild("balloon");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeDeformation raised = new CubeDeformation(0.3F);

        PartDefinition chest = root.addOrReplaceChild("chest", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-6.0F, 5.0F, -5.0F, 12.0F, 7.0F, 10.0F)
                .texOffs(0, 31).addBox(-4.5F, 5.0F, -5.0F, 2.0F, 7.0F, 10.0F, raised)
                .texOffs(0, 31).addBox(2.5F, 5.0F, -5.0F, 2.0F, 7.0F, 10.0F, raised)
                .texOffs(44, 10).addBox(-6.0F, 12.0F, -5.0F, 2.0F, 1.0F, 2.0F)
                .texOffs(44, 10).addBox(4.0F, 12.0F, -5.0F, 2.0F, 1.0F, 2.0F)
                .texOffs(44, 10).addBox(-6.0F, 12.0F, 3.0F, 2.0F, 1.0F, 2.0F)
                .texOffs(44, 10).addBox(4.0F, 12.0F, 3.0F, 2.0F, 1.0F, 2.0F),
                PartPose.offset(0.0F, RING_HEIGHT, 0.0F));
        chest.addOrReplaceChild("lid", CubeListBuilder.create()
                .texOffs(0, 17).addBox(-6.0F, -4.0F, -10.0F, 12.0F, 4.0F, 10.0F)
                .texOffs(24, 31).addBox(-4.5F, -4.0F, -10.0F, 2.0F, 4.0F, 10.0F, raised)
                .texOffs(24, 31).addBox(2.5F, -4.0F, -10.0F, 2.0F, 4.0F, 10.0F, raised)
                .texOffs(44, 0).addBox(-2.0F, -2.0F, -11.0F, 4.0F, 4.0F, 1.0F)
                .texOffs(44, 6).addBox(-1.0F, -5.0F, -6.0F, 2.0F, 1.0F, 2.0F),
                PartPose.offset(0.0F, HINGE_Y, HINGE_Z));

        root.addOrReplaceChild("balloon", CubeListBuilder.create()
                .texOffs(64, 0).addBox(-4.0F, -5.0F, -4.0F, 8.0F, 10.0F, 8.0F)
                .texOffs(96, 0).addBox(-3.0F, -4.0F, -5.0F, 6.0F, 8.0F, 1.0F)
                .texOffs(96, 0).addBox(-3.0F, -4.0F, 4.0F, 6.0F, 8.0F, 1.0F)
                .texOffs(96, 9).addBox(-5.0F, -4.0F, -3.0F, 1.0F, 8.0F, 6.0F)
                .texOffs(96, 9).addBox(4.0F, -4.0F, -3.0F, 1.0F, 8.0F, 6.0F)
                .texOffs(64, 18).addBox(-3.0F, -6.0F, -3.0F, 6.0F, 1.0F, 6.0F)
                .texOffs(64, 25).addBox(-3.0F, 5.0F, -3.0F, 6.0F, 1.0F, 6.0F)
                .texOffs(110, 0).addBox(-1.0F, 6.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                .texOffs(110, 4).addBox(-1.5F, 8.0F, -1.5F, 3.0F, 1.0F, 3.0F),
                PartPose.ZERO);
        return LayerDefinition.create(mesh, 128, 64);
    }

    /**
     * Poses the parts.
     *
     * @param age ticks, may be fractional
     * @param swingScale how much wider than usual the swing is
     * @param lidAngle how far the lid is open, in radians
     * @param inflation size of the balloon, 0..1
     */
    public void pose(float age, float swingScale, float lidAngle, float inflation) {
        float swingX = GraveAnimation.swingX(age) * swingScale;
        float swingZ = GraveAnimation.swingZ(age) * swingScale;

        this.chest.xRot = -swingZ * 0.5F;
        this.chest.zRot = swingX * 0.5F;
        this.lid.xRot = -lidAngle;

        // The ring sits on the lid, so follow it through the lid's and the chest's rotation.
        float ringY = -5.0F;
        float ringZ = -5.0F;
        float y = HINGE_Y + ringY * Mth.cos(this.lid.xRot) - ringZ * Mth.sin(this.lid.xRot);
        float z = HINGE_Z + ringY * Mth.sin(this.lid.xRot) + ringZ * Mth.cos(this.lid.xRot);
        float tiltedY = y * Mth.cos(this.chest.xRot) - z * Mth.sin(this.chest.xRot);
        float tiltedZ = y * Mth.sin(this.chest.xRot) + z * Mth.cos(this.chest.xRot);
        this.stringStartX = -tiltedY * Mth.sin(this.chest.zRot);
        this.stringStartY = RING_HEIGHT + tiltedY * Mth.cos(this.chest.zRot);
        this.stringStartZ = tiltedZ;

        // The balloon floats at the end of the string, leaning the way the string points.
        float scale = BALLOON_SCALE * (0.25F + 0.75F * inflation);
        float upX = Mth.sin(swingX);
        float upY = -Mth.cos(swingX) * Mth.cos(swingZ);
        float upZ = Mth.sin(swingZ);
        float reach = STRING_LENGTH + KNOT_DROP * scale;
        this.balloon.x = this.stringStartX + upX * reach;
        this.balloon.y = this.stringStartY + upY * reach;
        this.balloon.z = this.stringStartZ + upZ * reach;
        this.balloon.xRot = -swingZ;
        this.balloon.zRot = swingX;
        this.balloon.xScale = scale;
        this.balloon.yScale = scale;
        this.balloon.zScale = scale;

        // Where the knot ends up, so the string meets it exactly.
        float knot = KNOT_DROP * scale;
        float knotY = knot * Mth.cos(this.balloon.xRot);
        float knotZ = knot * Mth.sin(this.balloon.xRot);
        this.stringEndX = this.balloon.x - knotY * Mth.sin(this.balloon.zRot);
        this.stringEndY = this.balloon.y + knotY * Mth.cos(this.balloon.zRot);
        this.stringEndZ = this.balloon.z + knotZ;
    }

    public float stringStartX() {
        return this.stringStartX;
    }

    public float stringStartY() {
        return this.stringStartY;
    }

    public float stringStartZ() {
        return this.stringStartZ;
    }

    public float stringEndX() {
        return this.stringEndX;
    }

    public float stringEndY() {
        return this.stringEndY;
    }

    public float stringEndZ() {
        return this.stringEndZ;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay, int color) {
        this.root.render(poseStack, buffer, packedLight, packedOverlay, color);
    }
}
