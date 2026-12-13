package com.rieno.gadgetsandgizmos.compat.create;

import com.rieno.gadgetsandgizmos.content.advanced.CreateFlapDisplayDataAdapter;
import com.rieno.gadgetsandgizmos.lib.probe.BlockEntityDataAdapterRegistry;
import com.rieno.gadgetsandgizmos.lib.probe.BlockEntityDataProvider;
import com.rieno.gadgetsandgizmos.lib.probe.CreateDisplayLinkDataAdapter;
import com.rieno.gadgetsandgizmos.lib.probe.CreateRollerDataAdapter;
import com.rieno.gadgetsandgizmos.lib.probe.ScrollValueDataAdapter;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import java.util.Map;

// Register data probes only after their optional machinery implementation is available
public final class CreateControllerDataAdapters{
    private CreateControllerDataAdapters(){}
    public static void register(){
        BlockEntityDataAdapterRegistry.register(200, new CreateDisplayLinkDataAdapter());
        BlockEntityDataAdapterRegistry.register(200, new CreateRollerDataAdapter());
        BlockEntityDataAdapterRegistry.register(200, new com.rieno.gadgetsandgizmos.lib.probe.CuckooClockDataAdapter());
        BlockEntityDataAdapterRegistry.register(100, new CreateFlapDisplayDataAdapter());
        // Consumer integration: addon_CreateControllerDataAdapters_1
        if(com.rieno.gadgetsandgizmos.registry.CTBlockEntities.INDUSTRIAL_MOTOR != null)
            BlockEntityDataAdapterRegistry.register(100, new com.rieno.gadgetsandgizmos.content.advanced.IndustrialMotorDataAdapter());
        // End consumer integration: addon_CreateControllerDataAdapters_1
        BlockEntityDataAdapterRegistry.register(0, new ScrollValueDataAdapter<>(SmartBlockEntity.class,
                target -> target instanceof BlockEntityDataProvider ? Map.of() : ScrollValueDataAdapter.fieldBehaviours(target)));
    }
}
