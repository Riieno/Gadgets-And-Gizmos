package com.rieno.gadgetsandgizmos.neoforge.client;

import com.google.gson.JsonParser;
import com.rieno.gadgetsandgizmos.neoforge.GraphV2ThemeData;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphCatalog;
import com.rieno.gadgetsandgizmos.lib.graph.DimensionPressureGraphNode;
import com.rieno.gadgetsandgizmos.lib.storage.JsonFileOperations;
import com.rieno.gadgetsandgizmos.neoforge.network.GraphV2ThemeSyncPayload;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.UUID;

// Exercise save-as and deletion on isolated files while retaining built-in templates
public final class ThemePresetChecks{
    private static int checks;
    private ThemePresetChecks(){}

    public static void main(String[] args) throws Exception{
        var directory = Files.createTempDirectory(Path.of(args[0]), "theme-check-");
        var template = new AdvancedControllerThemePresets.Preset(AdvancedControllerThemePresets.DEFAULT_ID, "Default", GraphV2ThemeData.DEFAULT, true);
        check(AdvancedControllerThemePresets.save(directory, template, "Default", template.palette()) == null,
                "Built-in template files cannot be overwritten");
        check(!AdvancedControllerThemePresets.delete(directory, template), "Built-in templates cannot be deleted");
        var existing = new ArrayList<>(List.of(template));
        var custom = AdvancedControllerThemePresets.create("My Default", template.palette(), existing);
        existing.add(custom);
        var duplicate = AdvancedControllerThemePresets.create("My Default", template.palette(), existing);
        check(!custom.id().equals(duplicate.id()) && !custom.locked(), "Template copies have unique custom identities");
        var saved = AdvancedControllerThemePresets.save(directory, custom, "My Default", template.palette());
        check(saved != null && saved.id().equals(custom.id()), "Save-as retains the custom identity");
        var file = directory.resolve(custom.id() + ".json");
        var json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        check(json.get("name").getAsString().equals("My Default"), "Custom names are persisted");
        check(json.getAsJsonObject("colors").size() == 19, "Every editable palette field is persisted");
        var renamed = AdvancedControllerThemePresets.save(directory, saved, "Renamed Theme", GraphV2ThemeData.ORIGINAL);
        check(renamed.id().equals(custom.id()) && Files.isRegularFile(file), "Renaming updates the same custom file");
        json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        check(json.get("name").getAsString().equals("Renamed Theme"), "Renamed custom themes survive reload");
        check(json.getAsJsonObject("colors").get("canvas_background").getAsString().equals("#0D1215"), "Edited palettes are saved");
        var neighbour = directory.resolve("keep.json");
        Files.writeString(neighbour, "{}\n");
        check(AdvancedControllerThemePresets.delete(directory, renamed) && !Files.exists(file), "Delete removes the selected custom theme");
        check(Files.isRegularFile(neighbour), "Delete preserves neighbouring presets");
        check(AdvancedControllerThemePresets.delete(directory, duplicate), "Unsaved custom copies can be removed from the editor");
        for(String id : List.of("default", "original", "soft2_light", "neumorphic_soft", "neumorphic_soft_light", "urban_slate",
                "hacker", "high_contrast", "mocha")){
            check(!AdvancedControllerThemePresets.delete(directory,
                    new AdvancedControllerThemePresets.Preset(id, "Protected", template.palette(), false)), "Reserved built-in ID stays protected: " + id);
        }
        var external = directory.resolveSibling("keep-outside.json");
        Files.writeString(external, "{}\n");
        check(!AdvancedControllerThemePresets.delete(directory,
                new AdvancedControllerThemePresets.Preset("../keep-outside", "Unsafe", template.palette(), false)) && Files.isRegularFile(external),
                "Invalid custom IDs cannot escape the theme directory");
        try(var files = Files.list(directory)){
            check(files.noneMatch(path -> path.toString().endsWith(".tmp")), "Atomic saves leave no temporary preset files");
        }
        var colors = new HashSet<Integer>();
        for(String category : List.of("core", "functions", "controller", "logic", "math", "data", "string", "ship_control", "flight_control",
                "let_it_walk", "shipping_schedule", "variables", "events", "profiler", "flow", "async", "response", "worker_bridge",
                "hud", "worker", "worker_containers", "worker_filters", "worker_transfer", "worker_actions")){
            check(colors.add(AdvancedGraphCatalog.categoryColor(category)), "Distinct category colour: " + category);
        }
        check(AdvancedGraphCatalog.categoryColor("lua_nodes") == AdvancedGraphCatalog.categoryColor("functions"), "Lua and User Library share their unique family colour");
        check(AdvancedGraphCatalog.categoryColor("list_map") == AdvancedGraphCatalog.categoryColor("data"), "Collections retain their data-family colour");
        check(AdvancedGraphCatalog.categoryColor("string") == 0xFFE79DD2, "String category uses the string-port pink");
        for(String id : List.of("string_concat", "split_string", "substring", "find_in_string", "createthrusters:strip_json")){
            check(AdvancedGraphCatalog.get(id).category().equals("string"), "String operation is grouped under String: " + id);
        }
        for(String id : List.of("convert_type", "createthrusters:length", "break_out", "get_block_data")){
            check(AdvancedGraphCatalog.get(id).category().equals("data"), "General data operations stay in Data: " + id);
        }
        check(DimensionPressureGraphNode.definition("createthrusters").category().equals("data"), "Dimension Pressure belongs to Data");
        checkThemePersistence(directory.resolve("client-config"), template);
        checkPromotedTheme(directory.resolve("promotion-config"), template);
        System.out.println("Theme preset checks passed: " + checks);
    }

