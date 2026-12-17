package com.rieno.gadgetsandgizmos.content.advanced;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.lib.control.hardware.HardwareControllerBindings;
import com.rieno.gadgetsandgizmos.lib.display.ShipInformationDisplayModes;
import com.rieno.gadgetsandgizmos.lib.graph.GraphVariableTypes;
import com.rieno.gadgetsandgizmos.lib.graph.GraphStringOperations;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

import java.util.List;
import java.util.Map;

// Build identical node defaults for the client editor and server integrations
public final class AdvancedGraphNodeFactory {
    public static final int STICKY_NOTE_DEFAULT_WIDTH = 190;
    public static final int STICKY_NOTE_DEFAULT_HEIGHT = 130;

    private static final String HUD_FIELD_LABELS = "HudFieldLabels";
    private static final String WIDGET_ELEMENTS = "WidgetElements";
    private static final int MIN_EXECUTION_OUTPUTS = 2;
    private static final int MAX_EXECUTION_OUTPUTS = 16;
    private static final int MIN_EXECUTION_INPUTS = 2;
    private static final int MAX_EXECUTION_INPUTS = 16;
    private static final double DEFAULT_SMOOTHING_AMOUNT = 0.25D;
    private static final List<String> COMPARE_OPERATOR_OPTIONS =
            List.of("==", ">", "<", ">=", "<=", "!=");
    private static final List<String> FILTER_OPERATION_OPTIONS =
            List.of("==", "!=", ">", "<", "contains", "starts_with");

    private AdvancedGraphNodeFactory() {
    }

    public record Context(String firstGogglesPairId,
                          String nextVariableName,
                          String firstVariableName,
                          String creatorName,
                          String serverTimezone) {
        public static final Context EMPTY =
                new Context("", "variable", "variable");

        public Context {
            firstGogglesPairId = normalize(firstGogglesPairId);
            nextVariableName = fallback(nextVariableName, "variable");
            firstVariableName = fallback(firstVariableName, "variable");
            creatorName = normalize(creatorName);
            serverTimezone = fallback(serverTimezone, "UTC");
        }

        // Preserve existing callers while using the local server zone outside a networked editor
        public Context(String firstGogglesPairId, String nextVariableName, String firstVariableName, String creatorName){
            this(firstGogglesPairId, nextVariableName, firstVariableName, creatorName,
                    com.rieno.gadgetsandgizmos.lib.time.ClockTime.serverTimezone());
        }

        public Context(String firstGogglesPairId, String nextVariableName, String firstVariableName){
            this(firstGogglesPairId, nextVariableName, firstVariableName, "");
        }

        private static String normalize(String value) {
            return value == null ? "" : value.strip();
        }

        private static String fallback(String value, String fallback) {
            String normalized = normalize(value);
            return normalized.isBlank() ? fallback : normalized;
        }
    }

