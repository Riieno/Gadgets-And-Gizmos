package com.rieno.gadgetsandgizmos.content;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphImageAssets;
import com.rieno.gadgetsandgizmos.lib.control.ControllerDirectTargetReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

// Store large controller state in SQLite and keep its frequently used lookups cached
final class ControllerSqliteStore {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private static final String DATABASE_NAME = "gadgets_graphs.db";
    private static final com.rieno.gadgetsandgizmos.lib.database.SqliteDocumentSnapshots CONTROLLER_RECOVERY =
            new com.rieno.gadgetsandgizmos.lib.database.SqliteDocumentSnapshots("controller_recovery");
    private static final com.rieno.gadgetsandgizmos.lib.script.ScriptSourceStore LUA_SOURCES =
            new com.rieno.gadgetsandgizmos.lib.script.ScriptSourceStore("Lua_Nodes", "LuaSource", "LuaSourceRef");
    private static final Map<Path, Connection> CONNECTIONS = new LinkedHashMap<>();
    private static final Map<MinecraftServer, Path> DATABASE_PATHS = new java.util.WeakHashMap<>();
    private static final ControllerSqliteLinkerTargetCache LINKER_TARGET_CACHE = new ControllerSqliteLinkerTargetCache();
    private static final Map<Connection, Map<String, ControllerSqliteControllerWriteState>> CONTROLLER_WRITE_CACHE =
            new IdentityHashMap<>();
    private static final String TAG_LINKER_ID = "LinkerId";
    private static final String TAG_EDIT_MODE = "EditMode";
    private static final String TAG_TARGET_MODE = "TargetMode";
    private static final String TAG_AREAS = "Areas";
    private static final String TAG_AREA_START = "AreaStart";
    private static final String TAG_AREA_SUBLEVEL = "AreaSubLevel";
    private static final String TAG_CHANNEL_BINDS = "ChannelBinds";
    private static final String TAG_CUSTOM_ENTRY_BINDS = "CustomEntryBinds";
    private static final String TAG_STORED_CONTROLLER_MANIFESTS = "StoredControllerManifests";
    private static final String TAG_STORED_GRAPHS = "StoredGraphs";
    private static final String TAG_SELECTED_GRAPH_ID = "SelectedGraphId";
    private static final String TAG_GRAPH_ID = "GraphId";
    private static final String TAG_GRAPH_NAME = "Name";
    private static final String TAG_GRAPH = "Graph";

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the controller sqlite store
    private ControllerSqliteStore() {
    }

    // Store the linker header
    record LinkerHeader(@Nullable UUID linkerId, ContraptionNetworkLinkerData.LinkMode editMode,
                        ContraptionNetworkLinkerData.TargetMode targetMode) {
    }

    // Store the linker targets
    record LinkerTargets(boolean found, @Nullable UUID linkerId,
                         ContraptionNetworkLinkerData.LinkMode editMode,
                         ContraptionNetworkLinkerData.TargetMode targetMode,
                         List<ContraptionNetworkLinkerData.LinkedTarget> targets) {
        // Initialize the linker targets
        LinkerTargets {
            editMode = editMode == null ? ContraptionNetworkLinkerData.LinkMode.OUTPUT : editMode;
            targetMode = targetMode == null ? ContraptionNetworkLinkerData.TargetMode.AUTO : targetMode;
            targets = targets == null ? List.of() : List.copyOf(targets);
        }
    }

    // Store the broken block cleanup
    record BrokenBlockCleanup(int updatedLinkers, int updatedControllers) {
    }

    // Expose the linker target loader
    @FunctionalInterface
    interface LinkerTargetLoader {
        // Load the linker target loader
        LinkerTargets load() throws SQLException;
    }

    // Store the indexed owner
    private record IndexedOwner(String ownerType, String ownerId, String nodeId) {
    }

    // Store the controller owner
    private record ControllerOwner(String id, String kind, int revision, BlockPos blockPos,
                                   @Nullable UUID subLevelId) {
    }

    // Identify one durable SCM state snapshot and its controller manifest.
    record ScmPersistenceBinding(UUID scmId, String manifestId) {
    }

    // One graph belongs to an alias; each controller keeps its own identity and local bindings.
    record ControllerAliasGraph(String alias, int revision, CompoundTag draft, CompoundTag active) {
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Get the cached controller write
    private static @Nullable ControllerSqliteControllerWriteState cachedControllerWrite(
            Connection connection,
            String id
    ) {
        Map<String, ControllerSqliteControllerWriteState> entries = CONTROLLER_WRITE_CACHE.get(connection);
        return entries == null ? null : entries.get(id);
    }

    // Cache the controller write
    private static void cacheControllerWrite(
            Connection connection,
            String id,
            ControllerSqliteControllerWriteState state
    ) {
        CONTROLLER_WRITE_CACHE.computeIfAbsent(
                connection, ignored -> new LinkedHashMap<>()).put(id, state);
    }

    // Invalidate the ctrl write
    private static void invalidateCtrlWrite(Connection connection, String id) {
        Map<String, ControllerSqliteControllerWriteState> entries = CONTROLLER_WRITE_CACHE.get(connection);
        if (entries == null) {
            return;
        }
        entries.remove(id);
        if (entries.isEmpty()) {
            CONTROLLER_WRITE_CACHE.remove(connection);
        }
    }

    static synchronized List<com.rieno.gadgetsandgizmos.lib.script.ScriptFunction> loadLuaFunctions(Level level, UUID owner){
        Connection connection = connection(level);
        if(connection == null) return List.of();
        try{ return LUA_SOURCES.functions(connection, "lua_controller", owner.toString()); }
        catch(SQLException ex){ com.mojang.logging.LogUtils.getLogger().warn("Cannot load Lua functions", ex); return List.of(); }
    }

    static synchronized java.util.Set<String> deletedLuaFunctions(Level level, UUID owner){
        Connection connection = connection(level);
        if(connection == null) return java.util.Set.of();
        try{ return LUA_SOURCES.deletedFunctions(connection, "lua_controller", owner.toString()); }
        catch(SQLException ex){ com.mojang.logging.LogUtils.getLogger().warn("Cannot load deleted Lua functions", ex); return java.util.Set.of(); }
    }

    static synchronized boolean deleteLuaFunction(Level level, UUID owner, String graphOwner, String id){
        Connection connection = connection(level);
        if(connection == null) return false;
        try{
            connection.setAutoCommit(false);
            LUA_SOURCES.deleteFunction(connection, "lua_controller", owner.toString(), id);
            if(!graphOwner.isBlank()) LUA_SOURCES.deleteFunction(connection, "controller", graphOwner, id);
            connection.commit(); return true;
        }catch(SQLException ex){
            try{ connection.rollback(); }catch(SQLException ignored){}
            com.mojang.logging.LogUtils.getLogger().warn("Cannot delete Lua function", ex); return false;
        }finally{ try{ connection.setAutoCommit(true); }catch(SQLException ignored){} }
    }

    static synchronized boolean saveLuaFunction(Level level, UUID owner, com.rieno.gadgetsandgizmos.lib.script.ScriptFunction function, boolean createOnly){
        Connection connection = connection(level);
        if(connection == null) return false;
        try{ return LUA_SOURCES.saveFunction(connection, "lua_controller", owner.toString(), function, createOnly); }
        catch(SQLException ex){ com.mojang.logging.LogUtils.getLogger().warn("Cannot store Lua function", ex); return false; }
    }

    // Code edits write this entry only; graph rows, manifests, history and revisions are untouched
    static synchronized boolean saveLuaPorts(Level level, UUID owner, com.rieno.gadgetsandgizmos.lib.script.ScriptFunction function){
        Connection connection = connection(level);
        if(connection == null) return false;
        try{ return LUA_SOURCES.updateDefinition(connection, "lua_controller", owner.toString(), function); }
        catch(SQLException ex){ com.mojang.logging.LogUtils.getLogger().warn("Cannot update Lua ports", ex); return false; }
    }

    // Source-only compare-and-set results include the actual SQL baseline for retrying editors
    static synchronized com.rieno.gadgetsandgizmos.lib.script.ScriptSourceStore.SourceWrite writeLuaSource(Level level, UUID owner, String id, String previous, String source){
        Connection connection = connection(level);
        if(connection == null) return new com.rieno.gadgetsandgizmos.lib.script.ScriptSourceStore.SourceWrite(
                com.rieno.gadgetsandgizmos.lib.script.ScriptSourceStore.SourceStatus.UNAVAILABLE, null);
        try{ return LUA_SOURCES.writeSource(connection, "lua_controller", owner.toString(), id, previous, source); }
        catch(SQLException ex){
            com.mojang.logging.LogUtils.getLogger().warn("Cannot update Lua source", ex);
            return new com.rieno.gadgetsandgizmos.lib.script.ScriptSourceStore.SourceWrite(
                    com.rieno.gadgetsandgizmos.lib.script.ScriptSourceStore.SourceStatus.UNAVAILABLE, null);
        }
    }

    // Load the controller
    static synchronized @Nullable ControllerManifestStore.ManifestSnapshot loadController(String manifestId,
                                                                                          @Nullable Level level) {
        if (manifestId == null || manifestId.isBlank()) {
            return null;
        }
        Connection connection = connection(level);
        if (connection == null) {
            return null;
        }
        return loadController(connection, manifestId);
    }

