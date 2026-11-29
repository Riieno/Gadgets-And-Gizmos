package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.lib.client.render.BlockTelemetryOverlays;
import com.rieno.gadgetsandgizmos.lib.physics.ForceUnits;
import com.rieno.gadgetsandgizmos.lib.compat.OptionalSubscriber;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import java.util.List;
import com.rieno.gadgetsandgizmos.content.ThrusterBlockEntity;
import com.rieno.gadgetsandgizmos.content.ThrusterBearingBlockEntity;
import com.rieno.gadgetsandgizmos.util.CTPropulsionTelemetry;

// Register native look-at telemetry without making it part of the core HUD class
@OptionalSubscriber(modid = "createthrusters", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class GogglesPropulsionOverlay{
    @SubscribeEvent
    public static void setup(FMLClientSetupEvent evt){
        evt.enqueueWork(() -> BlockTelemetryOverlays.register(ResourceLocation.fromNamespaceAndPath("createthrusters", "propulsion"), 100, (blockEntity, namespace) -> {

            if (blockEntity instanceof ThrusterBlockEntity thruster) {
            Vec3 dir = thruster.getWorldThrustDirection();
            return List.of(
                Component.translatable(namespace + ".physics_goggles.propulsion"),
                Component.translatable(namespace + ".physics_goggles.thrust",
                    ForceUnits.thrust(thruster.getRealThrust())),
                Component.translatable(namespace + ".physics_goggles.lift",
                    ForceUnits.lift(thruster.getLiftCapacity())),
                Component.translatable(namespace + ".physics_goggles.direction", vectorString(dir)));
            }
            if (blockEntity instanceof ThrusterBearingBlockEntity bearing && !bearing.getAttachedThrustersById().isEmpty()) {
            return List.of(
                Component.translatable(namespace + ".physics_goggles.assembly_propulsion"),
                Component.translatable(namespace + ".physics_goggles.thrust",
                    ForceUnits.thrust(bearing.getAssemblyRealThrust())),
                Component.translatable(namespace + ".physics_goggles.lift",
                    ForceUnits.lift(bearing.getAssemblyLiftCapacity())),
                Component.translatable(namespace + ".physics_goggles.thruster_count",
                    bearing.getAttachedThrustersById().size()));
            }

            return List.of();
        }));
    }
    private static String vectorString(Vec3 vec){ return String.format(java.util.Locale.ROOT, "%.2f, %.2f, %.2f", vec.x, vec.y, vec.z); }
    private static String format(double val){ return String.format(java.util.Locale.ROOT, "%.2f", val); }
}
