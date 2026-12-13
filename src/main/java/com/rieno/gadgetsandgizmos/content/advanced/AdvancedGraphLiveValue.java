package com.rieno.gadgetsandgizmos.content.advanced;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import java.util.LinkedHashMap;
import java.util.Map;

// Store one live graph value
public record AdvancedGraphLiveValue(String type, double numberValue,
                                     boolean booleanValue, String textValue, int entryCount,
                                     Map<String, String> entryTypes, AdvancedGraphDocument.Value value) {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private static final int MAX_TEXT_LENGTH = 512;
    private static final int MAX_ENTRY_TYPES = 64;
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the advanced graph live value
    public AdvancedGraphLiveValue {
        type = type == null ? "" : type;
        textValue = truncate(textValue == null ? "" : textValue);
        entryCount = Math.max(0, entryCount);
        entryTypes = entryTypes == null ? Map.of() : com.rieno.gadgetsandgizmos.lib.graph.GraphPortOrder.copy(entryTypes);
        value = value == null ? null : value.copy();
    }

    public AdvancedGraphLiveValue(String type, double numberValue, boolean booleanValue, String textValue,
                                  int entryCount, Map<String, String> entryTypes){
        this(type, numberValue, booleanValue, textValue, entryCount, entryTypes, switch(type == null ? "" : type){
            case "number" -> AdvancedGraphDocument.Value.number(numberValue);
            case "boolean" -> AdvancedGraphDocument.Value.bool(booleanValue);
            case "string", "direction", "image" -> new AdvancedGraphDocument.Value(type,
                    AdvancedGraphDocument.Value.string(textValue == null ? "" : textValue).readPayload());
            default -> null;
        });
    }

    @Override public AdvancedGraphDocument.Value value(){
        return value == null ? null : value.copy();
    }

    public AdvancedGraphLiveValue withValue(AdvancedGraphDocument.Value val){
        return new AdvancedGraphLiveValue(type, numberValue, booleanValue, textValue, entryCount, entryTypes, val);
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Create the advanced graph live value
    public static AdvancedGraphLiveValue from(AdvancedGraphDocument.Value val) {
        if (val == null) {
            return new AdvancedGraphLiveValue("", 0.0D, false, "", 0, Map.of());
        }
        var cached = val.preview();
        if(cached != null) return cached;
        AdvancedGraphLiveValue display = switch (val.type()) {
            case "number" -> new AdvancedGraphLiveValue(
                    val.type(), val.asNumber(), false, "", 0, Map.of());
            case "boolean" -> new AdvancedGraphLiveValue(
                    val.type(), 0.0D, val.asBoolean(), "", 0, Map.of());
            case "string", "direction", "image" -> new AdvancedGraphLiveValue(
                    val.type(), 0.0D, false, val.asString(), 0, Map.of());
            case "target" -> new AdvancedGraphLiveValue(
                    val.type(), 0.0D, false, val.readPayload().getString("Label"), 0, Map.of());
            case "widget" -> new AdvancedGraphLiveValue(val.type(), 0.0D, false,
                    com.rieno.gadgetsandgizmos.lib.graph.GraphWidgetValue.summary(GraphRuntime.toLibraryValue(val)),
                    val.readPayload().getList("WidgetElements", net.minecraft.nbt.Tag.TAG_COMPOUND).size(), Map.of());
            default -> new AdvancedGraphLiveValue(
                    val.type(), 0.0D, false,
                    val.readPayload().isEmpty() ? val.type() : com.rieno.gadgetsandgizmos.lib.graph.GraphValuePreview.text(val.readPayload(), MAX_TEXT_LENGTH),
                    "list".equals(val.type()) ? GraphRuntime.listSize(val) : val.readPayload().size(),
                    entryTypes(val));
        };
        var result = display.withValue(val);
        val.preview(result);
        return result;
    }

    // Get the entry types
    private static Map<String, String> entryTypes(AdvancedGraphDocument.Value val) {
        Map<String, String> outputs = com.rieno.gadgetsandgizmos.lib.graph.GraphValuePreview.entryTypes(
                val.readPayload(), val.entryOrder().isEmpty() ? val.readPayload().getAllKeys() : val.entryOrder(), MAX_ENTRY_TYPES);
        Map<String, String> res = new LinkedHashMap<>();
        for (String key : outputs.keySet()) {
            if (res.size() >= MAX_ENTRY_TYPES) {
                break;
            }
            res.put(truncate(key), truncate(outputs.get(key)));
        }
        return res;
    }

    // Truncate the live graph value
    private static String truncate(String val) {
        return val.length() <= MAX_TEXT_LENGTH ? val : val.substring(0, MAX_TEXT_LENGTH);
    }
}
