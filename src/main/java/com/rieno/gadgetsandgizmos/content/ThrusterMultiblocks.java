package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper;
import com.rieno.gadgetsandgizmos.config.CTConfigs;
import com.rieno.gadgetsandgizmos.lib.multiblock.RectangularGroupIndex;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

// Bind loaded thrusters to the library's filled 3x3x3 grouping policy.
public final class ThrusterMultiblocks{
    private static final Map<Level, RectangularGroupIndex<Key>> INDEX = new WeakHashMap<>();
    private static final Set<Level> REBUILDING = Collections.newSetFromMap(new IdentityHashMap<>());
    private record Key(Block block, Direction facing, boolean small, boolean focused, Object assembly, BlockPos independent){}
    private ThrusterMultiblocks(){}

    public static void changed(ThrusterBlockEntity member){ rebuild(member.getLevel(), member.getBlockPos(), null); }
    public static void removed(ThrusterBlockEntity member){ rebuild(member.getLevel(), member.getBlockPos(), member.getBlockPos()); }

    // Apply server config changes through the existing loaded-block topology check.
    static void refresh(ThrusterBlockEntity member){
        var level = member.getLevel();
        if(level == null || level.isClientSide) return;
        var index = INDEX.get(level);
        var group = index == null ? null : index.group(member.getBlockPos());
        if(group == null || (group.key().independent() == null) != CTConfigs.SERVER.thrusterMultiblocksEnabled.get()) changed(member);
    }

    private static void rebuild(Level level, BlockPos changed, BlockPos excluded){
        if(level == null || level.isClientSide || !REBUILDING.add(level)) return;
        try{
            var index = INDEX.computeIfAbsent(level, ignored -> new RectangularGroupIndex<>(3));
            boolean enabled = CTConfigs.SERVER.thrusterMultiblocksEnabled.get();
            var groups = index.rebuild(changed, pos -> {
                if(pos.equals(excluded) || !level.isLoaded(pos)) return null;
                if(!(level.getBlockEntity(pos) instanceof ThrusterBlockEntity thruster) || thruster.isRemoved()) return null;
                var state = thruster.getBlockState();
                return new Key(state.getBlock(),thruster.getBlockDirection(),state.getValue(ThrusterBlock.SMALL),
                        thruster.isFocusedMode(),SimulatedHelper.getContainingSubLevelId(thruster),enabled ? null : pos.immutable());
            });
            for(var group : groups){
                var members = new ArrayList<ThrusterBlockEntity>();
                for(var pos : group.members()) if(level.getBlockEntity(pos) instanceof ThrusterBlockEntity member) members.add(member);
                if(members.size() != group.size()) continue;
                var controller = members.getFirst();
                var source = controller.getClusterController();
                for(var member : members){
                    if(member.getClusterSize() > source.getClusterSize()) source = member.getClusterController();
                }
                controller.copyClusterConfiguration(source);
                var snapshot = java.util.List.copyOf(members);
                for(var member : members) member.setCluster(controller,snapshot,group.sizeX(),group.sizeY(),group.sizeZ());
                controller.updateSignal();
            }
        }finally{ REBUILDING.remove(level); }
    }
}
