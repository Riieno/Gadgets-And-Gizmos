package com.rieno.gadgetsandgizmos.content.shipmap;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** One component per logical line; no control characters are passed through Xaero's text splitter. */
public final class ShipMapTooltips {
    private ShipMapTooltips() {}
    public static List<Component> lines(ShipMapPoint marker) {
        var lines = new ArrayList<Component>();
        lines.add(Component.literal(oneLine(marker.name())).withStyle(ChatFormatting.GOLD));
        lines.add(Component.empty());
        if (marker instanceof ShipMapMarker ship) {
            lines.add(detail("Activity", ship.activity()));
            if (!ship.destination().isBlank()) lines.add(detail("Destination", ship.destination()));
        } else lines.add(Component.literal("Ship Dock").withStyle(ChatFormatting.GRAY));
        lines.add(detail("Position", String.format(Locale.ROOT, "%.0f, %.0f, %.0f", marker.x(), marker.y(), marker.z())));
        if (marker instanceof ShipMapMarker ship) lines.add(detail("Heading", String.format(Locale.ROOT, "%.0f\u00B0", ship.yaw())));
        return List.copyOf(lines);
    }
    private static Component detail(String label, String value) {
        return Component.literal(label + ": ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(oneLine(value)).withStyle(ChatFormatting.AQUA));
    }
    private static String oneLine(String value) { return value == null ? "" : value.replaceAll("\\p{Cntrl}+", " "); }
}
