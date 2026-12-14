package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.geometry.PlanarSurface;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

// Slot positions are authored against each device's unrotated model.
public final class CassetteSlots{
    public static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath("createthrusters", "item/casette");
    public static final double INSERTION = .75D;
    public static final AABB MODEL_BOUNDS = new AABB(4D / 16, 0, 5D / 16,
            13D / 16, 2D / 16, 10.524873734152917D / 16);
    public static final PlanarSurface ANALOGUE = PlanarSurface.face(new AABB(9.5D / 16, 2.15D / 16, 5D / 16,
            12.5D / 16, 2.85D / 16, 5D / 16), Direction.NORTH);
    public static final PlanarSurface ADVANCED = PlanarSurface.face(new AABB(6D / 16, 1D / 16, 0,
            10D / 16, 2D / 16, 0), Direction.NORTH);
    public static final PlanarSurface ADVANCED_LEGACY = PlanarSurface.face(new AABB(6D / 16, .6D / 16, 0,
            10D / 16, 1.4D / 16, 0), Direction.NORTH);
    public static final PlanarSurface COMPUTE = PlanarSurface.face(new AABB(2D / 16, 3.1D / 16, 0,
            6D / 16, 3.9D / 16, 0), Direction.NORTH);
    private CassetteSlots(){}

    public static PlanarSurface controllerSlot(AnalogueContraptionControllerBlockEntity controller){
        if(!(controller instanceof AdvancedContraptionControllerBlockEntity)) return ANALOGUE;
        return com.rieno.gadgetsandgizmos.config.CTConfigs.newControllerContentEnabled()
                && !(controller.getBlockState().getBlock() instanceof CreativeAdvancedContraptionControllerBlock)
                ? ADVANCED : ADVANCED_LEGACY;
    }
}
