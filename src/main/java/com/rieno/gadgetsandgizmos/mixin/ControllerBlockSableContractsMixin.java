package com.rieno.gadgetsandgizmos.mixin;

import com.rieno.gadgetsandgizmos.content.AnalogueContraptionControllerBlock;
import dev.ryanhcode.sable.api.block.BlockSubLevelAssemblyListener;
import dev.ryanhcode.sable.api.block.BlockSubLevelCollisionShape;
import org.spongepowered.asm.mixin.Mixin;

// Attach ship assembly and collision callbacks only while Sable is installed
@Mixin(AnalogueContraptionControllerBlock.class)
public abstract class ControllerBlockSableContractsMixin implements BlockSubLevelAssemblyListener, BlockSubLevelCollisionShape{}
