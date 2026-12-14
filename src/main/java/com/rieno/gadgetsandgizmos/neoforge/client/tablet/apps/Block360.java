package com.rieno.gadgetsandgizmos.neoforge.client.tablet.apps;

import com.rieno.gadgetsandgizmos.lib.client.render.PlayerSkinCache;
import com.rieno.gadgetsandgizmos.lib.client.render.TiledWorldMap;
import com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientContext;
import com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientRenderer;
import com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientState;
import com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppPanel;
import com.rieno.gadgetsandgizmos.lib.client.tablet.TabletLayout.Rect;
import com.rieno.gadgetsandgizmos.lib.client.ui.GuiControlPreviews;
import com.rieno.gadgetsandgizmos.lib.text.LocalizedText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

// Present the accepted circle and send selected ships through its authenticated tablet actions.
public final class Block360 implements TabletAppClientRenderer{
    private static final String TEXT = "createthrusters.block360.";
    private static final int PRIMARY = 0xFFF4FAF7;
    private static final int MUTED = 0xFF9FB6AE;
    private static final int GOLD = 0xFFE5BA64;
    private static final int ROW = 21;

    private enum Pane { FRIENDS, REQUESTS, SHIPS }

    private static final class State implements TabletAppClientState, AutoCloseable{
        final TabletAppPanel controls = new TabletAppPanel();
        final TiledWorldMap map = new TiledWorldMap("createthrusters");
        final PlayerSkinCache skins = new PlayerSkinCache();
        final List<Pin> pins = new ArrayList<>();
        Pane pane = Pane.FRIENDS;
        String selectedFriend = "";
        String selectedShip = "";
        int scroll, maxScroll;
        Rect list = new Rect(0, 0, 0, 0);
        @Nullable Person pressed;
        int dragButton = -1;
        double dragDistance;

        @Override public void close(){ map.close(); skins.clear(); }
    }

    private record Person(String id, String name, @Nullable ResourceLocation dimension, Vec3 position,
                          boolean online, float health, float maxHealth, int hunger){
        static Person read(CompoundTag row){
            return new Person(row.getString("Uuid"), row.getString("Name"), ResourceLocation.tryParse(row.getString("Dimension")),
                    new Vec3(row.getInt("X"), row.getInt("Y"), row.getInt("Z")), row.getBoolean("Online"),
                    row.getFloat("Health"), row.getFloat("MaxHealth"), row.getInt("Hunger"));
        }
    }

    private record Pin(Person person, Rect area){}

    @Override public TabletAppClientState createScreenState(){ return new State(); }

    @Override public void render(TabletAppClientContext ctx, TabletAppClientState raw){
        var state = (State)raw;
        state.controls.begin(ctx, false);
        int sideWidth = Math.min(156, ctx.width() / 3);
        int mapX = sideWidth + 12;
        int mapWidth = ctx.width() - mapX;
        int mapHeight = Math.max(1, ctx.height() - 36);
        state.map.layout(ctx.left() + mapX, ctx.top() + 20, mapWidth, mapHeight);
        state.map.accept(ctx.data().getCompound("MapTile"));

        var self = Person.read(ctx.data().getCompound("Self"));
        var friends = ctx.data().getList("Friends", Tag.TAG_COMPOUND).stream()
                .map(value -> Person.read((CompoundTag)value)).toList();
        var pending = ctx.data().getList("Pending", Tag.TAG_COMPOUND);
        var ships = ctx.data().getList("Ships", Tag.TAG_COMPOUND);
        var selected = friends.stream().filter(person -> person.id.equals(state.selectedFriend)).findFirst().orElse(null);
        if(state.map.dimension() == null) center(state, self);
        renderMap(ctx, state, self, friends, mapX, mapWidth, mapHeight);
        renderSidebar(ctx, state, 0, sideWidth, friends, pending, ships, selected);
        requestTerrain(ctx, state, self, friends);
    }

