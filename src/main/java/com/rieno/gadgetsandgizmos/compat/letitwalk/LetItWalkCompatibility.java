package com.rieno.gadgetsandgizmos.compat.letitwalk;

import com.rieno.gadgetsandgizmos.lib.compat.letitwalk.LetItWalkApi;
import com.rieno.gadgetsandgizmos.lib.scm.ScmControlModeRegistry;
import com.rieno.gadgetsandgizmos.lib.scm.ScmPilotControl;
import com.rieno.gadgetsandgizmos.lib.scm.ScmPilotNavigationMode;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;

// Register addon-owned vehicle identity while the library owns native compatibility
public final class LetItWalkCompatibility{
    private LetItWalkCompatibility(){}

    public static void register(){
        LetItWalkApi.register(ResourceLocation.fromNamespaceAndPath("createthrusters", "let_it_walk"));
        ScmControlModeRegistry.register(new ScmPilotNavigationMode(
                ResourceLocation.fromNamespaceAndPath("createthrusters", "walker"), "Walker",
                LetItWalkCompatibility::isWalker, LetItWalkCompatibility::profile));
        LetItWalkNodes.register();
    }
    public static boolean isWalker(BlockEntity host){ return LetItWalkApi.find(host) != null; }
    public static BlockEntity findCore(BlockEntity host){
        var walker = LetItWalkApi.find(host);
        return walker == null ? null : walker.host();
    }
    public static double frameScale(BlockEntity host){
        var walker = LetItWalkApi.from(host);
        return walker == null ? 1 : walker.frameScale();
    }
    public static Direction forward(BlockEntity host){
        var walker = LetItWalkApi.find(host);
        return walker == null ? Direction.NORTH : walker.forward();
    }
    public static ScmPilotControl.Profile profile(BlockEntity host){
        var walker = LetItWalkApi.find(host);
        return walker == null ? ScmPilotControl.Profile.GROUND : walker.profile();
    }
}