    public static CompoundTag createDefaultData(String type, Context context) {
        if(AdvancedGraphCatalog.isNodeDisabled(type)) return new CompoundTag();
        Context safeContext = context == null ? Context.EMPTY : context;
        CompoundTag data = new CompoundTag();
        if("createthrusters:convert_angle".equals(type)){
            data.putString(com.rieno.gadgetsandgizmos.lib.graph.math.AngleConversionNode.INPUT_TYPE, "radians");
            data.putString(com.rieno.gadgetsandgizmos.lib.graph.math.AngleConversionNode.OUTPUT_TYPE, "degrees");
        }
        if(AdvancedGraphCatalog.usesAngleUnit(type)){
            data.putString(AdvancedGraphCatalog.ANGLE_UNIT_TAG,
                    com.rieno.gadgetsandgizmos.lib.control.math.AngleUnit.RADIANS.id());
        }
        if(GraphSignalRange.usesValueType(type)){
            data.putString(GraphSignalRange.VALUE_TYPE_TAG,
                    com.rieno.gadgetsandgizmos.lib.control.SignalValueType.REDSTONE.id());
        }
        com.rieno.gadgetsandgizmos.lib.graph.GraphNodePresentationRegistry.initialize(type, data);
        if("createthrusters:lua".equals(type)){
            data.putBoolean(com.rieno.gadgetsandgizmos.lib.script.ScriptPorts.TRACKED, true);
            data.putString(com.rieno.gadgetsandgizmos.lib.graph.LuaGraphNode.SOURCE,
                    com.rieno.gadgetsandgizmos.lib.graph.LuaGraphNode.DEFAULT_SOURCE);
            CompoundTag inputs = new CompoundTag();
            inputs.putString("value", "any");
            data.put("DynamicInputs", inputs);
            CompoundTag outputs = new CompoundTag();
            outputs.putString("result", "any");
            data.put("DynamicOutputs", outputs);
            CompoundTag defaults = new CompoundTag();
            defaults.put("name", graphDefault("string", "Lua"));
            defaults.put("value", graphDefault("number", 0));
            data.put("Defaults", defaults);
        }
        if("createthrusters:time".equals(type))
            com.rieno.gadgetsandgizmos.lib.graph.TimeGraphNode.initializeTimezone(data, safeContext.serverTimezone());
        if("createthrusters:command".equals(type)){
            CompoundTag defaults = new CompoundTag();
            defaults.put("command", graphDefault("string", ""));
            data.put("Defaults", defaults);
        }
        if("camera".equals(type) || "control_camera".equals(type)){
            CompoundTag defaults = new CompoundTag();
            defaults.put("max_ray_length", graphDefault("number", 64.0D));
            defaults.put("rays_per_second", graphDefault("number", 20.0D));
            defaults.put("filter", graphDefault("string", ""));
            defaults.put("mode", graphDefault("string", "control_camera".equals(type) ? "Manual" : "Locked"));
            defaults.put("fov", graphDefault("number", 70.0D));
            defaults.put("flashlight", graphDefault("boolean", false));
            defaults.put("orientation_mode", graphDefault("string", "local"));
            defaults.put("auto_tracking", graphDefault("boolean", false));
            defaults.put("lock_target", graphDefault("boolean", false));
            defaults.put("pan", graphDefault("number", 0.0D));
            defaults.put("tilt", graphDefault("number", 0.0D));
            data.put("Defaults", defaults);
            CompoundTag opts = new CompoundTag();
            for(var entry : Map.of("filter", com.rieno.gadgetsandgizmos.lib.view.ViewRaycast.Category.optionIds(),
                    "mode", List.of("Locked", "Sentry", "Manual"),
                    "orientation_mode", List.of("local", "global")).entrySet()){
                ListTag vals = new ListTag();
                entry.getValue().forEach(val -> vals.add(StringTag.valueOf(val)));
                opts.put(entry.getKey(), vals);
            }
            data.put("InputOptions", opts);
        }
        if("camera".equals(type) || "control_camera".equals(type) || "acc_display_camera_source".equals(type)){
            CompoundTag labels = new CompoundTag();
            labels.putString("target", "acc_display_camera_source".equals(type) ? "Display Target" : "Camera Target");
            labels.putString("source", "Camera Source");
            if("acc_display_camera_source".equals(type)) labels.putString("active", "Active");
            labels.putString("exec", "Execution");
            if("camera".equals(type)) labels.putString("auto_tracking", "AutoTracking");
            if("camera".equals(type)) labels.putString("lock_target", "LockTarget");
            if("camera".equals(type)) labels.putString("interact_with_hit", "Interact with Hit");
            data.put(AdvancedGraphCatalog.INPUT_LABELS_TAG, labels);
            if("camera".equals(type)){
                CompoundTag outputs = new CompoundTag();
                outputs.putString("ray_cast", "Ray-cast");
                outputs.putString("hit_x", "Hit X");
                outputs.putString("hit_y", "Hit Y");
                outputs.putString("hit_z", "Hit Z");
                outputs.putString("is_sub_level", "Is Sub-level");
                data.put("OutputLabels", outputs);
            }
        }
        if("acc_display_camera_source".equals(type) || "acc_display_external".equals(type)){
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("name", graphDefault("string", ""));
            if("acc_display_camera_source".equals(type)) defaults.put("active", graphDefault("boolean", true));
            data.put("Defaults", defaults);
        }
        if ("constant_color".equals(type)) data.putInt("Value", 0xFFFFFFFF);
        if("createthrusters:length".equals(type) || "createthrusters:strip_json".equals(type)){
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("value", graphDefault("string", ""));
            data.put("Defaults", defaults);
        }
        if ("desmos_plot_point".equals(type)) {
            CompoundTag defaults = new CompoundTag();
            defaults.put("x_functionality", graphDefault("string", "ignore"));
            defaults.put("color", graphDefault("number", 0xFF25C6D8));
            data.put("Defaults", defaults);
            CompoundTag options = new CompoundTag();
            ListTag modes = new ListTag();
            for (String mode : com.rieno.gadgetsandgizmos.lib.plot.PlotPointTimeline.XMode.optionIds()) {
                modes.add(StringTag.valueOf(mode));
            }
            options.put("x_functionality", modes);
            data.put("InputOptions", options);
        }
        if ("get_block_data".equals(type) || "set_block_data".equals(type)) {
            data.putBoolean(AdvancedGraphCatalog.MERGE_LIKE_PORTS_TAG, false);
        }
        if ("sticky_note".equals(type)) {
            data.putString("Text", "# Note");
            data.putInt("Width", STICKY_NOTE_DEFAULT_WIDTH);
            data.putInt("Height", STICKY_NOTE_DEFAULT_HEIGHT);
        }
        if("createthrusters:gradient".equals(type)){
            data.put(com.rieno.gadgetsandgizmos.lib.graph.GradientGraphNode.PRESET,
                    com.rieno.gadgetsandgizmos.lib.graph.GradientGraphNode.preset(data).write());
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("value", graphDefault("number", 0.0D));
            data.put("Defaults", defaults);
        }
        if ("image_reference".equals(type)) {
            data.putString("Source", "");
            data.putInt("Width", 240);
            data.putInt("Height", 180);
        }
        if ("event_trigger".equals(type)) data.putString("Event", "custom");
        if("watch_chat".equals(type) || "send_chat_message".equals(type) || "createthrusters:announce".equals(type)){
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("watch_chat".equals(type) ? "start_word" : "message", graphDefault("string", ""));
            if("watch_chat".equals(type)){
                defaults.put("players", graphDefault("list", new CompoundTag()));
                defaults.put("hide_message", graphDefault("boolean", false));
            }else{
                List<String> players = safeContext.creatorName().isBlank()
                        ? List.of() : List.of(safeContext.creatorName());
                defaults.put("players", GraphRuntime.fromLibraryValue(
                        com.rieno.gadgetsandgizmos.lib.graph.GraphValue.list(players)).toTag());
            }
            data.put("Defaults", defaults);
            if("send_chat_message".equals(type)) data.putBoolean(AdvancedGraphCatalog.CHAT_BROADCAST_TAG, false);
        }
        if("createthrusters:announce".equals(type)){
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("action", graphDefault("string", "title"));
            defaults.put("text_format", graphDefault("string", "plain"));
            defaults.put("color_mode", graphDefault("string", "custom"));
            defaults.put("color", graphDefault("number", -1));
            defaults.put("fade_in", graphDefault("number", 10));
            defaults.put("stay", graphDefault("number", 70));
            defaults.put("fade_out", graphDefault("number", 20));
            defaults.put("time_unit", graphDefault("string", "ticks"));
            CompoundTag options = data.getCompound("InputOptions");
            Map<String, List<String>> choices = new java.util.LinkedHashMap<>();
            choices.put("action", com.rieno.gadgetsandgizmos.lib.chat.ServerTitleApi.Action.options());
            choices.put("time_unit", com.rieno.gadgetsandgizmos.lib.chat.ServerTitleApi.TimeUnit.options());
            choices.put("text_format", List.of("plain", "json"));
            choices.put("color_mode", List.of("custom", "message"));
            for(String port : List.of("bold", "italic", "underlined", "strikethrough", "obfuscated")){
                defaults.put(port, graphDefault("string", "inherit"));
                choices.put(port, com.rieno.gadgetsandgizmos.lib.chat.ServerTitleApi.Text.flagOptions());
            }
            choices.forEach((port, values) -> {
                ListTag entries = new ListTag();
                values.forEach(value -> entries.add(StringTag.valueOf(value)));
                options.put(port, entries);
            });
            data.put("Defaults", defaults);
            data.put("InputOptions", options);
        }
        if ("gamepad_input".equals(type)) {
            HardwareControllerBindings.options().stream().findFirst().ifPresent(option -> {
                data.putString("BindingId", option.id());
                data.putString("BindingLabel", option.label());
            });
        }
        if ("event_named_controller".equals(type) || "send_named_controller_event".equals(type)) {
            data.putString("Event", "event");
        }
        if ("send_named_controller_event".equals(type)) {
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("distance", graphDefault("number", 0.0D));
            data.put("Defaults", defaults);
        }
        if ("split_string".equals(type)
                || "substring".equals(type)
                || "find_in_string".equals(type)) {
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("string", graphDefault("string", ""));
            if ("split_string".equals(type)) {
                defaults.put("delimiter", graphDefault("string", ","));
                defaults.put("mode", graphDefault("string",
                        GraphStringOperations.SplitMode.DELIMITER.id()));
                CompoundTag options = data.getCompound("InputOptions");
                putOptions(options, "mode", GraphStringOperations.SplitMode.optionIds());
                data.put("InputOptions", options);
            } else if ("substring".equals(type)) {
                defaults.put("start_index", graphDefault("number", 0.0D));
                defaults.put("end_index", graphDefault("number", 0.0D));
            } else {
                defaults.put("search", graphDefault("string", ""));
            }
            data.put("Defaults", defaults);
        }
        if ("str_split".equals(type) || "str_parse_array".equals(type)
                || "str_join_array".equals(type) || "str_regex".equals(type)
                || "math_atan2".equals(type) || "math_power".equals(type)
                || "math_ln".equals(type) || "math_log".equals(type)
                || "math_average".equals(type) || "arr_slice".equals(type)
                || "arr_filter".equals(type)) {
            CompoundTag defaults = data.getCompound("Defaults");
            if ("str_split".equals(type)) defaults.put("Split On", graphDefault("string", ","));
            if ("str_parse_array".equals(type)) defaults.put("Delimiter", graphDefault("string", ","));
            if ("str_join_array".equals(type)) defaults.put("Separator", graphDefault("string", ", "));
            if ("str_regex".equals(type)) defaults.put("Pattern", graphDefault("string", ".*"));
            if ("math_atan2".equals(type)) defaults.put("X", graphDefault("number", 1.0D));
            if ("math_power".equals(type)) {
                defaults.put("Base", graphDefault("number", 1.0D));
                defaults.put("Exp", graphDefault("number", 1.0D));
            }
            if ("math_ln".equals(type)) defaults.put("In", graphDefault("number", 1.0D));
            if ("math_log".equals(type)) {
                defaults.put("In", graphDefault("number", 10.0D));
                defaults.put("Base", graphDefault("number", 10.0D));
            }
            if ("math_average".equals(type)) defaults.put("Samples", graphDefault("number", 10.0D));
            if ("arr_slice".equals(type)) defaults.put("End", graphDefault("number", 1.0D));
            if ("arr_filter".equals(type)) {
                defaults.put("Operation", graphDefault("string", "=="));
                CompoundTag inputOptions = data.getCompound("InputOptions");
                ListTag operations = new ListTag();
                for (String operation : FILTER_OPERATION_OPTIONS) {
                    operations.add(StringTag.valueOf(operation));
                }
                inputOptions.put("Operation", operations);
                data.put("InputOptions", inputOptions);
            }
            data.put("Defaults", defaults);
        }
        // -----------------------------------------------------SHIP DEFAULTS-----------------------------------------------------

        if("ship_dock".equals(type)){
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("dock", graphDefault("string", ""));
            data.put("Defaults", defaults);
            CompoundTag labels = data.getCompound("InputLabels");
            labels.putString("dock", "Ship Dock");
            data.put("InputLabels", labels);
        }

        if ("ship_navigate".equals(type)) {
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("target_point", graphDefault("string", "center_of_mass"));
            data.put("Defaults", defaults);
        }
        if ("ship_flight_behavior".equals(type)) {
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("behavior", graphDefault(
                    "string", AdvancedGraphCatalog.defaultShipFlightBehavior()));
            data.put("Defaults", defaults);
        }
        if ("ship_initialize".equals(type)) {
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("control_mode", graphDefault(
                    "string", AdvancedGraphCatalog.defaultShipControlMode()));
            data.put("Defaults", defaults);
        }
        if (AdvancedGraphCatalog.isShipCouplerCommandType(type)) {
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("endpoint", graphDefault("number", -1.0D));
            data.put("Defaults", defaults);
        }
        if (AdvancedGraphCatalog.isShipSpeedNode(type)) {
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("speed", graphDefault(
                    "number", AdvancedGraphCatalog.defaultShipSpeedPercent(type)));
            data.put("Defaults", defaults);
            data.putBoolean(AdvancedGraphCatalog.SHIP_SPEED_PERCENT_TAG, true);
        }
        if ("ship_telemetry".equals(type)) {
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("collision_detection_distance", graphDefault(
                    "number",
                    AdvancedGraphCatalog.DEFAULT_COLLISION_DETECTION_DISTANCE));
            defaults.put("collision_poll_rate", graphDefault(
                    "number", AdvancedGraphCatalog.DEFAULT_COLLISION_POLL_RATE));
            data.put("Defaults", defaults);
        }
        if ("ship_follow".equals(type)) {
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("follow_distance", graphDefault("number", 8.0D));
            data.put("Defaults", defaults);
        }
        if(com.rieno.gadgetsandgizmos.lib.graph.ScmChunkLoadingNode.TYPE.equals(type)){
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("enabled", graphDefault("boolean", false));
            data.put("Defaults", defaults);
        }
        if("ship_max_speed".equals(type)){
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("speed", graphDefault("number", 0.0D));
            data.put("Defaults", defaults);
        }
        if("ship_follow".equals(type) || "ship_climb".equals(type) || "ship_navigate".equals(type)){
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("avoid_collisions", graphDefault("boolean", false));
            data.put("Defaults", defaults);
        }
        if (AdvancedGraphCatalog.isConstructorType(type)) {
            data.putBoolean(AdvancedGraphCatalog.DYNAMIC_CONSTRUCTOR_TAG, true);
            CompoundTag inputs = new CompoundTag();
            CompoundTag labels = new CompoundTag();
            CompoundTag defaults = data.getCompound("Defaults");
            String port = "list_create".equals(type) ? "value_1" : "field_1";
            inputs.putString(port, "any");
            labels.putString(port, "list_create".equals(type) ? "Value 1" : "Field 1");
            defaults.put(port, graphDefault("string", ""));
            data.put("DynamicInputs", inputs);
            data.put(AdvancedGraphCatalog.INPUT_LABELS_TAG, labels);
            data.put("Defaults", defaults);
        }
        if ("portable_tracker".equals(type)
                && !safeContext.firstGogglesPairId().isBlank()) {
            data.putString("GogglesPair", safeContext.firstGogglesPairId());
        }
        if ("ship_tracker".equals(type)) {
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("filter", graphDefault("string", "All"));
            defaults.put("tracking_distance", graphDefault("number", 128.0D));
            data.put("Defaults", defaults);
        }
        if ("mouse_input".equals(type)) {
            data.putString("MouseInput", "left_click");
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("capture_input", graphDefault("boolean", true));
            defaults.put("reset_axis", graphDefault("boolean", false));
            defaults.put("timeout", graphDefault("number", 20.0D));
            data.put("Defaults", defaults);
        }
        if ("lqr_controller".equals(type)) {
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("target", graphDefault("number", 0.0D));
            defaults.put("actual", graphDefault("number", 0.0D));
            defaults.put("gain", graphDefault("number", 1.0D));
            defaults.put("feed_forward", graphDefault("number", 0.0D));
            defaults.put("min", graphDefault("number", -1.0D));
            defaults.put("max", graphDefault("number", 1.0D));
            data.put("Defaults", defaults);
        }
        if ("adrc".equals(type)) {
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("target", graphDefault("number", 0.0D));
            defaults.put("actual", graphDefault("number", 0.0D));
            defaults.put("delta_time", graphDefault("number", 0.05D));
            defaults.put("controller_bandwidth", graphDefault("number", 1.0D));
            defaults.put("observer_bandwidth", graphDefault("number", 4.0D));
            defaults.put("plant_gain", graphDefault("number", 1.0D));
            defaults.put("output_limit", graphDefault("number", 1.0D));
            data.put("Defaults", defaults);
        }
        if("local_redstone_input".equals(type)){
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("face", graphDefault("direction", "north"));
            data.put("Defaults", defaults);
        }
        if (isPulseBehaviorInputType(type)) data.putString("PulseBehavior", "both");
        if ("variable_set".equals(type)) data.putString("Variable", safeContext.nextVariableName());
        if ("variable_get".equals(type) || "event_variable_change".equals(type)) {
            data.putString("Variable", safeContext.firstVariableName());
        }
        if ("delay".equals(type) || "debounce".equals(type)) data.putInt("Ticks", 20);
        if ("event_periodic".equals(type)) data.putInt("Period", 20);
        if ("random_int".equals(type)) {
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("max", graphDefault("number", 2.0D));
            data.put("Defaults", defaults);
        }
        if ("random_float_in_range".equals(type) || "random_int_in_range".equals(type)) {
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("min", graphDefault("number", 0.0D));
            defaults.put("max", graphDefault("number", 1.0D));
            data.put("Defaults", defaults);
        }
        if ("switch".equals(type)) {
            data.putString(AdvancedGraphCatalog.SWITCH_TYPE_TAG,
                    AdvancedGraphCatalog.SWITCH_EXECUTION_TYPE);
        }
        if (isExecutionSplitterType(type)) {
            data.putInt("OutputCount", MIN_EXECUTION_OUTPUTS);
            putExecutionOutputs(type, data, MIN_EXECUTION_OUTPUTS);
        }
        if (isExecutionCombinerType(type)) {
            data.putInt("InputCount", MIN_EXECUTION_INPUTS);
            putExecutionInputs(data, MIN_EXECUTION_INPUTS);
        }
        if ("convert_type".equals(type)) {
            data.putString("OutputType", "string");
            CompoundTag outputs = new CompoundTag();
            outputs.putString("value", "string");
            data.put("DynamicOutputs", outputs);
        }
        if("do_n".equals(type)){
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("count", graphDefault("number", 1));
            defaults.put("reset", graphDefault("boolean", false));
            data.put("Defaults", defaults);
        }
        if("count".equals(type)){
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("step", graphDefault("number", 1));
            defaults.put("decrement", graphDefault("boolean", false));
            defaults.put("reset", graphDefault("boolean", false));
            defaults.put("remember_count", graphDefault("boolean", false));
            data.put("Defaults", defaults);
        }
        if("bounded_loop".equals(type)){
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("iterations", graphDefault("number", 1));
            data.put("Defaults", defaults);
        }
        if("flip_flop".equals(type)){
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("flip_on", graphDefault("string", "Every Pulse"));
            defaults.put("skip_pulses", graphDefault("number", 0));
            data.put("Defaults", defaults);
            CompoundTag options = data.getCompound("InputOptions");
            ListTag modes = new ListTag();
            com.rieno.gadgetsandgizmos.lib.graph.GraphCounters.FlipMode.optionLabels().forEach(mode -> modes.add(StringTag.valueOf(mode)));
            options.put("flip_on", modes);
            data.put("InputOptions", options);
        }
        if ("compare".equals(type) || "pulse_if".equals(type)) {
            CompoundTag defaults = new CompoundTag();
            defaults.put("operator", graphDefault("string", "=="));
            data.put("Defaults", defaults);
            putCompareOperatorOptions(data);
        }
        if("lerp".equals(type) || "ramp".equals(type)){
            CompoundTag defaults = data.getCompound("Defaults");
            if("lerp".equals(type)){
                defaults.put("a", graphDefault("number", 0));
                defaults.put("b", graphDefault("number", 1));
                defaults.put("amount", graphDefault("number", .1));
            }else{
                defaults.put("value", graphDefault("number", 1));
                defaults.put("rise", graphDefault("number", .1));
                defaults.put("fall", graphDefault("number", .1));
                defaults.put("reset_delay", graphDefault("number", 0));
            }
            data.put("Defaults", defaults);
        }
        if ("smoothing".equals(type)) {
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("amount", graphDefault("number", DEFAULT_SMOOTHING_AMOUNT));
            data.put("Defaults", defaults);
        }
        // -----------------------------------------------------HUD DEFAULTS------------------------------------------------------

        if (isHudType(type)) {
            data.putString("Label", isAccDisplayWidgetType(type) ? "ACC Display"
                    : "advanced_hud_element".equals(type) ? "Advanced HUD" : "HUD");
            CompoundTag inputs = data.getCompound("DynamicInputs");
            inputs.putString("value", "any");
            data.put("DynamicInputs", inputs);
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("value", graphDefault("string", ""));
            defaults.put("visible", graphDefault("boolean", true));
            if (isAccDisplayWidgetType(type)) {
                defaults.put("label", graphDefault("string", "Widget"));
                defaults.put("x", graphDefault("number", 4.0D));
                defaults.put("y", graphDefault("number", 4.0D));
                defaults.put("width", graphDefault("number", 132.0D));
                defaults.put("height", graphDefault("number", 64.0D));
                defaults.put("rotation", graphDefault("number", 0.0D));
                defaults.put("scale", graphDefault("number", 1.0D));
                defaults.put("font_size", graphDefault("number",
                        AdvancedHudElementStyle.DEFAULT_FONT_SIZE));
                defaults.put("color", graphDefault("number",
                        AdvancedHudElementStyle.DEFAULT_TEXT_COLOR));
                defaults.put("background_color", graphDefault("number",
                        AdvancedHudElementStyle.DEFAULT_WIDGET_BACKGROUND_COLOR));
                defaults.put("accent_color", graphDefault("number",
                        AdvancedHudElementStyle.DEFAULT_WIDGET_ACCENT_COLOR));
                defaults.put("track_color", graphDefault("number",
                        AdvancedHudElementStyle.DEFAULT_WIDGET_TRACK_COLOR));
                defaults.put("border_color", graphDefault("number", 0xFF527185));
                defaults.put("border_width", graphDefault("number", 1.0D));
                defaults.put("border_radius", graphDefault("number", 4.0D));
                defaults.put("minimum", graphDefault("number", 0.0D));
                defaults.put("maximum", graphDefault("number", 1.0D));
            }
            data.put("Defaults", defaults);
            CompoundTag labels = new CompoundTag();
            labels.putString("value", "Value");
            data.put(HUD_FIELD_LABELS, labels);
            if ("advanced_hud_element".equals(type) || isAccDisplayWidgetType(type)) {
                data.putInt("WidgetWidth", 140);
                data.putInt("WidgetHeight", 72);
                ListTag elements = new ListTag();
                if (isAccDisplayWidgetType(type)) {
                    data.putString("WidgetType", "text");
                    CompoundTag elm = new CompoundTag();
                    elm.putBoolean("ManagedWidget", true);
                    elm.putString("Type", "text");
                    elm.putString("Text", "Widget");
                    elm.putInt("X", 4);
                    elm.putInt("Y", 4);
                    elm.putInt("W", 132);
                    elm.putInt("H", 64);
                    bindManagedAccWidget(elm);
                    AdvancedHudElementStyle.applyDefaults(elm);
                    elements.add(elm);
                }
                data.put(WIDGET_ELEMENTS, elements);
            }
        }
        if(isAccDisplayWidgetType(type)) AdvancedDisplayWidgets.initialize(type, data);
        if("acc_display_compute_module_stats".equals(type)){
            var defaults = data.getCompound("Defaults");
            var attached = new CompoundTag(); attached.putString("NodeId", "attached"); attached.putString("Label", "Attached");
            defaults.put("target", graphDefault("target", attached));
            defaults.put("visible", graphDefault("boolean", true));
            data.put("Defaults", defaults);
        }
        if ("acc_display_graph".equals(type) || "acc_display_plotter".equals(type)
                || "acc_display_external".equals(type)
                || "acc_display_crn".equals(type)
                || "acc_display_shipping_information".equals(type)
                || "acc_display_compute_temperature".equals(type)
                || "acc_display_scm_information".equals(type)) {
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("visible", graphDefault("boolean", true));
            if ("acc_display_plotter".equals(type)) {
                defaults.put("value", graphDefault("number", 0.0D));
            }
            if ("acc_display_crn".equals(type) || "acc_display_shipping_information".equals(type)) {
                data.putString("DisplayMode",
                        ShipInformationDisplayModes.DEFAULT);
                defaults.put("text", graphDefault("string", ""));
            }
            if ("acc_display_scm_information".equals(type)) {
                for (String port : AdvancedGraphCatalog.get(type).inputs().keySet()) {
                    if (port.startsWith("show_")) {
                        defaults.put(port, graphDefault("boolean", false));
                    }
                }
            }
            defaults.put("x", graphDefault("number", 0.0D));
            defaults.put("y", graphDefault("number", 0.0D));
            defaults.put("width", graphDefault("number", 320.0D));
            defaults.put("height", graphDefault("number", 180.0D));
            defaults.put("scale", graphDefault("number", 1.0D));
            defaults.put("rotation", graphDefault("number", 0.0D));
            data.put("Defaults", defaults);
        }
        if("local_gravity".equals(type)){
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("active", graphDefault("boolean", true));
            defaults.put("down", graphDefault("direction", "down"));
            data.put("Defaults", defaults);
        }
        if ("acc_display_mode".equals(type)) {
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("mode", graphDefault("string", com.rieno.gadgetsandgizmos.lib.display.DisplaySurfaceLayout.AUTO));
            data.put("Defaults", defaults);
            CompoundTag inputOptions = data.getCompound("InputOptions");
            ListTag opts = new ListTag();
            com.rieno.gadgetsandgizmos.lib.display.DisplaySurfaceLayout.MODES.forEach(
                    mode -> opts.add(StringTag.valueOf(mode)));
            inputOptions.put("mode", opts);
            data.put("InputOptions", inputOptions);
        }
        if ("play_sound".equals(type)) {
            CompoundTag defaults = data.getCompound("Defaults");
            defaults.put("sound", graphDefault("string", "minecraft:block.note_block.pling"));
            defaults.put("world", graphDefault("boolean", false));
            defaults.put("x", graphDefault("number", 0.0));
            defaults.put("y", graphDefault("number", 0.0));
            defaults.put("z", graphDefault("number", 0.0));
            defaults.put("volume", graphDefault("number", 1.0));
            defaults.put("pitch", graphDefault("number", 1.0));
            defaults.put("loop", graphDefault("boolean", false));
            data.put("Defaults", defaults);
        }
        if ("variable_set".equals(type)) {
            CompoundTag inputs = new CompoundTag();
            inputs.putString("default", "boolean");
            inputs.putString("value", "boolean");
            data.put("DynamicInputs", inputs);
            CompoundTag outputs = new CompoundTag();
            outputs.putString("value", "boolean");
            data.put("DynamicOutputs", outputs);
            data.putString("VariableType", "boolean");
            CompoundTag defaults = new CompoundTag();
            CompoundTag typeTag = new CompoundTag();
            CompoundTag typePayload = new CompoundTag();
            typeTag.putString("Type", "string");
            typePayload.putString("Value", "boolean");
            typeTag.put("Payload", typePayload);
            defaults.put("type", typeTag);
            CompoundTag val = new CompoundTag();
            CompoundTag valuePayload = new CompoundTag();
            val.putString("Type", "boolean");
            valuePayload.putBoolean("Value", false);
            val.put("Payload", valuePayload);
            defaults.put("default", val);
            data.put("Defaults", defaults);
            putVariableTypeOptions(data);
        }
        if ("curve".equals(type)) {
            com.rieno.gadgetsandgizmos.lib.graph.CurveGraphNode.initialize(data);
        }
        // -----------------------------------------------------WORKER GRAPH-----------------------------------------------------

        if (type.startsWith("worker_") || "request_worker_task".equals(type)
                || "cancel_worker_task".equals(type)) {
            putWorkerDefaults(type, data);
        }
        var collection = AdvancedGraphCatalog.collectionNode(type);
        if(collection != null){
            CompoundTag defaults = data.getCompound("Defaults");
            collection.defaults().forEach((port, value) -> defaults.put(port, GraphRuntime.fromLibraryValue(value).toTag()));
            data.put("Defaults", defaults);
        }
        var math = AdvancedGraphCatalog.mathNode(type);
        if(math != null){
            CompoundTag defaults = data.getCompound("Defaults");
            math.defaults().forEach((port, val) -> {
                if(math.definition().inputs().containsKey(port) || "createthrusters:convert_angle".equals(type)){
                    defaults.put(port, GraphRuntime.fromLibraryValue(val).toTag());
                }
            });
            data.put("Defaults", defaults);
        }
        if("createthrusters:convert_unit".equals(type)){
            com.rieno.gadgetsandgizmos.lib.graph.math.UnitConversionNode.synchronize(data);
        }
        putScmInputDefaults(type, data);
        TelemetryGraphNodes.configure(type, data);
        return data;
    }

