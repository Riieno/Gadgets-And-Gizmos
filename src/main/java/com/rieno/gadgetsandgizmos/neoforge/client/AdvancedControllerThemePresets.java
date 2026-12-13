package com.rieno.gadgetsandgizmos.neoforge.client;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.rieno.gadgetsandgizmos.lib.storage.JsonFileOperations;
import com.rieno.gadgetsandgizmos.neoforge.GraphV2ThemeData;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

// Load and save the client-local Advanced Contraption Controller theme presets.
final class AdvancedControllerThemePresets {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            CONSTANTS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    static final String DEFAULT_ID = "neumorphic_soft";
    private static final String DIRECTORY_NAME = "acc_theme";
    private static final String PREFERENCES_ID = "acc_theme_preferences";
    private static final Set<String> BUILTIN_IDS = Set.of("default", "original", "soft2_light", DEFAULT_ID, "neumorphic_soft_light", "urban_slate",
            "hacker", "high_contrast", "mocha");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Logger LOGGER = LogUtils.getLogger();
    private static UUID fontPlayer;
    private static Boolean fontChoice;

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the ACC theme preset store.
    private AdvancedControllerThemePresets() {
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Keep the built-in dark and light palettes ahead of every readable user theme.
    static List<Preset> load() {
        List<Preset> presets = new ArrayList<>();
        presets.add(builtin(DEFAULT_ID, "Default", GraphV2ThemeData.DEFAULT));
        presets.add(builtin("neumorphic_soft_light", "Default Light", GraphV2ThemeData.DEFAULT));
        presets.add(builtin("default", "Slate", GraphV2ThemeData.SLATE));
        presets.add(builtin("soft2_light", "Slate (Light)", GraphV2ThemeData.SLATE));
        presets.add(builtin("urban_slate", "Urban Slate", GraphV2ThemeData.SLATE));
        presets.add(builtin("hacker", "Hacker", GraphV2ThemeData.SLATE));
        presets.add(builtin("high_contrast", "High Contrast", GraphV2ThemeData.SLATE));
        presets.add(builtin("mocha", "Mocha", GraphV2ThemeData.SLATE));
        presets.add(builtin("original", "Original", GraphV2ThemeData.ORIGINAL));
        return load(directory(), presets);
    }

    static List<Preset> load(Path directory, List<Preset> builtins){
        List<Preset> presets = new ArrayList<>(builtins);
        if (directory == null || !Files.isDirectory(directory)) return List.copyOf(presets);
        try (var files = Files.list(directory)) {
            files.filter(path -> Files.isRegularFile(path)
                            && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString(), String.CASE_INSENSITIVE_ORDER))
                    .map(AdvancedControllerThemePresets::read)
                    .filter(preset -> preset != null)
                    .filter(preset -> promotedPreset(preset, builtins) == null)
                    .forEach(presets::add);
        } catch (Exception err) {
            LOGGER.warn("Could not list ACC theme presets in {}", directory, err);
        }
        return List.copyOf(presets);
    }

    // Resolve a missing or removed selection to the built-in default.
    static Preset selected(List<Preset> presets, String id){
        return presets.stream().filter(preset -> preset.id().equals(id)).findFirst()
                .orElseGet(() -> presets.stream().filter(preset -> DEFAULT_ID.equals(preset.id())).findFirst().orElseThrow());
    }

    // Account identity remains stable when joining another world or server.
    static String selection(){
        return selection(load());
    }

    static String selection(List<Preset> presets){
        var minecraft = Minecraft.getInstance();
        Path themes = directory();
        return minecraft == null || themes == null ? DEFAULT_ID
                : selection(themes.getParent(), minecraft.getUser().getProfileId(), presets);
    }

    // Keep a selected custom palette when an identical built-in replaces its catalogue entry.
    static String selection(Path directory, UUID player, List<Preset> presets){
        String id = selection(directory, player);
        if(directory == null || player == null || presets.stream().anyMatch(preset -> preset.id().equals(id))) return id;
        Path file = directory.resolve(DIRECTORY_NAME).resolve(id + ".json");
        if(!Files.isRegularFile(file)) return id;
        Preset custom = read(file);
        Preset promoted = custom == null ? null : promotedPreset(custom, presets);
        if(promoted == null) return id;
        remember(directory, player, promoted.id());
        return promoted.id();
    }

