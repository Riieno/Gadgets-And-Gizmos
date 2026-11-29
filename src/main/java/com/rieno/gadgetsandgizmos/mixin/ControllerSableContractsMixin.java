package com.rieno.gadgetsandgizmos.mixin;

import com.rieno.gadgetsandgizmos.content.AnalogueContraptionControllerBlockEntity;
import dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor;
import org.spongepowered.asm.mixin.Mixin;

// Supply Sable actor callbacks through the installed physics integration
@Mixin(AnalogueContraptionControllerBlockEntity.class)
public abstract class ControllerSableContractsMixin implements BlockEntitySubLevelActor{}
