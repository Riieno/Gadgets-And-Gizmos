package com.rieno.gadgetsandgizmos.neoforge.client.tablet.apps;

import com.rieno.gadgetsandgizmos.lib.client.tablet.PaintedContainerRenderer;
import com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientContext;
import com.rieno.gadgetsandgizmos.lib.text.LocalizedText;

// Toggle the mounted storage between its normal and Smart Container forms on the Manifest artwork
public final class SmartConversion extends PaintedContainerRenderer{
    public SmartConversion(){ super(Manifest.SKIN); }

    @Override
    protected void renderBody(TabletAppClientContext ctx, State state){
        var data = ctx.data();
        if(!data.getBoolean("Available")){
            text(ctx, LocalizedText.read(data, "Help").getString(), 16, 42, 288, 35, .8F, TEXT, true);
            return;
        }
        boolean smart = data.getBoolean("Smart");
        boolean blocked = smart && data.getBoolean("MultipleFluids");
        text(ctx, LocalizedText.read(data, "Name").getString(), 16, 30, 288, 14, 1F, GOLD, true);
        text(ctx, LocalizedText.get(smart ? "createthrusters.smart_conversion.status_smart"
                : "createthrusters.smart_conversion.status_normal"), 16, 50, 288, 30, .75F, TEXT, true);
        if(blocked) text(ctx, LocalizedText.get("createthrusters.smart_conversion.multiple_fluids"), 16, 108, 288, 24, .7F, RED, true);
        button(ctx, state, 83, 92, 154, LocalizedText.get(smart ? "createthrusters.smart_conversion.revert"
                : "createthrusters.smart_conversion.convert"), !blocked, () -> ctx.actions().send(smart ? "revert" : "convert", ""));
    }
}
