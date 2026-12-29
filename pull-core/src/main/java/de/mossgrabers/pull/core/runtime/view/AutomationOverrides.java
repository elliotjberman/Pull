// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.AutomationSnapshot;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.ParameterTargetIdentitySnapshot;
import de.mossgrabers.pull.core.api.ParameterTargetSnapshot;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Automated parameters which were taken over from the controller. Bitwig only reports that something
 * in the project is overridden, not what. A parameter counts once it was moved here during playback
 * and a later snapshot reports an override. Overrides made anywhere else stay unknown.
 */
public final class AutomationOverrides
{
    private static final long CONFIRMATION_NANOS = 1_000_000_000L;

    private final Map<ParameterTargetIdentitySnapshot, Long> moved = new HashMap<> ();
    private final Set<ParameterTargetIdentitySnapshot> overridden = new HashSet<> ();
    private String project = "";


    /** Confirm recent moves, or forget everything once Bitwig reports no override. */
    void observe (final ControllerSnapshot snapshot)
    {
        final AutomationSnapshot automation = snapshot.bridge ().automation ();
        if (!this.project.equals (automation.projectIdentity ()))
        {
            this.project = automation.projectIdentity ();
            this.moved.clear ();
            this.overridden.clear ();
        }
        // A move Bitwig did not answer must not claim an override made elsewhere later.
        this.moved.values ().removeIf (at -> snapshot.monotonicTimeNanos () - at.longValue () > CONFIRMATION_NANOS);
        if (automation.overrideActive ())
        {
            this.overridden.addAll (this.moved.keySet ());
            this.moved.clear ();
        }
        else
            this.overridden.clear ();
    }


    /** The controller asked to change this parameter. */
    void move (final ParameterTargetSnapshot target, final ControllerSnapshot snapshot)
    {
        // Bitwig only overrides during playback. While stopped, play returns to the automation.
        if (!snapshot.bridge ().transport ().playing ())
            return;
        if (writing (snapshot))
            this.overridden.remove (target.identity ());
        else if (target.automated ())
            this.moved.put (target.identity (), Long.valueOf (snapshot.monotonicTimeNanos ()));
    }


    boolean contains (final ParameterTargetSnapshot target)
    {
        return this.overridden.contains (target.identity ());
    }


    /** Moves are recorded instead of overriding the automation. */
    static boolean writing (final ControllerSnapshot snapshot)
    {
        return snapshot.bridge ().automation ().writingEnabled () && snapshot.bridge ().transport ().playing ();
    }
}
