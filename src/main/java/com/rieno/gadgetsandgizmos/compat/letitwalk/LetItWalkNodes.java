package com.rieno.gadgetsandgizmos.compat.letitwalk;

import com.rieno.gadgetsandgizmos.lib.compat.letitwalk.LetItWalkApi;
import com.rieno.gadgetsandgizmos.lib.graph.GraphApi;
import com.rieno.gadgetsandgizmos.lib.graph.GraphHostServices;
import com.rieno.gadgetsandgizmos.lib.graph.GraphNodeDefinition;
import com.rieno.gadgetsandgizmos.lib.graph.GraphNodePresentationRegistry;
import com.rieno.gadgetsandgizmos.lib.graph.GraphValue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Bind addon graph IDs and presentation to the library's native walker API
public final class LetItWalkNodes{
    public static final String PREFIX = "createthrusters:let_it_walk_";
    public static final List<String> ACTIONS = List.of("movement", "parking", "jump", "height", "lean", "flight", "dash",
            "grab", "stop", "status", "climbing", "limb", "jet_mount", "joint", "control_board", "control_desk", "plunger", "connector", "allay", "connector_facing", "signal_lever");
    private static final List<String> READINGS = List.of("status", "control_board", "control_desk", "plunger", "connector", "allay");

    private LetItWalkNodes(){}

    public static void register(){
        register("movement", Map.of("forward", GraphValue.number(0), "strafe", GraphValue.number(0),
                "turn", GraphValue.number(0), "gear", GraphValue.number(1), "gallop", GraphValue.bool(false)));
        register("parking", Map.of("parked", GraphValue.bool(true)));
        register("jump", Map.of("held", GraphValue.bool(true)));
        register("height", Map.of("amount", GraphValue.number(0)));
        register("lean", Map.of("roll", GraphValue.number(0), "pitch", GraphValue.number(0)));
        register("flight", Map.of("enabled", GraphValue.bool(true)));
        register("dash", Map.of("held", GraphValue.bool(true)));
        register("grab", Map.of("held", GraphValue.bool(true)));
        register("stop", Map.of());
        register("status", Map.of());
        register("climbing", Map.of("enabled", GraphValue.bool(true)));
        register("limb", Map.of("index", GraphValue.number(0), "up", GraphValue.number(0), "forward", GraphValue.number(0)));
        register("jet_mount", Map.of("index", GraphValue.number(0), "yaw_steps", GraphValue.number(0), "pitch_steps", GraphValue.number(0)));
        register("joint", Map.of("index", GraphValue.number(0), "joint_mode", GraphValue.string("both"),
                "limb_mode", GraphValue.string("leg"), "rest_offset", GraphValue.number(0), "rest_offset_2", GraphValue.number(0)));
        register("control_board", Map.of("index", GraphValue.number(0), "port", GraphValue.number(0)));
        register("control_desk", Map.of("index", GraphValue.number(0), "port", GraphValue.number(0)));
        register("plunger", Map.of("index", GraphValue.number(0)));
        register("connector", Map.of("index", GraphValue.number(0)));
        register("allay", Map.of("index", GraphValue.number(0)));
        register("connector_facing", Map.of("index", GraphValue.number(0), "direction", GraphValue.string("north")));
        register("signal_lever", Map.of("index", GraphValue.number(0), "power", GraphValue.number(0)));
    }

