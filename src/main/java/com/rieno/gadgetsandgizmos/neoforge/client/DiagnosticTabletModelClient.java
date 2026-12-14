package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.content.DiagnosticTabletBlock;
import com.rieno.gadgetsandgizmos.content.DiagnosticTabletSurface;
import com.rieno.gadgetsandgizmos.content.DiagnosticTabletView;
import com.rieno.gadgetsandgizmos.lib.client.model.ModelGeometry;
import com.rieno.gadgetsandgizmos.lib.geometry.BlockOutlineShapes;
import com.rieno.gadgetsandgizmos.lib.geometry.BlockScreenSurfaces;
import com.rieno.gadgetsandgizmos.lib.geometry.PlanarSurface;
import com.rieno.gadgetsandgizmos.lib.geometry.VoxelShapeTransforms;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import java.util.HashMap;
import java.util.Map;

// Keep the smart tablet's screen, pointer ray and outline on its authored model geometry.
public final class DiagnosticTabletModelClient{
    private static final Vec3 CENTER = new Vec3(.5D, .5D, .5D);
    private static final Map<BlockState, PlanarSurface> SCREENS = new HashMap<>();
    private static final Map<BlockState, VoxelShape> SHAPES = new HashMap<>();
    private DiagnosticTabletModelClient(){}

    public static void register(IEventBus bus){
        bus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> {
            if(CTBlocks.DIAGNOSTIC_TABLET == null) return;
            BlockScreenSurfaces.register(CTBlocks.DIAGNOSTIC_TABLET.get(), DiagnosticTabletModelClient::screen);
            BlockOutlineShapes.register(CTBlocks.DIAGNOSTIC_TABLET.get(), DiagnosticTabletModelClient::outline);
        }));
        bus.addListener((RegisterClientReloadListenersEvent event) -> event.registerReloadListener(
                (ResourceManagerReloadListener) resources -> { SCREENS.clear(); SHAPES.clear(); }));
    }

    // Held tablets use the authored 45-degree model and its display transforms.
    public static PlanarSurface itemScreen(){
        PlanarSurface surface = AdvancedControllerModelClient.enabled() ? surface(DiagnosticTabletView.ANGLED_45) : null;
        return surface == null ? DiagnosticTabletSurface.screen(Direction.UP) : surface;
    }

    private static PlanarSurface screen(BlockState state){
        if(!AdvancedControllerModelClient.enabled()) return null;
        return SCREENS.computeIfAbsent(state, value -> {
            PlanarSurface surface = surface(value.getValue(DiagnosticTabletBlock.VIEW));
            return surface == null ? null : surface.rotate(DiagnosticTabletSurface.rotation(value), CENTER);
        });
    }

    private static VoxelShape outline(BlockState state){
        if(!AdvancedControllerModelClient.enabled()) return null;
        return SHAPES.computeIfAbsent(state, value -> {
            VoxelShape shape = ModelGeometry.shape(model(value.getValue(DiagnosticTabletBlock.VIEW)));
            if(shape == null || shape.isEmpty()) return null;
            PlanarSurface screen = surface(value.getValue(DiagnosticTabletBlock.VIEW));
            if(screen != null) shape = Shapes.or(shape, Shapes.create(screen.bounds(.001D)));
            return VoxelShapeTransforms.rotate(shape, DiagnosticTabletSurface.rotation(value), CENTER);
        });
    }

    private static PlanarSurface surface(DiagnosticTabletView view){
        Direction face = view == DiagnosticTabletView.FLAT || view == DiagnosticTabletView.NEG_22_5
                ? Direction.UP : Direction.NORTH;
        return ModelGeometry.surface(model(view), "screen", face, .001D);
    }

    private static ResourceLocation model(DiagnosticTabletView view){
        String suffix = switch(view){
            case FLAT -> "";
            case NEG_22_5 -> "_neg_22_5";
            case ANGLED_22_5 -> "_22_5";
            case ANGLED_45 -> "_45";
        };
        return ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/smart_tablet" + suffix);
    }
}
