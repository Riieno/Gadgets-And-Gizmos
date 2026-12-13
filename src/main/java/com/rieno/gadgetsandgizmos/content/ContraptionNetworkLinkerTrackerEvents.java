package com.rieno.gadgetsandgizmos.content;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.lib.compat.PhysicsStaffInteractionGuard;
import com.rieno.gadgetsandgizmos.lib.shipping.ShipDockScheduler;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import com.rieno.gadgetsandgizmos.lib.compat.OptionalSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// Request linker reconciliation after block and chunk changes instead of rescanning every tick
@OptionalSubscriber(modid = CreateThrusters.MOD_ID)
public final class ContraptionNetworkLinkerTrackerEvents {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the contraption network linker tracker events
    private ContraptionNetworkLinkerTrackerEvents() {
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Handle the post-server tick
    @SubscribeEvent
    public static void postServerTick(ServerTickEvent.Post event) {
        ShipDockRegistry.get(event.getServer()).expireLanes();
        // Consumer integration: addon_ContraptionNetworkLinkerTrackerEvents_1
        ShipCouplerService.pruneTopologyCaches(event.getServer());
        // End consumer integration: addon_ContraptionNetworkLinkerTrackerEvents_1
    }

    // Handle level unloading
    @SubscribeEvent
    public static void levelUnloaded(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            // Consumer integration: addon_ContraptionNetworkLinkerTrackerEvents_2
            ShipCouplerService.clearLoadedCouplers(level);
            // End consumer integration: addon_ContraptionNetworkLinkerTrackerEvents_2
        }
    }

    // Handle block placement
    @SubscribeEvent
    public static void blockPlaced(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel().isClientSide() || CTBlocks.SHIP_CONTROL_MODULE == null
                || CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER == null) {
            return;
        }
        // Tool removal and embedded support restoration also pass through NeoForge's placement capture
        var previous = event.getBlockSnapshot().getState().getBlock();
        if(event.getPlacedBlock().isAir() || previous instanceof com.rieno.gadgetsandgizmos.lib.control.ControlComputerMount
                || previous instanceof com.rieno.gadgetsandgizmos.lib.control.ComputerMountSurface) return;
        BlockPos modulePosition = event.getPos().below();
        boolean shipControlModule = event.getLevel().getBlockState(modulePosition).getBlock() instanceof com.rieno.gadgetsandgizmos.lib.control.ControlModuleMount;
        boolean slabModule = CTBlocks.ACC_DISPLAY_SLAB != null
                && event.getLevel().getBlockState(modulePosition)
                .is(CTBlocks.ACC_DISPLAY_SLAB.get());
        if (!shipControlModule && !slabModule) {
            return;
        }
        if (!(event.getPlacedBlock().getBlock() instanceof com.rieno.gadgetsandgizmos.lib.control.ControlComputerMount)) {
            event.setCanceled(true);
        }
    }

    // Handle server shutdown
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void serverStopping(ServerStoppingEvent event) {
        // Consumer integration: addon_ContraptionNetworkLinkerTrackerEvents_3
        ShipCouplerService.clearLoadedCouplers(event.getServer());
        // End consumer integration: addon_ContraptionNetworkLinkerTrackerEvents_3
        ShipDockScheduler.shutdown(event.getServer());
        AccDisplayControllerRegistry.beginShutdown(event.getServer());
        ShippingScheduleRuntime.closeAllForServer(event.getServer());
        ShipControlModuleRuntime.closeAllForServer(event.getServer());
        PhysicsStaffInteractionGuard.clearInitializationTargets();
        ShipDockRegistry.finishShutdown(event.getServer());
    }

    // Handle server shutdown
    @SubscribeEvent
    public static void serverStopped(ServerStoppedEvent event) {
        ShipDockScheduler.finishShutdown(event.getServer());
        ShipDockRegistry.finishShutdown(event.getServer());
        AccDisplayControllerRegistry.finishShutdown(event.getServer());
    }

}
