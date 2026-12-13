package com.rieno.gadgetsandgizmos.registry;

import com.rieno.gadgetsandgizmos.content.advanced.GenericBlockEntityDataAdapter;
import com.rieno.gadgetsandgizmos.content.advanced.VanillaSignDataAdapter;
import com.rieno.gadgetsandgizmos.compat.scm.SynaxisDataAdapter;
import com.rieno.gadgetsandgizmos.lib.probe.BlockEntityDataAdapterRegistry;
import com.rieno.gadgetsandgizmos.lib.probe.PowerGridDataAdapter;

// Register the addon block entity graph data adapters
public final class CTBlockEntityDataAdapters {
    private static boolean registered;

    private CTBlockEntityDataAdapters() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        com.rieno.gadgetsandgizmos.content.BearingAttachmentBindings.register();
        BlockEntityDataAdapterRegistry.register(200, new PowerGridDataAdapter());
        if(net.neoforged.fml.ModList.get().isLoaded("createpropulsion")) BlockEntityDataAdapterRegistry.register(200,
                new com.rieno.gadgetsandgizmos.lib.compat.propulsion.PropulsionThrusterDataAdapter());
        if(net.neoforged.fml.ModList.get().isLoaded("numismatics")) BlockEntityDataAdapterRegistry.register(300,
                new com.rieno.gadgetsandgizmos.lib.compat.numismatics.NumismaticsDataAdapter());
        BlockEntityDataAdapterRegistry.register(100, new VanillaSignDataAdapter());
        BlockEntityDataAdapterRegistry.register(100, new com.rieno.gadgetsandgizmos.lib.probe.LecternDataAdapter());
        if(net.neoforged.fml.ModList.get().isLoaded("create_controlling")) BlockEntityDataAdapterRegistry.register(300,
                new com.rieno.gadgetsandgizmos.lib.compat.controlling.ControlPanelDataAdapter());
        if(net.neoforged.fml.ModList.get().isLoaded("create")) com.rieno.gadgetsandgizmos.compat.create.CreateControllerDataAdapters.register();
        if(net.neoforged.fml.ModList.get().isLoaded("sable") && net.neoforged.fml.ModList.get().isLoaded("simulated")) com.rieno.gadgetsandgizmos.compat.simulated.PhysicsControllerDataAdapters.register();
        BlockEntityDataAdapterRegistry.register(100, new SynaxisDataAdapter());
        BlockEntityDataAdapterRegistry.register(-1000, new GenericBlockEntityDataAdapter());
    }

    // Resolve optional implementation types only after their owning mod is available


}