    // Add persisted defaults and direct selector choices for the worker graph node library
    private static void putWorkerDefaults(String type, CompoundTag data) {
        CompoundTag defaults = data.getCompound("Defaults");
        CompoundTag options = data.getCompound("InputOptions");
        switch (type) {
            case "worker_routine" -> {
                defaults.put("workers", graphDefault("string", "All assigned workers"));
                defaults.put("loop_routine", graphDefault("boolean", true));
                defaults.put("idle_delay", graphDefault("number", 20.0D));
            }
            case "worker_task_event" -> {
                defaults.put("task_name", graphDefault("string", "Worker Task"));
                defaults.put("default_priority", graphDefault("number", 0.0D));
                defaults.put("interrupt_policy", graphDefault("string", "interrupt_current"));
                defaults.put("resume_previous_task", graphDefault("boolean", true));
                defaults.put("allow_re_entry", graphDefault("boolean", false));
                putOptions(options, "interrupt_policy", List.of("interrupt_current", "queue", "only_when_idle"));
            }
            case "worker_source_container", "worker_destination_container" -> {
                defaults.put("mode", graphDefault("string", "automatic"));
                defaults.put("preference", graphDefault("string", "nearest"));
                defaults.put("search_range", graphDefault("number", 0.0D));
                putOptions(options, "mode", List.of("automatic", "specific"));
                putOptions(options, "preference", "worker_source_container".equals(type)
                        ? List.of("nearest", "highest_stock", "priority", "any")
                        : List.of("nearest", "most_space", "priority", "any"));
            }
            case "worker_item_filter" -> {
                defaults.put("mode", graphDefault("string", "allow_list"));
                defaults.put("filter_type", graphDefault("string", "item"));
                defaults.put("items", graphDefault("string", ""));
                defaults.put("match_components", graphDefault("boolean", false));
                defaults.put("ignore_damage", graphDefault("boolean", false));
                defaults.put("match_mod", graphDefault("string", ""));
                defaults.put("enabled", graphDefault("boolean", true));
                putOptions(options, "mode", List.of("allow_list", "deny_list"));
                putOptions(options, "filter_type", List.of("item", "tag"));
            }
            case "worker_fluid_filter" -> {
                defaults.put("mode", graphDefault("string", "allow_list"));
                defaults.put("filter_type", graphDefault("string", "fluid"));
                defaults.put("fluids", graphDefault("string", ""));
                defaults.put("match_components", graphDefault("boolean", false));
                defaults.put("enabled", graphDefault("boolean", true));
                putOptions(options, "mode", List.of("allow_list", "deny_list"));
                putOptions(options, "filter_type", List.of("fluid", "tag"));
            }
            case "worker_tag_filter" -> {
                defaults.put("mode", graphDefault("string", "allow_list"));
                defaults.put("match", graphDefault("string", "any"));
                defaults.put("tags", graphDefault("string", ""));
                putOptions(options, "mode", List.of("allow_list", "deny_list"));
                putOptions(options, "match", List.of("any", "all"));
            }
            case "worker_move_items" -> {
                defaults.put("amount", graphDefault("number", 1728.0D));
                defaults.put("amount_mode", graphDefault("string", "up_to"));
                defaults.put("retry", graphDefault("boolean", true));
                defaults.put("timeout", graphDefault("number", 0.0D));
                putOptions(options, "amount_mode", List.of("exact", "up_to", "no_limit"));
            }
            case "worker_move_fluid" -> {
                defaults.put("amount", graphDefault("number", 27000.0D));
                defaults.put("amount_mode", graphDefault("string", "up_to"));
                defaults.put("retry", graphDefault("boolean", true));
                defaults.put("timeout", graphDefault("number", 0.0D));
                putOptions(options, "amount_mode", List.of("exact", "up_to"));
            }
            case "worker_move_fe" -> {
                defaults.put("amount", graphDefault("number", 100000.0D));
                defaults.put("amount_mode", graphDefault("string", "up_to"));
                defaults.put("minimum_source_reserve", graphDefault("number", 0.0D));
                defaults.put("retry", graphDefault("boolean", true));
                putOptions(options, "amount_mode", List.of("exact", "up_to"));
            }
            case "worker_deposit" -> {
                defaults.put("amount_mode", graphDefault("string", "all"));
                defaults.put("retry", graphDefault("boolean", true));
                defaults.put("return_remainder", graphDefault("boolean", true));
                putOptions(options, "amount_mode", List.of("all", "exact", "up_to"));
            }
            case "worker_process" -> {
                defaults.put("operation", graphDefault("string", ""));
                defaults.put("count", graphDefault("number", 1.0D));
                defaults.put("collect_result", graphDefault("boolean", true));
                defaults.put("timeout", graphDefault("number", 0.0D));
            }
            case "worker_craft" -> {
                defaults.put("count", graphDefault("number", 1.0D));
                defaults.put("use_worker_inventory", graphDefault("boolean", true));
            }
            case "worker_give_items" -> {
                defaults.put("follow_recipient", graphDefault("boolean", true));
                defaults.put("drop_if_full", graphDefault("boolean", true));
                defaults.put("timeout", graphDefault("number", 0.0D));
            }
            case "worker_move_to" -> {
                defaults.put("target_mode", graphDefault("string", "target"));
                defaults.put("player", graphDefault("string", ""));
                defaults.put("entity", graphDefault("string", ""));
                defaults.put("position", graphDefault("string", ""));
                defaults.put("stopping_distance", graphDefault("number", 1.5D));
                defaults.put("follow_moving_target", graphDefault("boolean", true));
                defaults.put("timeout", graphDefault("number", 0.0D));
                putOptions(options, "target_mode", List.of("target", "player", "entity", "position", "home"));
            }
            case "request_worker_task" -> {
                defaults.put("task", graphDefault("string", "Worker Task"));
                defaults.put("workers", graphDefault("string", "All assigned workers"));
                defaults.put("request_type", graphDefault("string", "items"));
                defaults.put("destination_type", graphDefault("string", "container"));
                defaults.put("items", graphDefault("string", ""));
                defaults.put("item_amount", graphDefault("number", 1.0D));
                defaults.put("fluids", graphDefault("string", ""));
                defaults.put("fluid_amount", graphDefault("number", 1000.0D));
                defaults.put("fe_amount", graphDefault("number", 100000.0D));
                defaults.put("destination_player", graphDefault("string", ""));
                defaults.put("can_craft", graphDefault("boolean", false));
                defaults.put("priority", graphDefault("number", 0.0D));
                defaults.put("interrupt", graphDefault("string", "use_task_default"));
                defaults.put("wait_for_completion", graphDefault("boolean", false));
                putOptions(options, "request_type", List.of("items", "fluids", "fe", "multiple"));
                putOptions(options, "destination_type", List.of("player", "container"));
                putOptions(options, "interrupt", List.of("use_task_default", "force_interrupt", "queue", "only_if_idle"));
            }
            default -> {
            }
        }
        if (!defaults.isEmpty()) data.put("Defaults", defaults);
        if (!options.isEmpty()) data.put("InputOptions", options);
    }

