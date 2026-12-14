package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.database.SqliteConnections;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import java.sql.Connection;

// Drive the production controller store against a disposable database and inject persistence failures.
public final class ControllerRecoveryRegressionChecks{
    private ControllerRecoveryRegressionChecks(){}
    public static void main(String[] args) throws Exception{
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
        try(Connection connection = SqliteConnections.connect("jdbc:sqlite::memory:")){
            var schema = ControllerSqliteStore.class.getDeclaredMethod("installSchema", Connection.class); schema.setAccessible(true); schema.invoke(null, connection);
            fullProgram(connection);
            failedSave(connection);
            interruptedTransaction(connection);
            damagedPrimary(connection);
            missingGraph(connection);
            missingHistory(connection);
            missingLuaSource(connection);
            missingPrimary(connection);
            unavailableRecovery(connection);
            legacyWithoutHistory(connection);
            cassetteNetworks(connection);
            pulledBindings();
        }
        System.out.println("All twelve controller recovery and media regression checks passed.");
    }

    private static CompoundTag graph(String source){
        CompoundTag graph = new CompoundTag(); graph.putInt("Version", 5); graph.putInt("Revision", 1);
        CompoundTag node = new CompoundTag(); node.putString("Id", "lua-node"); node.putString("Type", "createthrusters:lua");
        CompoundTag data = new CompoundTag(); data.putString("LuaSource", source); data.putString("HudProjectorText", "HUD value".repeat(12_000)); node.put("Data", data);
        ListTag nodes = new ListTag(); nodes.add(node); graph.put("Nodes", nodes); graph.put("Edges", new ListTag()); return graph;
    }
    private static CompoundTag body(){
        CompoundTag body = new CompoundTag(); body.putString("CustomName", "Retained ACC"); body.putDouble("PidGain", 3.5);
        ListTag versions = new ListTag(); CompoundTag version = new CompoundTag(); version.put("Graph", graph("-- prior source")); versions.add(version);
        body.put("AdvancedGraphVersions", versions); return body;
    }
    private static ControllerManifestStore.ManifestSnapshot save(Connection connection, String id, CompoundTag body){
        return ControllerSqliteStore.saveController(connection, id, 1, "advanced_controller", null, BlockPos.ZERO, null,
                body, graph("-- Lua\n" + "\u20ac\u0000".repeat(40_000)), graph("-- applied"), "");
    }
    private static void assertProgram(ControllerManifestStore.ManifestSnapshot saved, ControllerManifestStore.ManifestSnapshot loaded){
        require(saved != null && loaded != null, "Controller was not saved or recovered");
        require(saved.draftGraph().equals(loaded.draftGraph()) && saved.activeGraph().equals(loaded.activeGraph()), "Draft or applied graph was lost");
        require(loaded.controllerData().getString("CustomName").equals("Retained ACC") && loaded.controllerData().getDouble("PidGain") == 3.5,
                "Name or controller configuration was lost");
        require(loaded.controllerData().getList("AdvancedGraphVersions", 10).equals(body().getList("AdvancedGraphVersions", 10)), "Version history was lost");
    }
    private static void fullProgram(Connection connection){
        var saved = save(connection, "full", body()); assertProgram(saved, ControllerSqliteStore.loadController(connection, "full"));
        System.out.println("PASS: Production save/load preserves large Lua/HUD data, configuration, name and history");
    }
    private static void failedSave(Connection connection){
        var saved = save(connection, "failed", body()); CompoundTag invalid = body(); invalid.putString("k".repeat(70_000), "invalid");
        require(save(connection, "failed", invalid) == null, "Invalid serialization was reported as a successful save");
        assertProgram(saved, ControllerSqliteStore.loadController(connection, "failed"));
        System.out.println("PASS: Invalid new data cannot replace the controller's last successful save");
    }
    private static void damagedPrimary(Connection connection) throws Exception{
        var saved = save(connection, "damaged", body());
        try(var statement = connection.createStatement()){ statement.executeUpdate("UPDATE controllers SET controller_data_nbt=X'0000' WHERE id='damaged'"); }
        assertProgram(saved, ControllerSqliteStore.loadController(connection, "damaged"));
        System.out.println("PASS: A damaged controller blob recovers the complete last-good snapshot");
    }
    private static void interruptedTransaction(Connection connection) throws Exception{
        var saved = save(connection, "transaction", body());
        try(var statement = connection.createStatement()){
            statement.execute("CREATE TRIGGER fail_active BEFORE INSERT ON graphs WHEN NEW.owner_id='transaction' AND NEW.graph_role='active' BEGIN SELECT RAISE(ABORT, 'injected save failure'); END");
        }
        try{
            CompoundTag changed = body(); changed.putString("CustomName", "Must not replace previous name");
            require(save(connection, "transaction", changed) == null, "Partial transaction reported success");
            assertProgram(saved, ControllerSqliteStore.loadController(connection, "transaction"));
        }finally{ try(var statement = connection.createStatement()){ statement.execute("DROP TRIGGER fail_active"); } }
        System.out.println("PASS: Failure after the controller and draft writes rolls back the entire save");
    }
    private static void missingGraph(Connection connection) throws Exception{
        var saved = save(connection, "graph", body());
        try(var statement = connection.createStatement()){ statement.executeUpdate("DELETE FROM graphs WHERE owner_type='controller' AND owner_id='graph' AND graph_role='draft'"); }
        assertProgram(saved, ControllerSqliteStore.loadController(connection, "graph"));
        save(connection, "graph", body());
        try(var statement = connection.createStatement(); var result = statement.executeQuery("SELECT 1 FROM graphs WHERE owner_id='graph' AND graph_role='draft'")){
            require(result.next(), "Recovered primary graph was not repaired on save");
        }
        System.out.println("PASS: A missing graph is recovered and its primary record is repaired on the next save");
    }
    private static void missingLuaSource(Connection connection) throws Exception{
        var saved = save(connection, "lua", body());
        try(var statement = connection.createStatement()){ statement.executeUpdate("DELETE FROM Lua_Nodes WHERE owner_id='lua'"); }
        assertProgram(saved, ControllerSqliteStore.loadController(connection, "lua"));
        System.out.println("PASS: Missing separate Lua source cannot reset a controller or erase its history");
    }
    private static void missingHistory(Connection connection) throws Exception{
        var saved = save(connection, "history", body());
        try(var statement = connection.createStatement()){ statement.executeUpdate("DELETE FROM graphs WHERE owner_id='history' AND graph_role='history'"); }
        assertProgram(saved, ControllerSqliteStore.loadController(connection, "history"));
        System.out.println("PASS: A missing version-history record triggers complete snapshot recovery");
    }
    private static void missingPrimary(Connection connection) throws Exception{
        var saved = save(connection, "missing", body());
        try(var statement = connection.createStatement()){ statement.executeUpdate("DELETE FROM controllers WHERE id='missing'"); }
        assertProgram(saved, ControllerSqliteStore.loadController(connection, "missing"));
        System.out.println("PASS: The checkpoint survives deletion of the primary controller row");
    }
    private static void unavailableRecovery(Connection connection) throws Exception{
        save(connection, "blocked", body());
        try(var statement = connection.createStatement()){
            statement.executeUpdate("UPDATE controllers SET controller_data_nbt=X'0000' WHERE id='blocked'");
            statement.executeUpdate("UPDATE controller_recovery SET document=X'0000' WHERE document_id='blocked'");
        }
        require(ControllerSqliteStore.loadController(connection, "blocked") == null, "Unrecoverable data silently became defaults");
        try(var statement = connection.createStatement(); var result = statement.executeQuery("SELECT 1 FROM controllers WHERE id='blocked'")){
            require(result.next(), "Failed recovery deleted the original controller");
        }
        System.out.println("PASS: Unrecoverable data remains stored and is reported unavailable instead of loading defaults");
    }
    private static void legacyWithoutHistory(Connection connection) throws Exception{
        var saved = save(connection, "legacy", body());
        try(var statement = connection.createStatement()){
            statement.executeUpdate("DELETE FROM controller_recovery WHERE document_id='legacy'");
            statement.executeUpdate("DELETE FROM graphs WHERE owner_id='legacy' AND graph_role='history'");
        }
        var loaded = ControllerSqliteStore.loadController(connection, "legacy");
        require(loaded != null && saved.draftGraph().equals(loaded.draftGraph()) && loaded.controllerData().getString("CustomName").equals("Retained ACC"),
                "An older controller without stored history was blocked");
        try(var statement = connection.createStatement(); var result = statement.executeQuery("SELECT 1 FROM controller_recovery WHERE document_id='legacy'")){
            require(result.next(), "The first valid legacy load did not seed its recovery checkpoint");
        }
        System.out.println("PASS: Older controllers without history remain readable and gain a recovery checkpoint");
    }