    private static Preset promotedPreset(Preset custom, List<Preset> presets){
        return presets.stream().filter(preset -> preset.locked() && preset.name().equalsIgnoreCase(custom.name())
                && preset.palette().equals(custom.palette())).findFirst().orElse(null);
    }

    static String selection(Path directory, UUID player){
        if(directory == null || player == null) return DEFAULT_ID;
        try{
            JsonObject document = JsonFileOperations.read(directory, PREFERENCES_ID);
            if(document == null || !document.has("players") || !document.get("players").isJsonObject()) return DEFAULT_ID;
            JsonElement value = document.getAsJsonObject("players").get(player.toString());
            if(value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) return DEFAULT_ID;
            String id = value.getAsString();
            return validSelection(id) ? id : DEFAULT_ID;
        }catch(Exception err){
            LOGGER.warn("Could not load ACC theme selection from {}", directory, err);
            return DEFAULT_ID;
        }
    }

    // Remember only built-ins and saved custom files, never an unsaved template copy.
    static boolean remember(Preset preset){
        Path themes = directory();
        if(preset == null || themes == null || !validSelection(preset.id())) return false;
        if(!preset.locked() && !Files.isRegularFile(themes.resolve(preset.id() + ".json"))) return false;
        return remember(themes.getParent(), Minecraft.getInstance().getUser().getProfileId(), preset.id());
    }

    static boolean remember(Path directory, UUID player, String id){
        if(directory == null || player == null || !validSelection(id)) return false;
        try{
            return JsonFileOperations.upsert(directory, PREFERENCES_ID, document -> {
                JsonObject players = document.has("players") && document.get("players").isJsonObject()
                        ? document.getAsJsonObject("players") : new JsonObject();
                players.addProperty(player.toString(), id);
                document.add("players", players);
            });
        }catch(Exception err){
            LOGGER.warn("Could not save ACC theme selection to {}", directory, err);
            return false;
        }
    }

    static boolean customFonts(){
        Path themes = directory();
        UUID player = Minecraft.getInstance().getUser().getProfileId();
        if(fontChoice == null || !player.equals(fontPlayer)){
            fontChoice = themes == null || customFonts(themes.getParent(), player);
            fontPlayer = player;
        }
        return fontChoice;
    }

    static boolean customFonts(Path directory, UUID player){
        if(directory == null || player == null) return true;
        try{
            JsonObject document = JsonFileOperations.read(directory, PREFERENCES_ID);
            if(document == null || !document.has("customFonts") || !document.get("customFonts").isJsonObject()) return true;
            JsonElement value = document.getAsJsonObject("customFonts").get(player.toString());
            return value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean() || value.getAsBoolean();
        }catch(Exception err){
            LOGGER.warn("Could not load ACC font preference from {}", directory, err);
            return true;
        }
    }

    static boolean rememberCustomFonts(boolean enabled){
        Path themes = directory();
        UUID player = Minecraft.getInstance().getUser().getProfileId();
        if(themes == null || !rememberCustomFonts(themes.getParent(), player, enabled)) return false;
        fontChoice = enabled;
        fontPlayer = player;
        return true;
    }

    static boolean rememberCustomFonts(Path directory, UUID player, boolean enabled){
        if(directory == null || player == null) return false;
        try{
            return JsonFileOperations.upsert(directory, PREFERENCES_ID, document -> {
                JsonObject fonts = document.has("customFonts") && document.get("customFonts").isJsonObject()
                        ? document.getAsJsonObject("customFonts") : new JsonObject();
                fonts.addProperty(player.toString(), enabled);
                document.add("customFonts", fonts);
            });
        }catch(Exception err){
            LOGGER.warn("Could not save ACC font preference to {}", directory, err);
            return false;
        }
    }

    private static boolean validSelection(String id){
        return id != null && id.matches("[a-z0-9_-]{1,48}");
    }

    // Create an unsaved preset with a unique stable file identifier.
    static Preset create(String name, GraphV2ThemeData.Palette palette, List<Preset> existing) {
        Set<String> ids = new LinkedHashSet<>();
        if (existing != null) existing.stream().map(Preset::id).forEach(ids::add);
        String base = idFor(name);
        String id = base;
        int suffix = 2;
        while (ids.contains(id)) id = base + "_" + suffix++;
        return new Preset(id, displayName(name), palette == null ? GraphV2ThemeData.DEFAULT : palette, false);
    }