    // Add a fixed set of direct node selector choices
    private static void putOptions(CompoundTag options, String port, List<String> values) {
        ListTag entries = new ListTag();
        for (String value : values) entries.add(StringTag.valueOf(value));
        options.put(port, entries);
    }

    public static CompoundTag graphDefault(String type, Object val) {
        CompoundTag entry = new CompoundTag();
        CompoundTag payload = new CompoundTag();
        entry.putString("Type", type);
        if (val instanceof Boolean bool) payload.putBoolean("Value", bool);
        else if (val instanceof Number num) payload.putDouble("Value", num.doubleValue());
        else if (val instanceof CompoundTag compound) payload.merge(compound.copy());
        else payload.putString("Value", String.valueOf(val));
        entry.put("Payload", payload);
        return entry;
    }

    // Get the variable choices from the published graph types
    public static List<String> variableTypeOptions(){
        return GraphVariableTypes.options(AdvancedGraphCatalog.registry());
    }

    public static void putVariableTypeOptions(CompoundTag data){
        GraphVariableTypes.putOptions(data, variableTypeOptions());
    }

    // Keep legacy SCM nodes armed when no explicit input value was saved
    public static void putCameraControlDefaults(String type, CompoundTag data){
        if(!"camera".equals(type) && !"control_camera".equals(type)) return;
        CompoundTag base = createDefaultData(type, null);
        for(String section : List.of("Defaults", "InputOptions")){
            CompoundTag saved = data.getCompound(section);
            CompoundTag defaults = base.getCompound(section);
            for(String key : defaults.getAllKeys()) if(!saved.contains(key)) saved.put(key, defaults.get(key).copy());
            data.put(section, saved);
        }
    }

