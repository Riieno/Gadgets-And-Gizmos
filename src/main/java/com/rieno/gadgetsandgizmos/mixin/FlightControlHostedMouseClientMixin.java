package com.rieno.gadgetsandgizmos.mixin;

import ace.flight.block.MouseFlightControllerBlockEntity;
import com.rieno.gadgetsandgizmos.compat.flightcontrol.client.FlightControlClient;
import com.rieno.gadgetsandgizmos.compat.flightcontrol.FlightControlIntegration;
import com.rieno.gadgetsandgizmos.compat.flightcontrol.FlightControlRequests;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Select the ACC's hosted mouse controller before the native seated-controller search
@Pseudo
@Mixin(targets = "ace.flight.neoforge.client.MouseFlightControllerClient", remap = false)
public abstract class FlightControlHostedMouseClientMixin{
    @Shadow private static MouseFlightControllerBlockEntity active;

    // Native camera compensation also applies to a standing ACC pilot on a Sable body
    @WrapOperation(method = "*", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/player/LocalPlayer;getVehicle()Lnet/minecraft/world/entity/Entity;"))
    private static net.minecraft.world.entity.Entity createThrusters$cameraVehicle(net.minecraft.client.player.LocalPlayer player, Operation<net.minecraft.world.entity.Entity> original){
        var vehicle = original.call(player);
        return vehicle == null ? FlightControlClient.cameraVehicle(player, active) : vehicle;
    }

    // Scale only player mouse deltas, leaving Sable camera following and target rebasing intact
    @ModifyVariable(method = {"cameraAngles", "trackWorldSpaceUnlockedCamera", "trackFixedShoulderCamera"},
            at = @At("STORE"), name = "mouseYawDelta")
    private static float createThrusters$mouseYawSensitivity(float val){ return createThrusters$scaleMouse(val); }

    @ModifyVariable(method = {"cameraAngles", "trackWorldSpaceUnlockedCamera", "trackFixedShoulderCamera"},
            at = @At("STORE"), name = "mousePitchDelta")
    private static float createThrusters$mousePitchSensitivity(float val){ return createThrusters$scaleMouse(val); }

    @org.spongepowered.asm.mixin.Unique
    private static float createThrusters$scaleMouse(float val){
        return active != null && FlightControlIntegration.hostedComponentHost(active) != null
                ? (float) (val * Math.clamp(active.mouseSensitivity / 0.12D, 0.1D, 8.0D)) : val;
    }

    @Inject(method = "selectController", at = @At("HEAD"), cancellable = true)
    private static void createThrusters$selectAcc(Minecraft minecraft,
            CallbackInfoReturnable<MouseFlightControllerBlockEntity> cir){
        MouseFlightControllerBlockEntity component = FlightControlClient.activeMouse();
        if(component != null) cir.setReturnValue(component);
    }

    // Anchor native aiming at the ACC while retaining detached identities for packets and links
    @WrapOperation(method = "resolveAircraftFrame", at = @At(value = "INVOKE", target =
            "Lace/flight/block/MouseFlightControllerBlockEntity;getBlockPos()Lnet/minecraft/core/BlockPos;"))
    private static BlockPos createThrusters$aimOrigin(MouseFlightControllerBlockEntity component, Operation<BlockPos> original){
        var host = FlightControlIntegration.hostedComponentHost(component);
        return host == null ? original.call(component) : host.getBlockPos();
    }

    // Match the native nose reticle and camera reset to the craft frame used by SCM steering.
    @WrapOperation(method = "resolveAircraftFrame", at = @At(value = "INVOKE", target =
            "Lace/flight/physics/AttitudeTargetUtil;rotateBodyToWorld(Ljava/lang/Object;Lorg/joml/Vector3d;)Lorg/joml/Vector3d;"))
    private static org.joml.Vector3d createThrusters$aircraftForward(Object body, org.joml.Vector3d direction,
            Operation<org.joml.Vector3d> original, MouseFlightControllerBlockEntity controller){
        return original.call(FlightControlRequests.frame(controller, body), direction);
    }

    // Earlier Flight Control versions resolve follow-nose aiming through a separate render-pose path.
    @WrapOperation(method = "resolveAircraftRenderForward", require = 0, at = @At(value = "INVOKE", target =
            "Lace/flight/physics/AttitudeTargetUtil;rotateRenderBodyToWorld(Ljava/lang/Object;Lorg/joml/Vector3d;)Lorg/joml/Vector3d;"))
    private static org.joml.Vector3d createThrusters$renderForward(Object body, org.joml.Vector3d direction,
            Operation<org.joml.Vector3d> original, MouseFlightControllerBlockEntity controller){
        return original.call(FlightControlRequests.frame(controller, body), direction);
    }
}