    // Save one custom preset to its own JSON file.
    static Preset save(Preset preset, String name, GraphV2ThemeData.Palette palette) {
        return save(directory(), preset, name, palette);
    }

    static Preset save(Path directory, Preset preset, String name, GraphV2ThemeData.Palette palette){
        if (preset == null || preset.locked()) return null;
        if (directory == null) return null;
        String id = idFor(preset.id());
        String displayName = displayName(name);
        GraphV2ThemeData.Palette resolved = palette == null ? GraphV2ThemeData.DEFAULT : palette;
        Path path = directory.resolve(id + ".json");
        Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
        try {
            Files.createDirectories(directory);
            try (Writer writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                GSON.toJson(toJson(displayName, resolved), writer);
            }
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
            return new Preset(id, displayName, resolved, false);
        } catch (Exception err) {
            LOGGER.warn("Could not save ACC theme preset to {}", path, err);
            return null;
        } finally {
            try {
                Files.deleteIfExists(temporary);
            } catch (Exception err) {
                LOGGER.debug("Could not remove temporary ACC theme file {}", temporary, err);
            }
        }
    }

    // Delete only custom preset files from this client's theme directory
    static boolean delete(Preset preset){
        return delete(directory(), preset);
    }

    static boolean delete(Path directory, Preset preset){
        if(preset == null || preset.locked() || BUILTIN_IDS.contains(preset.id())) return false;
        if(directory == null || !preset.id().equals(idFor(preset.id()))) return false;
        directory = directory.toAbsolutePath().normalize();
        Path path = directory.resolve(preset.id() + ".json").normalize();
        if(!directory.equals(path.getParent()) || Files.isDirectory(path)) return false;
        try{
            Files.deleteIfExists(path);
            return true;
        }catch(Exception err){
            LOGGER.warn("Could not delete ACC theme preset {}", path, err);
            return false;
        }
    }

