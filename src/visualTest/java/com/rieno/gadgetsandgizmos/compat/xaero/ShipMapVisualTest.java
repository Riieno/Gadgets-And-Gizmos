package com.rieno.gadgetsandgizmos.compat.xaero;

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.neoforge.client.ClientShipMap;
import com.rieno.gadgetsandgizmos.config.ShipMapClientConfig;
import com.rieno.gadgetsandgizmos.content.shipmap.*;
import com.rieno.gadgetsandgizmos.lib.navigation.NavigationMapProjection;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

/** Opt-in GPU visual check. This source set is never included in the release jar. */
@EventBusSubscriber(modid = CreateThrusters.MOD_ID, value = Dist.CLIENT)
public final class ShipMapVisualTest {
    private static boolean opened;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var minecraft = Minecraft.getInstance();
        if (!opened && minecraft.level == null && minecraft.screen != null && minecraft.getOverlay() == null) {
            opened = true;
            if (!ClientShipMap.available()) { minecraft.stop(); return; }
            minecraft.options.guiScale().set(2);
            minecraft.resizeDisplay();
            minecraft.setScreen(new Preview());
        }
    }
    static final class Preview extends Screen {
        private int frames;
        private boolean initialOverlay;
        private ShipNetworkOverlayButton toggle;
        private final DockMapMarker dock = new DockMapMarker(UUID.randomUUID(), Level.OVERWORLD.location(), 170, 65, -90, "test1");
        private final ShipMapMarker ship = new ShipMapMarker(UUID.randomUUID(), Level.OVERWORLD.location(), -98, -51, 67, 270,
                "Air Bus", "Waiting at\ntest1", "test1", dock.id());
        Preview() { super(Component.literal("Ship map visual test")); }
        @Override protected void init() {
            initialOverlay = ClientShipMap.overlayEnabled();
            ShipMapClientConfig.enabled(minecraft.getUser().getProfileId(), true);
            ClientShipMap.update(List.of(ship), List.of(dock));
            toggle = addRenderableWidget(new ShipNetworkOverlayButton());
        }
        @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            graphics.fill(0, 0, width, height, 0xFF526B38);
            for (int x = 0; x < width; x += 32) graphics.fill(x, 0, x + 1, height, 0xFF607A43);
            for (int y = 0; y < height; y += 32) graphics.fill(0, y, width, y + 1, 0xFF607A43);
            var frame = new NavigationMapProjection(Vec3.ZERO, 0, width, height, 600);
            var pose = graphics.pose();
            pose.pushPose(); pose.translate(width / 2, height / 2, 0);
            XaeroShipMap.drawRoutes(graphics, frame, ship.dimension(), ClientShipMap.markers(), ClientShipMap.docks());
            pose.popPose();
            var shipPoint = frame.project(new Vec3(ship.x(), ship.y(), ship.z()));
            var dockPoint = frame.project(new Vec3(dock.x(), dock.y(), dock.z()));
            if (!ClientShipMap.markers().isEmpty()) {
                pose.pushPose(); pose.translate(shipPoint.x(), shipPoint.y(), 3); XaeroShipMap.drawShip(graphics, ship, false); pose.popPose();
                pose.pushPose(); pose.translate(dockPoint.x(), dockPoint.y(), 3); XaeroShipMap.drawDock(graphics, false); pose.popPose();
            }
            AllGuiTextures.TRAINMAP_TOGGLE_PANEL.render(graphics, 3, 30);
            AllGuiTextures.TRAINMAP_TOGGLE_ON.render(graphics, 21, 33);
            toggle.render(graphics, 12, 52, partialTick);
            if (frames < 30) {
                new XaeroShipMap.Reader().getTooltip(ship, null, true).drawBox(graphics, width - 30, height / 2, width, height);
            } else {
                toggle.getXaero_tooltip().get().drawBox(graphics, 12, 72, width, height);
            }
            graphics.flush();
            frames++;
            if (frames == 20 || frames == 40 || frames == 60) {
                try (var image = Screenshot.takeScreenshot(minecraft.getMainRenderTarget())) {
                    var output = Path.of(System.getProperty("createthrusters.visualOutput"));
                    Files.createDirectories(output);
                    image.writeToFile(output.resolve(frames == 20 ? "ship-tooltip.png" : frames == 40 ? "ship-overlay-off.png" : "ship-overlay-on.png"));
                } catch (Exception failure) { throw new IllegalStateException("Could not capture map tooltip", failure); }
            }
            if (frames == 30 || frames == 50) {
                if (!toggle.mouseClicked(12, 52, 0)) throw new AssertionError("Overlay toggle did not handle its click");
                if (ClientShipMap.overlayEnabled() != (frames == 50)) throw new AssertionError("Overlay toggle did not switch state");
                ClientShipMap.update(List.of(ship), List.of(dock));
                if (frames == 30 && (!ClientShipMap.markers().isEmpty() || !ClientShipMap.docks().isEmpty())) {
                    throw new AssertionError("Disabled overlay accepted late marker data");
                }
            }
            if (frames == 61) {
                ShipMapClientConfig.enabled(minecraft.getUser().getProfileId(), initialOverlay);
                minecraft.stop();
            }
        }
    }
}
