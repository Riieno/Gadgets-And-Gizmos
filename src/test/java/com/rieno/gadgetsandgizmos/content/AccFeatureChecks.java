package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.*;
import com.rieno.gadgetsandgizmos.lib.control.ControlComputer;
import com.rieno.gadgetsandgizmos.lib.graph.ManualPulseNode;
import com.rieno.gadgetsandgizmos.lib.geometry.VoxelShapeTransforms;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Quaterniond;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.lang.reflect.Proxy;
import java.util.*;

public final class AccFeatureChecks{
    private static int checks;
    public static void main(String[] args) throws Exception{
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.neoforged.fml.ModList.of(List.of(), List.of());
        var loaded = net.neoforged.fml.ModList.class.getDeclaredMethod("setLoadedMods", List.class); loaded.setAccessible(true); loaded.invoke(net.neoforged.fml.ModList.get(), List.of());
        net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
        controllerShapeChecks();
        check(AdvancedGraphCatalog.get("portable_tracker").outputs().get("pressed_keys").equals("map"), "Goggles Tracker exposes pressed keys as a map");
        check(!AdvancedGraphCatalog.registry().deprecated("event_periodic") && AdvancedGraphCatalog.editorDefinition("event_periodic") != null, "On Interval is creatable and not deprecated");
        var graph = new AdvancedGraphDocument();
        graph.nodes().add(node("pulse", "createthrusters:generate_pulse")); graph.nodes().add(node("sink", "variable_set"));
        graph.nodes().get(1).data().putString("Variable", "result");
        var defaults = new CompoundTag(); defaults.put("value", AdvancedGraphDocument.Value.number(7).toTag()); graph.nodes().get(1).data().put("Defaults", defaults);
        graph.variables().put("result", AdvancedGraphDocument.Value.number(0));
        graph.edges().add(new AdvancedGraphDocument.Edge("wire", "pulse", "exec", "sink", "exec"));
        var runtime = new GraphRuntime(null); runtime.compile(graph);
        check(runtime.executionPulses().isEmpty(), "A manual source does not fire automatically");
        runtime.tryEnqueue(ManualPulseNode.event("pulse"), null); runtime.tick(graph);
        check(!runtime.executionPulses().isEmpty() && runtime.liveOutput("sink", "value").asNumber() == 7, "A manual click executes the downstream wire once");
        runtime.clear();
        graph.nodes().set(0, node("pulse", "event_periodic"));
        defaults = new CompoundTag(); defaults.put("period", AdvancedGraphDocument.Value.number(1).toTag()); graph.nodes().getFirst().data().put("Defaults", defaults);
        runtime = new GraphRuntime(null); runtime.compile(graph);
        var programFor = GraphRuntime.class.getDeclaredMethod("programFor", AdvancedGraphDocument.class); programFor.setAccessible(true); var program = programFor.invoke(runtime, graph);
        var tick = GraphRuntime.class.getDeclaredMethod("tickProgram", program.getClass(), long.class, boolean.class); tick.setAccessible(true);
        for(long now = 1; now <= 24; now++){
            tick.invoke(runtime, program, now, false);
            long current = now;
            boolean fired = runtime.executionPulses().values().stream().anyMatch(value -> value == current);
            check(fired == (now % 8 == 0), "A one-tick request is clamped to eight ticks in the actual runtime");
        }
        runtime.clear();
        var displays = new AdvancedGraphDocument();
        for(String type : List.of("acc_display_widget", "acc_display_graph", "acc_display_plotter", "acc_display_external", "acc_hologram_widget", "advanced_hud_element")) displays.nodes().add(node(type, type));
        ControlComputer source = (ControlComputer)Proxy.newProxyInstance(ControlComputer.class.getClassLoader(), new Class<?>[]{ControlComputer.class},
                (proxy, method, values) -> method.getName().equals("controlPresentationNodes") ? displays.toTag().getList("Nodes", Tag.TAG_COMPOUND) : null);
        var outputs = AccDisplayBlockEntity.portableOutputs(source); var ids = new HashSet<String>();
        for(Tag raw : outputs) ids.add(((CompoundTag)raw).getString("Id"));
        check(ids.equals(Set.of("acc_display_widget", "acc_display_graph", "acc_display_plotter", "acc_display_external")), "Portable output selection includes display outputs and excludes holograms and HUD nodes");
        System.out.println("ACC feature checks passed: " + checks + " assertions");
    }
    private static void controllerShapeChecks() throws Exception{
        var model = resource("models/block/analogue_contraption_controller/block.json");
        VoxelShape shape = Shapes.empty();
        for(var raw : model.getAsJsonArray("elements")){
            var element = raw.getAsJsonObject();
            check(!element.has("rotation") || element.getAsJsonObject("rotation").get("angle").getAsDouble() == 0,
                    "The controller's collision boxes match the model's unrotated elements");
            var from = element.getAsJsonArray("from"); var to = element.getAsJsonArray("to");
            double x = from.get(0).getAsDouble(), y = from.get(1).getAsDouble(), z = from.get(2).getAsDouble();
            double maxX = to.get(0).getAsDouble(), maxY = to.get(1).getAsDouble(), maxZ = to.get(2).getAsDouble();
            if(x == maxX || y == maxY || z == maxZ) continue;
            shape = Shapes.or(shape, Shapes.box(x / 16, y / 16, z / 16, maxX / 16, maxY / 16, maxZ / 16));
        }
        var variants = resource("blockstates/analogue_contraption_controller.json").getAsJsonObject("variants");
        var factory = Arrays.stream(AnalogueContraptionControllerBlock.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("createCurrentShape")).findFirst().orElseThrow();
        factory.setAccessible(true);
        var key = factory.getParameterTypes()[0].getDeclaredConstructor(Direction.class, Direction.class, boolean.class, int.class);
        key.setAccessible(true);
        for(Direction normal : Direction.values()){
            for(Direction facing : Direction.Plane.HORIZONTAL){
                String variant = "facing=" + normal.getSerializedName() + ",horizontal_facing=" + facing.getSerializedName() + ",embedded_slab=false";
                var definition = variants.getAsJsonObject(variant);
                int xRotation = definition.has("x") ? definition.get("x").getAsInt() : 0;
                int yRotation = definition.has("y") ? definition.get("y").getAsInt() : 0;
                var rotation = new Quaterniond().rotationY(Math.toRadians(-yRotation)).rotateX(Math.toRadians(-xRotation));
                var expected = VoxelShapeTransforms.rotate(shape, rotation, new Vec3(.5, .5, .5));
                for(int offset : new int[]{-1, 0, 1, 8, 15}){
                    var actual = (VoxelShape)factory.invoke(null, key.newInstance(normal, facing, offset >= 0, Math.max(0, offset)));
                    double distance = Math.max(0, offset) / 16.0;
                    var mounted = expected.move(normal.getStepX() * distance, normal.getStepY() * distance, normal.getStepZ() * distance);
                    double difference = Shapes.join(actual, mounted, BooleanOp.NOT_SAME).toAabbs().stream()
                            .mapToDouble(box -> box.getXsize() * box.getYsize() * box.getZsize()).sum();
                    check(difference < 1E-9, "Controller hitbox matches its model for " + variant + ", mount offset " + offset);
                }
            }
        }
    }
    private static JsonObject resource(String path) throws Exception{
        try(var stream = Objects.requireNonNull(AccFeatureChecks.class.getResourceAsStream("/assets/createthrusters/" + path), path);
            var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)){
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
    private static AdvancedGraphDocument.Node node(String id, String type){ return new AdvancedGraphDocument.Node(id, type, "", 0, 0, AdvancedGraphNodeFactory.createDefaultData(type, null)); }
    private static void check(boolean passed, String message){ if(!passed) throw new AssertionError(message); checks++; }
}