    // Get the user-visible directory used by this client.
    static Path directory() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.gameDirectory == null) return null;
        return minecraft.gameDirectory.toPath().resolve("config").resolve("createthrusters").resolve(DIRECTORY_NAME);
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            HELPERS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Let resource packs override a built-in palette without exposing addon types through the library
    private static Preset builtin(String id, String name, GraphV2ThemeData.Palette fallback){
        var minecraft = Minecraft.getInstance();
        if(minecraft != null){
            var location = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("createthrusters", "themes/" + id + ".json");
            try(Reader reader = minecraft.getResourceManager().getResourceOrThrow(location).openAsReader()){
                return new Preset(id, name, readPalette(JsonParser.parseReader(reader).getAsJsonObject()), true);
            }catch(Exception err){
                LOGGER.warn("Could not load built-in ACC theme {}", location, err);
            }
        }
        return new Preset(id, name, fallback, true);
    }

    // Read one saved theme file.
    private static Preset read(Path path) {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            JsonElement element = JsonParser.parseReader(reader);
            if (!element.isJsonObject()) return null;
            JsonObject root = element.getAsJsonObject();
            String fileName = path.getFileName().toString();
            String stem = fileName.substring(0, fileName.length() - 5);
            if(BUILTIN_IDS.contains(stem.toLowerCase(Locale.ROOT))) return null;
            String id = idFor(stem);
            if (DEFAULT_ID.equals(id)) return null;
            String name = root.has("name") ? displayName(root.get("name").getAsString()) : displayName(id);
            return new Preset(id, name, readPalette(root), false);
        } catch (Exception err) {
            LOGGER.warn("Could not read ACC theme preset {}", path, err);
            return null;
        }
    }

    // Read every supported Graph V2 theme color from one preset document.
    private static GraphV2ThemeData.Palette readPalette(JsonObject root) {
        JsonObject colors = root.has("colors") && root.get("colors").isJsonObject()
                ? root.getAsJsonObject("colors") : root;
        GraphV2ThemeData.Palette base = GraphV2ThemeData.DEFAULT;
        return new GraphV2ThemeData.Palette(
                color(colors, "canvas_background", base.canvasBackground()),
                color(colors, "canvas_dot", base.canvasDot()),
                color(colors, "title_background", base.titleBackground()),
                color(colors, "panel_background", base.panelBackground()),
                color(colors, "panel_raised", base.panelRaised()),
                color(colors, "panel_hovered", base.panelHovered()),
                color(colors, "panel_selected", base.panelSelected()),
                color(colors, "border", base.border()),
                color(colors, "border_strong", base.borderStrong()),
                color(colors, "border_soft", base.borderSoft()),
                color(colors, "primary", base.primary()),
                color(colors, "secondary", base.secondary()),
                color(colors, "muted", base.muted()),
                color(colors, "accent", base.accent()),
                color(colors, "accent_light", base.accentLight()),
                color(colors, "accent_dark", base.accentDark()),
                color(colors, "accent_overlay", base.accentOverlay()),
                color(colors, "primary_action_text", base.primaryActionText()),
                color(colors, "danger", base.danger()));
    }

    // Create a saved preset document matching the existing Graph V2 theme schema.
    private static JsonObject toJson(String name, GraphV2ThemeData.Palette palette) {
        JsonObject root = new JsonObject();
        root.addProperty("name", name);
        root.addProperty("color_format", "#RRGGBB or #AARRGGBB");
        JsonObject colors = new JsonObject();
        colors.addProperty("canvas_background", colorHex(palette.canvasBackground()));
        colors.addProperty("canvas_dot", colorHex(palette.canvasDot()));
        colors.addProperty("title_background", colorHex(palette.titleBackground()));
        colors.addProperty("panel_background", colorHex(palette.panelBackground()));
        colors.addProperty("panel_raised", colorHex(palette.panelRaised()));
        colors.addProperty("panel_hovered", colorHex(palette.panelHovered()));
        colors.addProperty("panel_selected", colorHex(palette.panelSelected()));
        colors.addProperty("border", colorHex(palette.border()));
        colors.addProperty("border_strong", colorHex(palette.borderStrong()));
        colors.addProperty("border_soft", colorHex(palette.borderSoft()));
        colors.addProperty("primary", colorHex(palette.primary()));
        colors.addProperty("secondary", colorHex(palette.secondary()));
        colors.addProperty("muted", colorHex(palette.muted()));
        colors.addProperty("accent", colorHex(palette.accent()));
        colors.addProperty("accent_light", colorHex(palette.accentLight()));
        colors.addProperty("accent_dark", colorHex(palette.accentDark()));
        colors.addProperty("accent_overlay", colorHex(palette.accentOverlay()));
        colors.addProperty("primary_action_text", colorHex(palette.primaryActionText()));
        colors.addProperty("danger", colorHex(palette.danger()));
        root.add("colors", colors);
        return root;
    }

    // Read one palette color without allowing malformed values to poison the preset.
    private static int color(JsonObject colors, String key, int fallback) {
        JsonElement element = colors.get(key);
        if (element == null || element.isJsonNull()) return fallback;
        try {
            if (element.getAsJsonPrimitive().isNumber()) return element.getAsInt();
            String value = element.getAsString().strip();
            if (value.matches("#[0-9a-fA-F]{6}")) return 0xFF000000 | Integer.parseInt(value.substring(1), 16);
            if (value.matches("#[0-9a-fA-F]{8}")) return (int) Long.parseLong(value.substring(1), 16);
            if (value.matches("0[xX][0-9a-fA-F]{1,8}")) return (int) Long.parseLong(value.substring(2), 16);
            return (int) Long.parseLong(value);
        } catch (RuntimeException err) {
            return fallback;
        }
    }

    // Convert a color to the documented JSON hex format.
    private static String colorHex(int color) {
        return (color >>> 24 & 0xFF) == 0xFF ? String.format("#%06X", color & 0x00FFFFFF)
                : String.format("#%08X", color);
    }

    // Normalize one human readable preset name.
    private static String displayName(String name) {
        String value = name == null ? "" : name.strip().replaceAll("\\s+", " ");
        if (value.isBlank()) return "New Theme";
        if ("Default".equalsIgnoreCase(value)) return "Custom Theme";
        return value.substring(0, Math.min(48, value.length()));
    }

    // Create a safe theme file identifier.
    private static String idFor(String value) {
        String id = value == null ? "" : value.strip().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9_-]+", "_")
                .replaceAll("^_+|_+$", "");
        return id.isBlank() || BUILTIN_IDS.contains(id) ? "theme" : id.substring(0, Math.min(48, id.length()));
    }

    // Store one loadable theme preset.
    record Preset(String id, String name, GraphV2ThemeData.Palette palette, boolean locked) {
        Preset withName(String requestedName){
            return locked ? this : new Preset(id, displayName(requestedName), palette, false);
        }
    }
}
