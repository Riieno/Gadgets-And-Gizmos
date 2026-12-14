package com.rieno.gadgetsandgizmos.content.shipmap;

import net.minecraft.world.phys.Vec3;

/** Read the retained navigation command without evaluating movement. */
public interface ShipMapCommand {
    String mapCommandType();
    Vec3 mapCommandTarget();
    boolean mapCommandDisabled();
}