    private static void renderMap(TabletAppClientContext ctx, State state, Person self, List<Person> friends,
                                  int x, int width, int height){
        state.pins.clear();
        try(var clip = state.map.clip(ctx.graphics())){
            state.map.render(ctx.graphics());
            drawPin(ctx, state, self, false);
            for(var person : friends) if(!person.id.equals(state.selectedFriend)) drawPin(ctx, state, person, true);
            for(var person : friends) if(person.id.equals(state.selectedFriend)) drawPin(ctx, state, person, true);
        }
        var dimension = state.map.dimension();
        if(dimension != null){
            int blocks = state.map.scaleBarBlocks(70);
            var a = state.map.project(Vec3.ZERO);
            var b = state.map.project(new Vec3(blocks, 0, 0));
            int y = ctx.top() + 24 + height;
            int left = ctx.left() + x;
            ctx.graphics().fill(left, y + 10, left + (int)Math.round(b.x() - a.x()), y + 11, PRIMARY);
            state.controls.text(ctx, text("scale", blocks), x, 24 + height, 90, PRIMARY);
            state.controls.text(ctx, dimension.getPath().replace('_', ' '), x, 4, width - 135, MUTED);
        }
        int right = x + width;
        button(ctx, state, right - 123, 0, 79, 16, text("my_location"), self.online, false, () -> center(state, self));
        button(ctx, state, right - 41, 0, 19, 16, "-", dimension != null, false,
                () -> state.map.zoom(ctx.left() + x + width / 2.0, ctx.top() + 20 + height / 2.0, -1));
        button(ctx, state, right - 19, 0, 19, 16, "+", dimension != null, false,
                () -> state.map.zoom(ctx.left() + x + width / 2.0, ctx.top() + 20 + height / 2.0, 1));
    }

    private static void drawPin(TabletAppClientContext ctx, State state, Person person, boolean friend){
        if(!person.online || person.dimension == null || !person.dimension.equals(state.map.dimension())) return;
        var point = state.map.project(person.position);
        if(!state.map.contains(point.x(), point.y())) return;
        int x = (int)Math.round(point.x()), y = (int)Math.round(point.y());
        boolean selected = person.id.equals(state.selectedFriend);
        int color = selected ? GOLD : friend ? 0xFF7CCAA4 : 0xFF90BDEC;
        ctx.graphics().fill(x - 10, y - 10, x + 10, y + 10, color);
        PlayerFaceRenderer.draw(ctx.graphics(), skin(state, person), x - 8, y - 8, 16);
        int labelWidth = ctx.font().width(person.name);
        ctx.graphics().fill(x - labelWidth / 2 - 3, y - 23, x + (labelWidth + 1) / 2 + 3, y - 12, 0xD817201F);
        ctx.graphics().drawCenteredString(ctx.font(), person.name, x, y - 21, PRIMARY);
        if(friend) state.pins.add(new Pin(person, new Rect(x - 10, y - 11, 20, 22)));
    }

    private static PlayerSkin skin(State state, Person person){
        UUID id = UUID.fromString(person.id);
        var connection = Minecraft.getInstance().getConnection();
        var info = connection == null ? null : connection.getPlayerInfo(id);
        return info == null ? state.skins.skin(id, DefaultPlayerSkin.get(id)) : info.getSkin();
    }

