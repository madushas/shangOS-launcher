package dev.madusha.shangos;

import android.content.Context;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * The dedicated top-bar profile button: a round initial glyph labelled "Profile: <name>. Switch
 * profile." Shown when multiple profiles exist or the current profile is a Kid; it keeps the
 * capsule focus order tabs -> chip -> profile -> quick -> power and is the Kid-accessible,
 * PIN-gated exit to switch profiles. Colours come from Theme/Ui tokens (rest/focus fills over the
 * glass capsule, OLED included).
 */
final class ProfileButton extends FrameLayout {
    interface Host {
        boolean light();

        void click();

        void openProfileSwitch();

        /** Left out of the button: the chip if shown, else the last tab. */
        void focusPrevious();

        /** Right out of the button: the quick-panel button. */
        void focusQuick();

        void leaveBarDown();
    }

    private final Ui ui;
    private final Prefs prefs;
    private final Host host;
    private final TextView glyph;

    ProfileButton(Context context, Ui ui, Prefs prefs, Host host) {
        super(context);
        this.ui = ui;
        this.prefs = prefs;
        this.host = host;
        ui.focus(this);
        setClickable(true);
        glyph = ui.text("", ChromeLayout.PROFILE_TEXT, Theme.WHITE, "sans-serif-medium");
        glyph.setGravity(Gravity.CENTER);
        glyph.setSingleLine(true);
        addView(glyph, new FrameLayout.LayoutParams(-1, -1));
        A11y.decorative(glyph); // the button's description already names the profile
        update();
        setOnFocusChangeListener((v, focused) -> paint());
        setOnClickListener(
                v -> {
                    host.click();
                    host.openProfileSwitch();
                });
        setOnKeyListener(
                (v, key, e) -> {
                    if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                    boolean rtl = ui.rtl();
                    if (key == (rtl ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT)) {
                        host.focusPrevious();
                        return true;
                    }
                    if (key == (rtl ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT)) {
                        host.focusQuick();
                        return true;
                    }
                    if (key == KeyEvent.KEYCODE_DPAD_DOWN) {
                        host.leaveBarDown();
                        return true;
                    }
                    return false;
                });
        paint();
    }

    /** Re-reads the profiles and current name: shows/hides and refreshes the glyph/label. */
    void update() {
        Profiles.Profile current = prefs.currentProfile();
        boolean show = ProfileRules.showProfileButton(prefs.profiles(), current);
        String name =
                current == null
                        ? ui.string(R.string.profile_button_fallback_name)
                        : Profiles.displayName(current, ui);
        String initial = initialOf(name);
        if (!glyph.getText().toString().equals(initial)) glyph.setText(initial);
        String description = ui.string(R.string.profile_button_description, name);
        CharSequence before = getContentDescription();
        if (before == null || !description.contentEquals(before))
            setContentDescription(description);
        setVisibility(show ? View.VISIBLE : View.GONE);
        paint();
    }

    private String initialOf(String name) {
        String fallback = ui.string(R.string.profile_button_fallback_initial);
        if (name == null) return fallback;
        String trimmed = name.trim();
        if (trimmed.isEmpty()) return fallback;
        int cp = trimmed.codePointAt(0);
        String piece =
                Character.getType(cp) == Character.UPPERCASE_LETTER
                        ? new String(Character.toChars(cp))
                        : new String(Character.toChars(Character.toUpperCase(cp)));
        return piece.length() > 4 ? piece.substring(0, 4) : piece;
    }

    void paint() {
        boolean light = host.light();
        boolean focused = hasFocus();
        setBackground(ui.oval(focused ? Theme.focusFill(light) : Theme.restFill(light)));
        glyph.setTextColor(focused ? Theme.focusInk(light) : Theme.ink(light, 0xF2));
    }
}
