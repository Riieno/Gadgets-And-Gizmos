package createthrusters.ponder;

import net.createmod.ponder.api.registration.IndexExclusionHelper;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.createmod.ponder.api.registration.SharedTextRegistrationHelper;
import net.createmod.ponder.foundation.PonderIndex;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(value = Dist.CLIENT)
public final class ExportedPonderPlugin implements PonderPlugin {
    public static final String NAMESPACE = "createthrusters";

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        PonderIndex.addPlugin(new ExportedPonderPlugin());
    }

    @Override
    public String getModId() {
        return NAMESPACE;
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        CreatethrustersAnalogueContraptionControllerScenes.register(helper);
        CreatethrustersComputeModuleScenes.register(helper);
    }

    @Override
    public void registerTags(PonderTagRegistrationHelper<ResourceLocation> helper) {
        CreatethrustersAnalogueContraptionControllerScenes.registerTags(helper);
        CreatethrustersComputeModuleScenes.registerTags(helper);
    }

    @Override
    public void registerSharedText(SharedTextRegistrationHelper helper) {
        CreatethrustersAnalogueContraptionControllerScenes.registerSharedText(helper);
        CreatethrustersComputeModuleScenes.registerSharedText(helper);
    }

    @Override
    public void indexExclusions(IndexExclusionHelper helper) {
        CreatethrustersAnalogueContraptionControllerScenes.indexExclusions(helper);
        CreatethrustersComputeModuleScenes.indexExclusions(helper);
    }
}
