package com.rieno.gadgetsandgizmos.mixin;

import com.rieno.gadgetsandgizmos.content.AccDisplayBlock;
import com.rieno.gadgetsandgizmos.content.AccDisplayBlockEntity;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import org.spongepowered.asm.mixin.Mixin;

// Attach optional Create block contracts to the neutral display
@Mixin(AccDisplayBlock.class)
public abstract class DisplayCreateContractsMixin implements IBE<AccDisplayBlockEntity>, IWrenchable{}
