package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.graph.CommandSubmission;
import com.rieno.gadgetsandgizmos.lib.scm.ScmDockingNavigation;
import com.rieno.gadgetsandgizmos.lib.scm.ShipPermission;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

// Submit an explicit tablet action through the controller's node command interface
final class TabletShipMovement{
    private TabletShipMovement(){}

    static boolean dock(ServerPlayer player, AdvancedContraptionControllerBlockEntity controller, String name){
        return command(player, controller, "ship_dock", Map.of("speed", 0.35D), Map.of("dock", name.strip()));
    }

    static boolean navigate(ServerPlayer player, AdvancedContraptionControllerBlockEntity controller, Vec3 target, boolean follow){
        String command = follow ? "ship_follow" : "ship_navigate";
        return command(player, controller, command, ScmDockingNavigation.cruiseParameters(Map.of(
                "x", target.x, "y", target.y, "z", target.z,
                follow ? "follow_distance" : "tolerance", follow ? 8.0D : 1.0D, "avoid_collisions", 1.0D), 1.0D), Map.of());
    }

    static boolean command(ServerPlayer player, AdvancedContraptionControllerBlockEntity controller, String command,
                           Map<String, Double> values, Map<String, String> text){
        return ShipPermissions.allows(player, controller, ShipPermission.INTERACT)
                && controller.executeShipControlGraphCommand(player.getUUID(), "tablet_" + player.getUUID() + "_" + command,
                command, values, text, CommandSubmission.PULSE);
    }
}