    private static void checkPromotedTheme(Path config, AdvancedControllerThemePresets.Preset template) throws Exception{
        UUID player = UUID.fromString("00000000-0000-0000-0000-000000000003");
        var builtin = new AdvancedControllerThemePresets.Preset("urban_slate", "Urban Slate", GraphV2ThemeData.SLATE, true);
        var custom = new AdvancedControllerThemePresets.Preset("new_theme", "Urban Slate", builtin.palette(), false);
        Path themes = config.resolve("acc_theme");
        check(AdvancedControllerThemePresets.save(themes, custom, custom.name(), custom.palette()) != null, "Custom source for a promoted theme can be read");
        Path file = themes.resolve("new_theme.json");
        String source = Files.readString(file);
        check(AdvancedControllerThemePresets.remember(config, player, custom.id()), "The custom theme identity can already be selected");
        var presets = AdvancedControllerThemePresets.load(themes, List.of(template, builtin));
        check(presets.size() == 2 && presets.stream().filter(preset -> preset.name().equals("Urban Slate")).count() == 1,
                "A promoted built-in appears once instead of duplicating its custom source");
        check(AdvancedControllerThemePresets.selection(config, player, presets).equals(builtin.id())
                && AdvancedControllerThemePresets.selection(config, player).equals(builtin.id()), "Existing custom selections migrate to the built-in identity");
        check(Files.readString(file).equals(source), "Promotion leaves the player's custom source file intact");
        check(AdvancedControllerThemePresets.delete(themes, custom), "The retained custom source can later be removed");
        check(AdvancedControllerThemePresets.selected(AdvancedControllerThemePresets.load(themes, List.of(template, builtin)),
                AdvancedControllerThemePresets.selection(config, player)).equals(builtin), "The built-in remains selected after removing its old custom source");
        check(AdvancedControllerThemePresets.save(themes, custom, custom.name(), GraphV2ThemeData.ORIGINAL) != null,
                "A different custom palette can use its original custom file");
        presets = AdvancedControllerThemePresets.load(themes, List.of(template, builtin));
        check(presets.size() == 3 && presets.stream().anyMatch(preset -> preset.id().equals(custom.id()) && !preset.locked()),
                "Same-named custom themes with different colours remain available");
    }

