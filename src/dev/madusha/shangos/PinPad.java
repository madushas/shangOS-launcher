package dev.madusha.shangos;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * A D-pad numeric PIN pad with no keyboard or EditText dependency: on-screen digits 0-9, Delete,
 * Clear, OK/Next and Cancel, masked dots and length, and an honest note that the PIN is a
 * launcher-level convenience. It supports creating a PIN (enter, then confirm) and verifying one
 * (with the shared {@link PinThrottle} rate limit and an honest cooldown message; the caller
 * records the completed background result in the throttle). The entered digits are never shown,
 * logged or stored; the buffer is cleared after submission. Focus stays inside the full-screen
 * overlay that holds it. Initial focus is the first digit (Cancel while cooling down).
 */
final class PinPad extends FrameLayout {
    interface Listener {
        /** A valid 4 to 8 digit PIN was submitted (or created and confirmed in CREATE mode). */
        void onSubmit(String pin);

        /** Cancel was chosen (Back closes the overlay the same way). */
        void onCancel();
    }

    enum Mode {
        VERIFY,
        CREATE
    }

    private final Ui ui;
    private final Mode mode;
    private final PinThrottle throttle;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final StringBuilder entry = new StringBuilder();
    private final PinCreateFlow createFlow = new PinCreateFlow();
    private final TextView dots, length, status, ok;
    private LinearLayout grid;
    private TextView firstCell, cancel;
    private boolean busy;

    private final Runnable cooldownTick =
            new Runnable() {
                public void run() {
                    if (mode != Mode.VERIFY) return;
                    int seconds = throttle.remainingSeconds(now());
                    if (seconds > 0) {
                        setMessage(
                                ui.string(R.string.pin_throttle_message, PinRules.throttleSeconds(seconds)),
                                true);
                        refreshInputState();
                        handler.postDelayed(this, 500);
                    } else {
                        refreshInputState();
                        showPrompt();
                    }
                }
            };

