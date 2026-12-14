package com.rieno.gadgetsandgizmos.compat.xaero;

import com.mojang.math.Axis;
import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.neoforge.client.ClientShipMap;
import com.rieno.gadgetsandgizmos.content.shipmap.*;
import com.rieno.gadgetsandgizmos.lib.client.render.NavigationMapLines;
import com.rieno.gadgetsandgizmos.lib.navigation.NavigationMapProjection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ScreenEvent;
import xaero.lib.client.gui.widget.Tooltip;
import xaero.map.WorldMap;
import xaero.map.element.render.*;
import xaero.map.graphics.renderer.multitexture.MultiTextureRenderTypeRendererProvider;
import xaero.map.gui.GuiMap;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Xaero positions and hit-tests the markers; Create renders tooltips and the library clips route lines. */
public final class XaeroShipMap {
    static final ResourceLocation AIRSHIP_ICON = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "textures/gui/xaeros/airship_icon.png");
    private static boolean registered;
    private XaeroShipMap() {}
    public static void addOverlayToggle(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof GuiMap map) map.addButton(new ShipNetworkOverlayButton());
    }
    public static void updateOverlayToggle(Screen screen) {
        if (screen instanceof GuiMap map) for (var child : map.children()) {
            if (child instanceof ShipNetworkOverlayButton button) button.visible = !GuiMap.hiddenUI;
        }
    }
    public static boolean isMapOpen() { return Minecraft.getInstance().screen instanceof GuiMap; }
    public static void register() {
        if (!registered && WorldMap.mapElementRenderHandler != null) {
            WorldMap.mapElementRenderHandler.add(new Renderer()); registered = true;
        }
    }
    static final class Context {
        ResourceLocation dimension;
        Vec3 camera = Vec3.ZERO;
        int width = 1, height = 1;
    }
    static final class Provider extends ElementRenderProvider<ShipMapPoint, Context> {
        private Iterator<ShipMapPoint> iterator;
        @Override public void begin(ElementRenderLocation location, Context context) {
            var points = new ArrayList<ShipMapPoint>();
            points.add(new ShipMapRouteLayer(context.dimension, context.camera.x, context.camera.y, context.camera.z));
            points.addAll(ClientShipMap.markers());
            points.addAll(ClientShipMap.docks());
            iterator = points.iterator();
        }
        @Override public boolean hasNext(ElementRenderLocation location, Context context) { return iterator != null && iterator.hasNext(); }
        @Override public ShipMapPoint getNext(ElementRenderLocation location, Context context) { return iterator.next(); }
        @Override public void end(ElementRenderLocation location, Context context) { iterator = null; }
    }
    static final class Reader extends ElementReader<ShipMapPoint, Context, Renderer> {
        private static int markerRadius(ShipMapPoint point) { return point instanceof ShipMapMarker ? 20 : 9; }
        @Override public boolean isHidden(ShipMapPoint point, Context context) { return !ClientShipMap.overlayEnabled() || !point.dimension().equals(context.dimension); }
        @Override public double getRenderX(ShipMapPoint point, Context context, float tick) { return point.x(); }
        @Override public double getRenderY(ShipMapPoint point, Context context, float tick) { return point.y(); }
        @Override public double getRenderZ(ShipMapPoint point, Context context, float tick) { return point.z(); }
        @Override public boolean hasYCoordinate() { return true; }
        @Override public int getInteractionBoxLeft(ShipMapPoint point, Context context, float tick) { return -markerRadius(point); }
        @Override public int getInteractionBoxRight(ShipMapPoint point, Context context, float tick) { return markerRadius(point); }
        @Override public int getInteractionBoxTop(ShipMapPoint point, Context context, float tick) { return -markerRadius(point); }
        @Override public int getInteractionBoxBottom(ShipMapPoint point, Context context, float tick) { return markerRadius(point); }
        @Override public int getRenderBoxLeft(ShipMapPoint point, Context context, float tick) { return -markerRadius(point); }
        @Override public int getRenderBoxRight(ShipMapPoint point, Context context, float tick) { return markerRadius(point); }
        @Override public int getRenderBoxTop(ShipMapPoint point, Context context, float tick) { return -markerRadius(point); }
        @Override public int getRenderBoxBottom(ShipMapPoint point, Context context, float tick) { return markerRadius(point); }
        @Override public int getLeftSideLength(ShipMapPoint point, Minecraft minecraft) { return markerRadius(point); }
        @Override public String getMenuName(ShipMapPoint point) { return point.name(); }
        @Override public String getFilterName(ShipMapPoint point) { return point.name(); }
        @Override public int getMenuTextFillLeftPadding(ShipMapPoint point) { return 0; }
        @Override public int getRightClickTitleBackgroundColor(ShipMapPoint point) { return 0xFF203F49; }
        @Override public boolean shouldScaleBoxWithOptionalScale() { return true; }
        @Override public boolean isRightClickValid(ShipMapPoint point) { return false; }
        @Override public boolean isInteractable(ElementRenderLocation location, ShipMapPoint point) {
            return location == ElementRenderLocation.WORLD_MAP && !(point instanceof ShipMapRouteLayer);
        }
        @Override public boolean isOnScreen(ShipMapPoint point, double cameraX, double cameraZ, int width, int height,
                double scale, double optionalScale, double dimensionScale, Context context, float tick) {
            context.width = width; context.height = height;
            return point instanceof ShipMapRouteLayer || super.isOnScreen(point, cameraX, cameraZ, width, height,
                    scale, optionalScale, dimensionScale, context, tick);
        }
        @Override public Tooltip getTooltip(ShipMapPoint point, Context context, boolean hovered) {
            return !ClientShipMap.overlayEnabled() || point instanceof ShipMapRouteLayer ? null : new CreateMapTooltip(ShipMapTooltips.lines(point));
        }
    }
    static final class Renderer extends ElementRenderer<ShipMapPoint, Context, Renderer> {
        Renderer() { super(new Context(), new Provider(), new Reader()); }
        @Override public int getOrder() { return 45; }
        @Override public boolean shouldBeDimScaled() { return false; }
        @Override public boolean shouldRender(ElementRenderLocation location, boolean shadow) { return ClientShipMap.overlayEnabled() && location == ElementRenderLocation.WORLD_MAP; }
        @Override public void preRender(ElementRenderInfo info, MultiBufferSource.BufferSource buffers,
                MultiTextureRenderTypeRendererProvider textures, boolean shadow) {
            context.dimension = info.mapDimension.location(); context.camera = info.renderPos;
        }
        @Override public void postRender(ElementRenderInfo info, MultiBufferSource.BufferSource buffers,
                MultiTextureRenderTypeRendererProvider textures, boolean shadow) {}
        @Override public void renderElementShadow(ShipMapPoint point, boolean hovered, float scale, double x, double z,
                ElementRenderInfo info, GuiGraphics graphics, MultiBufferSource.BufferSource buffers,
                MultiTextureRenderTypeRendererProvider textures) {}
        @Override public boolean renderElement(ShipMapPoint point, boolean hovered, double depth, float scale, double x, double z,
                ElementRenderInfo info, GuiGraphics graphics, MultiBufferSource.BufferSource buffers,
                MultiTextureRenderTypeRendererProvider textures) {
            var pose = graphics.pose();
            pose.pushPose(); pose.translate(x, z, depth);
            if (point instanceof ShipMapRouteLayer) {
                pose.translate(0, 0, -2);
                drawRoutes(graphics, info, context.width, context.height);
            } else {
                pose.scale(scale, scale, 1);
                if (point instanceof ShipMapMarker ship) drawShip(graphics, ship, hovered);
                else drawDock(graphics, hovered);
            }
            pose.popPose();
            return !(point instanceof ShipMapRouteLayer);
        }
    }

    static void drawRoutes(GuiGraphics graphics, ElementRenderInfo info, int width, int height) {
        if (width <= 0 || height <= 0 || !Double.isFinite(info.scale) || info.scale <= 0) return;
        var frame = new NavigationMapProjection(info.renderPos, 0, width, height, Math.max(width, height) / info.scale);
        drawRoutes(graphics, frame, info.mapDimension.location(), ClientShipMap.markers(), ClientShipMap.docks());
    }
    static void drawRoutes(GuiGraphics graphics, NavigationMapProjection frame, ResourceLocation dimension,
                           List<ShipMapMarker> ships, List<DockMapMarker> docks) {
        for (var route : ShipMapRoutes.connect(ships, docks)) {
            if (!route.ship().dimension().equals(dimension)) continue;
            NavigationMapLines.draw(graphics, frame, List.of(new Vec3(route.ship().x(), route.ship().y(), route.ship().z()),
                    new Vec3(route.dock().x(), route.dock().y(), route.dock().z())), -frame.width() / 2, -frame.height() / 2, 0xAA55E6D5);
        }
    }
    static void drawShip(GuiGraphics graphics, ShipMapMarker ship, boolean hovered) {
        var pose = graphics.pose();
        pose.pushPose(); pose.mulPose(Axis.ZP.rotationDegrees(ship.yaw()));
        pose.scale(2, 2, 1);
        if (hovered) pose.scale(1.125F, 1.125F, 1);
        graphics.blit(AIRSHIP_ICON, -8, -8, 0, 0, 16, 16, 16, 16);
        pose.popPose();
    }
    static void drawDock(GuiGraphics graphics, boolean hovered) {
        int color = hovered ? 0xFFFFFFFF : 0xFFFFC86A;
        graphics.fill(-7, -7, 8, 8, 0xFF302619);
        graphics.fill(-5, -5, 6, 6, color);
        graphics.fill(-3, -3, 4, 4, 0xFF302619);
        graphics.fill(-1, 0, 2, 6, color);
    }
}
