package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphCatalog;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphNodeFactory;
import com.rieno.gadgetsandgizmos.lib.graph.GraphInputDefaults;
import com.rieno.gadgetsandgizmos.lib.scm.ScmAttitudeControl;
import com.rieno.gadgetsandgizmos.lib.scm.ScmOrientation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Check graph exposure and saved command state through the actual SCM host adapter
public final class ScmAttitudeRuntimeChecks{
    private static int checks;
    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception{
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
        var definition = AdvancedGraphCatalog.get("ship_hold_attitude");
        check(definition.inputs().equals(Map.of("exec", "exec", "strength", "number")), "Hold Attitude has execution and strength inputs");
        check(definition.stateful() && AdvancedGraphCatalog.isScmFunctionPrimitiveType("ship_hold_attitude"), "The retained hold works in SCM action functions");
        check(AdvancedGraphCatalog.defaultDisplayName("ship_hold_attitude").equals("Hold Attitude"), "The node browser names the new control");
        CompoundTag defaults = new CompoundTag();
        AdvancedGraphNodeFactory.putScmInputDefaults("ship_hold_attitude", defaults);
        check(GraphInputDefaults.configuredValue(defaults, "strength").getCompound("Payload").getDouble("Value") == 1,
                "New hold nodes default to full recovery strength");
        defaults.getCompound("Defaults").getCompound("strength").getCompound("Payload").putDouble("Value", 0);
        AdvancedGraphNodeFactory.putScmInputDefaults("ship_hold_attitude", defaults);
        check(GraphInputDefaults.configuredValue(defaults, "strength").getCompound("Payload").getDouble("Value") == 0,
                "An explicit zero-strength release survives node reload");

        Class<?> command = Class.forName(ShipControlModuleRuntime.class.getName() + "$ActiveShipCommand");
        Method strength = method(command, "strength", String.class, String.class, double.class);
        Method capture = method(command, "withAttitudeTarget", ScmAttitudeControl.Target.class);
        Method disabled = method(command, "disabled");
        Method same = method(command, "sameRequestAs", command);
        var frame = ScmOrientation.fromMount(null, null);
        var target = ScmAttitudeControl.capture(new Quaterniond().rotateX(0.4).rotateZ(Math.PI), frame);
        Object held = capture.invoke(strength.invoke(null, "hold", "ship_hold_attitude", 0.4), target);
        check(!(Boolean) disabled.invoke(held), "A positive strength enables retained attitude control");
        check((Boolean) disabled.invoke(strength.invoke(null, "hold", "ship_hold_attitude", 0.0)), "Zero strength disables retained attitude control");
        Object repeated = capture.invoke(strength.invoke(null, "hold", "ship_hold_attitude", 0.4),
                ScmAttitudeControl.capture(new Quaterniond(), frame));
        check((Boolean) same.invoke(held, repeated), "Repeated equal pulses preserve the originally captured inclination");
        Object changed = capture.invoke(strength.invoke(null, "hold", "ship_hold_attitude", 0.7), target);
        check(!(Boolean) same.invoke(held, changed), "Strength adjustments remain live requests");
        Method save = method(ShipControlModuleRuntime.class, "commandListTag", Collection.class);
        Method load = method(ShipControlModuleRuntime.class, "readCommands", ListTag.class, Map.class);
        ListTag tags = (ListTag) save.invoke(null, List.of(held));
        Map<String, Object> restored = new LinkedHashMap<>();
        load.invoke(null, tags, restored);
        Object loaded = restored.values().iterator().next();
        Vec3 forward = (Vec3) method(command, "targetDirection").invoke(loaded);
        Vec3 up = (Vec3) method(command, "targetUp").invoke(loaded);
        var recovered = new ScmAttitudeControl.Target(forward, up);
        check(recovered.pole().distanceTo(target.pole()) < 1.0E-10, "The captured gravity pole survives actual SCM command serialization");
        check((Boolean) same.invoke(held, loaded), "Reloaded holds retain their strength and request identity");
        // Hold Yaw's separate residual-damping policy must still see automatic navigation yaw
        var runtime = new ShipControlModuleRuntime(null);
        Field commands = ShipControlModuleRuntime.class.getDeclaredField("activeCommands"); commands.setAccessible(true);
        ((Map<String, Object>) commands.get(runtime)).put("yaw", strength.invoke(null, "yaw", "ship_hold_yaw", 1.0));
        Method optional = method(ShipControlModuleRuntime.class, "optionalSteeringFeedback", Vec3.class, Vec3.class, Vec3.class);
        Vec3 navigationYaw = new Vec3(0, 0.3, 0);
        check(((Vec3) optional.invoke(runtime, navigationYaw, new Vec3(0, 0, -1), new Vec3(0, 1, 0))).equals(navigationYaw),
                "Navigation yaw reaches Hold Yaw's own yielding policy");
        Field live = ShipControlModuleRuntime.class.getDeclaredField("LIVE_RUNTIMES"); live.setAccessible(true);
        ((Collection<?>) live.get(null)).remove(runtime);
        System.out.println("SCM attitude runtime checks passed: " + checks);
    }
    private static Method method(Class<?> type, String name, Class<?>... args) throws Exception{
        Method method = type.getDeclaredMethod(name, args); method.setAccessible(true); return method;
    }
    private static void check(boolean condition, String message){ if(!condition) throw new AssertionError(message); checks++; }
}
