package com.rieno.gadgetsandgizmos.mixin;

import com.rieno.gadgetsandgizmos.content.ContraptionNetworkLinkerPlaneBlock;
import com.rieno.gadgetsandgizmos.content.ContraptionNetworkLinkerPlaneBlockEntity;
import com.simibubi.create.foundation.block.IBE;
import org.spongepowered.asm.mixin.Mixin;

// Retain Create's block entity discovery contract when its integration is installed
@Mixin(ContraptionNetworkLinkerPlaneBlock.class)
public abstract class LinkerPlaneCreateContractsMixin implements IBE<ContraptionNetworkLinkerPlaneBlockEntity>{}
