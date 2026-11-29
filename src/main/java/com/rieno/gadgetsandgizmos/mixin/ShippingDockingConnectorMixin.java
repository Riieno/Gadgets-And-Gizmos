package com.rieno.gadgetsandgizmos.mixin;

import org.spongepowered.asm.mixin.Mixin;

// Retain the consumer interface while the library owns the shared connector state
@Mixin(targets = "dev.simulated_team.simulated.content.blocks.docking_connector.DockingConnectorBlockEntity", remap = false)
public abstract class ShippingDockingConnectorMixin implements com.rieno.gadgetsandgizmos.compat.simulated.DockingConnectorBindingAccess{}