    private static void cassetteNetworks(Connection connection) throws Exception{
        var groups = new com.rieno.gadgetsandgizmos.lib.inventory.StorageNetworkGroups();
        String id = groups.create("Cargo"); groups.members(id, java.util.List.of("minecraft:overworld|null|123"));
        CompoundTag root = new CompoundTag(); root.put(SmartStorageNetworks.TAG, groups.toTag());
        require(ContraptionNetworkLinkerData.mergeRootWithExistingBindings(new CompoundTag(), root)
                .getCompound(SmartStorageNetworks.TAG).equals(groups.toTag()), "Editing targets or PUSH discarded cassette groups");
        var encode = ControllerSqliteStore.class.getDeclaredMethod("workerAreaBytes", CompoundTag.class); encode.setAccessible(true);
        byte[] section = (byte[])encode.invoke(null, root);
        var load = ControllerSqliteStore.class.getDeclaredMethod("loadLinkerRoot", Connection.class, String.class, String.class,
                String.class, String.class, byte[].class, byte[].class, byte[].class, byte[].class, String.class);
        load.setAccessible(true);
        CompoundTag restored = (CompoundTag)load.invoke(null, connection, "cassette-groups", java.util.UUID.randomUUID().toString(),
                "scm", "face", null, null, null, section, "");
        require(restored.getCompound(SmartStorageNetworks.TAG).equals(groups.toTag()), "Cassette SQLite save/load lost network groups");
        var metadata = new ControllerManifestStore.ManifestSnapshot("network-preview", 1, "hash", 1, "linker",
                new CompoundTag(), new CompoundTag(), new CompoundTag(), root);
        ContraptionNetworkLinkerData.writeClientSnapshot(new CompoundTag(), root, metadata);
        require(com.rieno.gadgetsandgizmos.lib.control.ControllerLinkerSnapshots.snapshot("network-preview")
                .getCompound(SmartStorageNetworks.TAG).equals(groups.toTag()), "Cassette client snapshots omitted network groups");
        System.out.println("PASS: Cassette group assignments survive their production SQLite section serialization");
    }