    public static void putScmInputDefaults(String type, CompoundTag data){
        if(type == null || !type.startsWith("ship_") || !AdvancedGraphCatalog.isShipControlType(type)) return;
        CompoundTag defaults = data.getCompound("Defaults");
        if(AdvancedGraphCatalog.get(type).inputs().containsKey("strength")
                && !defaults.contains("strength") && !data.contains("Strength")){
            defaults.put("strength", graphDefault("number", 1.0D));
        }
        if(AdvancedGraphCatalog.isShipRotationModeNode(type)){
            if(!defaults.contains("mode")) defaults.put("mode", graphDefault("string", "Free"));
            if(!defaults.contains("angle")) defaults.put("angle", graphDefault("number", 0.0D));
            if(!defaults.contains("reference")) defaults.put("reference", graphDefault("string", "North Relative"));
            CompoundTag options = data.getCompound("InputOptions");
            ListTag modes = new ListTag();
            com.rieno.gadgetsandgizmos.lib.scm.ScmAngleControl.Mode.options().forEach(mode -> modes.add(StringTag.valueOf(mode)));
            options.put("mode", modes);
            putOptions(options, "reference", com.rieno.gadgetsandgizmos.lib.scm.ScmAngleControl.Reference.options());
            data.put("InputOptions", options);
        }
        if("ship_hold_yaw".equals(type)){
            defaults.remove("hold");
            data.remove("Hold");
            data.getCompound("DynamicInputs").remove("hold");
        }
        data.put("Defaults", defaults);
    }

