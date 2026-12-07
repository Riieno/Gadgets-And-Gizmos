package com.rieno.gadgetsandgizmos.neoforge.client;

import com.google.gson.JsonObject;
import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.lib.client.ponder.PonderTooltipActions;
import com.rieno.gadgetsandgizmos.lib.client.tutorial.GuidedTutorials;
import com.rieno.gadgetsandgizmos.lib.client.tutorial.TutorialLaunchers;
import com.rieno.gadgetsandgizmos.lib.tutorial.GuidedTutorial;
import com.rieno.gadgetsandgizmos.lib.tutorial.TutorialData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Set;

// Launch the ACC's existing guided tutorials from inventory tooltips or the tutorial catalog
final class AccTutorials{
    private static final ResourceLocation ITEM = id("advanced_contraption_controller");
    private static final ResourceLocation INTRO = id("acc/main_graph");
    private static final Set<ResourceLocation> SCREENS = Set.of(INTRO, id("acc/lua"), id("acc/scm"));

    private AccTutorials(){}

    static void register(){
        TutorialLaunchers.register(id("acc"), new TutorialLaunchers.Launcher(){
            @Override public boolean supports(GuidedTutorial tutorial){
                return SCREENS.contains(tutorial.screen()) && (tutorial.block() == null || ITEM.equals(tutorial.block()));
            }
            @Override public Screen create(GuidedTutorial tutorial, JsonObject settings){
                return AdvancedContraptionControllerScreen.createTutorialScreen(settings);
            }
        });
        PonderTooltipActions.register(ITEM, new PonderTooltipActions.Action(){
            @Override public boolean available(ItemStack stack, Screen origin){
                var minecraft = Minecraft.getInstance();
                var tutorial = TutorialData.clientTutorials().get(INTRO);
                return minecraft.player != null && minecraft.level != null && tutorial != null && GuidedTutorials.launchable(origin, tutorial);
            }
            @Override public boolean open(ItemStack stack, Screen origin){ return GuidedTutorials.launch(origin, INTRO); }
        });
    }

    private static ResourceLocation id(String path){ return ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, path); }
}
