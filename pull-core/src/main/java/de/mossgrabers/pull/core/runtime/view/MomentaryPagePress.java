// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.ControllerPageRef;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.effect.CoreEffect;

import java.util.List;

/** Opens a page on press. Releasing a long press returns to where it came from, even after an intervening page. */
final class MomentaryPagePress extends ButtonPresses.Press
{
    private final PageNavigation navigation;
    private final ControllerPageRef returnTo;
    private boolean entered;

    /**
     * @param destination The page to open; none does nothing
     * @param returnTo The page a long press returns to; none stays
     * @param onEntered What else to do when the page did open
     */
    MomentaryPagePress (final PageNavigation navigation, final ControllerPageRef destination, final ControllerPageRef returnTo, final List<CoreEffect> onEntered)
    {
        this.navigation = navigation;
        this.returnTo = returnTo;
        final PageNavigation.Origin origin = navigation.origin ();
        this.then (latest -> {
            this.entered = destination.isPresent () && navigation.select (origin, destination);
            return this.entered ? onEntered : List.of ();
        });
    }

    @Override
    void onRelease (final ControllerSnapshot snapshot)
    {
        if (this.longSeen () && this.returnTo.isPresent ()) this.then (latest -> {
            if (this.entered) this.navigation.select (this.returnTo);
            return List.of ();
        });
    }
}