    private static void renderSidebar(TabletAppClientContext ctx, State state, int x, int width,
                                      List<Person> friends, net.minecraft.nbt.ListTag pending,
                                      net.minecraft.nbt.ListTag ships, @Nullable Person selected){
        int friendsWidth = (width - 6) / 3;
        int shipsWidth = (width - 6) / 4;
        int requestsWidth = width - friendsWidth - shipsWidth - 6;
        button(ctx, state, x, 0, friendsWidth, 16, text("friends"), true, state.pane == Pane.FRIENDS,
                () -> changePane(state, Pane.FRIENDS));
        button(ctx, state, x + friendsWidth + 3, 0, requestsWidth, 16, text("requests"), true,
                state.pane == Pane.REQUESTS, () -> changePane(state, Pane.REQUESTS));
        button(ctx, state, x + width - shipsWidth, 0, shipsWidth, 16, text("ships"), true,
                state.pane == Pane.SHIPS, () -> changePane(state, Pane.SHIPS));

        int details = ctx.height() - 76;
        int rows = Math.max(1, (details - 23) / ROW);
        state.list = new Rect(ctx.left() + x, ctx.top() + 20, width, rows * ROW);
        int count = switch(state.pane){
            case FRIENDS -> friends.size();
            case REQUESTS -> pending.size();
            case SHIPS -> ships.size();
        };
        state.maxScroll = Math.max(0, count - rows);
        state.scroll = Math.clamp(state.scroll, 0, state.maxScroll);
        if(count == 0) state.controls.wrap(ctx, text(switch(state.pane){
            case FRIENDS -> "no_friends";
            case REQUESTS -> "no_requests";
            case SHIPS -> "no_ships";
        }), x + 3, 23, width - 6, rows * ROW);
        if(state.selectedShip.isBlank() || ships.stream().noneMatch(raw -> ((CompoundTag)raw).getString("Key").equals(state.selectedShip))){
            state.selectedShip = "";
            for(var raw : ships){
                var row = (CompoundTag)raw;
                if(row.getBoolean("Selected")){ state.selectedShip = row.getString("Key"); break; }
            }
        }
        for(int idx = state.scroll; idx < Math.min(count, state.scroll + rows); idx++){
            int y = 20 + (idx - state.scroll) * ROW;
            switch(state.pane){
                case FRIENDS -> {
                    var friend = friends.get(idx);
                    button(ctx, state, x, y, width, ROW - 2, friend.online ? friend.name : text("offline_name", friend.name),
                            true, friend.id.equals(state.selectedFriend), () -> chooseFriend(state, friend, true));
                }
                case REQUESTS -> {
                    var row = pending.getCompound(idx);
                    state.controls.text(ctx, row.getString("Name"), x + 3, y + 6, width - 60, PRIMARY);
                    button(ctx, state, x + width - 53, y, 53, ROW - 2, LocalizedText.get("createthrusters.text.accept"),
                            true, false, () -> ctx.actions().send("accept_friend", row.getString("Uuid")));
                }
                case SHIPS -> {
                    var row = ships.getCompound(idx);
                    String key = row.getString("Key");
                    button(ctx, state, x, y, width, ROW - 2, row.getString("Name"), row.getBoolean("Ready"),
                            key.equals(state.selectedShip), () -> state.selectedShip = key);
                }
            }
        }
        renderDetails(ctx, state, x, details, width, ships, selected);
    }

    private static void renderDetails(TabletAppClientContext ctx, State state, int x, int y, int width,
                                      net.minecraft.nbt.ListTag ships, @Nullable Person selected){
        ctx.graphics().fill(ctx.left() + x, ctx.top() + y, ctx.left() + x + width, ctx.top() + y + 1, 0xFF666A62);
        if(selected == null){
            state.controls.wrap(ctx, text("select_friend"), x + 3, y + 7, width - 6, 33);
        }else{
            state.controls.text(ctx, selected.name, x + 3, y + 6, width - 6, GOLD);
            if(selected.online){
                Vec3 pos = selected.position;
                GuiControlPreviews.drawFittedText(ctx.graphics(), ctx.font(),
                        Component.translatable(TEXT + "coordinates", (int)pos.x, (int)pos.y, (int)pos.z),
                        ctx.left() + x + 3, ctx.top() + y + 17, width - 6, 10, 1, PRIMARY, false);
                state.controls.text(ctx, text("health", hearts(selected.health), hearts(selected.maxHealth)), x + 3, y + 29, width - 6, PRIMARY);
                state.controls.text(ctx, text("hunger", selected.hunger), x + 3, y + 40, width - 6, PRIMARY);
            }else{
                state.controls.text(ctx, text("offline"), x + 3, y + 18, width - 6, MUTED);
            }
        }
        if(state.pane == Pane.SHIPS){
            boolean ready = selected != null && selected.online && ships.stream().map(value -> (CompoundTag)value)
                    .anyMatch(ship -> ship.getString("Key").equals(state.selectedShip) && ship.getBoolean("Ready")
                            && selected.dimension != null && selected.dimension.toString().equals(ship.getString("Dimension")));
            button(ctx, state, x, y + 55, width, 20, text("send_ship"), ready, false,
                    () -> ctx.actions().send("navigate_friend", selected.id + "|" + state.selectedShip));
        }else{
            int half = (width - 4) / 2;
            button(ctx, state, x, y + 55, half, 20, LocalizedText.get("createthrusters.text.add_friend"), true, false,
                    () -> ctx.ui().editText(LocalizedText.get("createthrusters.text.add_friend"), "", 16, name -> {
                        if(!name.isBlank()) ctx.actions().send("add_friend", name.strip());
                    }));
            button(ctx, state, x + half + 4, y + 55, width - half - 4, 20, text("remove_friend"),
                    selected != null, false, () -> ctx.actions().send("remove_friend", selected.id));
        }
    }

