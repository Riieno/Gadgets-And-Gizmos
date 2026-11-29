package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.registry.CTItems;
import net.minecraft.world.item.ItemStack;

// Keep absent goggles content outside controller inventory and equipment checks
public final class ControllerGoggles{
    private ControllerGoggles(){}
    public static boolean isFunctional(ItemStack stack){
        if(stack == null || stack.isEmpty()) return false;
        return stack.getItem() instanceof com.rieno.gadgetsandgizmos.lib.control.ControllerWearable;
    }
}
