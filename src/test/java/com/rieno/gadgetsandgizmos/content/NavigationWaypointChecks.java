package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.navigation.SablePathfinder;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;

// Verify that live flight routes capture their final bypass before resuming the command destination
public final class NavigationWaypointChecks{
    public static void main(String[] args) throws Exception{
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var type = Class.forName(ShipControlModuleRuntime.class.getName() + "$NavigationPathState");
        var constructor = type.getDeclaredConstructor();
        constructor.setAccessible(true);
        Object state = constructor.newInstance();
        var route = type.getDeclaredMethod("setSableRoute", List.class, Vec3.class, Vec3.class, long.class);
        var capture = type.getDeclaredMethod("hasSpatialWaypoint", boolean.class);
        route.setAccessible(true);
        capture.setAccessible(true);
        Vec3 waypoint = new Vec3(3, 72, 5), destination = new Vec3(100, 65, -30);
        route.invoke(state, List.of(waypoint), destination, Vec3.ZERO, 0L);
        check((boolean)capture.invoke(state, true), "The last bypass point remains a checkpoint far from the destination");
        check(!(boolean)capture.invoke(state, false), "Surface navigation retains its existing capture policy");
        route.invoke(state, List.of(destination), destination, Vec3.ZERO, 1L);
        check(!(boolean)capture.invoke(state, true), "The actual destination retains the requested arrival tolerance");
        route.invoke(state, List.of(waypoint, destination), destination, Vec3.ZERO, 2L);
        check((boolean)capture.invoke(state, true), "A flight bend remains active until the control point reaches it");
        var partial = SablePathfinder.queue(
                new SablePathfinder.Request(
                        null, SablePathfinder.Location.world(Vec3.ZERO),
                        SablePathfinder.Location.world(new Vec3(10, 0, 0)),
                        SablePathfinder.Safety.DEFAULT,
                        SablePathfinder.Movement.FLIGHT,
                        1D, 32D, 2, 0.25D,
                        query -> query.start().distanceTo(query.end()) < 2D
                                ? SablePathfinder.Traversal.clear(query.mode())
                                : SablePathfinder.Traversal.blocked()));
        partial.advance(4);
        check(partial.finished() && !partial.result().reachedDestination() && !partial.result().waypoints().isEmpty(),
                "An exhausted search can retain a safe prefix far short of the command destination");
        var queued = type.getDeclaredField("queuedSableRoute");
        var origin = type.getDeclaredField("queuedRouteOrigin");
        queued.setAccessible(true);
        origin.setAccessible(true);
        queued.set(state, partial);
        origin.set(state, Vec3.ZERO);
        var tracking = type.getDeclaredMethod("queuedRouteTrackingTarget", Vec3.class, boolean.class, double.class);
        tracking.setAccessible(true);
        check(tracking.invoke(state, Vec3.ZERO, false, 1D) == null,
                "An exhausted partial route must be retired instead of steering forever to its nearby endpoint");
        System.out.println("SCM waypoint checks passed: 6 assertions");
    }

    private static void check(boolean value, String message){
        if(!value) throw new AssertionError(message);
    }
}
