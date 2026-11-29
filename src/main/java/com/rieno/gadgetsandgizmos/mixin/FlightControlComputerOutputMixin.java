package com.rieno.gadgetsandgizmos.mixin;

import ace.flight.api.IFCCThruster;
import ace.flight.api.IFCCFlapBearing;
import ace.flight.api.IFCCSwivelMount;
import com.rieno.gadgetsandgizmos.compat.flightcontrol.FlightControlRequests;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

// Native request evaluation must leave external actuators and swivel constraints under SCM ownership
@Pseudo
@Mixin(targets = "ace.flight.block.FlightControlComputerBlockEntity", remap = false)
public abstract class FlightControlComputerOutputMixin{
    @WrapOperation(method = "*", at = @At(value = "INVOKE", target = "Lace/flight/api/IFCCThruster;setFCCAllocatedForce([D)V"), require = 0)
    private void createThrusters$force(IFCCThruster target, double[] force, Operation<Void> original){
        if(!FlightControlRequests.computing()) original.call(target, force);
    }

    @WrapOperation(method = "*", at = @At(value = "INVOKE", target = "Lace/flight/api/IFCCThruster;setFCCControlActive(Z)V"), require = 0)
    private void createThrusters$active(IFCCThruster target, boolean active, Operation<Void> original){
        if(!FlightControlRequests.computing()) original.call(target, active);
    }

    @WrapOperation(method = "*", at = @At(value = "INVOKE", target = "Lace/flight/api/IFCCThruster;setFCCThrottle(F)V"), require = 0)
    private void createThrusters$throttle(IFCCThruster target, float val, Operation<Void> original){
        if(!FlightControlRequests.computing()) original.call(target, val);
    }

    @WrapOperation(method = "*", at = @At(value = "INVOKE", target = "Lace/flight/api/IFCCFlapBearing;setFCCFlapTargetAngleDeg(D)V"), require = 0)
    private void createThrusters$flap(IFCCFlapBearing target, double angle, Operation<Void> original){
        if(!FlightControlRequests.computing()) original.call(target, angle);
    }

    @WrapOperation(method = "*", at = @At(value = "INVOKE", target = "Lace/flight/api/IFCCFlapBearing;setFCCFlapControlActive(Z)V"), require = 0)
    private void createThrusters$flapActive(IFCCFlapBearing target, boolean active, Operation<Void> original){
        if(!FlightControlRequests.computing()) original.call(target, active);
    }

    @WrapOperation(method = "*", at = @At(value = "INVOKE", target = "Lace/flight/api/IFCCSwivelMount;enforceFCCKinematicLock(Ljava/lang/Object;D)V"), require = 0)
    private void createThrusters$mount(IFCCSwivelMount target, Object body, double dt, Operation<Void> original){
        if(!FlightControlRequests.computing()) original.call(target, body, dt);
    }
}
