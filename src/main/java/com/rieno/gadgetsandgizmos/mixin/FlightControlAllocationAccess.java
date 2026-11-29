package com.rieno.gadgetsandgizmos.mixin;


// Clamp external force commands with Flight Control's native cone projection
public interface FlightControlAllocationAccess{
    static void createThrusters$project(double[] force, double[][] axes, double[] limits,
            double[] cones, int count, double sparsity){
        com.rieno.gadgetsandgizmos.lib.mixin.FlightControlAllocationAccess.createThrusters$project(force, axes, limits, cones, count, sparsity);
    }
}
