package com.rieno.gadgetsandgizmos.acc;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.lib.control.ComputeBudget;
import com.rieno.gadgetsandgizmos.lib.control.ComputeResourcePool;
import com.rieno.gadgetsandgizmos.lib.control.ComputeResources;
import com.rieno.gadgetsandgizmos.lib.script.ScriptPooledStorage;
import com.rieno.gadgetsandgizmos.lib.script.ScriptStorageCapacity;
import com.rieno.gadgetsandgizmos.registry.CTFeatureToggles;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// Resolve an ACC's CPU, RAM and SSD budget from its graph, built-in hardware and connected module cluster
public final class AccComputeBudget{
/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        CONSTANTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

    public static final long SHIP_CONTROL_MODULE_RAM = 126 * ComputeBudget.MIB;
    public static final String INTERNAL_STORAGE_LABEL = "Internal Storage";
    public static final String BUILT_IN_LABEL = "Built-in";
    public static final String BUILT_IN_SSD_LABEL = "Built-in + SSD";
    private static final int REFRESH_TICKS = 20;
    private final AdvancedContraptionControllerBlockEntity controller;
    private volatile ComputeBudget.Report report = ComputeBudget.Report.NONE;
    private volatile long reservedStorage;
    private long refreshed = Long.MIN_VALUE;
    // Drive usage reads the file system, so it is sampled less often than the rest of the budget
    private static final int FILE_REFRESH_TICKS = 100;
    private long filesRefreshed = Long.MIN_VALUE;
    private long cachedFiles, cachedInternalFiles;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        FUNCTIONS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

    public AccComputeBudget(AdvancedContraptionControllerBlockEntity controller){ this.controller = controller; }

    // CPU and RAM follow their grouped upgrade switches; SSD storage needs the Compute Module and Requires SSD
    public static ComputeBudget.Requirements requirements(){
        return new ComputeBudget.Requirements(itemEnabled("cpu_upgrades"), itemEnabled("ram_upgrades"),
                blockEnabled("compute_module") && requiresSsd());
    }

    // Read the storage requirement once the common config has loaded
    private static boolean requiresSsd(){
        return com.rieno.gadgetsandgizmos.config.CTConfigs.COMMON_SPEC.isLoaded() && com.rieno.gadgetsandgizmos.config.CTConfigs.COMMON.requiresSsd != null
                && com.rieno.gadgetsandgizmos.config.CTConfigs.COMMON.requiresSsd.get();
    }

    // Add the measured Ship Control Module load to a runtime's measured graph load
    public long load(long graphNanos){ return graphNanos + controller.shipControlLoadNanos(); }

    public ComputeBudget.Report report(){ return report; }

    // Refresh the CPU load from the running graph so editors see it change every publication
    public ComputeBudget.Report liveReport(){
        var current = report;
        if(!current.required().cpu()) return current;
        return new ComputeBudget.Report(current.required(), current.cpuCapacity(), controller.graphLoadNanos(), current.ramCapacity(),
                current.ramReserved(), current.ssdCapacity(), current.ssdUsed());
    }

    public void tick(long gameTime){
        var level = controller.getLevel();
        if(level == null || level.isClientSide || level.getServer() == null) return;
        if(refreshed != Long.MIN_VALUE && gameTime >= refreshed && gameTime - refreshed < REFRESH_TICKS) return;
        refreshed = gameTime;
        refresh(level.getServer());
    }

