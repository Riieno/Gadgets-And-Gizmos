package com.rieno.gadgetsandgizmos.compat.create;

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.content.PhysicsGogglesItem;
import com.rieno.gadgetsandgizmos.lib.compat.OptionalSubscriber;
import com.simibubi.create.content.equipment.goggles.GogglesItem;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

// Enable Create's tooltips for the owning mod's glasses only when Create is present
@OptionalSubscriber(modid = CreateThrusters.MOD_ID, bus = EventBusSubscriber.Bus.MOD, inferDependencies = false, requiredMods = {"create"})
public final class ControllerGogglesCreateCompat{
    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent evt){
        evt.enqueueWork(() -> GogglesItem.addIsWearingPredicate(player ->
                PhysicsGogglesItem.isFunctionalGoggles(player.getItemBySlot(EquipmentSlot.HEAD))));
    }
}