    private static void register(String action, Map<String, GraphValue> defaults){
        Map<String, String> inputs = new LinkedHashMap<>();
        if(!READINGS.contains(action)) inputs.put("exec", "exec");
        for(String key : List.of("forward", "strafe", "turn", "gear", "gallop", "parked", "held", "amount", "roll", "pitch", "enabled",
                "index", "up", "yaw_steps", "pitch_steps", "joint_mode", "limb_mode", "rest_offset", "rest_offset_2", "port", "direction", "power")){
            if(defaults.containsKey(key)) inputs.put(key, defaults.get(key).type());
        }
        String type = PREFIX + action;
        Map<String, String> outputs = new LinkedHashMap<>();
        outputs.put("exec", "exec");
        for(String key : List.of("available", "assembled", "powered", "parked", "flying", "can_climb", "can_fly")) outputs.put(key, "boolean");
        for(String key : List.of("rpm", "gear", "legs", "arms", "jet_mounts", "spike_mounts", "value")) outputs.put(key, "number");
        GraphApi.nodes("createthrusters").register(new GraphNodeDefinition(type, "let_it_walk", inputs, outputs, true));
        Map<String, List<String>> options = "joint".equals(action)
                ? Map.of("joint_mode", List.of("hinge", "swivel", "both"), "limb_mode", List.of("leg", "arm")) : "connector_facing".equals(action)
                ? Map.of("direction", List.of("north", "south", "east", "west")) : Map.of();
        GraphNodePresentationRegistry.register(type, new GraphNodePresentationRegistry.Presentation(defaults, List.of(), options));
        GraphApi.runtimes("createthrusters").register(type, (ctx, vals) -> {
            var host = ctx.service(GraphHostServices.BLOCK_ENTITY).orElse(null);
            var walker = LetItWalkApi.find(host);
            var state = walker == null ? null : walker.context();
            boolean available = state != null && state.supports(action) && walker.loaded();
            if(available && ctx.executionTriggered() && !READINGS.contains(action)) apply(walker, action, vals);
            if(available) state = walker.context();
            Map<String, GraphValue> res = new LinkedHashMap<>();
            res.put("available", GraphValue.bool(available));
            res.put("assembled", GraphValue.bool(state != null && state.assembled()));
            res.put("powered", GraphValue.bool(available && state.powered()));
            res.put("parked", GraphValue.bool(available && state.parked()));
            res.put("flying", GraphValue.bool(available && state.flying()));
            res.put("can_climb", GraphValue.bool(available && state.canClimb()));
            res.put("can_fly", GraphValue.bool(available && state.canFly()));
            res.put("rpm", GraphValue.number(available ? state.rpm() : 0));
            res.put("gear", GraphValue.number(available ? state.gear() : 0));
            res.put("legs", GraphValue.number(available ? state.legs() + state.arms() : 0));
            res.put("arms", GraphValue.number(available ? state.arms() : 0));
            res.put("jet_mounts", GraphValue.number(available ? state.jetMounts() : 0));
            res.put("spike_mounts", GraphValue.number(available ? state.spikeMounts() : 0));
            res.put("value", GraphValue.number(available && (READINGS.contains(action) && !"status".equals(action) || "signal_lever".equals(action)) ? walker.readings(action, integer(vals, "index"), integer(vals, "port")).getOrDefault("value", 0D) : 0));
            return res;
        });
    }

    private static void apply(LetItWalkApi.Walker walker, String action, Map<String, GraphValue> vals){
        switch(action){
            case "movement" -> walker.move(axis(vals, "forward"), axis(vals, "strafe"), axis(vals, "turn"), integer(vals, "gear"), bool(vals, "gallop"));
            case "parking" -> { walker.park(bool(vals, "parked")); if(walker.parked()) walker.stop(); }
            case "jump" -> walker.jump(bool(vals, "held"));
            case "height" -> walker.height(axis(vals, "amount"));
            case "lean" -> walker.lean(Math.toRadians(Math.clamp(number(vals, "roll"), -25, 25)), Math.toRadians(Math.clamp(number(vals, "pitch"), -25, 25)));
            case "flight" -> walker.flight(bool(vals, "enabled"));
            case "dash" -> walker.dash(bool(vals, "held"));
            case "grab" -> walker.grab(bool(vals, "held"));
            case "climbing" -> walker.climbing(bool(vals, "enabled"));
            case "limb" -> walker.limb(integer(vals, "index"), integer(vals, "up"), integer(vals, "forward"));
            case "jet_mount" -> walker.aim(integer(vals, "index"), integer(vals, "yaw_steps"), integer(vals, "pitch_steps"));
            case "joint" -> walker.joint(integer(vals, "index"), vals.getOrDefault("joint_mode", GraphValue.string("both")).asString(),
                    vals.getOrDefault("limb_mode", GraphValue.string("leg")).asString(), integer(vals, "rest_offset"), integer(vals, "rest_offset_2"));
            case "connector_facing" -> walker.connectorFacing(integer(vals, "index"), net.minecraft.core.Direction.byName(
                    vals.getOrDefault("direction", GraphValue.string("north")).asString()));
            case "signal_lever" -> walker.signal(integer(vals, "index"), integer(vals, "power"));
            case "stop" -> walker.stop();
        }
    }

    private static double number(Map<String, GraphValue> vals, String key){
        double val = vals.getOrDefault(key, GraphValue.number(0)).asNumber();
        return Double.isFinite(val) ? val : 0;
    }
    private static double axis(Map<String, GraphValue> vals, String key){ return Math.clamp(number(vals, key), -1, 1); }
    private static int integer(Map<String, GraphValue> vals, String key){ return (int)Math.clamp(Math.round(number(vals, key)), -32768, 32767); }
    private static boolean bool(Map<String, GraphValue> vals, String key){ return vals.getOrDefault(key, GraphValue.bool(false)).asBoolean(); }
}
