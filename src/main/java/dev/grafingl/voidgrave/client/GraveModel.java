package dev.grafingl.voidgrave.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.grafingl.voidgrave.VoidGrave;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * The shapes: a small iron-bound chest and a balloon. Sizes are in pixels, 16 to a block, at one
 * pixel density for both; up is negative Y.
 *
 * <p>The chest is built around the ring on its lid, because that is the point it hangs from and
 * swings around. The balloon is built around its middle. The two are drawn separately, each where
 * the physics has put it.
 */
public final class GraveModel {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(VoidGrave.id("grave"), "main");
    public static final int TEXTURE_WIDTH = 128;
    public static final int TEXTURE_HEIGHT = 80;

    private final ModelPart chest;
    private final ModelPart lid;
    private final ModelPart balloon;

    public GraveModel(ModelPart root) {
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
                PartPose.ZERO);
        chest.addOrReplaceChild("lid", CubeListBuilder.create()
                .texOffs(0, 17).addBox(-6.0F, -4.0F, -10.0F, 12.0F, 4.0F, 10.0F)
                .texOffs(24, 31).addBox(-4.5F, -4.0F, -10.0F, 2.0F, 4.0F, 10.0F, raised)
                .texOffs(24, 31).addBox(2.5F, -4.0F, -10.0F, 2.0F, 4.0F, 10.0F, raised)
                .texOffs(44, 0).addBox(-2.0F, -2.0F, -11.0F, 4.0F, 4.0F, 1.0F)
                .texOffs(44, 6).addBox(-1.0F, -5.0F, -6.0F, 2.0F, 1.0F, 2.0F),
                PartPose.offset(0.0F, 5.0F, 5.0F));

        root.addOrReplaceChild("balloon", CubeListBuilder.create()
                .texOffs(64, 0).addBox(-6.0F, -7.0F, -6.0F, 12.0F, 14.0F, 12.0F)
                .texOffs(64, 26).addBox(-5.0F, -6.0F, -7.0F, 10.0F, 12.0F, 1.0F)
                .texOffs(64, 26).addBox(-5.0F, -6.0F, 6.0F, 10.0F, 12.0F, 1.0F)
                .texOffs(86, 26).addBox(-7.0F, -6.0F, -5.0F, 1.0F, 12.0F, 10.0F)
                .texOffs(86, 26).addBox(6.0F, -6.0F, -5.0F, 1.0F, 12.0F, 10.0F)
                .texOffs(0, 64).addBox(-5.0F, -8.0F, -5.0F, 10.0F, 1.0F, 10.0F)
                .texOffs(40, 64).addBox(-5.0F, 7.0F, -5.0F, 10.0F, 1.0F, 10.0F)
                .texOffs(80, 64).addBox(-3.0F, -9.0F, -3.0F, 6.0F, 1.0F, 6.0F)
                .texOffs(104, 64).addBox(-3.0F, 8.0F, -3.0F, 6.0F, 1.0F, 6.0F)
                .texOffs(112, 0).addBox(-1.0F, 9.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                .texOffs(112, 4).addBox(-2.0F, 11.0F, -2.0F, 4.0F, 1.0F, 4.0F),
                PartPose.ZERO);
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    /** Draws the chest around its ring, with the lid open by the given angle in radians. */
    public void renderChest(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay, int color, float lidAngle) {
        this.lid.xRot = -lidAngle;
        this.chest.render(poseStack, buffer, packedLight, packedOverlay, color);
    }

    /** Draws the balloon around its middle. */
    public void renderBalloon(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay, int color) {
        this.balloon.render(poseStack, buffer, packedLight, packedOverlay, color);
    }
}
