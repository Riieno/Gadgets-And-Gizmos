package com.rieno.gadgetsandgizmos.content.shipmap;

import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.content.ShipDockRegistry;

/** Read the actual selected schedule dock, independently of its display name. */
public interface ShipMapSchedule {
    AdvancedContraptionControllerBlockEntity mapController();
    ShipDockRegistry.Dock mapTargetDock();
}
