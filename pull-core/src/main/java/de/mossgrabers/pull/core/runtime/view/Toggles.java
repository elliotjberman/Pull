// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.effect.CoreEffect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Flips on/off properties in Bitwig. A press while Bitwig has not yet shown the previous change waits
 * for it, so quick presses never act on an old value. One view has to call {@link #advance} on every
 * event to send the waiting presses.
 *
 * @param <T> Names one property of one thing
 */
abstract class Toggles<T>
{
    private final Map<T, AuthoritativeBooleanToggle<T>> lanes = new LinkedHashMap<> ();

    /** What Bitwig shows now, or nothing when the thing is gone. */
    abstract Optional<Boolean> observed (T target, ControllerSnapshot snapshot);

    abstract CoreEffect change (T target, boolean on);

    /** Flip one property. */
    final List<CoreEffect> press (final T target, final ControllerSnapshot snapshot) { return this.update (target, snapshot, true); }

    /** Send waiting presses whose previous change is now visible. */
    final List<CoreEffect> advance (final ControllerSnapshot snapshot)
    {
        final List<CoreEffect> effects = new ArrayList<> ();
        for (final T target: List.copyOf (this.lanes.keySet ()))
            effects.addAll (this.update (target, snapshot, false));
        return effects;
    }

    /** Whether a change is still waiting to become visible. */
    final boolean pending () { return !this.lanes.isEmpty (); }

    final void clear () { this.lanes.clear (); }

    private List<CoreEffect> update (final T target, final ControllerSnapshot snapshot, final boolean pressed)
    {
        final Optional<Boolean> observed = this.observed (target, snapshot);
        if (observed.isEmpty ())
        {
            this.lanes.remove (target);
            return List.of ();
        }
        final AuthoritativeBooleanToggle<T> toggle = this.lanes.computeIfAbsent (target, ignored -> new AuthoritativeBooleanToggle<> ());
        final List<CoreEffect> effects = toggle.update (target, observed.get ().booleanValue (), snapshot.monotonicTimeNanos (), pressed,
            (same, on) -> this.change (same, on.booleanValue ()));
        if (!toggle.pending ())
            this.lanes.remove (target);
        return effects;
    }
}
