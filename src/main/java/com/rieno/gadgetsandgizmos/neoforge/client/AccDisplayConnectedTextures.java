package com.rieno.gadgetsandgizmos.neoforge.client;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import com.rieno.gadgetsandgizmos.lib.client.model.ConnectedSurfaceModel;
import com.rieno.gadgetsandgizmos.lib.client.model.ConnectedSurfaceAtlas;
import com.rieno.gadgetsandgizmos.lib.client.model.ConnectedSurfaceAtlas.Pattern;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

// Choose display border connections so adjacent panels render as one surface
public final class AccDisplayConnectedTextures {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            DEFAULTS
                                                       #################
                                                           Variables
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Tracks whether ACC display connected textures are registered
    private static boolean registered;
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private static final Map<Block, List<ConnectedSurfaceAtlas>> BEHAVIOURS = new IdentityHashMap<>();

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the ACC display connected textures
    private AccDisplayConnectedTextures() {
    }

    // Register the ACC display connected textures
    public static void register() {
        if (registered || CTBlocks.ACC_DISPLAY == null) {
            return;
        }
        registered = true;
        ConnectedSurfaceAtlas fullScreen = shift(Pattern.OMNIDIRECTIONAL,
                "advanced_display", "advanced_display_connected");
        ConnectedSurfaceAtlas fullBorder = shift(Pattern.OMNIDIRECTIONAL,
                "advanced_display_border", "advanced_display_border_connected");
        ConnectedSurfaceAtlas smallScreen = shift(Pattern.HORIZONTAL,
                "advanced_display_small", "advanced_display_small_connected");
        ConnectedSurfaceAtlas smallBorder = shift(Pattern.HORIZONTAL,
                "advanced_display_small_border", "advanced_display_small_border_connected");

        register(CTBlocks.ACC_DISPLAY.get(), fullScreen, fullBorder);
        register(CTBlocks.ACC_DISPLAY_BLOCK.get(), fullScreen, fullBorder);
        register(CTBlocks.ACC_DISPLAY_PANEL.get(), fullScreen, fullBorder);
        register(CTBlocks.ACC_DISPLAY_HALF_PANEL.get(), smallScreen, smallBorder);
        register(CTBlocks.ACC_DISPLAY_SLAB.get(), smallScreen, smallBorder);

        List<ConnectedSurfaceAtlas> casing = AccDisplayCasingTextures.create();
        for(Block block : List.of(CTBlocks.ACC_DISPLAY.get(), CTBlocks.ACC_DISPLAY_BLOCK.get(),
                CTBlocks.ACC_DISPLAY_PANEL.get(), CTBlocks.ACC_DISPLAY_HALF_PANEL.get(), CTBlocks.ACC_DISPLAY_SLAB.get())){
            for(var behaviour : casing) register(block, behaviour);
        }
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Resolve an addon sprite and its connected atlas
    private static ConnectedSurfaceAtlas shift(Pattern type,
                                             String src, String connected) {
        return new ConnectedSurfaceAtlas(
                ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/" + src),
                ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/" + connected), type);
    }

    // Register the ACC display connected textures
    private static void register(Block block, ConnectedSurfaceAtlas... behaviours) {
        BEHAVIOURS.computeIfAbsent(block, ignored -> new ArrayList<>()).addAll(List.of(behaviours));
    }

    // Wrap the ACC display connected textures
    public static BakedModel wrap(Block block, BakedModel model) {
        List<ConnectedSurfaceAtlas> behaviours = BEHAVIOURS.get(block);
        if(behaviours == null || model instanceof ConnectedSurfaceModel) return model;
        return new ConnectedSurfaceModel(model, behaviours.toArray(ConnectedSurfaceAtlas[]::new));
    }

}