    // Publish this ACC's demand to the shared cluster pool and cache the budget left for it
    public void refresh(MinecraftServer server){
        var required = requirements();
        if(!required.any()){
            ComputeResourcePool.remove(controller);
            report = ComputeBudget.Report.NONE;
            reservedStorage = 0;
            return;
        }
        var modules = controller.getComputeModules();
        var installed = ComputeBudget.capacity(ComputeResources.hardware(modules));
        var shared = ComputeResourcePool.shared(server, controller, modules);
        var builtIn = ComputeBudget.BUILT_IN;
        int draftNodes = controller.graphNodeCount(true);
        int nodes = Math.max(draftNodes, controller.graphNodeCount(false));
        int wires = Math.max(controller.graphEdgeCount(true), controller.graphEdgeCount(false));
        long ramReserved = controller.hasShipControlModule() ? SHIP_CONTROL_MODULE_RAM : 0;
        long load = controller.graphLoadNanos();
        long files = 0, internalFiles = 0;
        if(required.ssd()){
            reservedStorage = ComputeBudget.storageBytes(draftNodes) + shared.ssdBytes();
            long time = server.getTickCount();
            if(filesRefreshed == Long.MIN_VALUE || time < filesRefreshed || time - filesRefreshed >= FILE_REFRESH_TICKS){
                filesRefreshed = time;
                cachedFiles = 0;
                cachedInternalFiles = 0;
                try{
                    var internal = internalVolume(server);
                    cachedInternalFiles = ScriptStorageCapacity.of(internal.storage(), "").used();
                    for(var volume : volumes(server, ComputeResources.volumes(server, () -> modules))){
                        if(volume.storage() instanceof ScriptPooledStorage pool) cachedFiles += pool.fileUsed();
                    }
                }catch(IOException | RuntimeException ex){
                    cachedFiles = Math.max(cachedFiles, builtIn.ssdBytes() + installed.ssdBytes());
                }
            }
            files = cachedFiles;
            internalFiles = cachedInternalFiles;
        }else reservedStorage = 0;
        report = new ComputeBudget.Report(required,
                Math.max(0, builtIn.cpuNanos() + installed.cpuNanos() - shared.cpuNanos()), load,
                Math.max(0, builtIn.ramBytes() + installed.ramBytes() - shared.ramBytes()), ramReserved,
                builtIn.ssdBytes() + installed.ssdBytes(), files + shared.ssdBytes());
        ComputeResourcePool.publish(server, controller, modules, new ComputeBudget.Resources(load,
                ComputeBudget.ramBytes(nodes, wires, ramReserved), ComputeBudget.storageBytes(draftNodes) + internalFiles), builtIn);
    }

    public void remove(){ ComputeResourcePool.remove(controller); }

    public boolean cpuAllows(long load){ return report.cpuAllows(load); }

    public boolean ramAllows(AdvancedGraphDocument prev, AdvancedGraphDocument next){
        if(next == null) return true;
        int nodes = prev == null ? 0 : prev.totalNodeCount(), wires = prev == null ? 0 : prev.totalEdgeCount();
        return report.ramAllows(nodes, wires, next.totalNodeCount(), next.totalEdgeCount());
    }

    public boolean storageAllows(AdvancedGraphDocument prev, AdvancedGraphDocument next){
        if(next == null) return true;
        return report.storageAllows(prev == null ? 0 : prev.totalNodeCount(), next.totalNodeCount());
    }

    // Mount the built-in drive ahead of connected SSDs and reserve the saved graph inside the shared quota
    public List<ComputeResources.Volume> volumes(MinecraftServer server, List<ComputeResources.Volume> connected) throws IOException{
        if(!requirements().ssd()) return ComputeResources.pooled(connected);
        List<ComputeResources.Volume> volumes = new ArrayList<>();
        volumes.add(internalVolume(server));
        volumes.addAll(connected);
        boolean ssds = connected.stream().anyMatch(volume -> !volume.removable());
        // Name the pooled fixed storage after the built-in drive it always contains
        return ComputeResources.pooled(volumes, () -> reservedStorage).stream().map(volume -> volume.removable() ? volume
                : new ComputeResources.Volume(volume.id(), ssds ? BUILT_IN_SSD_LABEL : BUILT_IN_LABEL, false, volume.capacity(), volume.storage())).toList();
    }

    public ComputeResources.Volume internalVolume(MinecraftServer server) throws IOException{
        return ComputeResources.internalVolume(server, internalStorageId(), INTERNAL_STORAGE_LABEL, ComputeBudget.BUILT_IN.ssdBytes());
    }

    // Derive the drive id from the ACC's persistent identity so it follows the controller's saved data
    public UUID internalStorageId(){
        return UUID.nameUUIDFromBytes(("acc_internal_storage:" + controller.getScmPersistenceId()).getBytes(StandardCharsets.UTF_8));
    }

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        HELPERS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

    private static boolean itemEnabled(String key){ return CTFeatureToggles.itemDefaults().containsKey(key) && CTFeatureToggles.isItemEnabled(key); }
    private static boolean blockEnabled(String key){ return CTFeatureToggles.blockDefaults().containsKey(key) && CTFeatureToggles.isBlockEnabled(key); }
}
