package com.rieno.gadgetsandgizmos.compat.letitwalk;

import com.rieno.gadgetsandgizmos.lib.compat.letitwalk.LetItWalkApi;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.fml.ModList;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

// Keep addon registration and synchronized editor context behind the optional mod boundary
public final class LetItWalkSupport{
    private static boolean loaded;
    private static final Map<BlockEntity, List<String>> CONTEXTS = new WeakHashMap<>();

    private LetItWalkSupport(){}

    public static void register(){
        loaded = ModList.get().isLoaded("let_it_walk");
        if(loaded) LetItWalkCompatibility.register();
    }
    public static boolean isWalker(BlockEntity host){ return loaded && LetItWalkApi.find(host) != null; }
    public static boolean hasCore(BlockEntity host){ return isWalker(host); }
    public static Direction forward(BlockEntity host){
        var walker = loaded ? LetItWalkApi.find(host) : null;
        return walker == null ? Direction.NORTH : walker.forward();
    }
    public static boolean nodeAvailable(BlockEntity host, String type){
        if(!loaded || host == null || !type.startsWith(LetItWalkNodes.PREFIX)) return false;
        String action = type.substring(LetItWalkNodes.PREFIX.length());
        if(host.getLevel() != null && host.getLevel().isClientSide && CONTEXTS.containsKey(host)) return CONTEXTS.get(host).contains(action);
        return LetItWalkApi.nodeAvailable(host, action);
    }
    public static boolean refreshContext(BlockEntity host){
        List<String> actions = actions(host);
        List<String> prev = CONTEXTS.put(host, actions);
        return prev != null ? !prev.equals(actions) : !actions.isEmpty();
    }
    public static void writeContext(BlockEntity host, CompoundTag tag){
        ListTag actions = new ListTag();
        actions(host).forEach(action -> actions.add(StringTag.valueOf(action)));
        tag.put("LetItWalkNodes", actions);
    }
    public static void readContext(BlockEntity host, CompoundTag tag){
        CONTEXTS.put(host, tag.getList("LetItWalkNodes", 8).stream().map(net.minecraft.nbt.Tag::getAsString).toList());
    }
    private static List<String> actions(BlockEntity host){
        var walker = loaded ? LetItWalkApi.find(host) : null;
        if(walker == null) return List.of();
        var context = walker.context();
        return LetItWalkNodes.ACTIONS.stream().filter(context::supports).toList();
    }
}
