package com.rieno.gadgetsandgizmos.compat.simulated;

import com.rieno.gadgetsandgizmos.content.advanced.PhysicsAssemblerDataAdapter;
import com.rieno.gadgetsandgizmos.lib.probe.BlockEntityDataAdapterRegistry;
import com.rieno.gadgetsandgizmos.lib.probe.ReadOnlyBooleanDataAdapter;
import dev.simulated_team.simulated.content.blocks.docking_connector.DockingConnectorBlockEntity;

// Register data probes only after their optional machinery implementation is available
public final class PhysicsControllerDataAdapters{
    private PhysicsControllerDataAdapters(){}
    public static void register(){
        BlockEntityDataAdapterRegistry.register(100, new PhysicsAssemblerDataAdapter());
        BlockEntityDataAdapterRegistry.register(100, new ReadOnlyBooleanDataAdapter<>(
                DockingConnectorBlockEntity.class, "connected",
                target -> !target.isRemoved() && target.isLocked() && target.hasOtherConnector()));
    }
}
