package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.compat.createrailwaysnavigator.RailwayNavigatorGraphCompat;
import com.simibubi.create.content.trains.schedule.Schedule;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import java.util.UUID;

// Keep the optional shipping implementation outside the controller lifecycle
interface ShippingScheduleService{
    void tick();
    void resumeAfterLoad();
    void forceResumeAfterLoad();
    void suspendForChunkUnload();
    void prepareForServerShutdown();
    boolean install(Schedule incoming, @Nullable UUID pilot);
    boolean install(Schedule incoming, @Nullable UUID pilot,
                           ShippingAutoRefuelSettings autoRefuel);
    boolean install(Schedule incoming, @Nullable UUID pilot,
                           ShippingAutoRefuelSettings autoRefuel, boolean blazeBurnerPilot);
    boolean replaceSchedule(Schedule incoming);
    @Nullable Schedule scheduleCopy();
    ItemStack remove();
    boolean hasSchedule();
    default boolean controlsMovement(){ return false; }
    boolean hasBlazeBurnerPilot();
    boolean requiresControlAfterLoad();
    void detachPilotForSchematicImport();
    ItemStack copyScheduleItem();
    @Nullable UUID pilotId();
    String status();
    boolean executeGraphCommand(String nodeType);
    boolean restartFromController();
    RailwayNavigatorGraphCompat.ShipDisplayData crnDisplayData(UUID shipId);
    AdvancedGraphDocument.Value graphValue(String port);
    boolean hasPresentPilot();
    boolean precalculateRoutes();
    boolean precalculateRoutes(@Nullable Schedule routeSchedule);
    boolean ensureEditableRoutes(@Nullable Schedule routeSchedule);
    void refreshSpeedLimit();
    void write(CompoundTag parent, HolderLookup.Provider provider);
    void read(CompoundTag parent, HolderLookup.Provider provider);
    void read(CompoundTag parent, HolderLookup.Provider provider,
                     boolean recoverAfterLoad);
}
