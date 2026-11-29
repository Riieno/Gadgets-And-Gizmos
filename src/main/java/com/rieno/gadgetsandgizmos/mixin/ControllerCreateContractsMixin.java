package com.rieno.gadgetsandgizmos.mixin;

import com.rieno.gadgetsandgizmos.content.AnalogueContraptionControllerBlockEntity;
import com.simibubi.create.api.contraption.transformable.TransformableBlockEntity;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.api.schematic.nbt.PartialSafeNBT;
import com.simibubi.create.api.schematic.requirement.SpecialBlockEntityItemRequirement;
import com.simibubi.create.foundation.utility.IInteractionChecker;
import net.createmod.ponder.api.VirtualBlockEntity;
import org.spongepowered.asm.mixin.Mixin;

// Attach Create's contracts to the neutral controller only when Create is installed
@Mixin(AnalogueContraptionControllerBlockEntity.class)
public abstract class ControllerCreateContractsMixin implements IHaveGoggleInformation,
        TransformableBlockEntity, PartialSafeNBT, SpecialBlockEntityItemRequirement,
        IInteractionChecker, VirtualBlockEntity{}
