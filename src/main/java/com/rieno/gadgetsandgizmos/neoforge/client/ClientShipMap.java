package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.compat.xaero.XaeroShipMap;
import com.rieno.gadgetsandgizmos.config.ShipMapClientConfig;
import com.rieno.gadgetsandgizmos.neoforge.network.ShipMapPackets;
import com.rieno.gadgetsandgizmos.content.shipmap.ShipMapMarker;
import com.rieno.gadgetsandgizmos.content.shipmap.DockMapMarker;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.List;

/** The optional Xaero classes are touched only after checking that the mod is present. */
@EventBusSubscriber(modid = CreateThrusters.MOD_ID, value = Dist.CLIENT)
public final class ClientShipMap {
    private static List<ShipMapMarker> markers = List.of();
    private static List<DockMapMarker> docks = List.of();
    private static long updated, nextRequest;
    private static boolean subscribed;
    private static int settingsContainer = -1;
    private static boolean settingsKnown, visible = true, editable;
    private ClientShipMap() {}

    public static boolean available() { return ModList.get().isLoaded("xaeroworldmap"); }
    public static boolean overlayEnabled() { return ShipMapClientConfig.enabled(Minecraft.getInstance().getUser().getProfileId()); }
    public static void toggleOverlay() {
        var minecraft = Minecraft.getInstance();
        ShipMapClientConfig.enabled(minecraft.getUser().getProfileId(), !overlayEnabled());
        markers = List.of(); docks = List.of(); updated = 0;
        if (subscribed && minecraft.getConnection() != null) PacketDistributor.sendToServer(new ShipMapPackets.Subscribe(false));
        subscribed = false; nextRequest = 0;
    }
    public static void update(List<ShipMapMarker> value, List<DockMapMarker> dockMarkers) {
        if (!overlayEnabled()) return;
        markers = List.copyOf(value); docks = List.copyOf(dockMarkers); updated = Util.getMillis();
    }
    public static List<ShipMapMarker> markers() { return overlayEnabled() && Util.getMillis() - updated <= 5000 ? markers : List.of(); }
    public static List<DockMapMarker> docks() { return overlayEnabled() && Util.getMillis() - updated <= 5000 ? docks : List.of(); }
    @SubscribeEvent public static void mapInitialized(ScreenEvent.Init.Post event) {
        if (available()) XaeroShipMap.addOverlayToggle(event);
    }
    @SubscribeEvent public static void mapRendering(ScreenEvent.Render.Pre event) {
        if (available()) XaeroShipMap.updateOverlayToggle(event.getScreen());
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!available()) return;
        var minecraft = Minecraft.getInstance();
        if (minecraft.getConnection() == null) return;
        XaeroShipMap.register();
        boolean open = overlayEnabled() && XaeroShipMap.isMapOpen();
        long now = Util.getMillis();
        if (open != subscribed || open && now >= nextRequest) {
            PacketDistributor.sendToServer(new ShipMapPackets.Subscribe(open));
            subscribed = open; nextRequest = now + 1000;
            if (!open) { markers = List.of(); docks = List.of(); }
        }
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        markers = List.of(); docks = List.of(); updated = 0; subscribed = false; nextRequest = 0;
        settingsContainer = -1; settingsKnown = false; editable = false;
    }
    public static void requestVisibility(int container) {
        if (settingsContainer == container) return;
        settingsContainer = container; settingsKnown = false; editable = false;
        PacketDistributor.sendToServer(new ShipMapPackets.VisibilityRequest(container, false, true));
    }
    public static void visibility(int container, boolean value, boolean canEdit) {
        if (container != settingsContainer) return;
        visible = value; editable = canEdit; settingsKnown = true;
    }
    public static boolean visible() { return visible; }
    public static boolean known() { return settingsKnown; }
    public static boolean editable() { return settingsKnown && editable; }
    public static void toggleVisibility(int container) {
        if (container != settingsContainer || !editable()) return;
        visible = !visible;
        PacketDistributor.sendToServer(new ShipMapPackets.VisibilityRequest(container, true, visible));
    }
    public static void closeVisibility() { settingsContainer = -1; settingsKnown = false; }
}
