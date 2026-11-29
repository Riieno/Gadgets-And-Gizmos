package com.rieno.gadgetsandgizmos.mixin;

import com.rieno.gadgetsandgizmos.content.AnalogueContraptionControllerBlock;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import org.spongepowered.asm.mixin.Mixin;

// Keep Create wrench behavior available without making it part of the common block hierarchy
@Mixin(AnalogueContraptionControllerBlock.class)
public abstract class DirectionalBlockCreateContractsMixin implements IWrenchable{}
