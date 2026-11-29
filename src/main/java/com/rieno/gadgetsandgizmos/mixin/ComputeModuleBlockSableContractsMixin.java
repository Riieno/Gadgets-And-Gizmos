package com.rieno.gadgetsandgizmos.mixin;

import com.rieno.gadgetsandgizmos.content.ComputeModuleBlock;
import dev.ryanhcode.sable.api.block.BlockSubLevelAssemblyListener;
import org.spongepowered.asm.mixin.Mixin;

// Attach ship assembly callbacks to the neutral module only while Sable is installed
@Mixin(ComputeModuleBlock.class)
public abstract class ComputeModuleBlockSableContractsMixin implements BlockSubLevelAssemblyListener{}
