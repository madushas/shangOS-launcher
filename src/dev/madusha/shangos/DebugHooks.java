package dev.madusha.shangos;

import android.content.Intent;
import android.view.View;

/**
 * QA hooks (daylight preview, demo content, fake inputs, layer switches) that exist only in the
 * debug build: the Activity is exported, so in a release another app could fake content. Called
 * from onNewIntent behind {@code Flavor.DEBUG}, so release builds drop it.
 */
final class DebugHooks {
    private DebugHooks() {}

    static void apply(
            Intent intent,
            View root,
            DaylightSync daylightSync,
            Lifecycle lifecycle,
            Pages pages,
            Navigator navigator) {
        Layers.apply(intent.getStringExtra("shangos.layers"), root);
        String look = intent.getStringExtra("shangos.daylight");
        if (look != null && look.matches("day|night|auto")) {
            daylightSync.preview(look);
            if (lifecycle.started()) daylightSync.sync();
        }
        String demo = intent.getStringExtra("shangos.demo");
        if (demo != null) {
            Promo.set(demo.equals("promo"));
            pages.resetWidgets();
            navigator.showPage("home", true);
        } // board=null: start on the first page
        String inputs = intent.getStringExtra("shangos.inputs");
        if (inputs != null) {
            InputsWidget.demo = inputs.equals("demo");
            navigator.rebuild();
        } // arrives while paused
    }
}
