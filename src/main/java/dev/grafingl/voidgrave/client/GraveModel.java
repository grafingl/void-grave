package dev.grafingl.voidgrave.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.grafingl.voidgrave.VoidGrave;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;

/**
 * The grave's shape: a mossy headstone on a stepped plinth, a soul crystal turning above it
 * and three stones circling below. Sizes are in pixels, 16 to a block; up is negative Y.
 */
public final class GraveModel extends Model {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(VoidGrave.id("grave"), "main");

    private static final float CRYSTAL_HEIGHT = -24.5F;
    private static final float ROCK_ORBIT = 9.5F;
    private static final String[] ROCKS = {"rock_a", "rock_b", "rock_c"};

    private final ModelPart root;
    private final ModelPart crystalSpin;
    private final ModelPart[] rocks = new ModelPart[ROCKS.length];

    public GraveModel(ModelPart root) {
        super(RenderType::entityCutoutNoCull);
        this.root = root;
        this.crystalSpin = root.getChild("crystal_spin");
        for (int i = 0; i < ROCKS.length; i++) {
            this.rocks[i] = root.getChild(ROCKS[i]);
        }
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("stone", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-7.0F, -3.0F, -4.0F, 14.0F, 3.0F, 8.0F)
                .texOffs(0, 11).addBox(-6.0F, -5.0F, -3.0F, 12.0F, 2.0F, 6.0F)
                .texOffs(0, 19).addBox(-5.0F, -16.0F, -1.5F, 10.0F, 11.0F, 3.0F)
                .texOffs(0, 33).addBox(-4.0F, -18.0F, -1.5F, 8.0F, 2.0F, 3.0F)
                .texOffs(0, 38).addBox(-2.0F, -19.0F, -1.5F, 4.0F, 1.0F, 3.0F), PartPose.ZERO);
        PartDefinition crystalSpin = root.addOrReplaceChild("crystal_spin", CubeListBuilder.create(), PartPose.offset(0.0F, CRYSTAL_HEIGHT, 0.0F));
        crystalSpin.addOrReplaceChild("crystal", CubeListBuilder.create()
                .texOffs(44, 0).addBox(-1.5F, -1.5F, -1.5F, 3.0F, 3.0F, 3.0F), PartPose.rotation(Mth.PI / 4.0F, 0.0F, 0.6155F));
        root.addOrReplaceChild("rock_a", CubeListBuilder.create().texOffs(44, 6).addBox(-1.5F, -1.5F, -1.5F, 3.0F, 3.0F, 3.0F), PartPose.ZERO);
        root.addOrReplaceChild("rock_b", CubeListBuilder.create().texOffs(44, 12).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F), PartPose.ZERO);
        root.addOrReplaceChild("rock_c", CubeListBuilder.create().texOffs(52, 12).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64);
    }

    /** Moves the small parts; {@code age} is in ticks and may be fractional. */
    public void animate(float age) {
        this.crystalSpin.yRot = age * 0.11F;
        this.crystalSpin.y = CRYSTAL_HEIGHT + Mth.sin(age * 0.13F) * 1.2F;
        for (int i = 0; i < this.rocks.length; i++) {
            float angle = age * 0.035F + i * (Mth.TWO_PI / this.rocks.length);
            ModelPart rock = this.rocks[i];
            rock.x = Mth.cos(angle) * ROCK_ORBIT;
            rock.z = Mth.sin(angle) * ROCK_ORBIT;
            rock.y = 3.0F + Mth.sin(age * 0.09F + i * 2.1F) * 1.5F;
            rock.yRot = age * 0.05F * (i + 1);
            rock.xRot = age * 0.03F + i;
        }
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay, int color) {
        this.root.render(poseStack, buffer, packedLight, packedOverlay, color);
    }
}
