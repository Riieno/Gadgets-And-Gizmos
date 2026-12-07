package createthrusters.ponder;

import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.resources.ResourceLocation;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.createmod.ponder.api.PonderPalette;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.createmod.ponder.api.registration.SharedTextRegistrationHelper;
import net.createmod.ponder.api.registration.IndexExclusionHelper;

public final class CreatethrustersComputeModuleScenes {
    private CreatethrustersComputeModuleScenes() {
    }

    public static void intro(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.configureBasePlate(0, 0, 5);
        scene.title("intro", "Intro");
        scene.world().showSection(util.select().fromTo(0, 0, 0, 4, 2, 4), Direction.UP);
        scene.showBasePlate();
        scene.idle(20);
        scene.overlay().showText(80)
                .text("The Compute Module adds more capability to the Advanced Control Computer")
                .pointAt(new Vec3(3, 1.5, 3))
                .placeNearTarget()
                .colored(PonderPalette.FAST)
                .attachKeyFrame()
                ;
        scene.idle(80);
        scene.idle(20);
        scene.idle(20);
        scene.addKeyframe();
        scene.overlay().showText(80)
                .text("To use it, you place the advanced control computer on top of it then insert hardware upgrades into the slots.")
                .pointAt(new Vec3(2.5, 1.5, 2.5))
                .placeNearTarget()
                .colored(PonderPalette.FAST)
                ;
        scene.idle(80);
        scene.markAsFinished();
    }

    public static void ct_cluster(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.configureBasePlate(0, 0, 5);
        scene.title("ct_cluster", "Clusters");
        scene.world().showSection(util.select().fromTo(0, 0, 0, 4, 2, 4), Direction.UP);
        scene.showBasePlate();
        scene.addKeyframe();
        scene.overlay().showText(80)
                .text("Compute Modules can be stacked to form Compute Clusters.")
                .pointAt(new Vec3(2.5, 1.5, 2.5))
                .placeNearTarget()
                .colored(PonderPalette.FAST)
                ;
        scene.idle(80);
        scene.addKeyframe();
        scene.overlay().showText(80)
                .text("You can link multiple Control Computers to a single Cluster to share resources using a Contraption Network Linker.")
                .pointAt(new Vec3(2.5, 1.5, 2.5))
                .placeNearTarget()
                .colored(PonderPalette.FAST)
                ;
        scene.overlay().showControls(new Vec3(2.5, 1.5, 2.5), Pointing.DOWN, 60)
                .rightClick()
                .withItem(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("createthrusters:contraption_network_linker"))))
                ;
        scene.idle(80);
        scene.idle(80);
        scene.markAsFinished();
    }

    public static void scm(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.configureBasePlate(0, 0, 5);
        scene.title("scm", "Single Stack");
        scene.world().showSection(util.select().fromTo(0, 0, 0, 4, 3, 4), Direction.UP);
        scene.showBasePlate();
        scene.addKeyframe();
        scene.overlay().showText(80)
                .text("Compute modules can be placed on top of a ship control module to form a stack with a control computer on top.")
                .pointAt(new Vec3(2.5, 1.5, 2.5))
                .placeNearTarget()
                .colored(PonderPalette.FAST)
                ;
        scene.idle(80);
        scene.addKeyframe();
        scene.overlay().showText(80)
                .text("Stacks can be up to 5 blocks tall, and can contain Ship Control Module, Compute Modules, and ACC Display Slabs.")
                .pointAt(new Vec3(2.5, 1.5, 2.5))
                .placeNearTarget()
                .colored(PonderPalette.FAST)
                ;
        scene.idle(80);
        scene.markAsFinished();
    }

    public static void register(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(ResourceLocation.parse("createthrusters:compute_module")).addStoryBoard("compute_module_intro", CreatethrustersComputeModuleScenes::intro);
        helper.forComponents(ResourceLocation.parse("createthrusters:compute_module")).addStoryBoard("compute_module_scene", CreatethrustersComputeModuleScenes::ct_cluster);
        helper.forComponents(ResourceLocation.parse("createthrusters:compute_module")).addStoryBoard("compute_module_scm", CreatethrustersComputeModuleScenes::scm);
    }

    public static void registerTags(PonderTagRegistrationHelper<ResourceLocation> helper) {
    }

    public static void registerSharedText(SharedTextRegistrationHelper helper) {
    }

    public static void indexExclusions(IndexExclusionHelper helper) {
    }
}