    PinPad(
            Context context,
            Ui ui,
            Mode mode,
            String title,
            String subtitle,
            PinThrottle throttle,
            Listener listener) {
        super(context);
        this.ui = ui;
        this.mode = mode;
        this.throttle = mode == Mode.VERIFY && throttle != null ? throttle : new PinThrottle();
        this.listener = listener;
        setClipChildren(false);
        setClipToPadding(false);
        setBackgroundColor(Theme.fullPanel(ui.oled()));

        TextView heading =
                ui.line(title, 28, Theme.WHITE, "sans-serif-medium");
        heading.setLetterSpacing(-.02f);
        addView(heading, ui.pos(864, 42, 48, 22));
        addView(
                ui.line(subtitle, 14, Theme.textWhite(0xC7), "sans-serif"),
                ui.pos(864, 22, 49, 70));

        dots = ui.text("", 24, Theme.WHITE, "sans-serif-medium");
        dots.setGravity(Gravity.CENTER);
        // The dots are the tallest line: size each box to its real text height (never below its
        // old box) and stack them, so the grid below keeps its place at every Text size.
        float dotsH = Math.max(30, ui.textUnits(24) + 2);
        float lengthY = 102 + dotsH;
        float lengthH = Math.max(16, ui.textUnits(12) + 2);
        addView(dots, ui.pos(600, dotsH, 180, 102));
        length = ui.text("", 12, Theme.textWhite(0x80), "sans-serif");
        length.setGravity(Gravity.CENTER);
        addView(length, ui.pos(600, lengthH, 180, lengthY));
        status = ui.text("", 14, Theme.textWhite(0xC7), "sans-serif");
        status.setGravity(Gravity.CENTER);
        status.setSingleLine(true);
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        float statusY = Math.max(156, lengthY + lengthH + 2);
        float statusH = Math.max(22, ui.textUnits(14) + 2);
        addView(status, ui.pos(760, statusH, 100, statusY));

        grid = new LinearLayout(context);
        grid.setOrientation(LinearLayout.VERTICAL);
        // The digit grid is a number keypad: it stays left-to-right ("1 2 3") even in RTL, like a
        // phone dialer. Only the surrounding layout mirrors.
        grid.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        addView(grid, ui.pos(376, -2, 292, 184));
        final String deleteLabel = ui.string(R.string.pin_delete);
        final String clearLabel = ui.string(R.string.pin_clear);
        String[][] rows = {
            {"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {deleteLabel, "0", clearLabel}
        };
        for (int r = 0; r < rows.length; r++) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            for (int c = 0; c < 3; c++) {
                final String label = rows[r][c];
                final int action = r < 3 || c == 1 ? 0 : c == 0 ? 1 : 2;
                String description =
                        action == 1
                                ? ui.string(R.string.pin_delete_description)
                                : action == 2 ? ui.string(R.string.pin_clear_description) : label;
                TextView cell = cell(label, description, action);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.px(120), ui.px(46));
                if (c < 2) lp.setMarginEnd(ui.px(8));
                row.addView(cell, lp);
                if (firstCell == null && label.equals("1")) firstCell = cell;
            }
            LinearLayout.LayoutParams rp =
                    new LinearLayout.LayoutParams(ui.px(376), ViewGroup.LayoutParams.WRAP_CONTENT);
            rp.bottomMargin = ui.px(8);
            grid.addView(row, rp);
        }

        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        addView(actions, ui.pos(330, 44, 315, 404));
        cancel = pill(ui.string(R.string.common_cancel), false);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ui.px(160), -1);
        cl.setMarginEnd(ui.px(10));
        actions.addView(cancel, cl);
        cancel.setOnClickListener(v -> {
            if (busy) return;
            entry.setLength(0);
            createFlow.reset();
            if (listener != null) listener.onCancel();
        });
        ok = pill(ui.string(R.string.common_ok), true);
        actions.addView(ok, new LinearLayout.LayoutParams(ui.px(160), -1));
        ok.setOnClickListener(v -> submit());

        TextView help = ui.text(R.string.pin_help, 12, Theme.textWhite(0x80), "sans-serif");
        help.setSingleLine(false);
        help.setMaxLines(3);
        help.setLineSpacing(ui.px(3), 1);
        addView(help, ui.pos(864, 56, 48, 462));

        wireKeys(ok);
        wireKeys(cancel);

        if (mode == Mode.VERIFY && !throttleAllowed()) {
            showCooldown();
        } else {
            showPrompt();
        }
        updateOkLabel();
        updateDots();
        refreshInputState();
    }

    private TextView cell(String label, String description, int action) {
        TextView cell =
                ui.line(label, label.length() == 1 ? 20 : 15, Theme.WHITE, "sans-serif-medium");
        cell.setGravity(Gravity.CENTER);
        ui.focus(cell);
        cell.setContentDescription(description);
        cell.setOnFocusChangeListener((v, focused) -> {
            boolean f = focused;
            cell.setBackground(
                    f
                            ? ui.shape(Theme.PANEL_FOCUS, Metrics.CONTROL)
                            : ui.shape(Theme.PANEL_ROW, Metrics.CONTROL));
            cell.setTextColor(f ? Theme.PANEL_FOCUS_INK : Theme.WHITE);
        });
        cell.setBackground(ui.shape(Theme.PANEL_ROW, Metrics.CONTROL));
        cell.setTextColor(Theme.WHITE);
        cell.setOnClickListener(v -> {
            if (action == 1) deleteLast();
            else if (action == 2) clearEntry();
            else appendDigit(label);
        });
        wireKeys(cell);
        return cell;
    }

    private TextView pill(String label, boolean main) {
        TextView pill = ui.line(label, Metrics.BODY, Theme.WHITE, "sans-serif-medium");
        pill.setGravity(Gravity.CENTER);
        ui.focus(pill);
        pill.setContentDescription(label);
        Runnable paint =
                () -> {
                    boolean f = pill.hasFocus();
                    pill.setBackground(
                            ui.shape(
                                    f
                                            ? Theme.PANEL_FOCUS
                                            : main ? Theme.BUTTON_MAIN : Theme.PANEL_ROW,
                                    Overlays.BUTTON_H / 2f));
                    pill.setTextColor(f ? Theme.PANEL_FOCUS_INK : Theme.WHITE);
                };
        pill.setOnFocusChangeListener((v, focused) -> paint.run());
        paint.run();
        return pill;
    }

    /** Optional keyboard bonus: digit keys and Delete, never a dependency. */
    private void wireKeys(View view) {
        view.setOnKeyListener(
                (v, keyCode, event) -> {
                    if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
                    int digit = digitOf(keyCode);
                    if (digit >= 0) {
                        appendDigit(String.valueOf(digit));
                        return true;
                    }
                    if (keyCode == KeyEvent.KEYCODE_DEL) {
                        deleteLast();
                        return true;
                    }
                    return false;
                });
    }

    private static int digitOf(int keyCode) {
        if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9)
            return keyCode - KeyEvent.KEYCODE_0;
        if (keyCode >= KeyEvent.KEYCODE_NUMPAD_0 && keyCode <= KeyEvent.KEYCODE_NUMPAD_9)
            return keyCode - KeyEvent.KEYCODE_NUMPAD_0;
        return -1;
    }

    /** Gives focus to the pad's first digit (or Cancel while cooling down). */
    void focusInitial() {
        if (mode == Mode.VERIFY && !throttleAllowed()) {
            if (cancel != null) cancel.requestFocus();
        } else if (firstCell != null) firstCell.requestFocus();
    }

    private long now() {
        return SystemClock.uptimeMillis();
    }

    private boolean throttleAllowed() {
        return mode != Mode.VERIFY || throttle.allowed(now());
    }

    private boolean inputReady() {
        return !busy && throttleAllowed();
    }

    private void appendDigit(String digit) {
        if (!inputReady() || entry.length() >= PinRules.MAX_PIN) return;
        entry.append(digit);
        updateDots();
        if (!busy) showPrompt();
    }

    private void deleteLast() {
        if (!inputReady()) return;
        if (entry.length() > 0) entry.deleteCharAt(entry.length() - 1);
        updateDots();
        if (!busy) showPrompt();
    }

    private void clearEntry() {
        entry.setLength(0);
        updateDots();
    }

    private void updateDots() {
        int count = entry.length();
        dots.setText(count == 0 ? "\u25CB" : PinRules.mask(count));
        dots.setContentDescription(ui.string(R.string.pin_dots_description, count));
        length.setText(
                count == 0
                        ? ui.string(R.string.pin_length_empty)
                        : ui.string(R.string.pin_length_count, count));
    }

    private String prompt() {
        if (mode == Mode.VERIFY) return ui.string(R.string.pin_prompt_enter);
        return createFlow.confirming()
                ? ui.string(R.string.pin_prompt_confirm)
                : ui.string(R.string.pin_prompt_choose);
    }

    private void showPrompt() {
        setMessage(prompt(), false);
    }

    private void setMessage(String message, boolean error) {
        status.setText(message);
        status.setTextColor(error ? Theme.WARNING : Theme.textWhite(0xC7));
        status.setContentDescription(message);
    }

    private void showCooldown() {
        handler.removeCallbacks(cooldownTick);
        int seconds = throttle.remainingSeconds(now());
        if (seconds <= 0) return;
        setMessage(ui.string(R.string.pin_throttle_message, PinRules.throttleSeconds(seconds)), true);
        handler.postDelayed(cooldownTick, 500);
    }

    private void refreshInputState() {
        boolean ready = inputReady();
        if (grid != null) grid.setAlpha(ready ? 1f : .55f);
        if (ok != null) ok.setAlpha(ready ? 1f : .55f);
    }

    private void updateOkLabel() {
        String value =
                mode == Mode.VERIFY || createFlow.confirming()
                        ? ui.string(R.string.common_ok)
                        : ui.string(R.string.common_next);
        ok.setText(value);
        ok.setContentDescription(value);
    }

    private void submit() {
        if (busy) return;
        if (mode == Mode.VERIFY && !throttleAllowed()) {
            showCooldown();
            return;
        }
        if (!PinRules.validLength(entry.length())) {
            setMessage(ui.string(R.string.pin_error_length), true);
            return;
        }
        final String pin = entry.toString();
        if (mode == Mode.VERIFY) {
            clearEntry();
            showPrompt();
            if (listener != null) listener.onSubmit(pin);
            return;
        }
        PinCreateFlow.Result result = createFlow.submit(pin);
        clearEntry();
        switch (result) {
            case INVALID:
                setMessage(ui.string(R.string.pin_error_length), true);
                break;
            case NEXT:
                showPrompt();
                updateOkLabel();
                break;
            case MISMATCH:
                setMessage(ui.string(R.string.pin_error_mismatch), true);
                updateOkLabel();
                break;
            case MATCH:
            default:
                showPrompt();
                updateOkLabel();
                if (listener != null) listener.onSubmit(pin);
                break;
        }
    }

    /** Caller-controlled disabled state while hashing/verifying off the main thread. */
    void setBusy(boolean busy, String message) {
        this.busy = busy;
        if (busy) {
            clearEntry();
            if (message != null) setMessage(message, false);
        } else if (throttleAllowed()) {
            showPrompt();
        } else {
            showCooldown();
        }
        refreshInputState();
    }

    /** Shows a caller error (for example a failed save) and re-enables input. */
    void showError(String message) {
        setMessage(message, true);
        refreshInputState();
    }

    /**
     * The caller has already recorded a wrong verify attempt in the shared throttle: clears the
     * entry and applies the cooldown or "Wrong PIN" message.
     */
    void wrong() {
        if (mode != Mode.VERIFY) return;
        clearEntry();
        if (throttle.locked(now())) {
            showCooldown();
            refreshInputState();
            if (cancel != null && (findFocus() == null || !isFocusInside(findFocus())))
                cancel.requestFocus();
        } else {
            setMessage(ui.string(R.string.pin_error_wrong), true);
            refreshInputState();
        }
    }

    private boolean isFocusInside(View view) {
        for (android.view.ViewParent p = view.getParent(); p != null; p = p.getParent())
            if (p == this) return true;
        return view == this;
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null);
        super.onDetachedFromWindow();
    }
}
