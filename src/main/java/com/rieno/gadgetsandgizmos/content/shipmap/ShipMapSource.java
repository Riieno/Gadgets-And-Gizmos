package com.rieno.gadgetsandgizmos.content.shipmap;

import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import java.util.Map;
import java.util.Set;

public interface ShipMapSource {
    AdvancedContraptionControllerBlockEntity mapController();
    Map<String, ?> mapCommands();
    Set<String> mapCompletedCommands();
    boolean mapManualControl();
}
