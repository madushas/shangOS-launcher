package dev.madusha.shangos;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.Toast;

/** What the widget board asks of the launcher, answered with the launcher's own parts. */
final class BoardLink implements WidgetBoard.Host {
    /** The two things only the page that owns the board can answer. */
    interface Home {
        /** The tile below the widget at {@code x}. */
        View down(float x);

        /** The board is on another widget page: Home remembers which. */
        void pageChanged();
    }

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Hero hero;
    private final Feedback feedback;
    private final Pages.Host host;
    private final NowPlayingSession session;
    private final Home home;

    BoardLink(
            Activity activity,
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Hero hero,
            Feedback feedback,
            Pages.Host host,
            NowPlayingSession session,
            Home home) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.repo = repo;
        this.hero = hero;
        this.feedback = feedback;
        this.host = host;
        this.session = session;
        this.home = home;
    }

    @Override
    public Ui ui() {
        return ui;
    }

    @Override
    public float unit() {
        return ui.unit;
    }

    @Override
    public Frost frost() {
        return ui.frost;
    }

    @Override
    public boolean light() {
        return host.light();
    }

    @Override
    public boolean motion() {
        return feedback.motion();
    }

    @Override
    public void step(int index) {
        feedback.step(index);
    }

    @Override
    public void open() {
        feedback.click();
    }

    @Override
    public void hero(String key, String title, String detail) {
        hero.widget(key, title, detail);
    }

    @Override
    public View up() {
        return host.tab(0);
    }

    @Override
    public View down(float x) {
        return home.down(x);
    }

    @Override
    public void pageChanged(int direction) {
        home.pageChanged();
    }

    @Override
    public App app(String pkg) {
        return repo.app(pkg);
    }

    @Override
    public View art(String pkg) {
        App a = repo.app(pkg);
        return a == null ? null : new AppArt(activity, ui, repo, a);
    }

    @Override
    public void launch(String pkg) {
        App a = repo.app(pkg);
        if (a != null) host.launch(a, null);
        else
            Toast.makeText(
                            activity,
                            ui.string(R.string.content_toast_not_installed),
                            Toast.LENGTH_SHORT)
                    .show();
    }

    @Override
    public void start(Intent intent) {
        host.launchIntent(intent, null);
    }

    @Override
    public void launchIntent(Intent intent, String pkgHint) {
        host.launchIntent(intent, pkgHint);
    }

    @Override
    public Prefs prefs() {
        return prefs;
    }

    @Override
    public Activity activity() {
        return activity;
    }

    @Override
    public NowPlayingSession session() {
        return session;
    }
}
