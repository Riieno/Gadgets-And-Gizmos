package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.AccDiskFunctions;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphFunctions;
import com.rieno.gadgetsandgizmos.lib.graph.PortableFunctionLibrary;
import com.rieno.gadgetsandgizmos.lib.script.ScriptAvailableStorage;
import com.rieno.gadgetsandgizmos.lib.script.ScriptDirectoryStorage;
import com.rieno.gadgetsandgizmos.lib.script.ScriptFunction;
import com.rieno.gadgetsandgizmos.lib.script.ScriptMemoryStorage;
import com.rieno.gadgetsandgizmos.lib.tutorial.TutorialNoticeLayout;
import com.rieno.gadgetsandgizmos.lib.tutorial.VersionedPopupHistory;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

// Check portable graph copies, actual media persistence, version history and resolution-independent notice sizing.
public final class AccDiskFunctionChecks{
    private static int checks;
    public static void main(String[] args) throws Exception{
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
        var graph = new AdvancedGraphDocument();
        var root = new AdvancedGraphDocument.FunctionGraph("root", "Portable function");
        var nested = new AdvancedGraphDocument.FunctionGraph("nested", "Nested function");
        root.nodes().add(call("call", "nested")); nested.nodes().add(call("cycle", "root"));
        var luaData = new CompoundTag(); luaData.putString(com.rieno.gadgetsandgizmos.lib.graph.LuaGraphNode.SOURCE, "return 42");
        String luaId = java.util.UUID.randomUUID().toString();
        graph.luaFunctions().add(new ScriptFunction(luaId, "Dependency", luaData));
        var instance = new CompoundTag(); instance.putString(ScriptFunction.REFERENCE, luaId);
        nested.nodes().add(new AdvancedGraphDocument.Node("lua-node", "createthrusters:lua", "", 1, 2, instance));
        var variable = new CompoundTag(); variable.putString("Variable", "used");
        nested.nodes().add(new AdvancedGraphDocument.Node("variable", "variable_get", "", 3, 4, variable));
        graph.variables().put("used", AdvancedGraphDocument.Value.number(42));
        graph.variables().put("unrelated", AdvancedGraphDocument.Value.number(99));
        graph.functions().add(root); graph.functions().add(nested);
        graph.functions().add(new AdvancedGraphDocument.FunctionGraph("unrelated", "Unrelated function"));
        var bundle = AccDiskFunctions.capture(graph, "root");
        check(bundle.definitions().size() == 3, "Only the recursive dependency closure is exported");
        check(bundle.context().getAllKeys().equals(Set.of("used")), "Unrelated variables stay outside the copy");
        var disk = new ScriptMemoryStorage(125_000);
        String path = PortableFunctionLibrary.save(disk, "createthrusters/functions", bundle);
        String second = PortableFunctionLibrary.save(disk, "createthrusters/functions", bundle);
        check(!path.equals(second) && disk.exists(path), "Repeated saves retain both copies");
        var restored = PortableFunctionLibrary.read(disk, path);
        check(restored.toTag().equals(bundle.toTag()), "Disk round trips preserve all function data");
        var imported = AccDiskFunctions.copy(restored);
        check(imported.functions().size() == 2 && imported.luaFunctions().size() == 1, "Nested graph and Lua functions import together");
        check(imported.function("root") == null && imported.function("nested") == null, "Imported graph ids are independent");
        check(!imported.luaFunctions().getFirst().id().equals(luaId), "Imported Lua ids are independent");
        check(imported.luaFunctions().getFirst().data().getString(com.rieno.gadgetsandgizmos.lib.graph.LuaGraphNode.SOURCE).equals("return 42"), "Lua source travels with the function dependency");
        check(imported.function(imported.templateId()) != null, "The imported entry point is retained");
        for(var function : imported.functions()) for(var node : function.nodes()){
            if(AdvancedGraphFunctions.CALL_TYPE.equals(node.type())) check(imported.function(node.data().getString(AdvancedGraphFunctions.FUNCTION_ID)) != null, "Nested calls follow remapped ids");
            if(node.type().equals("createthrusters:lua")) check(node.data().getString(ScriptFunction.REFERENCE).equals(imported.luaFunctions().getFirst().id()), "Lua calls follow remapped ids");
        }
        check(root.nodes().getFirst().data().getString(AdvancedGraphFunctions.FUNCTION_ID).equals("nested"), "Import leaves the source graph unchanged");
        var dir = Files.createTempDirectory("acc-portable-function-checks");
        var physical = new ScriptDirectoryStorage(dir.resolve("media"), 125_000);
        String physicalPath = PortableFunctionLibrary.save(physical, "createthrusters/functions", bundle);
        check(PortableFunctionLibrary.read(new ScriptDirectoryStorage(dir.resolve("media"), 125_000), physicalPath).toTag().equals(bundle.toTag()), "Another controller sees the same physical disk files");
        var connected = new AtomicBoolean(true);
        var available = new ScriptAvailableStorage(physical, connected::get);
        connected.set(false);
        fails(() -> PortableFunctionLibrary.read(available, physicalPath), "Ejected media cannot be imported");
        fails(() -> PortableFunctionLibrary.save(new ScriptMemoryStorage(1), "functions", bundle), "Full disks reject saves");
        var oversized = new CompoundTag(); oversized.putByteArray("Large", new byte[9 * 1024 * 1024]);
        var oversizedBundle = new PortableFunctionLibrary.Bundle("large", List.of(new PortableFunctionLibrary.Definition("large", "Large", oversized, Set.of())), new CompoundTag());
        var emptyDisk = new ScriptMemoryStorage(125_000);
        fails(() -> PortableFunctionLibrary.save(emptyDisk, "functions", oversizedBundle), "Oversized expanded archives are rejected before saving");
        check(emptyDisk.list("").isEmpty(), "Rejected archives leave the disk untouched");
        fails(() -> PortableFunctionLibrary.capture("missing", id -> null, new CompoundTag()), "Missing dependencies reject exports");
        disk.write("createthrusters/functions/broken.nbt", new byte[]{1, 2, 3});
        check(PortableFunctionLibrary.catalog(disk, "createthrusters/functions").size() == 2, "Malformed files do not hide valid functions");
        var popup = ResourceLocation.fromNamespaceAndPath("createthrusters", "popup/changes.json");
        var history = new VersionedPopupHistory(dir.resolve("history.json"));
        check(!history.seen("player", popup, "2.2.0"), "The current version starts unseen");
        history.acknowledge("player", popup, "2.2.0");
        check(new VersionedPopupHistory(dir.resolve("history.json")).seen("player", popup, "2.2.0"), "Acknowledgement survives restarts");
        check(!history.seen("player", popup, "2.2.1") && !history.seen("another-player", popup, "2.2.0"), "Versions and players remain independent");
        history.acknowledge("player", popup, "2.2.1");
        check(history.seen("player", popup, "2.2.0"), "An update retains previous acknowledgements");
        var announcement = com.google.gson.JsonParser.parseString(Files.readString(java.nio.file.Path.of("src/main/resources/data/createthrusters/popup/changes.json"))).getAsJsonObject();
        check(announcement.get("title").getAsString().equals("Gadgets & Gizmos 2.2.0") && announcement.get("button").getAsString().equals("Continue"), "The supplied notice has the requested title and sole button");
        var body = announcement.getAsJsonArray("body");
        check(body.size() == 4 && body.get(1).getAsString().isEmpty(), "The announcement retains its authored blank line");
        String markdown = String.join("\n", body.asList().stream().map(value -> value.getAsString()).toList());
        var font = new TestFont();
        for(int width : new int[]{160, 320, 427, 640, 1920}) for(int height : new int[]{90, 180, 240, 360, 1080}){
            var fit = TutorialNoticeLayout.fit(width, height, font.width(announcement.get("title").getAsString()),
                    wrap -> com.rieno.gadgetsandgizmos.lib.client.ui.MarkdownText.layout(font, markdown, wrap).size());
            check(fit.width()*fit.scale() <= width && fit.height()*fit.scale() <= height, "Every GUI size contains the entire bubble");
            check(fit.height() >= 70 + fit.lines()*10, "No wrapped lines are clipped");
            var lines = com.rieno.gadgetsandgizmos.lib.client.ui.MarkdownText.layout(font, markdown, fit.width() - 20);
            check(lines.size() == fit.lines() && lines.stream().allMatch(line -> font.width(line.text()) + line.indent() <= fit.width() - 20), "Actual Markdown lines fit the measured bubble");
        }
        System.out.println("ACC disk function and popup checks passed: " + checks);
    }
    private static AdvancedGraphDocument.Node call(String id, String target){
        var data = new CompoundTag(); data.putString(AdvancedGraphFunctions.FUNCTION_ID, target);
        return new AdvancedGraphDocument.Node(id, AdvancedGraphFunctions.CALL_TYPE, "", 0, 0, data);
    }
    private static void check(boolean value, String message){ if(!value) throw new AssertionError(message); checks++; }
    @FunctionalInterface private interface Action{ void run() throws Exception; }
    private static void fails(Action action, String message) throws Exception{
        try{ action.run(); }catch(java.io.IOException | IllegalArgumentException expected){ checks++; return; }
        throw new AssertionError(message);
    }
    private static final class TestFont extends net.minecraft.client.gui.Font{
        private final net.minecraft.client.StringSplitter splitter = new net.minecraft.client.StringSplitter((code, style) -> style.isBold() ? 7 : 5);
        TestFont(){ super(id -> null, false); }
        @Override public int width(String text){ return (int)Math.ceil(splitter.stringWidth(text)); }
        @Override public int width(net.minecraft.util.FormattedCharSequence text){ return (int)Math.ceil(splitter.stringWidth(text)); }
        @Override public List<net.minecraft.util.FormattedCharSequence> split(net.minecraft.network.chat.FormattedText text, int width){
            return splitter.splitLines(text, width, net.minecraft.network.chat.Style.EMPTY).stream().map(net.minecraft.locale.Language.getInstance()::getVisualOrder).toList();
        }
    }
}
