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
import java.util.Map;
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
    private static final int REFRESH_TICKS = 5;
    private final AdvancedContraptionControllerBlockEntity controller;
    private volatile ComputeBudget.Report report = ComputeBudget.Report.NONE;
    private volatile long reservedStorage;
    private long refreshed = Long.MIN_VALUE;
    private boolean detached, monitoring;
    private final com.rieno.gadgetsandgizmos.lib.control.ComputeWorkload workload = new com.rieno.gadgetsandgizmos.lib.control.ComputeWorkload();
    private volatile Map<String, Object> statistics = Map.of();
    private List<ComputeResources.Volume> connectedVolumes, pooledVolumes;
    private boolean pooledRequiresSsd;
    private MinecraftServer volumeServer, builtInServer;
    private ComputeResources.Volume builtInVolume;
    public boolean monitoring(){ return monitoring; }
    public Map<String, Object> statistics(){ return statistics; }
    public void resume(){ detached = false; refreshed = Long.MIN_VALUE; }


/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        FUNCTIONS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

    public AccComputeBudget(AdvancedContraptionControllerBlockEntity controller){ this.controller = controller; }

    // Server settings govern requirements independently of hardware item availability
    public static ComputeBudget.Requirements requirements(){
        var config = com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER;
        boolean loaded = com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER_SPEC.isLoaded() && blockEnabled("compute_module");
        return new ComputeBudget.Requirements(loaded && config.requiresCpu.get(), loaded && config.requiresRam.get(), loaded && config.requiresSsd.get());
    }

    public static ComputeBudget.Requirements requirements(AdvancedContraptionControllerBlockEntity controller){
        return ComputeBudget.requirements(controller.getBlockState().getBlock(), requirements());
    }

    // Add the measured Ship Control Module load to a runtime's measured graph load
    public long load(long graphNanos){ return graphNanos + controller.shipControlLoadNanos(); }

    public ComputeBudget.Report report(){ return report; }

    // Refresh the CPU load from the running graph so editors see it change every publication
    public ComputeBudget.Report liveReport(){
        var current = report;
        return new ComputeBudget.Report(current.required(), current.cpuCapacity(), Math.max(current.cpuLoad(), controller.graphLoadNanos()), current.ramCapacity(),
                current.ramReserved(), current.ssdCapacity(), current.ssdUsed(), current.cpuBaseCapacity(), current.ramBaseCapacity());
    }

    public void tick(long gameTime){
        var level = controller.getLevel();
        if(detached || level == null || level.isClientSide || level.getServer() == null) return;
        if(refreshed != Long.MIN_VALUE && gameTime >= refreshed && gameTime - refreshed < REFRESH_TICKS) return;
        refreshed = gameTime;
        refresh(level.getServer());
    }

    // Publish this ACC's demand to the shared cluster pool and cache the budget left for it
    public void refresh(MinecraftServer server){
        if(detached) return;
        var required = requirements(controller);
        var modules = controller.getComputeModules();
        var installed = com.rieno.gadgetsandgizmos.lib.control.ComputeOverclocking.capacity(modules);
        var baseInstalled = ComputeBudget.capacity(ComputeResources.hardware(modules));
        var shared = ComputeResourcePool.shared(server, controller, modules);
        var builtIn = ComputeBudget.BUILT_IN;
        int draftNodes = controller.graphNodeCount(true);
        int nodes = Math.max(draftNodes, controller.graphNodeCount(false));
        int wires = Math.max(controller.graphEdgeCount(true), controller.graphEdgeCount(false));
        long ramReserved = controller.hasShipControlModule() ? SHIP_CONTROL_MODULE_RAM : 0;
        var demand = workload.combined(server.getTickCount(), new com.rieno.gadgetsandgizmos.lib.control.ComputeWorkload.Sample(
                nodes, wires, draftNodes, controller.graphLoadNanos()));
        nodes = demand.nodes(); wires = demand.wires(); draftNodes = demand.storageNodes();
        long load = demand.cpuNanos();
        long files = 0, internalFiles = 0;
        monitoring = !modules.isEmpty();
        var media = com.rieno.gadgetsandgizmos.lib.control.ComputeMediaUsage.files(server, modules);
        var internal = !modules.isEmpty() || required.ssd()
                ? com.rieno.gadgetsandgizmos.lib.control.ComputeMediaUsage.internal(server, internalStorageId(), builtIn.ssdBytes())
                : new com.rieno.gadgetsandgizmos.lib.control.ComputeMediaUsage.Sample(0, true);
        internalFiles = internal.used();
        files = media.ssd() + internalFiles;
        if(required.ssd() && (!media.ready() || !internal.ready())) files = Math.max(files, builtIn.ssdBytes() + installed.ssdBytes());
        reservedStorage = ComputeBudget.storageBytes(draftNodes) + shared.ssdBytes();
        report = new ComputeBudget.Report(required,
                Math.max(0, builtIn.cpuNanos() + installed.cpuNanos() - shared.cpuNanos()), load,
                Math.max(0, builtIn.ramBytes() + installed.ramBytes() - shared.ramBytes()), ramReserved,
                builtIn.ssdBytes() + installed.ssdBytes(), files + shared.ssdBytes(),
                Math.max(0, builtIn.cpuNanos() + baseInstalled.cpuNanos() - shared.cpuNanos()),
                Math.max(0, builtIn.ramBytes() + baseInstalled.ramBytes() - shared.ramBytes()));
        if(required.any()) ComputeResourcePool.publish(server, controller, modules, new ComputeBudget.Resources(load,
                ComputeBudget.ramBytes(nodes, wires, ramReserved), ComputeBudget.storageBytes(draftNodes) + internalFiles), builtIn);
        else ComputeResourcePool.remove(controller);
        statistics = com.rieno.gadgetsandgizmos.lib.control.ComputeClusterStats.capture(server, controller.getComputeClusters());
    }

    public void preview(Object owner, int nodes, int wires, long load){
        if(detached || controller.getLevel() == null || controller.getLevel().getServer() == null) return;
        workload.publish(owner, controller.getLevel().getServer().getTickCount(),
                new com.rieno.gadgetsandgizmos.lib.control.ComputeWorkload.Sample(nodes, wires, nodes, load));
    }
    public void removePreview(Object owner){ workload.remove(owner); }

    public void remove(){
        detached = true; monitoring = false; statistics = Map.of(); reservedStorage = 0;
        connectedVolumes = pooledVolumes = null; volumeServer = builtInServer = null; builtInVolume = null;
        workload.clear();
        ComputeResourcePool.remove(controller);
    }

    public boolean cpuAllows(long load){ return com.rieno.gadgetsandgizmos.lib.control.ComputeOverclocking.cpuAllows(controller.getComputeModules(), report, load); }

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
        boolean requiresSsd = requirements(controller).ssd();
        if(volumeServer == server && connectedVolumes == connected && pooledVolumes != null && pooledRequiresSsd == requiresSsd
                && (!requiresSsd || builtInVolume != null && builtInVolume.id().equals(internalStorageId()))) return pooledVolumes;
        List<ComputeResources.Volume> next;
        if(!requiresSsd) next = ComputeResources.pooled(connected);
        else next = pooledVolumesWithInternal(server, connected);
        volumeServer = server; connectedVolumes = connected; pooledRequiresSsd = requiresSsd; pooledVolumes = next;
        return next;
    }

    private List<ComputeResources.Volume> pooledVolumesWithInternal(MinecraftServer server, List<ComputeResources.Volume> connected) throws IOException{
        List<ComputeResources.Volume> volumes = new ArrayList<>();
        volumes.add(internalVolume(server));
        volumes.addAll(connected);
        boolean ssds = connected.stream().anyMatch(volume -> !volume.removable());
        // Name the pooled fixed storage after the built-in drive it always contains
        return ComputeResources.pooled(volumes, () -> reservedStorage).stream().map(volume -> volume.removable() ? volume
                : new ComputeResources.Volume(volume.id(), ssds ? BUILT_IN_SSD_LABEL : BUILT_IN_LABEL, false, volume.capacity(), volume.storage())).toList();
    }

    public ComputeResources.Volume internalVolume(MinecraftServer server) throws IOException{
        var id = internalStorageId();
        if(builtInVolume == null || builtInServer != server || !builtInVolume.id().equals(id)){
            builtInVolume = ComputeResources.internalVolume(server, id, INTERNAL_STORAGE_LABEL, ComputeBudget.BUILT_IN.ssdBytes());
            builtInServer = server;
        }
        return builtInVolume;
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
