package com.rieno.gadgetsandgizmos.compat.createpropulsion;

import com.rieno.gadgetsandgizmos.lib.compat.propulsion.PropulsionThrusterAccess;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import java.util.Map;
import java.util.LinkedHashMap;

// Retain angle conversion aliases while native Propulsion owns steering and animation
public final class PropulsionVectorThrusterAngles{
    public static final float MAX_VECTOR_ANGLE_DEGREES = 30.0F;
    public static final String ANGLE_OVERRIDE_TAG = "CreateThrustersVectorAngleOverride";
    public static final String ANGLE_X_TAG = "CreateThrustersVectorAngleX";
    public static final String ANGLE_Y_TAG = "CreateThrustersVectorAngleY";
    private static final double NATIVE_TANGENT = Math.tan(Math.toRadians(MAX_VECTOR_ANGLE_DEGREES));
    private PropulsionVectorThrusterAngles(){}
    // Get the maximum angle degrees
    public static double maxAngleDegrees() {
        return MAX_VECTOR_ANGLE_DEGREES;
    }

    public static double maxAngleDegrees(Object target){
        return com.rieno.gadgetsandgizmos.lib.compat.propulsion.PropulsionThrusterAccess.maxVectorAngle(target);
    }

    public static float clampDegrees(Object target, double degrees){
        return com.rieno.gadgetsandgizmos.lib.compat.propulsion.PropulsionThrusterAccess.clampVectorAngle(target, degrees);
    }

    public static float normalizedAngle(Object target, float degrees){
        return com.rieno.gadgetsandgizmos.lib.compat.propulsion.PropulsionThrusterAccess.normalizedVectorAngle(target, degrees);
    }

    public static float degreesFromNormalized(Object target, float coordinate){
        return com.rieno.gadgetsandgizmos.lib.compat.propulsion.PropulsionThrusterAccess.vectorAngleDegrees(target, coordinate);
    }

    public static Vec3 nativeThrustDirection(Object target, Direction facing, double x, double y){
        return com.rieno.gadgetsandgizmos.lib.compat.propulsion.PropulsionThrusterAccess.vectorDirection(target, facing, x, y);
    }

    public static Vec3 nativeCoordinates(Object target, Direction facing, Vec3 force){
        return com.rieno.gadgetsandgizmos.lib.compat.propulsion.PropulsionThrusterAccess.vectorCoordinates(target, facing, force);
    }

    // Clamp the degrees
    public static float clampDegrees(double deg) {
        return Mth.clamp((float) deg, -MAX_VECTOR_ANGLE_DEGREES, MAX_VECTOR_ANGLE_DEGREES);
    }

    // Get the normalized angle
    public static float normalizedAngle(float deg) {
        return Mth.clamp(deg / MAX_VECTOR_ANGLE_DEGREES, -1.0f, 1.0f);
    }

    // Get the degrees from normalized
    public static float degreesFromNormalized(float normalized) {
        return Mth.clamp(normalized, -1.0f, 1.0f) * MAX_VECTOR_ANGLE_DEGREES;
    }

    // Write the propulsion vector thruster angles
    public static void write(CompoundTag tag, boolean override, float xDegrees, float yDegrees) {
        write(null, tag, override, xDegrees, yDegrees);
    }

    public static void write(Object target, CompoundTag tag, boolean override, float xDegrees, float yDegrees){
        if (!override) {
            tag.remove(ANGLE_OVERRIDE_TAG);
            tag.remove(ANGLE_X_TAG);
            tag.remove(ANGLE_Y_TAG);
            return;
        }

        tag.putBoolean(ANGLE_OVERRIDE_TAG, true);
        tag.putFloat(ANGLE_X_TAG, clampDegrees(target, xDegrees));
        tag.putFloat(ANGLE_Y_TAG, clampDegrees(target, yDegrees));
    }

    // Check if this has stored override
    public static boolean hasStoredOverride(CompoundTag tag) {
        return tag.getBoolean(ANGLE_OVERRIDE_TAG);
    }

    // Read the stored angle
    public static float readStoredAngle(CompoundTag tag, String key) {
        return clampDegrees(tag.getFloat(key));
    }

    public static float readStoredAngle(Object target, CompoundTag tag, String key){
        return clampDegrees(target, tag.getFloat(key));
    }

    // Get the angles
    public static Map<String, Object> angles(float targetVectorX, float targetVectorY, float currentVectorX,
                                             float currentVectorY, boolean override) {
        return angles(null, targetVectorX, targetVectorY, currentVectorX, currentVectorY, override);
    }

    public static Map<String, Object> angles(Object target, float targetVectorX, float targetVectorY, float currentVectorX,
                                             float currentVectorY, boolean override){
        Map<String, Object> angles = new LinkedHashMap<>();
        angles.put("targetX", degreesFromNormalized(target, targetVectorX));
        angles.put("targetY", degreesFromNormalized(target, targetVectorY));
        angles.put("currentX", degreesFromNormalized(target, currentVectorX));
        angles.put("currentY", degreesFromNormalized(target, currentVectorY));
        angles.put("override", override);
        angles.put("min", -maxAngleDegrees(target));
        angles.put("max", maxAngleDegrees(target));
        return angles;
    }

    // Neutral thrust direction in block space; Propulsion negates its exhaust, so vector engines push along their facing
    public static Vec3 nativeNeutralDirection(Direction facing) {
        return Vec3.atLowerCornerOf(facing.getNormal());
    }

    // Thrust direction for native nozzle coordinates, the negated exhaust exactly as Propulsion computes it
    public static Vec3 nativeThrustDirection(Direction facing, double x, double y) {
        return PropulsionThrusterAccess.vectorDirection(null, facing, x, y);
    }

    public static Vec3 nativeCoordinates(Direction facing, Vec3 force){
        return PropulsionThrusterAccess.vectorCoordinates(null, facing, force);
    }

    // Read the live thrust direction from the engine, so a lagging nozzle is measured rather than predicted
    public static @Nullable Vec3 liveThrustDirection(Object target){
        if(target == null) return null;
        try{
            Object value = target.getClass().getMethod("getThrustDirectionLocal").invoke(target);
            if(value instanceof org.joml.Vector3dc v) return new Vec3(v.x(), v.y(), v.z());
            return value instanceof Vec3 v ? v : null;
        }catch(ReflectiveOperationException ignored){ return null; }
    }
}