    private static void requestTerrain(TabletAppClientContext ctx, State state, Person self, List<Person> friends){
        var dimension = state.map.dimension();
        if(dimension == null) return;
        Person anchor = self.online && dimension.equals(self.dimension) ? self : friends.stream()
                .filter(friend -> friend.online && dimension.equals(friend.dimension)).findFirst().orElse(null);
        if(anchor == null) return;
        var request = state.map.nextRequest(tile -> tile.dimension().equals(dimension));
        if(request == null) return;
        var tile = request.tile();
        String key = anchor == self ? "self" : anchor.id;
        ctx.actions().send("map_tile", key + "|" + tile.step() + "|" + tile.x() + "|" + tile.z() + "|" + request.id());
    }

    private static void changePane(State state, Pane pane){ state.pane = pane; state.scroll = 0; }

    private static void chooseFriend(State state, Person person, boolean recenter){
        state.selectedFriend = person.id;
        if(recenter) center(state, person);
    }

    private static void center(State state, Person person){
        if(person.online && person.dimension != null) state.map.center(person.dimension, person.position);
    }

    @Override public boolean mouseClicked(TabletAppClientContext ctx, TabletAppClientState raw, double x, double y, int button){
        if(!"circle".equals(ctx.tab().id())) return false;
        var state = (State)raw;
        if(state.controls.click(x, y, button)) return true;
        if(button != 0 || !state.map.contains(x, y)) return false;
        state.pressed = null;
        for(var pin : state.pins.reversed()) if(pin.area.contains(x, y)) { state.pressed = pin.person; break; }
        if(ctx.ui().projected()){
            if(state.pressed != null) chooseFriend(state, state.pressed, false);
            return true;
        }
        state.dragButton = button;
        state.dragDistance = 0;
        return true;
    }

    @Override public boolean mouseDragged(TabletAppClientContext ctx, TabletAppClientState raw, double x, double y,
                                          int button, double dx, double dy){
        var state = (State)raw;
        if(state.dragButton != button) return false;
        state.dragDistance += Math.hypot(dx, dy);
        if(state.dragDistance > 2) state.map.pan(dx, dy);
        return true;
    }

    @Override public boolean mouseReleased(TabletAppClientContext ctx, TabletAppClientState raw, double x, double y, int button){
        var state = (State)raw;
        if(state.dragButton != button) return false;
        state.dragButton = -1;
        if(state.dragDistance <= 2 && state.pressed != null && state.map.contains(x, y)) chooseFriend(state, state.pressed, false);
        state.pressed = null;
        return true;
    }

    @Override public boolean mouseScrolled(TabletAppClientContext ctx, TabletAppClientState raw, double x, double y,
                                           double scrollX, double scrollY){
        if(!"circle".equals(ctx.tab().id())) return false;
        var state = (State)raw;
        if(state.map.contains(x, y)){
            state.map.zoom(x, y, scrollY);
            return true;
        }
        if(!state.list.contains(x, y)) return false;
        state.scroll = Math.clamp(state.scroll - (int)Math.signum(scrollY), 0, state.maxScroll);
        return true;
    }

    private static void button(TabletAppClientContext ctx, State state, int x, int y, int width, int height,
                               String label, boolean enabled, boolean selected, Runnable action){
        state.controls.button(ctx, x, y, width, height, label, enabled, action);
        if(selected){
            int left = ctx.left() + x;
            int bottom = ctx.top() + y + height;
            ctx.graphics().fill(left, bottom - 2, left + width, bottom, ctx.app().accentColor() | 0xFF000000);
        }
    }

    private static String hearts(float points){
        return String.format(Locale.ROOT, "%.1f", points / 2);
    }

    private static String text(String key, Object... args){ return Component.translatable(TEXT + key, args).getString(); }
}