    public static void putCompareOperatorOptions(CompoundTag data) {
        CompoundTag inputOptions = data.getCompound("InputOptions");
        ListTag values = new ListTag();
        for (String option : COMPARE_OPERATOR_OPTIONS) {
            values.add(StringTag.valueOf(option));
        }
        inputOptions.put("operator", values);
        data.put("InputOptions", inputOptions);
    }

    public static boolean isPulseBehaviorInputType(String type) {
        return "controller_channel_input".equals(type)
                || "gamepad_input".equals(type)
                || "local_redstone_input".equals(type)
                || "wireless_frequency_input".equals(type);
    }

    public static boolean isHudType(String type) {
        return "hud_element".equals(type)
                || "advanced_hud_element".equals(type)
                || isAccDisplayWidgetType(type);
    }

    public static boolean isAccDisplayWidgetType(String type) {
        return "acc_display_widget".equals(type)
                || "acc_hologram_widget".equals(type);
    }

    public static void bindManagedAccWidget(CompoundTag element) {
        Map<String, String> bindings = Map.ofEntries(
                Map.entry("Text", "label"), Map.entry("X", "x"),
                Map.entry("Y", "y"), Map.entry("W", "width"),
                Map.entry("H", "height"), Map.entry("Rotation", "rotation"),
                Map.entry("Scale", "scale"), Map.entry("FontSize", "font_size"),
                Map.entry("Color", "color"),
                Map.entry("BackgroundColor", "background_color"),
                Map.entry("AccentColor", "accent_color"),
                Map.entry("TrackColor", "track_color"),
                Map.entry("BorderColor", "border_color"),
                Map.entry("BorderWidth", "border_width"),
                Map.entry("BorderRadius", "border_radius"),
                Map.entry("Min", "minimum"), Map.entry("Max", "maximum"));
        bindings.forEach((property, port) ->
                AdvancedHudElementBinding.bind(element, property, port));
    }

    private static boolean isExecutionSplitterType(String type) {
        return "parallel_execution".equals(type)
                || "sequenced_execution".equals(type)
                || "switch".equals(type);
    }

    private static boolean isExecutionCombinerType(String type) {
        return "exec_combine".equals(type);
    }

    private static void putExecutionOutputs(
            String type, CompoundTag data, int count) {
        int clamped = Math.max(MIN_EXECUTION_OUTPUTS,
                Math.min(MAX_EXECUTION_OUTPUTS, count));
        CompoundTag outputs = new CompoundTag();
        for (int idx = 0; idx < clamped; idx++) {
            String port = "switch".equals(type)
                    ? "case_" + idx : "exec_" + (idx + 1);
            outputs.putString(port, "exec");
        }
        data.put("DynamicOutputs", outputs);
    }

    private static void putExecutionInputs(CompoundTag data, int count) {
        int clamped = Math.max(MIN_EXECUTION_INPUTS,
                Math.min(MAX_EXECUTION_INPUTS, count));
        CompoundTag inputs = new CompoundTag();
        for (int idx = 1; idx <= clamped; idx++) {
            inputs.putString("exec_" + idx, "exec");
        }
        data.put("DynamicInputs", inputs);
    }
}
