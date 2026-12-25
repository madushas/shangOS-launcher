package dev.madusha.shangos;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.Consumer;

/**
 * A small remote-and-keyboard-friendly text prompt over Home: a name field with Save and Cancel
 * rows. Back cancels without saving, a blank or invalid value keeps the prompt open with a message,
 * and closing returns focus to the view that opened it. It never leaves the Activity or blocks the
 * main thread.
 */
final class TextPrompt {
    interface Validator {
        /** Returns a clear error message, or null when {@code text} may be saved. */
        String error(String text);
    }

    private final Activity activity;
    private final Ui ui;
    private final Overlays overlays;

    TextPrompt(Activity activity, Ui ui, Overlays overlays) {
        this.activity = activity;
        this.ui = ui;
        this.overlays = overlays;
    }

    private InputMethodManager keyboard() {
        return (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
    }

    void show(
            String title,
            String message,
            String hint,
            String initial,
            int maxCodePoints,
            String saveLabel,
            Validator validator,
            Consumer<String> onSave) {
        // Every prompt opens the keyboard, so every prompt sits above it.
        showTop(title, message, hint, initial, maxCodePoints, saveLabel, validator, onSave);
    }

    /**
     * The same prompt anchored to the top of the stage with a 28-unit margin, so the field stays
     * above the on-screen keyboard (used by Settings → Your name).
     */
    void showTop(
            String title,
            String message,
            String hint,
            String initial,
            int maxCodePoints,
            String saveLabel,
            Validator validator,
            Consumer<String> onSave) {
        open(title, message, hint, initial, maxCodePoints, saveLabel, validator, onSave);
    }

    private void open(
            String title,
            String message,
            String hint,
            String initial,
            int maxCodePoints,
            String saveLabel,
            Validator validator,
            Consumer<String> onSave) {
        FrameLayout o = overlays.open(Theme.SCRIM);
        FrameLayout panel = new FrameLayout(activity);
        panel.setBackground(ui.shape(Theme.panel(ui.oled()), Metrics.CARD));
        panel.setElevation(ui.px(24));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ui.px(440), ui.px(252));
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.topMargin = ui.px(28);
        o.addView(panel, lp);
        panel.addView(
                ui.text(title, Metrics.TITLE, Theme.WHITE, "sans-serif-medium"),
                ui.pos(392, 30, 24, 20));
        TextView body = ui.line(message, Metrics.CAPTION, Theme.textWhite(0xB3), "sans-serif");
        body.setSingleLine(false);
        body.setMaxLines(2);
        panel.addView(body, ui.pos(392, 32, 24, 56));
        EditText field = new EditText(activity);
        field.setSingleLine(true);
        field.setText(initial == null ? "" : initial);
        field.setSelection(field.getText().length());
        field.setHint(hint);
        field.setHintTextColor(Theme.textWhite(0x66));
        field.setTextColor(Theme.WHITE);
        ui.textSize(field, Metrics.HEADING);
        field.setFilters(
                new InputFilter[] {
                    (source, start, end, dest, dstart, dend) ->
                            TextLimit.limit(
                                    source, start, end, dest, dstart, dend, maxCodePoints),
                    new InputFilter.LengthFilter(128)
                });
        field.setPadding(ui.px(16), 0, ui.px(16), 0);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        Runnable ring =
                () -> {
                    GradientDrawable bg = ui.shape(Theme.white(0x1F), Metrics.CONTROL);
                    if (field.hasFocus()) bg.setStroke(ui.px(1.5f), Theme.WHITE);
                    field.setBackground(bg);
                };
        ring.run();
        field.setOnFocusChangeListener((v, f) -> ring.run());
        panel.addView(field, ui.pos(392, 46, 24, 94));
        TextView error = ui.line("", Metrics.CAPTION, Theme.WARNING, "sans-serif");
        error.setVisibility(android.view.View.INVISIBLE);
        panel.addView(error, ui.pos(392, 18, 24, 146));
        Runnable hideKeyboard = () -> keyboard().hideSoftInputFromWindow(field.getWindowToken(), 0);
        Runnable save =
                () -> {
                    String text = field.getText().toString();
                    String problem = validator == null ? null : validator.error(text);
                    if (problem != null && !problem.isEmpty()) {
                        error.setText(problem);
                        error.setVisibility(android.view.View.VISIBLE);
                        field.requestFocus();
                        return;
                    }
                    hideKeyboard.run();
                    overlays.close(false);
                    onSave.accept(text);
                };
        field.setOnEditorActionListener((v, action, event) -> {
            if (action == EditorInfo.IME_ACTION_DONE) {
                save.run();
                return true;
            }
            return false;
        });
        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        panel.addView(buttons, ui.pos(392, 42, 24, 184));
        LinearLayout a = new LinearLayout(activity), b = new LinearLayout(activity);
        a.setOrientation(LinearLayout.VERTICAL);
        b.setOrientation(LinearLayout.VERTICAL);
        buttons.addView(a, new LinearLayout.LayoutParams(ui.px(120), -1));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(ui.px(120), -1);
        gap.setMarginStart(ui.px(10));
        buttons.addView(b, gap);
        TextView saveRow = overlays.row(a, saveLabel, false, save);
        saveRow.setGravity(Gravity.CENTER);
        TextView cancel =
                overlays.row(
                        b,
                        ui.string(R.string.common_cancel),
                        false,
                        () -> {
                            hideKeyboard.run();
                            overlays.close(false);
                        });
        cancel.setGravity(Gravity.CENTER);
        overlays.onCancel(hideKeyboard);
        overlays.post(() -> {
            field.requestFocus();
            keyboard().showSoftInput(field, 0);
        });
    }
}
