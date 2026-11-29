package com.rieno.gadgetsandgizmos.mixin;

import com.rieno.gadgetsandgizmos.compat.computercraft.WheelMountControlBridge;
import com.rieno.gadgetsandgizmos.compat.offroad.WheelMountTerrainRaycastCompatibility;
import org.spongepowered.asm.mixin.Mixin;

// Keep legacy addon interfaces while the library supplies the wheel's single control implementation
@Mixin(targets = "dev.ryanhcode.offroad.content.blocks.wheel_mount.WheelMountBlockEntity")
public abstract class WheelMountDirectControlDbwCompatMixin implements WheelMountControlBridge, WheelMountTerrainRaycastCompatibility{}