    static @Nullable ControllerManifestStore.ManifestSnapshot loadController(Connection connection, String manifestId){
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT kind, dimension, block_x, block_y, block_z, sublevel_id,
                       revision, content_hash, controller_data_nbt
                FROM controllers
                WHERE id = ?
                """)) {
            statement.setString(1, manifestId);
            try (ResultSet res = statement.executeQuery()) {
                if (!res.next()) return recoverController(connection, manifestId);
                byte[] controllerBytes = res.getBytes("controller_data_nbt");
                if (controllerBytes == null || controllerBytes.length == 0) throw new SQLException("Missing controller data: " + manifestId);
                CompoundTag controllerData = compoundFromBytes(controllerBytes);
                if(controllerData.isEmpty()) throw new SQLException("Empty controller data: " + manifestId);
                CompoundTag draftGraph = loadGraph(connection, "controller", manifestId, "draft");
                CompoundTag activeGraph = loadGraph(connection, "controller", manifestId, "active");
                if("advanced_controller".equals(res.getString("kind")) && (draftGraph.isEmpty() || activeGraph.isEmpty()))
                    throw new SQLException("Missing advanced controller graph: " + manifestId);
                CompoundTag graphHistory = loadGraph(connection, "controller", manifestId, "history");
                if("advanced_controller".equals(res.getString("kind")) && graphHistory.isEmpty()
                        && CONTROLLER_RECOVERY.contains(connection, manifestId))
                    throw new SQLException("Missing advanced controller history: " + manifestId);
                if (graphHistory.contains("Versions", Tag.TAG_LIST)) {
                    controllerData.put("AdvancedGraphVersions",
                            graphHistory.getList("Versions", Tag.TAG_COMPOUND).copy());
                }
                ControllerManifestStore.ManifestSnapshot snapshot = new ControllerManifestStore.ManifestSnapshot(
                        manifestId,
                        res.getInt("revision"),
                        res.getString("content_hash"),
                        ControllerManifestStore.STORAGE_VERSION,
                        res.getString("kind"),
                        controllerData,
                        draftGraph,
                        activeGraph,
                        new CompoundTag());
                if(!CONTROLLER_RECOVERY.contains(connection, manifestId)){
                    boolean autoCommit = connection.getAutoCommit();
                    if(autoCommit) connection.setAutoCommit(false);
                    try{
                        CONTROLLER_RECOVERY.save(connection, manifestId, recoveryDocument(snapshot.kind(), snapshot.revision(), snapshot.hash(),
                                controllerDataForStorage(controllerData), draftGraph, activeGraph, controllerGraphHistory(controllerData)));
                        if(autoCommit) connection.commit();
                    }catch(SQLException | RuntimeException ex){
                        if(autoCommit) connection.rollback();
                        throw ex;
                    }finally{ if(autoCommit) connection.setAutoCommit(true); }
                }
                cacheControllerWrite(connection, manifestId, new ControllerSqliteControllerWriteState(
                        snapshot.kind(), res.getString("dimension"),
                        new BlockPos(res.getInt("block_x"), res.getInt("block_y"),
                                res.getInt("block_z")),
                        res.getString("sublevel_id"), insertedLinkerManifestId(controllerData),
                        controllerDataForStorage(controllerData), draftGraph.copy(), activeGraph.copy(),
                        controllerGraphHistory(controllerData), snapshot.revision(), snapshot.hash()));
                return snapshot;
            }
        } catch (SQLException | RuntimeException err) {
            com.mojang.logging.LogUtils.getLogger().warn("Failed to load controller {} from SQLite", manifestId, err);
            return recoverController(connection, manifestId);
        }
    }

    private static CompoundTag recoveryDocument(String kind, int revision, String hash, CompoundTag controller,
            CompoundTag draft, CompoundTag active, CompoundTag history){
        CompoundTag data = new CompoundTag(); data.putString("Kind", kind); data.putInt("Revision", revision); data.putString("Hash", hash);
        data.put("Controller", controller.copy()); data.put("Draft", draft.copy()); data.put("Active", active.copy()); data.put("History", history.copy());
        return data;
    }

    private static @Nullable ControllerManifestStore.ManifestSnapshot recoverController(Connection connection, String id){
        try{
            CompoundTag data = CONTROLLER_RECOVERY.load(connection, id);
            if(data == null) return null;
            if(!data.contains("Controller", Tag.TAG_COMPOUND) || data.getCompound("Controller").isEmpty()
                    || !data.contains("Draft", Tag.TAG_COMPOUND) || !data.contains("Active", Tag.TAG_COMPOUND)
                    || !data.contains("History", Tag.TAG_COMPOUND)) throw new SQLException("Incomplete controller checkpoint");
            CompoundTag controller = data.getCompound("Controller").copy();
            controller.put("AdvancedGraphVersions", data.getCompound("History").getList("Versions", Tag.TAG_COMPOUND).copy());
            invalidateCtrlWrite(connection, id);
            com.mojang.logging.LogUtils.getLogger().warn("Recovered controller {} from its last good checkpoint; primary data will be repaired on its next save", id);
            return new ControllerManifestStore.ManifestSnapshot(id, data.getInt("Revision"), data.getString("Hash"),
                    ControllerManifestStore.STORAGE_VERSION, data.getString("Kind"), controller,
                    data.getCompound("Draft").copy(), data.getCompound("Active").copy(), new CompoundTag());
        }catch(SQLException | RuntimeException ex){
            com.mojang.logging.LogUtils.getLogger().error("Cannot recover controller {}; existing records have been preserved", id, ex);
            return null;
        }
    }

    static synchronized @Nullable ControllerAliasGraph controllerAliasGraph(@Nullable Level level, String controllerId) {
        Connection connection = connection(level);
        if (connection == null || controllerId == null || controllerId.isBlank()) return null;
        try {
            return loadControllerAliasGraph(connection, controllerId);
        } catch (SQLException err) {
            com.mojang.logging.LogUtils.getLogger().warn("Failed to load graph alias for controller {}", controllerId, err);
            return null;
        }
    }

    private static @Nullable ControllerAliasGraph loadControllerAliasGraph(Connection connection, String controllerId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT a.alias, a.revision
                FROM controller_alias_map m JOIN controller_aliases a ON a.alias = m.alias
                WHERE m.controller_id = ?
                """)) {
            statement.setString(1, controllerId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) return null;
                String alias = result.getString("alias");
                CompoundTag draft = loadGraph(connection, "alias", alias, "draft");
                CompoundTag active = loadGraph(connection, "alias", alias, "active");
                if(draft.isEmpty() || active.isEmpty()) throw new SQLException("Missing graph for controller alias: " + alias);
                return new ControllerAliasGraph(alias, result.getInt("revision"), draft, active);
            }
        }
    }

    static synchronized @Nullable ControllerAliasGraph bindControllerAlias(@Nullable Level level,
            String controllerId, String requestedAlias, CompoundTag draft, CompoundTag active) {
        Connection connection = connection(level);
        if (connection == null || controllerId == null || controllerId.isBlank() || requestedAlias == null) return null;
        String alias = requestedAlias.strip().toLowerCase(Locale.ROOT);
        if (alias.length() > 64) return null;
        try {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                if (alias.isEmpty()) {
                    try (PreparedStatement statement = connection.prepareStatement(
                            "DELETE FROM controller_alias_map WHERE controller_id = ?")) {
                        statement.setString(1, controllerId);
                        statement.executeUpdate();
                    }
                    connection.commit();
                    return new ControllerAliasGraph("", 0, draft.copy(), active.copy());
                }
                boolean created;
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT OR IGNORE INTO controller_aliases(alias, revision) VALUES (?, 1)")) {
                    statement.setString(1, alias);
                    created = statement.executeUpdate() != 0;
                }
                try (PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO controller_alias_map(controller_id, alias) VALUES (?, ?)
                        ON CONFLICT(controller_id) DO UPDATE SET alias = excluded.alias
                        """)) {
                    statement.setString(1, controllerId);
                    statement.setString(2, alias);
                    statement.executeUpdate();
                }
                if (created) {
                    String now = Instant.now().toString();
                    upsertGraph(connection, "alias", alias, "draft", alias, draft, 1, now);
                    upsertGraph(connection, "alias", alias, "active", alias, active, 1, now);
                }
                ControllerAliasGraph graph = loadControllerAliasGraph(connection, controllerId);
                if(graph != null && (!com.rieno.gadgetsandgizmos.lib.graph.GraphNodeAvailability.canReplace(
                        draft, graph.draft(), com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphCatalog::isNodeDisabled)
                        || !com.rieno.gadgetsandgizmos.lib.graph.GraphNodeAvailability.canReplace(
                        active, graph.active(), com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphCatalog::isNodeDisabled)
                        || !com.rieno.gadgetsandgizmos.lib.graph.edit.PrivilegedGraphEdits.canReplace(
                        draft, graph.draft(), "createthrusters:command"::equals)
                        || !com.rieno.gadgetsandgizmos.lib.graph.edit.PrivilegedGraphEdits.canReplace(
                        active, graph.active(), "createthrusters:command"::equals))){
                    connection.rollback();
                    return null;
                }
                connection.commit();
                return graph;
            } catch (SQLException | RuntimeException err) {
                connection.rollback();
                throw err;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (SQLException err) {
            com.mojang.logging.LogUtils.getLogger().warn("Failed to bind controller {} to alias {}", controllerId, alias, err);
            return null;
        }
    }

    static synchronized @Nullable ControllerAliasGraph publishControllerAliasGraph(@Nullable Level level,
            String controllerId, int expectedRevision, CompoundTag draft, CompoundTag active) {
        Connection connection = connection(level);
        if (connection == null || controllerId == null || controllerId.isBlank()) return null;
        try {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                ControllerAliasGraph current = loadControllerAliasGraph(connection, controllerId);
                if (current == null || current.revision() != expectedRevision) {
                    connection.rollback();
                    return null;
                }
                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE controller_aliases SET revision = revision + 1 WHERE alias = ? AND revision = ?")) {
                    statement.setString(1, current.alias());
                    statement.setInt(2, expectedRevision);
                    if (statement.executeUpdate() != 1) {
                        connection.rollback();
                        return null;
                    }
                }
                int revision = expectedRevision + 1;
                String now = Instant.now().toString();
                upsertGraph(connection, "alias", current.alias(), "draft", current.alias(), draft, revision, now);
                upsertGraph(connection, "alias", current.alias(), "active", current.alias(), active, revision, now);
                connection.commit();
                return new ControllerAliasGraph(current.alias(), revision, draft.copy(), active.copy());
            } catch (SQLException | RuntimeException err) {
                connection.rollback();
                throw err;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (SQLException err) {
            com.mojang.logging.LogUtils.getLogger().warn("Failed to publish graph alias for controller {}", controllerId, err);
            return null;
        }
    }

    // Find an SCM manifest by its durable SCM id, or unambiguously by its retained sublevel.
    static synchronized @Nullable ScmPersistenceBinding findScmPersistence(
            @Nullable Level level,
            @Nullable UUID subLevelId,
            @Nullable UUID scmId
    ) {
        Connection connection = connection(level);
        if (connection == null) {
            return null;
        }
        try {
            if (scmId != null) {
                try (PreparedStatement statement = connection.prepareStatement("""
                        SELECT scm_uuid, manifest_id
                        FROM scm_persistence
                        WHERE scm_uuid = ?
                        """)) {
                    statement.setString(1, scmId.toString());
                    try (ResultSet res = statement.executeQuery()) {
                        if (res.next()) {
                            UUID storedId = parseUuid(res.getString("scm_uuid"));
                            String manifestId = res.getString("manifest_id");
                            if (storedId != null && manifestId != null && !manifestId.isBlank()) {
                                return new ScmPersistenceBinding(storedId, manifestId);
                            }
                        }
                    }
                }
            }
            if (subLevelId == null) {
                return null;
            }
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT scm_uuid, manifest_id
                    FROM scm_persistence
                    WHERE sublevel_id = ?
                    ORDER BY updated_at DESC
                    LIMIT 2
                    """)) {
                statement.setString(1, subLevelId.toString());
                try (ResultSet res = statement.executeQuery()) {
                    if (!res.next()) {
                        return null;
                    }
                    UUID storedId = parseUuid(res.getString("scm_uuid"));
                    String manifestId = res.getString("manifest_id");
                    // More than one SCM on a hull is ambiguous; never restore
                    // another module's graph merely because it was most recent.
                    if (res.next() || storedId == null || manifestId == null || manifestId.isBlank()) {
                        return null;
                    }
                    return new ScmPersistenceBinding(storedId, manifestId);
                }
            }
        } catch (SQLException err) {
            com.mojang.logging.LogUtils.getLogger().warn("Failed to find SCM persistence in SQLite", err);
            return null;
        }
    }

    // Bind a durable SCM identity to its current sublevel and SQLite manifest.
    static synchronized boolean saveScmPersistence(
            @Nullable Level level,
            @Nullable UUID subLevelId,
            @Nullable UUID scmId,
            String manifestId
    ) {
        if (subLevelId == null || scmId == null || manifestId == null || manifestId.isBlank()) {
            return false;
        }
        Connection connection = connection(level);
        if (connection == null) {
            return false;
        }
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO scm_persistence(scm_uuid, sublevel_id, manifest_id, updated_at)
                VALUES (?, ?, ?, ?)
                ON CONFLICT(scm_uuid) DO UPDATE SET
                    sublevel_id = excluded.sublevel_id,
                    manifest_id = excluded.manifest_id,
                    updated_at = excluded.updated_at
                """)) {
            statement.setString(1, scmId.toString());
            statement.setString(2, subLevelId.toString());
            statement.setString(3, manifestId);
            statement.setString(4, Instant.now().toString());
            return statement.executeUpdate() > 0;
        } catch (SQLException err) {
            com.mojang.logging.LogUtils.getLogger().warn("Failed to save SCM persistence to SQLite", err);
            return false;
        }
    }

    // Load the linker
    static synchronized @Nullable ControllerManifestStore.ManifestSnapshot loadLinker(String manifestId) {
        if (manifestId == null || manifestId.isBlank()) {
            return null;
        }
        Connection connection = connection(null);
        if (connection == null) {
            return null;
        }
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT revision, content_hash, linker_uuid, edit_mode, target_mode,
                       channel_binds_nbt, custom_entry_binds_nbt, stored_controller_manifests_nbt,
                       worker_areas_nbt,
                       selected_graph_id
                FROM linkers
                WHERE id = ?
                """)) {
            statement.setString(1, manifestId);
            try (ResultSet res = statement.executeQuery()) {
                if (!res.next()) {
                    return null;
                }
                CompoundTag linkerData = loadLinkerRoot(
                        connection,
                        manifestId,
                        res.getString("linker_uuid"),
                        res.getString("edit_mode"),
                        res.getString("target_mode"),
                        res.getBytes("channel_binds_nbt"),
                        res.getBytes("custom_entry_binds_nbt"),
                        res.getBytes("stored_controller_manifests_nbt"),
                        res.getBytes("worker_areas_nbt"),
                        res.getString("selected_graph_id"));
                return new ControllerManifestStore.ManifestSnapshot(
                        manifestId,
                        res.getInt("revision"),
                        res.getString("content_hash"),
                        ControllerManifestStore.STORAGE_VERSION,
                        "contraption_network_linker",
                        new CompoundTag(),
                        new CompoundTag(),
                        new CompoundTag(),
                        linkerData);
            }
        } catch (SQLException err) {
            LINKER_TARGET_CACHE.invalidate(connection, manifestId);
            com.mojang.logging.LogUtils.getLogger().warn("Failed to load linker {} from SQLite", manifestId, err);
            return null;
        }
    }

    // Load the linker header
    static synchronized @Nullable LinkerHeader loadLinkerHeader(String manifestId) {
        if (manifestId == null || manifestId.isBlank()) {
            return null;
        }
        Connection connection = connection(null);
        if (connection == null) {
            return null;
        }
        LinkerTargets cached = LINKER_TARGET_CACHE.get(connection, manifestId);
        if (cached != null) {
            return cached.found() ? new LinkerHeader(cached.linkerId(), cached.editMode(), cached.targetMode()) : null;
        }
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT linker_uuid, edit_mode, target_mode
                FROM linkers
                WHERE id = ?
                """)) {
            statement.setString(1, manifestId);
            try (ResultSet res = statement.executeQuery()) {
                if (!res.next()) {
                    return null;
                }
                return new LinkerHeader(
                        parseUuid(res.getString("linker_uuid")),
                        ContraptionNetworkLinkerData.LinkMode.byId(res.getString("edit_mode")),
                        ContraptionNetworkLinkerData.TargetMode.byId(res.getString("target_mode")));
            }
        } catch (SQLException err) {
            com.mojang.logging.LogUtils.getLogger().warn("Failed to load linker header {} from SQLite", manifestId, err);
            return null;
        }
    }

    // Load the linker revision
    static synchronized int loadLinkerRevision(String manifestId) {
        if (manifestId == null || manifestId.isBlank()) {
            return 0;
        }
        Connection connection = connection(null);
        if (connection == null) {
            return 0;
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT revision FROM linkers WHERE id = ?")) {
            statement.setString(1, manifestId);
            try (ResultSet res = statement.executeQuery()) {
                return res.next() ? Math.max(0, res.getInt(1)) : 0;
            }
        } catch (SQLException err) {
            com.mojang.logging.LogUtils.getLogger().warn("Failed to load linker revision {} from SQLite", manifestId, err);
            return 0;
        }
    }

    // Load the linker stored graphs
    static synchronized ListTag loadLinkerStoredGraphs(String manifestId) {
        if (manifestId == null || manifestId.isBlank()) {
            return new ListTag();
        }
        Connection connection = connection(null);
        if (connection == null) {
            return new ListTag();
        }
        try {
            return loadStoredGraphs(connection, "linker", manifestId);
        } catch (SQLException err) {
            com.mojang.logging.LogUtils.getLogger().warn("Failed to load stored graphs for linker {}", manifestId, err);
            return new ListTag();
        }
    }

    // Load the linker targets
    static synchronized LinkerTargets loadLinkerTargets(String manifestId) {
        if (manifestId == null || manifestId.isBlank()) {
            return new LinkerTargets(false, null, null, null, List.of());
        }
        Connection connection = connection(null);
        if (connection == null) {
            return new LinkerTargets(false, null, null, null, List.of());
        }
        try {
            return LINKER_TARGET_CACHE.getOrLoad(connection, manifestId,
                    () -> loadLinkerTargetsWithPresence(connection, manifestId));
        } catch (SQLException err) {
            LINKER_TARGET_CACHE.invalidate(connection, manifestId);
            com.mojang.logging.LogUtils.getLogger().warn("Failed to load linker targets {} from SQLite", manifestId, err);
            return new LinkerTargets(false, null, null, null, List.of());
        }
    }

    // Save the controller
    static synchronized @Nullable ControllerManifestStore.ManifestSnapshot saveController(
            String id,
            int revision,
            String kind,
            @Nullable Level level,
            @Nullable BlockPos ownerPos,
            @Nullable UUID subLevelId,
            @Nullable CompoundTag controllerData,
            @Nullable CompoundTag draftGraph,
            @Nullable CompoundTag activeGraph,
            String insertedLinkerManifestId) {
        // ------------------------------------SNAPSHOT CHECKS------------------------------------
        Connection connection = connection(level);
        if (connection == null) {
            return null;
        }
        return saveController(connection, id, revision, kind, level, ownerPos, subLevelId, controllerData, draftGraph, activeGraph, insertedLinkerManifestId);
    }

    static @Nullable ControllerManifestStore.ManifestSnapshot saveController(Connection connection, String id, int revision,
            String kind, @Nullable Level level, @Nullable BlockPos ownerPos, @Nullable UUID subLevelId,
            @Nullable CompoundTag controllerData, @Nullable CompoundTag draftGraph, @Nullable CompoundTag activeGraph,
            String insertedLinkerManifestId){
        try {
            // ------------------------------------CONTROLLER SNAPSHOT------------------------------------
            CompoundTag controllerCopy = controllerDataForStorage(controllerData);
            CompoundTag draftCopy = draftGraph == null ? new CompoundTag() : draftGraph.copy();
            CompoundTag activeCopy = activeGraph == null ? new CompoundTag() : activeGraph.copy();
            CompoundTag historyCopy = controllerGraphHistory(controllerData);
            String dimension = level == null ? "" : level.dimension().location().toString();
            BlockPos pos = ownerPos == null ? BlockPos.ZERO : ownerPos;
            String subLevel = subLevelId == null ? "" : subLevelId.toString();
            String insertedLinker = insertedLinkerManifestId == null ? "" : insertedLinkerManifestId;
            ControllerSqliteControllerWriteState cached = cachedControllerWrite(connection, id);
            if (cached != null && cached.matches(
                    kind, dimension, pos, subLevel, insertedLinker,
                    controllerCopy, draftCopy, activeCopy, historyCopy) && CONTROLLER_RECOVERY.contains(connection, id)) {
                return cached.snapshot(id);
            }
            // -----------------------------------------------------CONTENT HASH-----------------------------------------------------
            byte[] controllerBytes = nbtBytes(controllerCopy);
            byte[] draftBytes = nbtBytes(draftCopy);
            byte[] activeBytes = nbtBytes(activeCopy);
            byte[] historyBytes = nbtBytes(historyCopy);
            String hash = sha256("controller:" + id + ":" + kind,
                    controllerBytes, draftBytes, activeBytes, historyBytes);
            String customName = controllerCopy.getString("CustomName");
            long gameTime = level == null ? 0L : level.getGameTime();
            String updatedAt = Instant.now().toString();
            String compiledHash = sha256("active:" + id, activeBytes);

            // ------------------------------------DATABASE TRANSACTION------------------------------------
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO controllers (
                            id, kind, dimension, block_x, block_y, block_z, sublevel_id,
                            custom_name, revision, content_hash, compiled_program_hash,
                            updated_at_game_time, updated_at, manifest_json, controller_data_nbt
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT(id) DO UPDATE SET
                            kind = excluded.kind,
                            dimension = excluded.dimension,
                            block_x = excluded.block_x,
                            block_y = excluded.block_y,
                            block_z = excluded.block_z,
                            sublevel_id = excluded.sublevel_id,
                            custom_name = excluded.custom_name,
                            revision = excluded.revision,
                            content_hash = excluded.content_hash,
                            compiled_program_hash = excluded.compiled_program_hash,
                            updated_at_game_time = excluded.updated_at_game_time,
                            updated_at = excluded.updated_at,
                            manifest_json = excluded.manifest_json,
                            controller_data_nbt = excluded.controller_data_nbt
                        """)) {
                    statement.setString(1, id);
                    statement.setString(2, kind);
                    statement.setString(3, dimension);
                    statement.setInt(4, pos.getX());
                    statement.setInt(5, pos.getY());
                    statement.setInt(6, pos.getZ());
                    statement.setString(7, subLevel);
                    statement.setString(8, customName);
                    statement.setInt(9, revision);
                    statement.setString(10, hash);
                    statement.setString(11, compiledHash);
                    statement.setLong(12, gameTime);
                    statement.setString(13, updatedAt);
                    statement.setString(14, "");
                    setNullableBytes(statement, 15, controllerBytes);
                    statement.executeUpdate();
                }
                upsertGraph(connection, "controller", id, "draft", "", draftCopy, revision, updatedAt);
                upsertGraph(connection, "controller", id, "active", "", activeCopy, revision, updatedAt);
                upsertGraph(connection, "controller", id, "history", "", historyCopy, revision, updatedAt);
                replaceCtrlLinkedBlocks(connection, id, dimension, controllerCopy);
                if (!insertedLinker.isBlank()) {
                    attachLinkerToCtrl(connection, insertedLinker, id, dimension);
                }
                CONTROLLER_RECOVERY.save(connection, id, recoveryDocument(kind, revision, hash, controllerCopy, draftCopy, activeCopy, historyCopy));
                connection.commit();
            } catch (SQLException | RuntimeException err) {
                connection.rollback();
                throw err;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
            // ------------------------------------CACHE UPDATE------------------------------------
            ControllerManifestStore.ManifestSnapshot snapshot = new ControllerManifestStore.ManifestSnapshot(id, revision, hash,
                    ControllerManifestStore.STORAGE_VERSION, kind, controllerCopy, draftCopy, activeCopy,
                    new CompoundTag());
            cacheControllerWrite(connection, id, new ControllerSqliteControllerWriteState(
                    kind, dimension, pos, subLevel, insertedLinker,
                    controllerCopy.copy(), draftCopy.copy(), activeCopy.copy(), historyCopy.copy(),
                    revision, hash));
            return snapshot;
        } catch (SQLException | RuntimeException err) {
            com.mojang.logging.LogUtils.getLogger().warn("Failed to save controller {} to SQLite", id, err);
            return null;
        }
    }

    // Save the linker
    static synchronized @Nullable ControllerManifestStore.ManifestSnapshot saveLinker(String id,
                                                                                      int revision,
                                                                                      @Nullable CompoundTag linkerData) {
        Connection connection = connection(null);
        if (connection == null) {
            return null;
        }
        // ------------------------------------LINKER SNAPSHOT------------------------------------
        try {
            CompoundTag linkerCopy = linkerData == null ? new CompoundTag() : linkerData.copy();
            byte[] linkerBytes = nbtBytes(linkerCopy);
            String hash = sha256("linker:" + id + ":" + revision, linkerBytes);
            String updatedAt = Instant.now().toString();
            String linkerUuid = linkerCopy.hasUUID(TAG_LINKER_ID) ? linkerCopy.getUUID(TAG_LINKER_ID).toString() : "";
            String editMode = modeOrDefault(linkerCopy.getString(TAG_EDIT_MODE), ContraptionNetworkLinkerData.LinkMode.OUTPUT.id());
            String targetMode = modeOrDefault(linkerCopy.getString(TAG_TARGET_MODE), ContraptionNetworkLinkerData.TargetMode.AUTO.id());
            String selectedGraphId = linkerCopy.getString(TAG_SELECTED_GRAPH_ID);
            byte[] channelBinds = sectionBytes(linkerCopy, TAG_CHANNEL_BINDS);
            byte[] customEntryBinds = sectionBytes(linkerCopy, TAG_CUSTOM_ENTRY_BINDS);
            byte[] storedControllerManifests = sectionBytes(linkerCopy, TAG_STORED_CONTROLLER_MANIFESTS);
            byte[] workerAreas = workerAreaBytes(linkerCopy);
            LinkerTargets nextTargets = linkerTargetsFromData(linkerCopy);

            // ------------------------------------TRANSACTION SETUP------------------------------------
            LinkerTargets previousTargets = LINKER_TARGET_CACHE.get(connection, id);
            if (previousTargets == null) {
                previousTargets = loadLinkerTargetsWithPresence(connection, id);
            }
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                // ------------------------------------LINKER ROW------------------------------------
                String existingControllerId = existingControllerId(connection, id);
                try (PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO linkers (
                            id, controller_id, revision, content_hash,
                            updated_at_game_time, updated_at, manifest_json,
                            linker_uuid, edit_mode, target_mode,
                            channel_binds_nbt, custom_entry_binds_nbt, stored_controller_manifests_nbt,
                            worker_areas_nbt, selected_graph_id
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT(id) DO UPDATE SET
                            controller_id = COALESCE(linkers.controller_id, excluded.controller_id),
                            revision = excluded.revision,
                            content_hash = excluded.content_hash,
                            updated_at_game_time = excluded.updated_at_game_time,
                            updated_at = excluded.updated_at,
                            manifest_json = excluded.manifest_json,
                            linker_uuid = excluded.linker_uuid,
                            edit_mode = excluded.edit_mode,
                            target_mode = excluded.target_mode,
                            channel_binds_nbt = excluded.channel_binds_nbt,
                            custom_entry_binds_nbt = excluded.custom_entry_binds_nbt,
                            stored_controller_manifests_nbt = excluded.stored_controller_manifests_nbt,
                            worker_areas_nbt = excluded.worker_areas_nbt,
                            selected_graph_id = excluded.selected_graph_id
                        """)) {
                    statement.setString(1, id);
                    setNullableString(statement, 2, existingControllerId);
                    statement.setInt(3, revision);
                    statement.setString(4, hash);
                    statement.setLong(5, 0L);
                    statement.setString(6, updatedAt);
                    statement.setString(7, "");
                    statement.setString(8, linkerUuid);
                    statement.setString(9, editMode);
                    statement.setString(10, targetMode);
                    setNullableBytes(statement, 11, channelBinds);
                    setNullableBytes(statement, 12, customEntryBinds);
                    setNullableBytes(statement, 13, storedControllerManifests);
                    setNullableBytes(statement, 14, workerAreas);
                    statement.setString(15, selectedGraphId);
                    statement.executeUpdate();
                }
                // ------------------------------------LINKED TARGETS------------------------------------
                if (!previousTargets.found()
                        || !Objects.equals(previousTargets.targets(), nextTargets.targets())) {
                    replaceLinkerLinkedBlocks(connection, id, existingLinkerDimension(connection, id), linkerCopy);
                }
                if (linkerCopy.contains(TAG_STORED_GRAPHS, Tag.TAG_LIST)) {
                    upsertStoredGraphs(connection, "linker", id, linkerCopy, revision, updatedAt);
                }
                connection.commit();
            } catch (SQLException | RuntimeException err) {
                connection.rollback();
                throw err;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
            // ------------------------------------CACHE UPDATE------------------------------------
            LINKER_TARGET_CACHE.put(connection, id, nextTargets);
            return new ControllerManifestStore.ManifestSnapshot(id, revision, hash,
                    ControllerManifestStore.STORAGE_VERSION, "contraption_network_linker",
                    new CompoundTag(), new CompoundTag(), new CompoundTag(), linkerCopy);
        } catch (SQLException | RuntimeException err) {
            com.mojang.logging.LogUtils.getLogger().warn("Failed to save linker {} to SQLite", id, err);
            return null;
        }
    }

    // Delete the controller
    static synchronized boolean deleteController(String manifestId, @Nullable Level level) {
        if (manifestId == null || manifestId.isBlank()) {
            return false;
        }
        Connection connection = connection(level);
        if (connection == null) {
            return false;
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM controllers WHERE id = ?")) {
            statement.setString(1, manifestId);
            boolean deleted = statement.executeUpdate() > 0;
            if (deleted) {
                invalidateCtrlWrite(connection, manifestId);
            }
            return deleted;
        } catch (SQLException err) {
            com.mojang.logging.LogUtils.getLogger().warn("Failed to delete controller {} from SQLite", manifestId, err);
            return false;
        }
    }

    // Rewrite the linkers
    static synchronized int rewriteLinkers(Function<CompoundTag, Boolean> rewriter) {
        if (rewriter == null) {
            return 0;
        }
        Connection connection = connection(null);
        if (connection == null) {
            return 0;
        }
        List<String> ids = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM linkers ORDER BY id")) {
            try (ResultSet res = statement.executeQuery()) {
                while (res.next()) {
                    ids.add(res.getString("id"));
                }
            }
        } catch (SQLException err) {
            com.mojang.logging.LogUtils.getLogger().warn("Failed to read linkers from SQLite", err);
            return 0;
        }

        int changed = 0;
        for (String id : ids) {
            ControllerManifestStore.ManifestSnapshot snapshot = loadLinker(id);
            if (snapshot == null) {
                continue;
            }
            CompoundTag linkerData = snapshot.linkerData();
            if (Boolean.TRUE.equals(rewriter.apply(linkerData))
                    && saveLinker(snapshot.id(), snapshot.revision() + 1, linkerData) != null) {
                changed++;
            }
        }
        return changed;
    }

    // Remove the linked block assignments
    static synchronized BrokenBlockCleanup removeLinkedBlockAssignments(Level level,
                                                                        BlockPos blockPos,
                                                                        @Nullable UUID subLevelId,
                                                                        String brokenBlockId) {
        if (level == null || blockPos == null) {
            return new BrokenBlockCleanup(0, 0);
        }
        Connection connection = connection(level);
        if (connection == null) {
            return new BrokenBlockCleanup(0, 0);
        }

        String dimension = level.dimension().location().toString();
        String subLevel = subLevelId == null ? "" : subLevelId.toString();
        // -----------------------------------------------------OWNER LOOKUP-----------------------------------------------------
        List<IndexedOwner> owners = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT DISTINCT owner_type, owner_id, node_id
                FROM linked_blocks
                WHERE dimension = ? AND sublevel_id = ?
                  AND rel_x = ? AND rel_y = ? AND rel_z = ?
                """)) {
            statement.setString(1, dimension);
            statement.setString(2, subLevel);
            statement.setInt(3, blockPos.getX());
            statement.setInt(4, blockPos.getY());
            statement.setInt(5, blockPos.getZ());
            try (ResultSet res = statement.executeQuery()) {
                while (res.next()) {
                    owners.add(new IndexedOwner(
                            res.getString("owner_type"),
                            res.getString("owner_id"),
                            nullToEmpty(res.getString("node_id"))));
                }
            }
        } catch (SQLException err) {
            com.mojang.logging.LogUtils.getLogger().warn("Failed to find linked assignments for broken block {}", blockPos, err);
            return new BrokenBlockCleanup(0, 0);
        }
        if (owners.isEmpty()) {
            return new BrokenBlockCleanup(0, 0);
        }

        // ------------------------------------AFFECTED OWNERS------------------------------------
        Set<String> removedNodeIds = new LinkedHashSet<>();
        Set<String> linkerIds = new LinkedHashSet<>();
        Set<String> controllerIds = new LinkedHashSet<>();
        for (IndexedOwner owner : owners) {
            if(ContraptionNetworkLinkerData.isFaceProxyId(owner.nodeId())) continue;
            if (!owner.nodeId().isBlank()) {
                removedNodeIds.add(ContraptionNetworkLinkerData.baseNodeIdFromTargetId(owner.nodeId()));
            }
            if ("linker".equals(owner.ownerType())) {
                linkerIds.add(owner.ownerId());
            } else if ("controller".equals(owner.ownerType())) {
                controllerIds.add(owner.ownerId());
            }
        }
        for (String linkerId : linkerIds) {
            try {
                String attachedControllerId = existingControllerId(connection, linkerId);
                if (attachedControllerId != null && !attachedControllerId.isBlank()) {
                    controllerIds.add(attachedControllerId);
                }
            } catch (SQLException err) {
                com.mojang.logging.LogUtils.getLogger().warn("Failed to find the controller attached to linker {}", linkerId, err);
            }
        }

        // ------------------------------------LINKER CLEANUP------------------------------------
        int updatedLinkers = 0;
        for (String linkerId : linkerIds) {
            ControllerManifestStore.ManifestSnapshot snapshot = loadLinker(linkerId);
            if (snapshot == null) {
                continue;
            }
            CompoundTag linkerData = snapshot.linkerData();
            if (ContraptionNetworkLinkerData.removeTargets(linkerData,
                    target -> ContraptionNetworkLinkerTracker.matchesBrokenTarget(
                            target, blockPos, subLevelId))
                    && saveLinker(snapshot.id(), snapshot.revision() + 1, linkerData) != null) {
                updatedLinkers++;
            }
        }

        // ------------------------------------CONTROLLER CLEANUP------------------------------------
        int updatedControllers = 0;
        for (String controllerId : controllerIds) {
            ControllerOwner owner = loadControllerOwner(connection, controllerId);
            ControllerManifestStore.ManifestSnapshot snapshot = loadController(controllerId, level);
            if (owner == null || snapshot == null) {
                continue;
            }
            CompoundTag controllerData = snapshot.controllerData();
            CompoundTag draftGraph = snapshot.draftGraph();
            CompoundTag activeGraph = snapshot.activeGraph();
            boolean changed = ContraptionNetworkLinkerData.removeControllerTargetReferences(
                    controllerData, blockPos, subLevelId, removedNodeIds);
            changed |= ContraptionNetworkLinkerData.removeGraphTargetReferences(draftGraph, removedNodeIds);
            changed |= ContraptionNetworkLinkerData.removeGraphTargetReferences(activeGraph, removedNodeIds);
            if (changed && saveController(
                    owner.id(), owner.revision() + 1, owner.kind(), level, owner.blockPos(), owner.subLevelId(),
                    controllerData, draftGraph, activeGraph, insertedLinkerManifestId(controllerData)) != null) {
                updatedControllers++;
            }
        }
        return new BrokenBlockCleanup(updatedLinkers, updatedControllers);
    }

    // Load the linker data
    static synchronized List<CompoundTag> loadLinkerData() {
        Connection connection = connection(null);
        if (connection == null) {
            return List.of();
        }
        List<String> ids = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM linkers ORDER BY id")) {
            try (ResultSet res = statement.executeQuery()) {
                while (res.next()) {
                    ids.add(res.getString("id"));
                }
            }
        } catch (SQLException err) {
            com.mojang.logging.LogUtils.getLogger().warn("Failed to list linker data from SQLite", err);
            return List.of();
        }

        List<CompoundTag> data = new ArrayList<>();
        for (String id : ids) {
            ControllerManifestStore.ManifestSnapshot snapshot = loadLinker(id);
            if (snapshot != null) {
                data.add(snapshot.linkerData());
            }
        }
        return List.copyOf(data);
    }

    // Close every controller database connection
    static synchronized void closeAll() {
        for (Connection connection : CONNECTIONS.values()) {
            try {
                connection.close();
            } catch (SQLException err) {
                com.mojang.logging.LogUtils.getLogger().warn("Failed to close controller SQLite database", err);
            }
        }
        CONNECTIONS.clear();
        DATABASE_PATHS.clear();
        LINKER_TARGET_CACHE.clearAll();
        CONTROLLER_WRITE_CACHE.clear();
    }

    // Get the connection
    private static @Nullable Connection connection(@Nullable Level level) {
        Path path = databasePath(level);
        if (path == null) {
            return null;
        }
        try {
            Path normalized = path;
            Connection existing = CONNECTIONS.get(normalized);
            if (existing != null && !existing.isClosed()) {
                return existing;
            }
            if (existing != null) {
                LINKER_TARGET_CACHE.clear(existing);
                CONTROLLER_WRITE_CACHE.remove(existing);
            }
            Files.createDirectories(normalized.getParent());
            Connection connection = SqliteDriverLoader.connect("jdbc:sqlite:" + normalized);
            applyPragmas(connection);
            installSchema(connection);
            CONNECTIONS.put(normalized, connection);
            return connection;
        } catch (SQLException | IOException err) {
            com.mojang.logging.LogUtils.getLogger().warn("Controller SQLite database is unavailable", err);
            return null;
        }
    }

    // Apply the pragmas
    private static void applyPragmas(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA journal_mode = WAL");
            statement.execute("PRAGMA synchronous = FULL");
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA temp_store = MEMORY");
            statement.execute("PRAGMA busy_timeout = 5000");
        }
    }

    // Install the schema
    private static void installSchema(Connection connection) throws SQLException {
        CONTROLLER_RECOVERY.install(connection);
        try (Statement statement = connection.createStatement()) {
            // ------------------------------------METADATA / OWNERS------------------------------------
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS schema_meta (
                        key TEXT PRIMARY KEY,
                        value TEXT NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS controllers (
                        id TEXT PRIMARY KEY,
                        kind TEXT NOT NULL,
                        dimension TEXT NOT NULL,
                        block_x INTEGER NOT NULL,
                        block_y INTEGER NOT NULL,
                        block_z INTEGER NOT NULL,
                        sublevel_id TEXT NOT NULL DEFAULT '',
                        custom_name TEXT NOT NULL DEFAULT '',
                        revision INTEGER NOT NULL DEFAULT 0,
                        content_hash TEXT NOT NULL DEFAULT '',
                        compiled_program_hash TEXT NOT NULL DEFAULT '',
                        updated_at_game_time INTEGER NOT NULL DEFAULT 0,
                        updated_at TEXT NOT NULL DEFAULT '',
                        manifest_json TEXT NOT NULL DEFAULT '',
                        controller_data_nbt BLOB
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS controller_aliases (
                        alias TEXT PRIMARY KEY COLLATE NOCASE,
                        revision INTEGER NOT NULL DEFAULT 1
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS controller_alias_map (
                        controller_id TEXT PRIMARY KEY,
                        alias TEXT NOT NULL,
                        FOREIGN KEY(controller_id) REFERENCES controllers(id) ON DELETE CASCADE,
                        FOREIGN KEY(alias) REFERENCES controller_aliases(alias)
                    )
                    """);
            statement.execute("""
                    CREATE INDEX IF NOT EXISTS controller_alias_map_alias
                    ON controller_alias_map(alias)
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS scm_persistence (
                        scm_uuid TEXT PRIMARY KEY,
                        sublevel_id TEXT NOT NULL,
                        manifest_id TEXT NOT NULL,
                        updated_at TEXT NOT NULL DEFAULT ''
                    )
                    """);
            statement.execute("""
                    CREATE INDEX IF NOT EXISTS scm_persistence_sublevel
                    ON scm_persistence(sublevel_id, updated_at DESC)
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS linkers (
                        id TEXT PRIMARY KEY,
                        controller_id TEXT,
                        revision INTEGER NOT NULL DEFAULT 0,
                        content_hash TEXT NOT NULL DEFAULT '',
                        updated_at_game_time INTEGER NOT NULL DEFAULT 0,
                        updated_at TEXT NOT NULL DEFAULT '',
                        manifest_json TEXT NOT NULL DEFAULT '',
                        linker_uuid TEXT NOT NULL DEFAULT '',
                        edit_mode TEXT NOT NULL DEFAULT 'output',
                        target_mode TEXT NOT NULL DEFAULT 'auto',
                        channel_binds_nbt BLOB,
                        custom_entry_binds_nbt BLOB,
                        stored_controller_manifests_nbt BLOB,
                        worker_areas_nbt BLOB,
                        selected_graph_id TEXT NOT NULL DEFAULT '',
                        FOREIGN KEY(controller_id) REFERENCES controllers(id) ON DELETE SET NULL
                    )
                    """);
            LUA_SOURCES.initialize(connection);
            // ------------------------------------GRAPHS / PROGRAMS------------------------------------
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS graphs (
                        id TEXT PRIMARY KEY,
                        owner_type TEXT NOT NULL,
                        owner_id TEXT NOT NULL,
                        graph_role TEXT NOT NULL,
                        graph_name TEXT NOT NULL DEFAULT '',
                        revision INTEGER NOT NULL DEFAULT 0,
                        graph_json TEXT NOT NULL DEFAULT '',
                        graph_nbt BLOB,
                        content_hash TEXT NOT NULL DEFAULT '',
                        needs_compilation INTEGER NOT NULL DEFAULT 0,
                        updated_at TEXT NOT NULL DEFAULT ''
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS graph_images (
                        owner_type TEXT NOT NULL,
                        owner_id TEXT NOT NULL,
                        graph_role TEXT NOT NULL,
                        asset_id TEXT NOT NULL,
                        media_type TEXT NOT NULL,
                        base64_data TEXT NOT NULL,
                        updated_at TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(owner_type, owner_id, graph_role, asset_id)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS compiled_programs (
                        owner_type TEXT NOT NULL,
                        owner_id TEXT NOT NULL,
                        graph_hash TEXT NOT NULL,
                        program_format TEXT NOT NULL,
                        program_blob BLOB NOT NULL,
                        compiled_at TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(owner_type, owner_id, graph_hash)
                    )
                    """);
            // ------------------------------------LINKED TARGETS / ACTIONS------------------------------------
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS linked_blocks (
                        id TEXT PRIMARY KEY,
                        owner_type TEXT NOT NULL,
                        owner_id TEXT NOT NULL,
                        linker_id TEXT,
                        node_id TEXT,
                        port_id TEXT,
                        link_kind TEXT NOT NULL,
                        scope TEXT NOT NULL,
                        mode TEXT NOT NULL,
                        block_id TEXT NOT NULL,
                        dimension TEXT NOT NULL,
                        sublevel_id TEXT NOT NULL DEFAULT '',
                        rel_x INTEGER NOT NULL,
                        rel_y INTEGER NOT NULL,
                        rel_z INTEGER NOT NULL,
                        world_x INTEGER,
                        world_y INTEGER,
                        world_z INTEGER,
                        face TEXT NOT NULL DEFAULT '',
                        label TEXT NOT NULL DEFAULT '',
                        face_label TEXT NOT NULL DEFAULT '',
                        face_signal_key TEXT NOT NULL DEFAULT '',
                        target_json TEXT NOT NULL DEFAULT '{}',
                        created_at TEXT NOT NULL DEFAULT '',
                        updated_at TEXT NOT NULL DEFAULT '',
                        FOREIGN KEY(linker_id) REFERENCES linkers(id) ON DELETE CASCADE
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS runtime_actions (
                        id TEXT PRIMARY KEY,
                        controller_id TEXT NOT NULL,
                        linker_id TEXT,
                        linked_block_id TEXT,
                        action_type TEXT NOT NULL,
                        active INTEGER NOT NULL DEFAULT 1,
                        payload_json TEXT NOT NULL DEFAULT '{}',
                        created_at_game_time INTEGER NOT NULL DEFAULT 0,
                        updated_at_game_time INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY(controller_id) REFERENCES controllers(id) ON DELETE CASCADE,
                        FOREIGN KEY(linker_id) REFERENCES linkers(id) ON DELETE SET NULL,
                        FOREIGN KEY(linked_block_id) REFERENCES linked_blocks(id) ON DELETE SET NULL
                    )
                    """);
        }
        // -----------------------------------------------------SCHEMA UPGRADES---------------------------------------------------
        ensureColumn(connection, "controllers", "controller_data_nbt", "BLOB");
        ensureColumn(connection, "linkers", "linker_uuid", "TEXT NOT NULL DEFAULT ''");
        ensureColumn(connection, "linkers", "edit_mode", "TEXT NOT NULL DEFAULT 'output'");
        ensureColumn(connection, "linkers", "target_mode", "TEXT NOT NULL DEFAULT 'auto'");
        ensureColumn(connection, "linkers", "channel_binds_nbt", "BLOB");
        ensureColumn(connection, "linkers", "custom_entry_binds_nbt", "BLOB");
        ensureColumn(connection, "linkers", "stored_controller_manifests_nbt", "BLOB");
        ensureColumn(connection, "linkers", "worker_areas_nbt", "BLOB");
        ensureColumn(connection, "linkers", "selected_graph_id", "TEXT NOT NULL DEFAULT ''");
        ensureColumn(connection, "graphs", "graph_name", "TEXT NOT NULL DEFAULT ''");
        ensureColumn(connection, "graphs", "graph_nbt", "BLOB");
        ensureColumn(connection, "linked_blocks", "face_label", "TEXT NOT NULL DEFAULT ''");
        ensureColumn(connection, "linked_blocks", "face_signal_key", "TEXT NOT NULL DEFAULT ''");
        // -----------------------------------------------------LOOKUP INDEXES----------------------------------------------------
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE INDEX IF NOT EXISTS idx_controllers_owner ON controllers(dimension, block_x, block_y, block_z, sublevel_id)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_linkers_controller ON linkers(controller_id)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_graphs_owner ON graphs(owner_type, owner_id)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_graphs_role ON graphs(owner_type, owner_id, graph_role)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_graphs_needs_compilation ON graphs(needs_compilation)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_graph_images_owner ON graph_images(owner_type, owner_id, graph_role)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_linked_blocks_relative ON linked_blocks(dimension, sublevel_id, rel_x, rel_y, rel_z)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_linked_blocks_world ON linked_blocks(dimension, world_x, world_y, world_z)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_linked_blocks_owner ON linked_blocks(owner_type, owner_id)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_linked_blocks_linker ON linked_blocks(linker_id)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_linked_blocks_block_id ON linked_blocks(block_id)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_runtime_actions_controller ON runtime_actions(controller_id, active)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_runtime_actions_linked_block ON runtime_actions(linked_block_id, active)");
        }
        repairLinkedTargetDimensions(connection);
        // -----------------------------------------------------SCHEMA METADATA---------------------------------------------------
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT OR IGNORE INTO schema_meta(key, value) VALUES (?, ?)")) {
            statement.setString(1, "schema_version");
            statement.setString(2, "3");
            statement.executeUpdate();
            statement.setString(1, "created_by_mod");
            statement.setString(2, "createthrusters");
            statement.executeUpdate();
            statement.setString(1, "created_at");
            statement.setString(2, Instant.now().toString());
            statement.executeUpdate();
        }
    }

    // Ensure the column
    private static void ensureColumn(Connection connection, String table, String column, String definition)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("PRAGMA table_info(" + table + ")")) {
            try (ResultSet res = statement.executeQuery()) {
                while (res.next()) {
                    if (column.equalsIgnoreCase(res.getString("name"))) {
                        return;
                    }
                }
            }
        }
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        }
    }

    // Load the linker root
    private static CompoundTag loadLinkerRoot(Connection connection,
                                             String manifestId,
                                             String linkerUuid,
                                             String editMode,
                                             String targetMode,
                                             byte @Nullable [] channelBinds,
                                             byte @Nullable [] customEntryBinds,
                                             byte @Nullable [] storedControllerManifests,
                                             byte @Nullable [] workerAreas,
                                             String selectedGraphId) throws SQLException {
        UUID uuid = parseUuid(linkerUuid);
        ContraptionNetworkLinkerData.LinkMode resolvedEditMode = ContraptionNetworkLinkerData.LinkMode.byId(editMode);
        ContraptionNetworkLinkerData.TargetMode resolvedTargetMode = ContraptionNetworkLinkerData.TargetMode.byId(targetMode);
        LinkerTargets cached = LINKER_TARGET_CACHE.get(connection, manifestId);
        List<ContraptionNetworkLinkerData.LinkedTarget> targets;
        if (cached != null && cached.found()) {
            targets = cached.targets();
        } else {
            targets = loadLinkerTargets(connection, manifestId);
            LINKER_TARGET_CACHE.put(connection, manifestId,
                    new LinkerTargets(true, uuid, resolvedEditMode, resolvedTargetMode, targets));
        }
        CompoundTag root = ContraptionNetworkLinkerData.writeRoot(
                targets,
                resolvedEditMode,
                resolvedTargetMode);
        if (uuid != null) {
            root.putUUID(TAG_LINKER_ID, uuid);
        }
        putSection(root, TAG_CHANNEL_BINDS, channelBinds);
        putSection(root, TAG_CUSTOM_ENTRY_BINDS, customEntryBinds);
        putSection(root, TAG_STORED_CONTROLLER_MANIFESTS, storedControllerManifests);
        CompoundTag areaData = compoundFromBytes(workerAreas);
        if(areaData.contains(SmartStorageNetworks.TAG, Tag.TAG_COMPOUND)) root.put(SmartStorageNetworks.TAG, areaData.getCompound(SmartStorageNetworks.TAG).copy());
        if(areaData.contains(TAG_AREAS, Tag.TAG_LIST)){
            root.put(TAG_AREAS, areaData.getList(TAG_AREAS, Tag.TAG_COMPOUND).copy());
        }
        if(areaData.contains(TAG_AREA_START, Tag.TAG_LONG)){
            root.putLong(TAG_AREA_START, areaData.getLong(TAG_AREA_START));
            if(areaData.hasUUID(TAG_AREA_SUBLEVEL)){
                root.putUUID(TAG_AREA_SUBLEVEL, areaData.getUUID(TAG_AREA_SUBLEVEL));
            }
        }
        if (selectedGraphId != null && !selectedGraphId.isBlank()) {
            root.putString(TAG_SELECTED_GRAPH_ID, selectedGraphId);
        }
        return root;
    }

    // Get the linker targets from data
    static LinkerTargets linkerTargetsFromData(@Nullable CompoundTag linkerData) {
        CompoundTag root = linkerData == null ? new CompoundTag() : linkerData;
        UUID linkerId = root.hasUUID(TAG_LINKER_ID) ? root.getUUID(TAG_LINKER_ID) : null;
        return new LinkerTargets(
                true,
                linkerId,
                ContraptionNetworkLinkerData.LinkMode.byId(root.getString(TAG_EDIT_MODE)),
                ContraptionNetworkLinkerData.TargetMode.byId(root.getString(TAG_TARGET_MODE)),
                ContraptionNetworkLinkerData.readTargets(root));
    }

    // Get the controller data for storage
    static CompoundTag controllerDataForStorage(@Nullable CompoundTag controllerData) {
        return com.rieno.gadgetsandgizmos.lib.nbt.CompoundTagCopies.copyExcept(controllerData, Set.of(
                "AdvancedDraftGraph", "AdvancedActiveGraph", "AdvancedGraphVersions", "PlotPoints",
                ControllerManifestStore.TAG_CONTROLLER_MANIFEST_ID, ControllerManifestStore.TAG_CONTROLLER_MANIFEST_REVISION,
                ControllerManifestStore.TAG_CONTROLLER_MANIFEST_HASH, ControllerManifestStore.TAG_CONTROLLER_MANIFEST_STORAGE_VERSION));
    }

    // Get the controller graph history
    static CompoundTag controllerGraphHistory(@Nullable CompoundTag controllerData) {
        CompoundTag history = new CompoundTag();
        if (controllerData != null && controllerData.contains("AdvancedGraphVersions", Tag.TAG_LIST)) {
            history.put("Versions",
                    controllerData.getList("AdvancedGraphVersions", Tag.TAG_COMPOUND).copy());
        }
        return history;
    }

    // Load the linker targets with presence
    private static LinkerTargets loadLinkerTargetsWithPresence(Connection connection, String manifestId)
            throws SQLException {
        Map<String, TargetBuilder> builders = new LinkedHashMap<>();
        boolean found = false;
        UUID linkerId = null;
        ContraptionNetworkLinkerData.LinkMode editMode = ContraptionNetworkLinkerData.LinkMode.OUTPUT;
        ContraptionNetworkLinkerData.TargetMode targetMode = ContraptionNetworkLinkerData.TargetMode.AUTO;
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT l.id AS linker_row_id, l.linker_uuid, l.edit_mode, l.target_mode,
                       lb.id AS block_row_id, lb.node_id, lb.block_id, lb.sublevel_id,
                       lb.rel_x, lb.rel_y, lb.rel_z, lb.mode, lb.scope, lb.face,
                       lb.label, lb.face_label, lb.face_signal_key, lb.dimension
                FROM linkers l
                LEFT JOIN linked_blocks lb ON lb.owner_type = 'linker' AND lb.owner_id = l.id
                WHERE l.id = ?
                ORDER BY lb.sublevel_id, lb.rel_x, lb.rel_y, lb.rel_z, lb.mode, lb.scope, lb.node_id, lb.face
                """)) {
            statement.setString(1, manifestId);
            try (ResultSet res = statement.executeQuery()) {
                while (res.next()) {
                    found = true;
                    linkerId = parseUuid(res.getString("linker_uuid"));
                    editMode = ContraptionNetworkLinkerData.LinkMode.byId(res.getString("edit_mode"));
                    targetMode = ContraptionNetworkLinkerData.TargetMode.byId(res.getString("target_mode"));
                    if (res.getString("block_row_id") == null) {
                        continue;
                    }
                    addTargetRow(builders, res);
                }
            }
        }
        return new LinkerTargets(found, linkerId, editMode, targetMode, buildTargets(builders));
    }

    // Load the linker targets
    private static List<ContraptionNetworkLinkerData.LinkedTarget> loadLinkerTargets(Connection connection,
                                                                                     String manifestId)
            throws SQLException {
        Map<String, TargetBuilder> builders = new LinkedHashMap<>();
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT node_id, block_id, sublevel_id, rel_x, rel_y, rel_z, mode, scope, face,
                       label, face_label, face_signal_key, dimension
                FROM linked_blocks
                WHERE owner_type = 'linker' AND owner_id = ?
                ORDER BY sublevel_id, rel_x, rel_y, rel_z, mode, scope, node_id, face
                """)) {
            statement.setString(1, manifestId);
            try (ResultSet res = statement.executeQuery()) {
                while (res.next()) {
                    addTargetRow(builders, res);
                }
            }
        }
        return buildTargets(builders);
    }

    // Older saves kept the endpoint dimension in its stable id while the database column used the controller's.
    private static String targetDimension(String stored, String nodeId){
        int start = nodeId.indexOf("#dim=");
        int end = start < 0 ? -1 : nodeId.indexOf(';', start + 5);
        if(end > start){
            String dimension = nodeId.substring(start + 5, end);
            if(net.minecraft.resources.ResourceLocation.tryParse(dimension) != null) return dimension;
        }
        return nullToEmpty(stored);
    }

    // Repair old rows once their connection opens so location indexes agree with recovered target references.
    private static void repairLinkedTargetDimensions(Connection connection) throws SQLException{
        try(var query = connection.prepareStatement(
                "SELECT id, node_id, dimension FROM linked_blocks WHERE instr(node_id, '#dim=') > 0");
            var update = connection.prepareStatement("UPDATE linked_blocks SET dimension = ? WHERE id = ?")){
            boolean changed = false;
            try(var rows = query.executeQuery()){
                while(rows.next()){
                    String dimension = targetDimension(rows.getString("dimension"), rows.getString("node_id"));
                    if(dimension.equals(nullToEmpty(rows.getString("dimension")))) continue;
                    update.setString(1, dimension); update.setString(2, rows.getString("id")); update.addBatch(); changed = true;
                }
            }
            if(changed) update.executeBatch();
        }
    }

    // Add the target row
    private static void addTargetRow(Map<String, TargetBuilder> builders, ResultSet res) throws SQLException {
        String subLevel = nullToEmpty(res.getString("sublevel_id"));
        BlockPos pos = new BlockPos(res.getInt("rel_x"), res.getInt("rel_y"), res.getInt("rel_z"));
        String mode = nullToEmpty(res.getString("mode"));
        String scope = nullToEmpty(res.getString("scope"));
        String blockId = nullToEmpty(res.getString("block_id"));
        String nodeId = nullToEmpty(res.getString("node_id"));
        String label = nullToEmpty(res.getString("label"));
        String dimension = targetDimension(res.getString("dimension"), nodeId);
        String key = dimension + "|" + (nodeId.isBlank()
                ? subLevel + "|" + pos.asLong() + "|" + mode + "|" + scope + "|" + blockId
                : nodeId);
        TargetBuilder builder = builders.computeIfAbsent(key, ignored -> new TargetBuilder(
                dimension, pos,
                parseUuid(subLevel),
                blockId,
                label,
                ContraptionNetworkLinkerData.LinkMode.byId(mode),
                ContraptionNetworkLinkerData.TargetScope.byId(scope)));
        Direction dir = Direction.byName(nullToEmpty(res.getString("face")));
        if (dir != null) {
            builder.faces.add(new ContraptionNetworkLinkerData.LinkedFace(
                    dir,
                    nullToEmpty(res.getString("face_label")),
                    nullToEmpty(res.getString("face_signal_key"))));
        }
    }

    // Build the targets
    private static List<ContraptionNetworkLinkerData.LinkedTarget> buildTargets(Map<String, TargetBuilder> builders) {
        List<ContraptionNetworkLinkerData.LinkedTarget> targets = new ArrayList<>();
        for (TargetBuilder builder : builders.values()) {
            builder.faces.sort(Comparator.comparingInt(face -> face.face().ordinal()));
            if (builder.scope.usesFaces() && builder.faces.isEmpty()) {
                continue;
            }
            targets.add(new ContraptionNetworkLinkerData.LinkedTarget(
                    builder.pos,
                    builder.subLevelId,
                    builder.blockId,
                    builder.label,
                    builder.mode,
                    builder.scope,
                    builder.faces).withDimension(builder.dimension));
        }
        targets.sort(Comparator
                .comparing((ContraptionNetworkLinkerData.LinkedTarget target) ->
                        target.subLevelId() == null ? "" : target.subLevelId().toString())
                .thenComparing(target -> target.blockPos().asLong())
                .thenComparing(target -> target.mode().id())
                .thenComparing(target -> target.label().toLowerCase(java.util.Locale.ROOT)));
        return targets;
    }

    // Update the graph
    private static void upsertGraph(Connection connection, String ownerType, String ownerId, String role,
                                    String graphName, @Nullable CompoundTag graphTag, int revision, String updatedAt)
            throws SQLException {
        AdvancedGraphImageAssets.StoredGraph storedGraph =
                AdvancedGraphImageAssets.separate(graphTag);
        CompoundTag graph = storedGraph.graph();
        if (graph.isEmpty()) {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM graphs WHERE owner_type = ? AND owner_id = ? AND graph_role = ?")) {
                statement.setString(1, ownerType);
                statement.setString(2, ownerId);
                statement.setString(3, role);
                statement.executeUpdate();
            }
            deleteGraphImages(connection, ownerType, ownerId, role);
            return;
        }
        graph = LUA_SOURCES.separate(connection, ownerType, ownerId, role, graph);
        byte[] graphBytes = nbtBytes(graph);
        byte[][] hashValues = new byte[storedGraph.assets().size() + 1][];
        hashValues[0] = graphBytes;
        for (int idx = 0; idx < storedGraph.assets().size(); idx++) {
            AdvancedGraphImageAssets.ImageAsset asset = storedGraph.assets().get(idx);
            hashValues[idx + 1] = (asset.id() + "\0" + asset.mimeType() + "\0" + asset.base64())
                    .getBytes(StandardCharsets.UTF_8);
        }
        String hash = sha256("graph:" + ownerType + ":" + ownerId + ":" + role, hashValues);
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO graphs (
                    id, owner_type, owner_id, graph_role, graph_name, revision,
                    graph_json, graph_nbt, content_hash, needs_compilation, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(id) DO UPDATE SET
                    graph_role = excluded.graph_role,
                    graph_name = excluded.graph_name,
                    revision = excluded.revision,
                    graph_json = excluded.graph_json,
                    graph_nbt = excluded.graph_nbt,
                    content_hash = excluded.content_hash,
                    needs_compilation = excluded.needs_compilation,
                    updated_at = excluded.updated_at
                """)) {
            statement.setString(1, ownerType + ":" + ownerId + ":" + role);
            statement.setString(2, ownerType);
            statement.setString(3, ownerId);
            statement.setString(4, role);
            statement.setString(5, graphName == null ? "" : graphName);
            statement.setInt(6, revision);
            statement.setString(7, "");
            setNullableBytes(statement, 8, graphBytes);
            statement.setString(9, hash);
            statement.setInt(10, 0);
            statement.setString(11, updatedAt);
            statement.executeUpdate();
        }
        replaceGraphImages(connection, ownerType, ownerId, role, storedGraph.assets(), updatedAt);
    }

    // Migrate older embedded Lua source atomically before restoring the in-memory graph
    private static CompoundTag hydrateScriptSources(Connection connection, String ownerType, String ownerId, String role, CompoundTag graph) throws SQLException{
        if(LUA_SOURCES.embedded(graph)){
            boolean autoCommit = connection.getAutoCommit();
            if(autoCommit) connection.setAutoCommit(false);
            try{
                graph = LUA_SOURCES.separate(connection, ownerType, ownerId, role, graph);
                try(var statement = connection.prepareStatement("UPDATE graphs SET graph_nbt=? WHERE owner_type=? AND owner_id=? AND graph_role=?")){
                    setNullableBytes(statement, 1, nbtBytes(graph));
                    statement.setString(2, ownerType); statement.setString(3, ownerId); statement.setString(4, role);
                    statement.executeUpdate();
                }
                if(autoCommit) connection.commit();
            }catch(SQLException | RuntimeException ex){
                if(autoCommit) connection.rollback();
                throw ex;
            }finally{ if(autoCommit) connection.setAutoCommit(true); }
        }
        return LUA_SOURCES.hydrate(connection, ownerType, ownerId, role, graph);
    }

    // Load the graph
    private static CompoundTag loadGraph(Connection connection, String ownerType, String ownerId, String role)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT graph_nbt
                FROM graphs
                WHERE owner_type = ? AND owner_id = ? AND graph_role = ?
                """)) {
            statement.setString(1, ownerType);
            statement.setString(2, ownerId);
            statement.setString(3, role);
            try (ResultSet res = statement.executeQuery()) {
                if (res.next()) {
                    byte[] bytes = res.getBytes("graph_nbt");
                    if(bytes == null || bytes.length == 0) throw new SQLException("Missing persisted graph: " + ownerId + "/" + role);
                    CompoundTag graph = hydrateScriptSources(connection, ownerType, ownerId, role, compoundFromBytes(bytes));
                    return AdvancedGraphImageAssets.hydrateCopy(
                            graph, loadGraphImages(connection, ownerType, ownerId, role));
                }
            }
        }
        return new CompoundTag();
    }

    // Load the stored graphs
    private static ListTag loadStoredGraphs(Connection connection, String ownerType, String ownerId)
            throws SQLException {
        ListTag list = new ListTag();
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT graph_role, graph_name, graph_nbt
                FROM graphs
                WHERE owner_type = ? AND owner_id = ?
                ORDER BY graph_role
                """)) {
            statement.setString(1, ownerType);
            statement.setString(2, ownerId);
            try (ResultSet res = statement.executeQuery()) {
                while (res.next()) {
                    String role = res.getString("graph_role");
                    CompoundTag graph = AdvancedGraphImageAssets.hydrateCopy(
                            hydrateScriptSources(connection, ownerType, ownerId, role, compoundFromBytes(res.getBytes("graph_nbt"))),
                            loadGraphImages(connection, ownerType, ownerId, role));
                    if (graph.isEmpty()) {
                        continue;
                    }
                    CompoundTag entry = new CompoundTag();
                    entry.putString(TAG_GRAPH_ID, role);
                    String graphName = res.getString("graph_name");
                    if (graphName != null && !graphName.isBlank()) {
                        entry.putString(TAG_GRAPH_NAME, graphName);
                    }
                    entry.put(TAG_GRAPH, graph);
                    list.add(entry);
                }
            }
        }
        return list;
    }

    // Update the stored graphs
    private static void upsertStoredGraphs(Connection connection, String ownerType, String ownerId,
                                           @Nullable CompoundTag linkerData, int revision, String updatedAt)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM graphs WHERE owner_type = ? AND owner_id = ?")) {
            statement.setString(1, ownerType);
            statement.setString(2, ownerId);
            statement.executeUpdate();
        }
        deleteGraphImages(connection, ownerType, ownerId, null);
        if (linkerData == null || !linkerData.contains(TAG_STORED_GRAPHS, Tag.TAG_LIST)) {
            return;
        }
        ListTag graphs = linkerData.getList(TAG_STORED_GRAPHS, Tag.TAG_COMPOUND);
        for (int idx = 0; idx < graphs.size(); idx++) {
            CompoundTag entry = graphs.getCompound(idx);
            CompoundTag graph = entry.getCompound(TAG_GRAPH);
            if (graph.isEmpty()) {
                continue;
            }
            String role = entry.getString(TAG_GRAPH_ID);
            if (role.isBlank()) {
                role = "stored_" + idx;
            }
            upsertGraph(connection, ownerType, ownerId, role, entry.getString(TAG_GRAPH_NAME), graph, revision, updatedAt);
        }
    }

    // Replace the graph images
    private static void replaceGraphImages(
            Connection connection, String ownerType, String ownerId, String role,
            List<AdvancedGraphImageAssets.ImageAsset> assets, String updatedAt) throws SQLException {
        deleteGraphImages(connection, ownerType, ownerId, role);
        if (assets == null || assets.isEmpty()) {
            return;
        }
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO graph_images (
                    owner_type, owner_id, graph_role, asset_id,
                    media_type, base64_data, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """)) {
            for (AdvancedGraphImageAssets.ImageAsset asset : assets) {
                statement.setString(1, ownerType);
                statement.setString(2, ownerId);
                statement.setString(3, role);
                statement.setString(4, asset.id());
                statement.setString(5, asset.mimeType());
                statement.setString(6, asset.base64());
                statement.setString(7, updatedAt);
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    // Load the graph images
    private static List<AdvancedGraphImageAssets.ImageAsset> loadGraphImages(
            Connection connection, String ownerType, String ownerId, String role) throws SQLException {
        List<AdvancedGraphImageAssets.ImageAsset> assets = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT asset_id, media_type, base64_data
                FROM graph_images
                WHERE owner_type = ? AND owner_id = ? AND graph_role = ?
                ORDER BY asset_id
                """)) {
            statement.setString(1, ownerType);
            statement.setString(2, ownerId);
            statement.setString(3, role);
            try (ResultSet res = statement.executeQuery()) {
                while (res.next()) {
                    assets.add(new AdvancedGraphImageAssets.ImageAsset(
                            res.getString("asset_id"),
                            res.getString("media_type"),
                            res.getString("base64_data")));
                }
            }
        }
        return assets;
    }

    // Delete the graph images
    private static void deleteGraphImages(
            Connection connection, String ownerType, String ownerId, @Nullable String role) throws SQLException {
        String sql = role == null
                ? "DELETE FROM graph_images WHERE owner_type = ? AND owner_id = ?"
                : "DELETE FROM graph_images WHERE owner_type = ? AND owner_id = ? AND graph_role = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, ownerType);
            statement.setString(2, ownerId);
            if (role != null) {
                statement.setString(3, role);
            }
            statement.executeUpdate();
        }
    }

    // Replace the linker linked blocks
    private static void replaceLinkerLinkedBlocks(Connection connection, String linkerId, String dimension,
                                                  @Nullable CompoundTag linkerData) throws SQLException {
        deleteLinkedBlocks(connection, "linker", linkerId);
        if (linkerData == null) {
            return;
        }
        List<ContraptionNetworkLinkerData.LinkedTarget> targets = ContraptionNetworkLinkerData.readTargets(linkerData);
        String now = Instant.now().toString();
        for (ContraptionNetworkLinkerData.LinkedTarget target : targets) {
            String nodeId = ContraptionNetworkLinkerData.nodeIdForTarget(target);
            if (target.scope().usesFaces() && !target.faces().isEmpty()) {
                for (ContraptionNetworkLinkerData.LinkedFace face : target.faces()) {
                    insertLinkedBlock(connection, new LinkedBlockRow(
                            sha256("linker:" + linkerId + ":" + nodeId + ":" + face.face().getSerializedName()),
                            "linker", linkerId, linkerId, nodeId, face.face().getSerializedName(),
                            "face_" + target.mode().id(), target.scope().id(), target.mode().id(),
                            target.blockId(), target.dimension().isBlank() ? dimension : target.dimension(), target.subLevelId(), target.blockPos(),
                            target.subLevelId() == null ? target.blockPos() : null,
                            face.face().getSerializedName(), target.label(), face.label(), face.signalKey(), now, now));
                }
                continue;
            }
            insertLinkedBlock(connection, new LinkedBlockRow(
                    sha256("linker:" + linkerId + ":" + nodeId),
                    "linker", linkerId, linkerId, nodeId, "",
                    "block_" + target.mode().id(), target.scope().id(), target.mode().id(),
                    target.blockId(), target.dimension().isBlank() ? dimension : target.dimension(), target.subLevelId(), target.blockPos(),
                    target.subLevelId() == null ? target.blockPos() : null,
                    "", target.label(), "", "", now, now));
        }
    }

    // Replace the ctrl linked blocks
    private static void replaceCtrlLinkedBlocks(Connection connection, String controllerId, String dimension,
                                                      @Nullable CompoundTag controllerData) throws SQLException {
        deleteLinkedBlocks(connection, "controller", controllerId);
        if (controllerData == null) {
            return;
        }
        String now = Instant.now().toString();
        collectCtrlTargets(connection, controllerId, dimension, "DirectTargets", "output", controllerData, now);
        collectCtrlTargets(connection, controllerId, dimension, "InputTargets", "input", controllerData, now);
        collectCustomCtrlTargets(connection, controllerId, dimension, controllerData, now);
    }

    // Collect the ctrl targets
    private static void collectCtrlTargets(Connection connection, String controllerId, String dimension,
                                                 String section, String mode, CompoundTag controllerData,
                                                 String now) throws SQLException {
        if (!controllerData.contains(section, Tag.TAG_COMPOUND)) {
            return;
        }
        CompoundTag targets = controllerData.getCompound(section);
        for (String portId : targets.getAllKeys()) {
            CompoundTag targetTag = targets.getCompound(portId);
            ControllerDirectTargetReference reference = ControllerDirectTargetReference.fromTag(targetTag);
            if (reference == null || reference.blockPos() == null) {
                continue;
            }
            String nodeId = reference.targetId();
            String blockId = reference.targetTypeId().isBlank() ? "unknown" : reference.targetTypeId();
            insertLinkedBlock(connection, new LinkedBlockRow(
                    sha256("controller:" + controllerId + ":" + section + ":" + portId + ":" + nodeId),
                    "controller", controllerId, null, nodeId, portId,
                    "block_" + mode, reference.subLevelId() == null ? "world" : "sublevel", mode,
                    blockId, reference.dimension().isBlank() ? dimension : reference.dimension(), reference.subLevelId(), reference.blockPos(),
                    reference.subLevelId() == null ? reference.blockPos() : null,
                    "", reference.label(), "", "", now, now));
        }
    }

    // Collect the custom ctrl targets
    private static void collectCustomCtrlTargets(Connection connection, String controllerId, String dimension,
                                                       CompoundTag controllerData, String now) throws SQLException {
        if (!controllerData.contains("CustomKeyEntries", Tag.TAG_LIST)) {
            return;
        }
        ListTag entries = controllerData.getList("CustomKeyEntries", Tag.TAG_COMPOUND);
        for (int idx = 0; idx < entries.size(); idx++) {
            CompoundTag entry = entries.getCompound(idx);
            String entryId = entry.getString("Id");
            collectCustomCtrlTarget(connection, controllerId, dimension, entryId,
                    "DirectTarget", "output", entry, now);
            collectCustomCtrlTarget(connection, controllerId, dimension, entryId,
                    "InputTarget", "input", entry, now);
        }
    }

    // Collect the custom ctrl target
    private static void collectCustomCtrlTarget(Connection connection, String controllerId, String dimension,
                                                      String entryId, String targetKey, String mode,
                                                      CompoundTag entry, String now) throws SQLException {
        if (!entry.contains(targetKey, Tag.TAG_COMPOUND)) {
            return;
        }
        ControllerDirectTargetReference reference = ControllerDirectTargetReference.fromTag(entry.getCompound(targetKey));
        if (reference == null || reference.blockPos() == null) {
            return;
        }
        String nodeId = reference.targetId();
        String blockId = reference.targetTypeId().isBlank() ? "unknown" : reference.targetTypeId();
        String portId = "custom:" + entryId + ":" + targetKey;
        insertLinkedBlock(connection, new LinkedBlockRow(
                sha256("controller:" + controllerId + ":" + portId + ":" + nodeId),
                "controller", controllerId, null, nodeId, portId,
                "block_" + mode, reference.subLevelId() == null ? "world" : "sublevel", mode,
                blockId, reference.dimension().isBlank() ? dimension : reference.dimension(), reference.subLevelId(), reference.blockPos(),
                reference.subLevelId() == null ? reference.blockPos() : null,
                "", reference.label(), "", "", now, now));
    }

    // Delete the linked blocks
    private static void deleteLinkedBlocks(Connection connection, String ownerType, String ownerId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM linked_blocks WHERE owner_type = ? AND owner_id = ?")) {
            statement.setString(1, ownerType);
            statement.setString(2, ownerId);
            statement.executeUpdate();
        }
    }

    // Insert the linked block
    private static void insertLinkedBlock(Connection connection, LinkedBlockRow row) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO linked_blocks (
                    id, owner_type, owner_id, linker_id, node_id, port_id,
                    link_kind, scope, mode, block_id, dimension, sublevel_id,
                    rel_x, rel_y, rel_z, world_x, world_y, world_z,
                    face, label, face_label, face_signal_key, target_json, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(id) DO UPDATE SET
                    owner_type = excluded.owner_type,
                    owner_id = excluded.owner_id,
                    linker_id = excluded.linker_id,
                    node_id = excluded.node_id,
                    port_id = excluded.port_id,
                    link_kind = excluded.link_kind,
                    scope = excluded.scope,
                    mode = excluded.mode,
                    block_id = excluded.block_id,
                    dimension = excluded.dimension,
                    sublevel_id = excluded.sublevel_id,
                    rel_x = excluded.rel_x,
                    rel_y = excluded.rel_y,
                    rel_z = excluded.rel_z,
                    world_x = excluded.world_x,
                    world_y = excluded.world_y,
                    world_z = excluded.world_z,
                    face = excluded.face,
                    label = excluded.label,
                    face_label = excluded.face_label,
                    face_signal_key = excluded.face_signal_key,
                    target_json = excluded.target_json,
                    updated_at = excluded.updated_at
                """)) {
            statement.setString(1, row.id);
            statement.setString(2, row.ownerType);
            statement.setString(3, row.ownerId);
            setNullableString(statement, 4, row.linkerId);
            statement.setString(5, row.nodeId);
            statement.setString(6, row.portId);
            statement.setString(7, row.linkKind);
            statement.setString(8, row.scope);
            statement.setString(9, row.mode);
            statement.setString(10, row.blockId);
            statement.setString(11, row.dimension);
            statement.setString(12, row.subLevelId == null ? "" : row.subLevelId.toString());
            statement.setInt(13, row.relativePos.getX());
            statement.setInt(14, row.relativePos.getY());
            statement.setInt(15, row.relativePos.getZ());
            setNullableInt(statement, 16, row.worldPos == null ? null : row.worldPos.getX());
            setNullableInt(statement, 17, row.worldPos == null ? null : row.worldPos.getY());
            setNullableInt(statement, 18, row.worldPos == null ? null : row.worldPos.getZ());
            statement.setString(19, row.face);
            statement.setString(20, row.label);
            statement.setString(21, row.faceLabel);
            statement.setString(22, row.faceSignalKey);
            statement.setString(23, "{}");
            statement.setString(24, row.createdAt);
            statement.setString(25, row.updatedAt);
            statement.executeUpdate();
        }
    }

    // Attach the linker to ctrl
    private static void attachLinkerToCtrl(Connection connection, String linkerId, String controllerId,
                                                 String dimension) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE linkers SET controller_id = ? WHERE id = ?")) {
            statement.setString(1, controllerId);
            statement.setString(2, linkerId);
            statement.executeUpdate();
        }
        if (dimension == null || dimension.isBlank()) {
            return;
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE linked_blocks SET dimension = ? WHERE owner_type = 'linker' AND owner_id = ? AND dimension = ''")) {
            statement.setString(1, dimension);
            statement.setString(2, linkerId);
            statement.executeUpdate();
        }
    }

    // Get the existing controller id
    private static @Nullable String existingControllerId(Connection connection, String linkerId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT controller_id FROM linkers WHERE id = ?")) {
            statement.setString(1, linkerId);
            try (ResultSet res = statement.executeQuery()) {
                if (res.next()) {
                    return res.getString(1);
                }
            }
        }
        return null;
    }

    // Get the existing linker dimension
    private static String existingLinkerDimension(Connection connection, String linkerId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT dimension
                FROM linked_blocks
                WHERE owner_type = 'linker' AND owner_id = ? AND dimension <> ''
                LIMIT 1
                """)) {
            statement.setString(1, linkerId);
            try (ResultSet res = statement.executeQuery()) {
                if (res.next()) {
                    return nullToEmpty(res.getString(1));
                }
            }
        }
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT c.dimension
                FROM linkers l
                JOIN controllers c ON c.id = l.controller_id
                WHERE l.id = ?
                """)) {
            statement.setString(1, linkerId);
            try (ResultSet res = statement.executeQuery()) {
                return res.next() ? nullToEmpty(res.getString(1)) : "";
            }
        }
    }

    // Load the controller owner
    private static @Nullable ControllerOwner loadControllerOwner(Connection connection, String controllerId) {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT id, kind, revision, block_x, block_y, block_z, sublevel_id
                FROM controllers
                WHERE id = ?
                """)) {
            statement.setString(1, controllerId);
            try (ResultSet res = statement.executeQuery()) {
                if (!res.next()) {
                    return null;
                }
                return new ControllerOwner(
                        res.getString("id"),
                        res.getString("kind"),
                        res.getInt("revision"),
                        new BlockPos(res.getInt("block_x"), res.getInt("block_y"), res.getInt("block_z")),
                        parseUuid(res.getString("sublevel_id")));
            }
        } catch (SQLException err) {
            com.mojang.logging.LogUtils.getLogger().warn("Failed to load controller owner metadata for {}", controllerId, err);
            return null;
        }
    }

    // Get the section bytes
    private static @Nullable byte[] sectionBytes(@Nullable CompoundTag root, String key) throws SQLException {
        if (root == null || !root.contains(key)) {
            return null;
        }
        Tag section = root.get(key);
        if (section == null) {
            return null;
        }
        CompoundTag wrapper = new CompoundTag();
        wrapper.put("value", section.copy());
        return nbtBytes(wrapper);
    }

    // Store worker areas and the pending first corner together
    private static @Nullable byte[] workerAreaBytes(@Nullable CompoundTag root) throws SQLException{
        if(root == null) return null;
        CompoundTag areaData = new CompoundTag();
        if(root.contains(SmartStorageNetworks.TAG, Tag.TAG_COMPOUND)) areaData.put(SmartStorageNetworks.TAG, root.getCompound(SmartStorageNetworks.TAG).copy());
        if(root.contains(TAG_AREAS, Tag.TAG_LIST)){
            areaData.put(TAG_AREAS, root.getList(TAG_AREAS, Tag.TAG_COMPOUND).copy());
        }
        if(root.contains(TAG_AREA_START, Tag.TAG_LONG)){
            areaData.putLong(TAG_AREA_START, root.getLong(TAG_AREA_START));
            if(root.hasUUID(TAG_AREA_SUBLEVEL)) areaData.putUUID(TAG_AREA_SUBLEVEL, root.getUUID(TAG_AREA_SUBLEVEL));
        }
        return nbtBytes(areaData);
    }

    // Put the section
    private static void putSection(CompoundTag root, String key, byte @Nullable [] bytes) throws SQLException {
        Tag section = sectionFromBytes(bytes);
        if (section != null) {
            root.put(key, section);
        }
    }

    // Get the section from bytes
    private static @Nullable Tag sectionFromBytes(byte @Nullable [] bytes) throws SQLException {
        CompoundTag wrapper = compoundFromBytes(bytes);
        Tag val = wrapper.get("value");
        return val == null ? null : val.copy();
    }

    // Get the NBT bytes
    private static @Nullable byte[] nbtBytes(@Nullable CompoundTag tag) throws SQLException {
        if(tag == null) return null;
        try{ return com.rieno.gadgetsandgizmos.lib.nbt.CompressedTagCodec.encode(tag); }
        catch(IOException | RuntimeException err){ throw new SQLException("Cannot encode SQLite NBT blob; previous data retained", err); }
    }

    // Missing optional sections stay empty; malformed persisted sections must abort their load.
    private static CompoundTag compoundFromBytes(byte @Nullable [] bytes) throws SQLException {
        if(bytes == null || bytes.length == 0) return new CompoundTag();
        try{ return com.rieno.gadgetsandgizmos.lib.nbt.CompressedTagCodec.decode(bytes); }
        catch(IOException | RuntimeException err){ throw new SQLException("Cannot decode SQLite NBT blob; previous data retained", err); }
    }

    // Get the inserted linker manifest id
    private static String insertedLinkerManifestId(@Nullable CompoundTag controllerData) {
        if (controllerData == null || !controllerData.contains("LinkerSlot", Tag.TAG_COMPOUND)) {
            return "";
        }
        String res = findStringRecursive(controllerData.getCompound("LinkerSlot"),
                ControllerManifestStore.TAG_LINKER_MANIFEST_ID);
        return res == null ? "" : res;
    }

    // Find the string recursive
    private static @Nullable String findStringRecursive(CompoundTag tag, String key) {
        if (tag.contains(key, Tag.TAG_STRING)) {
            return tag.getString(key);
        }
        for (String childKey : tag.getAllKeys()) {
            if (tag.contains(childKey, Tag.TAG_COMPOUND)) {
                String nested = findStringRecursive(tag.getCompound(childKey), key);
                if (nested != null && !nested.isBlank()) {
                    return nested;
                }
            }
        }
        return null;
    }

    // Get the mode or default
    private static String modeOrDefault(String val, String fallback) {
        return val == null || val.isBlank() ? fallback : val;
    }

    // Convert null text to an empty string
    private static String nullToEmpty(@Nullable String val) {
        return val == null ? "" : val;
    }

    // Parse the UUID
    private static @Nullable UUID parseUuid(@Nullable String val) {
        if (val == null || val.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(val);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    // Set the nullable string
    private static void setNullableString(PreparedStatement statement, int idx, @Nullable String val)
            throws SQLException {
        if (val == null) {
            statement.setNull(idx, Types.VARCHAR);
        } else {
            statement.setString(idx, val);
        }
    }

    // Set the nullable bytes
    private static void setNullableBytes(PreparedStatement statement, int idx, byte @Nullable [] val)
            throws SQLException {
        if (val == null || val.length == 0) {
            statement.setNull(idx, Types.BLOB);
        } else {
            statement.setBytes(idx, val);
        }
    }

    // Set the nullable int
    private static void setNullableInt(PreparedStatement statement, int idx, @Nullable Integer val)
            throws SQLException {
        if (val == null) {
            statement.setNull(idx, Types.INTEGER);
        } else {
            statement.setInt(idx, val);
        }
    }

    // Get the database path
    private static @Nullable Path databasePath(@Nullable Level level) {
        MinecraftServer server = currentServer(level);
        if (server == null) {
            return null;
        }
        return DATABASE_PATHS.computeIfAbsent(server, owner -> owner.getWorldPath(LevelResource.ROOT).resolve("data").resolve(DATABASE_NAME).toAbsolutePath().normalize());
    }

    // Get the current server
    private static @Nullable MinecraftServer currentServer(@Nullable Level level) {
        if (level != null && level.getServer() != null) {
            return level.getServer();
        }
        try {
            return ServerLifecycleHooks.getCurrentServer();
        } catch (RuntimeException err) {
            return null;
        }
    }

    // Calculate the SHA-256 text hash
    private static String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update((text == null ? "" : text).getBytes(StandardCharsets.UTF_8));
            return hex(digest.digest());
        } catch (NoSuchAlgorithmException err) {
            return Integer.toHexString(Objects.hashCode(text));
        }
    }

    // Calculate the SHA-256 data hash
    private static String sha256(String text, byte @Nullable []... values) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update((text == null ? "" : text).getBytes(StandardCharsets.UTF_8));
            for (byte[] val : values) {
                if (val != null) {
                    digest.update(val);
                }
            }
            return hex(digest.digest());
        } catch (NoSuchAlgorithmException err) {
            return Integer.toHexString(Objects.hash(text, values == null ? 0 : values.length));
        }
    }

    // Get the hex
    private static String hex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (byte val : bytes) {
            builder.append(String.format("%02x", val));
        }
        return builder.toString();
    }

    // Handle the target builder
    private static final class TargetBuilder {
        private final String dimension;
        // Target builder position
        private final BlockPos pos;
        // Sub-level id
        private final @Nullable UUID subLevelId;
        // Block id
        private final String blockId;
        // Display label
        private final String label;
        // Target builder mode
        private final ContraptionNetworkLinkerData.LinkMode mode;
        // Scope
        private final ContraptionNetworkLinkerData.TargetScope scope;
        // Tracked faces
        private final List<ContraptionNetworkLinkerData.LinkedFace> faces = new ArrayList<>();

        // Initialize the target builder
        private TargetBuilder(String dimension, BlockPos pos,
                              @Nullable UUID subLevelId,
                              String blockId,
                              String label,
                              ContraptionNetworkLinkerData.LinkMode mode,
                              ContraptionNetworkLinkerData.TargetScope scope) {
            this.dimension = dimension;
            this.pos = pos == null ? BlockPos.ZERO : pos.immutable();
            this.subLevelId = subLevelId;
            this.blockId = blockId == null ? "" : blockId;
            this.label = label == null ? "" : label;
            this.mode = mode == null ? ContraptionNetworkLinkerData.LinkMode.OUTPUT : mode;
            this.scope = scope == null ? ContraptionNetworkLinkerData.TargetScope.FACE : scope;
        }
    }

    // Store the linked block row
    private record LinkedBlockRow(
            String id,
            String ownerType,
            String ownerId,
            @Nullable String linkerId,
            String nodeId,
            String portId,
            String linkKind,
            String scope,
            String mode,
            String blockId,
            String dimension,
            @Nullable UUID subLevelId,
            BlockPos relativePos,
            @Nullable BlockPos worldPos,
            String face,
            String label,
            String faceLabel,
            String faceSignalKey,
            String createdAt,
            String updatedAt) {
    }
}
