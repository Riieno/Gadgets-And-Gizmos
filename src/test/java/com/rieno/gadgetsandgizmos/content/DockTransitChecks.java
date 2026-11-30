package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.scm.ScmDockingNavigation;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import com.rieno.gadgetsandgizmos.lib.navigation.DockingApproachAxis;

import java.util.List;
import java.util.Map;

// Verify that the native runtime still avoids hazards in transit and retains direct final docking
public final class DockTransitChecks{
    private static int checks;
    public static void main(String[] args) throws Exception{
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
        var runtime = new ShipControlModuleRuntime(null);
        var type = Class.forName(ShipControlModuleRuntime.class.getName() + "$ActiveShipCommand");
        var factory = java.util.Arrays.stream(type.getDeclaredMethods()).filter(method -> method.getName().equals("target")
                && method.getParameterCount() == 15).findFirst().orElseThrow();
        factory.setAccessible(true);
        var avoidance = ShipControlModuleRuntime.class.getDeclaredMethod("collisionAvoidanceEnabled", type);
        avoidance.setAccessible(true);
        var axis = ShipControlModuleRuntime.class.getDeclaredMethod("isDockingAxisApproach", type);
        axis.setAccessible(true);
        var overlap = ShipControlModuleRuntime.class.getDeclaredMethod("dockingCaptureCommand", type);
        overlap.setAccessible(true);
        var point = java.util.Arrays.stream(ShipTargetPoint.values()).filter(ShipTargetPoint::dockingConnector).findFirst().orElseThrow();
        for(var facing : List.of(new Vec3(0, 0, 1), new Vec3(1, 0, 0), new Vec3(0, -1, 0))){
            var destination = new Vec3(32, 70, -18);
            for(boolean capture : new boolean[]{false, true}){
                var values = ScmDockingNavigation.targetParameters(destination, facing, new Vec3(0, 1, 0), capture);
                var direction = new Vec3(values.getOrDefault("target_direction_x", 0D),
                        values.getOrDefault("target_direction_y", 0D), values.getOrDefault("target_direction_z", 0D));
                var up = new Vec3(values.getOrDefault("target_up_x", 0D),
                        values.getOrDefault("target_up_y", 0D), values.getOrDefault("target_up_z", 0D));
                var command = factory.invoke(null, "dock", capture ? "ship_dock" : "ship_navigate", destination,
                        5D, 1D, 0.75D, true, false, Vec3.ZERO, point, 0, direction, up, -1, null);
                check((boolean)avoidance.invoke(runtime, command) != capture,
                        "Transit uses the native collision path while final connector capture keeps its intentional bypass");
                check((boolean)axis.invoke(null, command) == capture,
                        "Only final docking selects direct connector-axis guidance");
                check((boolean)overlap.invoke(runtime, command) == capture,
                        "Transit keeps the destination dock body blocking until its docking approach is captured");
                if(capture) check(direction.equals(facing.scale(-1)), "Final capture retains the opposing connector orientation");
            }
        }
        var approachAxis = new DockingApproachAxis(Vec3.ZERO, new Vec3(0, 0, 1), 10);
        var entry = approachAxis.endpoint();
        check(!approachAxis.overlaps(AABB.ofSize(entry.add(0, 0, 1.25D), 1, 1, 1)),
                "The old schedule tolerance stopped the selected connector outside its handoff segment");
        check(approachAxis.overlaps(AABB.ofSize(entry.add(0, 0, ScmDockingNavigation.ENTRY_TOLERANCE), 1, 1, 1)),
                "Approach navigation reaches the connector segment before destination braking stops it");
        check(ScmDockingNavigation.entryTransitReached(true, false), "A completed center-of-mass transit hands off before its connector reaches the docking corridor");
        check(ScmDockingNavigation.entryTransitReached(false, true), "Existing hull or connector entry overlap can still hand off early");
        check(!ScmDockingNavigation.entryTransitReached(false, false), "Transit never hands off before either arrival condition");
        System.out.println("Dock transit checks passed: " + checks + " assertions");
    }
    private static void check(boolean value, String message){ if(!value) throw new AssertionError(message); checks++; }
}
