package dev.madusha.shangos;

import android.view.View;
import android.widget.FrameLayout;

import java.util.List;

/**
 * What {@link Pages} needs of the Home page, whichever style the user chose: {@link HomePage}
 * (Widgets first) or {@link ContentHomePage} (Content first). {@link Pages} picks one when Home is
 * built and talks to that one until the next build.
 */
interface HomePageView {
    /** Adds Home to {@code content}. */
    void build(FrameLayout content);

    /** The page is about to be rebuilt: stop the tiles and remember what Home was showing. */
    void clear();

    /** Home pressed on Home: the next build shows Home itself, from its start. */
    void park();

    /** Forget the widgets, so the next build starts on their first page. */
    void resetWidgets();

    /** The first appearance after the launcher starts; false when there is nothing to show yet. */
    boolean rise();

    /** The views that slide in with the page. */
    void entering(List<View> out);

    /** Focuses the selected app's or folder's tile, else the first one. */
    void focusFirst();

    /** Opens the folder panel for folder {@code folderId} (from a folder tile's menu). */
    void openFolder(String folderId);

    /** The hero shows the selected app again: it may have been opened since. */
    void refreshHero();

    /** Home's first widget, or null when there are none. */
    View firstWidget();

    /** Back: the widgets return to their first page. True if that was needed. */
    boolean rewindWidgets();

    /** Back: the grid scrolls to its top, or the panel slides down. True if that was needed. */
    boolean rewindGrid();

    boolean grabActive();

    /** Back puts the tile down where it is. True if one was picked up. */
    boolean cancelGrab();

    /** 1 while the panel below Home is up, else 0. */
    int level();

    int widgetPage();

    /** Pixels scrolled in the grid that Back would rewind. */
    int gridScroll();

    /** The launcher is in front again. */
    void resume();

    void pause();

    /** A permission was granted or refused: what depends on it looks again. */
    void refreshWidgets();
}
