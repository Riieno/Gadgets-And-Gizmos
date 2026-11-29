package com.rieno.gadgetsandgizmos.compat.createpropulsion;

import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.lib.compat.propulsion.PropulsionLidarAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// Read and configure a Propulsion lidar through the get and set data nodes
public final class PropulsionLidarGraphData{
    private static final String DETECT_PREFIX = "detect_";
    private PropulsionLidarGraphData(){}

    public static Map<String, String> readable(){
        Map<String, String> ports = new LinkedHashMap<>(settingPorts());
        ports.put("signal", "number");
        ports.put("facing", "direction");
        ports.put("range", "number");
        ports.put("detected", "boolean");
        ports.put("hit_distance", "number");
        ports.put("hit_type", "string");
        ports.put("hit_id", "string");
        ports.put("hit_name", "string");
        ports.put("hit_x", "number");
        ports.put("hit_y", "number");
        ports.put("hit_z", "number");
        ports.put("hit_entity_uuid", "string");
        ports.put("hit_ship_id", "string");
        ports.put("hit_ship_name", "string");
        return ports;
    }

    public static Map<String, String> writable(){ return settingPorts(); }

    private static Map<String, String> settingPorts(){
        Map<String, String> ports = new LinkedHashMap<>();
        for(String detection : PropulsionLidarAccess.DETECTIONS) ports.put(DETECT_PREFIX + detection, "boolean");
        ports.put("exclude_filter", "boolean");
        ports.put("binary_signal", "boolean");
        ports.put("inverted_signal", "boolean");
        ports.put("filter", "string");
        return ports;
    }

    public static AdvancedGraphDocument.Value read(BlockEntity lidar, String field){
        var settings = PropulsionLidarAccess.settings(lidar);
        if(field.startsWith(DETECT_PREFIX)) return AdvancedGraphDocument.Value.bool(settings.detects(field.substring(DETECT_PREFIX.length())));
        var hit = PropulsionLidarAccess.lastHit(lidar);
        return switch(field){
            case "exclude_filter" -> AdvancedGraphDocument.Value.bool(settings.exclude());
            case "binary_signal" -> AdvancedGraphDocument.Value.bool(settings.binary());
            case "inverted_signal" -> AdvancedGraphDocument.Value.bool(settings.inverted());
            case "filter" -> AdvancedGraphDocument.Value.string(filterText(lidar));
            case "signal" -> AdvancedGraphDocument.Value.number(PropulsionLidarAccess.signal(lidar));
            case "facing" -> {
                var facing = PropulsionLidarAccess.facing(lidar);
                yield AdvancedGraphDocument.Value.direction(facing == null ? "north" : facing.getSerializedName());
            }
            case "range" -> AdvancedGraphDocument.Value.number(PropulsionLidarAccess.RANGE);
            case "detected" -> AdvancedGraphDocument.Value.bool(hit != null);
            case "hit_distance" -> AdvancedGraphDocument.Value.number(hit == null ? PropulsionLidarAccess.RANGE : hit.distance());
            case "hit_type" -> AdvancedGraphDocument.Value.string(hit == null ? "" : hit.type());
            case "hit_id" -> AdvancedGraphDocument.Value.string(hit == null || hit.id() == null ? "" : hit.id());
            case "hit_name" -> AdvancedGraphDocument.Value.string(hit == null || hit.name() == null ? "" : hit.name());
            case "hit_x" -> AdvancedGraphDocument.Value.number(hit == null ? 0 : hit.position().x);
            case "hit_y" -> AdvancedGraphDocument.Value.number(hit == null ? 0 : hit.position().y);
            case "hit_z" -> AdvancedGraphDocument.Value.number(hit == null ? 0 : hit.position().z);
            case "hit_entity_uuid" -> AdvancedGraphDocument.Value.string(hit == null || hit.entityId() == null ? "" : hit.entityId().toString());
            case "hit_ship_id" -> AdvancedGraphDocument.Value.string(hit == null || hit.shipId() == null ? "" : hit.shipId().toString());
            case "hit_ship_name" -> AdvancedGraphDocument.Value.string(hit == null || hit.shipName() == null ? "" : hit.shipName());
            default -> null;
        };
    }

    public static boolean write(BlockEntity lidar, String field, AdvancedGraphDocument.Value val){
        if(val == null) return false;
        if("filter".equals(field)) return PropulsionLidarAccess.setFilter(lidar, parseFilter(val.asString()));
        var settings = PropulsionLidarAccess.settings(lidar);
        var next = field.startsWith(DETECT_PREFIX)
                ? settings.withDetection(field.substring(DETECT_PREFIX.length()), val.asBoolean())
                : switch(field){
                    case "exclude_filter" -> settings.withExclude(val.asBoolean());
                    case "binary_signal" -> settings.withBinary(val.asBoolean());
                    case "inverted_signal" -> settings.withInverted(val.asBoolean());
                    default -> null;
                };
        return next != null && (next.equals(settings) || PropulsionLidarAccess.apply(lidar, next));
    }

    // Filter slots as a comma separated list of item ids
    private static String filterText(BlockEntity lidar){
        List<String> ids = new ArrayList<>();
        for(ItemStack stack : PropulsionLidarAccess.filter(lidar)) ids.add(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        return String.join(", ", ids);
    }

    // Accept item ids separated by commas or spaces; unknown ids are skipped
    private static List<ItemStack> parseFilter(String text){
        List<ItemStack> stacks = new ArrayList<>();
        if(text == null) return stacks;
        for(String part : text.toLowerCase(Locale.ROOT).split("[,\\s]+")){
            if(stacks.size() >= PropulsionLidarAccess.FILTER_SLOTS) break;
            ResourceLocation id = ResourceLocation.tryParse(part.strip());
            if(id == null || part.isBlank()) continue;
            BuiltInRegistries.ITEM.getOptional(id).map(ItemStack::new).filter(stack -> !stack.isEmpty()).ifPresent(stacks::add);
        }
        return stacks;
    }
}
