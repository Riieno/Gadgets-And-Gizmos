package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.compat.createrailwaysnavigator.RailwayNavigatorGraphCompat;
import com.simibubi.create.content.trains.schedule.Schedule;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import java.util.UUID;

// Retain stored schedules while optional ship integrations are unavailable
final class ShippingScheduleServices{
    private ShippingScheduleServices(){}
    static ShippingScheduleService create(AdvancedContraptionControllerBlockEntity controller){
        var mods = net.neoforged.fml.ModList.get();
        return mods.isLoaded("create") && mods.isLoaded("sable") && mods.isLoaded("simulated") && mods.isLoaded("aeronautics")
                ? new ShippingScheduleRuntime(controller) : new Unavailable();
    }
    private static final class Unavailable implements ShippingScheduleService{
        private CompoundTag retained = new CompoundTag();
        @Override public void tick(){  }
        @Override public void resumeAfterLoad(){  }
        @Override public void forceResumeAfterLoad(){  }
        @Override public void suspendForChunkUnload(){  }
        @Override public void prepareForServerShutdown(){  }
        @Override public boolean install(Schedule incoming, @Nullable UUID pilot){ return false; }
        @Override public boolean install(Schedule incoming, @Nullable UUID pilot,
                           ShippingAutoRefuelSettings autoRefuel){ return false; }
        @Override public boolean install(Schedule incoming, @Nullable UUID pilot,
                           ShippingAutoRefuelSettings autoRefuel, boolean blazeBurnerPilot){ return false; }
        @Override public boolean replaceSchedule(Schedule incoming){ return false; }
        @Override public @Nullable Schedule scheduleCopy(){ return null; }
        @Override public ItemStack remove(){ return ItemStack.EMPTY; }
        @Override public boolean hasSchedule(){ return false; }
        @Override public boolean hasBlazeBurnerPilot(){ return false; }
        @Override public boolean requiresControlAfterLoad(){ return false; }
        @Override public void detachPilotForSchematicImport(){  }
        @Override public ItemStack copyScheduleItem(){ return ItemStack.EMPTY; }
        @Override public @Nullable UUID pilotId(){ return null; }
        @Override public String status(){ return "Ship support unavailable"; }
        @Override public boolean executeGraphCommand(String nodeType){ return false; }
        @Override public boolean restartFromController(){ return false; }
        @Override public RailwayNavigatorGraphCompat.ShipDisplayData crnDisplayData(UUID shipId){ return null; }
        @Override public AdvancedGraphDocument.Value graphValue(String port){ return AdvancedGraphDocument.Value.number(0); }
        @Override public boolean hasPresentPilot(){ return false; }
        @Override public boolean precalculateRoutes(){ return false; }
        @Override public boolean precalculateRoutes(@Nullable Schedule routeSchedule){ return false; }
        @Override public boolean ensureEditableRoutes(@Nullable Schedule routeSchedule){ return false; }
        @Override public void refreshSpeedLimit(){  }
        @Override public void write(CompoundTag parent, HolderLookup.Provider provider){ if(!retained.isEmpty()) parent.put("ShippingScheduleRuntime", retained.copy()); }
        @Override public void read(CompoundTag parent, HolderLookup.Provider provider){ retained = parent.getCompound("ShippingScheduleRuntime").copy(); }
        @Override public void read(CompoundTag parent, HolderLookup.Provider provider,
                     boolean recoverAfterLoad){ retained = parent.getCompound("ShippingScheduleRuntime").copy(); }
    }
}