    private static void checkThemePersistence(Path config, AdvancedControllerThemePresets.Preset template) throws Exception{
        UUID first = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID second = UUID.fromString("00000000-0000-0000-0000-000000000002");
        String preferences = "acc_theme_preferences";
        check(AdvancedControllerThemePresets.selection(config, first).equals(AdvancedControllerThemePresets.DEFAULT_ID), "New accounts start with Default");
        check(!Files.exists(config), "Loading a missing selection does not create preferences");
        check(AdvancedControllerThemePresets.remember(config, first, "soft2_light"), "Built-in selections can be persisted");
        check(AdvancedControllerThemePresets.selection(config, first).equals("soft2_light"), "Fresh disk reads restore a built-in theme");
        check(AdvancedControllerThemePresets.selection(config, second).equals(AdvancedControllerThemePresets.DEFAULT_ID), "Another account retains its own default");
        JsonFileOperations.upsert(config, preferences, root -> root.addProperty("unrelated", "keep"));
        check(AdvancedControllerThemePresets.remember(config, second, "neumorphic_soft"), "A second account can save a different theme");
        check(AdvancedControllerThemePresets.selection(config, first).equals("soft2_light"), "Saving another account preserves the first selection");
        check(AdvancedControllerThemePresets.selection(config, second).equals("neumorphic_soft"), "Second account selection survives a fresh read");
        check(JsonFileOperations.read(config, preferences).get("unrelated").getAsString().equals("keep"), "Selection updates preserve unrelated properties");
        Path themes = config.resolve("acc_theme");
        var custom = AdvancedControllerThemePresets.create("Restart Theme", GraphV2ThemeData.ORIGINAL, List.of(template));
        var saved = AdvancedControllerThemePresets.save(themes, custom, custom.name(), custom.palette());
        check(saved != null && AdvancedControllerThemePresets.remember(config, first, saved.id()), "A custom theme's stable ID is persisted");
        var restarted = AdvancedControllerThemePresets.selected(AdvancedControllerThemePresets.load(themes, List.of(template)),
                AdvancedControllerThemePresets.selection(config, first));
        check(restarted.id().equals(saved.id()) && restarted.palette().equals(saved.palette()), "Restart restores the custom palette from its file");
        var renamed = AdvancedControllerThemePresets.save(themes, saved, "Renamed Restart Theme", saved.palette());
        restarted = AdvancedControllerThemePresets.selected(AdvancedControllerThemePresets.load(themes, List.of(template)),
                AdvancedControllerThemePresets.selection(config, first));
        check(renamed != null && restarted.name().equals(renamed.name()), "Renaming preserves the selected theme across restart");
        check(AdvancedControllerThemePresets.delete(themes, renamed), "Selected custom theme can be deleted");
        check(AdvancedControllerThemePresets.selected(AdvancedControllerThemePresets.load(themes, List.of(template)),
                AdvancedControllerThemePresets.selection(config, first)).equals(template), "A removed theme falls back to Default on restart");
        check(!AdvancedControllerThemePresets.remember(config, first, "../outside"), "Invalid preset identities cannot become selections");
        check(AdvancedControllerThemePresets.remember(config, first, "default"), "Legacy Default identity can still be selected as Slate");
        var slate = new AdvancedControllerThemePresets.Preset("default", "Slate", GraphV2ThemeData.SLATE, true);
        check(AdvancedControllerThemePresets.selected(List.of(template, slate), AdvancedControllerThemePresets.selection(config, first)).equals(slate),
                "Previously saved Default selections retain the Slate palette");
        check(AdvancedControllerThemePresets.remember(config, first, AdvancedControllerThemePresets.DEFAULT_ID), "Returning to Default replaces an earlier selection");
        check(AdvancedControllerThemePresets.selection(config, first).equals(AdvancedControllerThemePresets.DEFAULT_ID), "Default selection survives restart");
        Path file = config.resolve(preferences + ".json");
        String before = Files.readString(file);
        try{
            JsonFileOperations.upsert(config, preferences, root -> { root.addProperty("unrelated", "changed"); throw new IllegalStateException("Rejected edit"); });
            throw new AssertionError("Rejected edits must propagate");
        }catch(IllegalStateException expected){
            check(Files.readString(file).equals(before), "A failed editor leaves all account preferences intact");
        }
        Files.writeString(file, "[]");
        check(AdvancedControllerThemePresets.selection(config, first).equals(AdvancedControllerThemePresets.DEFAULT_ID), "Malformed preference objects fall back safely");
        try{
            JsonFileOperations.upsert(config, preferences, root -> root.addProperty("changed", true));
            throw new AssertionError("Malformed preferences must not be overwritten");
        }catch(IOException expected){
            check(Files.readString(file).equals("[]"), "Malformed preference files remain untouched");
        }
        check(!JsonFileOperations.upsert(config, "../outside", root -> root.addProperty("bad", true)), "JSON creation cannot escape its directory");
        check(!JsonFileOperations.update(config, "missing", root -> root.addProperty("bad", true)), "Existing-only JSON updates retain their contract");
        try(var files = Files.list(config)){
            check(files.noneMatch(path -> path.toString().endsWith(".tmp")), "Selection writes leave no temporary files");
        }
        AdvancedControllerV2Theme.applyPalette(GraphV2ThemeData.ORIGINAL);
        GraphV2ThemeSyncPayload.handle(new GraphV2ThemeSyncPayload(GraphV2ThemeData.DEFAULT), null);
        check(AdvancedControllerV2Theme.CANVAS_BACKGROUND == GraphV2ThemeData.ORIGINAL.canvasBackground()
                && AdvancedControllerV2Theme.ACCENT == GraphV2ThemeData.ORIGINAL.accent(), "Legacy server packets cannot override the client's palette");
        AdvancedControllerV2Theme.applyPalette(GraphV2ThemeData.DEFAULT);
    }

    private static void check(boolean value, String message){ if(!value) throw new AssertionError(message); checks++; }
}