    private static void pulledBindings(){
        CompoundTag source = new CompoundTag(); CompoundTag channel = new CompoundTag(); channel.putString("Target", "retained-face-route");
        var reference = new com.rieno.gadgetsandgizmos.lib.control.ControllerDirectTargetReference(
                "linker:face-output", "linker_face_output", "linker", "Retained face", "", null, new BlockPos(1, 2, 3));
        channel.put("DirectTarget", reference.toTag());
        CompoundTag channels = new CompoundTag(); channels.put("pitch", channel); source.put("ChannelBinds", channels);
        ListTag custom = new ListTag(); CompoundTag entry = new CompoundTag(); entry.putString("Id", "face-output"); entry.putString("Label", "Retained custom output"); custom.add(entry); source.put("CustomEntryBinds", custom);
        var stored = new ControllerStoredTargets(); require(stored.pull(source), "PULL did not retain bindings");
        CompoundTag saved = stored.snapshot(); var loaded = new ControllerStoredTargets(); loaded.read(saved);
        source.getCompound("ChannelBinds").getCompound("pitch").putString("Target", "edited cassette");
        source.getList("CustomEntryBinds", 10).clear();
        require(loaded.snapshot().getCompound("ChannelBinds").getCompound("pitch").getString("Target").equals("retained-face-route"), "Pulled channel route depends on the cassette");
        require(loaded.snapshot().getList("CustomEntryBinds", 10).size() == 1, "Pulled custom bindings depend on the cassette");
        require(ContraptionNetworkLinkerData.readChannelBindings(loaded.snapshot()).get("pitch").directTarget().targetId().equals(reference.targetId()),
                "Pulled bindings cannot be resolved through the runtime binding reader");
        CompoundTag next = new CompoundTag(); ListTag nextEntries = new ListTag(); CompoundTag second = new CompoundTag(); second.putString("Id", "second-output"); nextEntries.add(second); next.put("CustomEntryBinds", nextEntries);
        loaded.pull(next);
        require(loaded.snapshot().getList("CustomEntryBinds", 10).size() == 2
                && loaded.snapshot().getCompound("ChannelBinds").contains("pitch"), "PULL from another cassette discarded previous bindings");
        System.out.println("PASS: PULL retains independent channel/custom bindings across cassette edits, removal, reload and later pulls");
    }
    private static void require(boolean condition, String message){ if(!condition) throw new AssertionError(message); }
}
