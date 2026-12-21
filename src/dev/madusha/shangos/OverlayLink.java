package dev.madusha.shangos;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/**
 * What dialogs and the full-screen panels (Privacy, the widget editor, the pickers) ask of the
 * launcher: the layer to draw on, the tab bar to dim, the feel, and the way back to Settings.
 */
final class OverlayLink implements Overlays.Host, ScreenHost {
    private final FrameLayout root, content;
    private final Chrome chrome;
    private final Feedback feedback;
    private final Activity activity;
    private final Navigator navigator;

    OverlayLink(
            FrameLayout root,
            FrameLayout content,
            Chrome chrome,
            Feedback feedback,
            Activity activity,
            Navigator navigator) {
        this.root = root;
        this.content = content;
        this.chrome = chrome;
        this.feedback = feedback;
        this.activity = activity;
        this.navigator = navigator;
    }

    @Override
    public FrameLayout root() {
        return root;
    }

    @Override
    public ViewGroup content() {
        return content;
    }

    @Override
    public ViewGroup nav() {
        return chrome.bar();
    }

    @Override
    public ViewGroup capsule() {
        return chrome.capsule();
    }

    @Override
    public boolean motion() {
        return feedback.motion();
    }

    @Override
    public void click() {
        feedback.click();
    }

    @Override
    public void step(int index) {
        feedback.step(index);
    }

    @Override
    public View currentFocus() {
        return activity.getCurrentFocus();
    }

    @Override
    public void fallbackFocus() {
        navigator.focusFirst();
    }

    @Override
    public void post(Runnable action) {
        root.post(action);
    }

    @Override
    public void backToSettings(String row) {
        root.post(() -> navigator.reload(row));
    }
}
