// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.effect.TrackEffect;
import de.mossgrabers.pull.core.api.effect.TrackEffect.Property;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;


/**
 * Flips on/off properties of any track. A press while Bitwig has not yet shown the previous change
 * waits for it, so quick presses never act on an old value. Every view shares one instance and only
 * calls {@link #press}; the always-present {@link SelectedTrackMuteSoloView} sends waiting presses.
 */
final class TrackToggles
{
    private final Map<Lane, AuthoritativeBooleanToggle<Lane>> lanes = new LinkedHashMap<> ();


    /** Flip one property of one track. */
    List<CoreEffect> press (final String channelId, final Property property, final ControllerSnapshot snapshot)
    {
        return this.update (new Lane (channelId, property), snapshot, true);
    }


    /** Send waiting presses whose previous change is now visible. */
    List<CoreEffect> advance (final ControllerSnapshot snapshot)
    {
        final List<CoreEffect> effects = new ArrayList<> ();
        for (final Lane lane: List.copyOf (this.lanes.keySet ()))
            effects.addAll (this.update (lane, snapshot, false));
        return effects;
    }


    /** Whether a change is still waiting to become visible. */
    boolean pending () { return !this.lanes.isEmpty (); }


    private List<CoreEffect> update (final Lane lane, final ControllerSnapshot snapshot, final boolean pressed)
    {
        final Optional<Boolean> observed = observed (lane, snapshot);
        if (observed.isEmpty ())
        {
            this.lanes.remove (lane);
            return List.of ();
        }
        final AuthoritativeBooleanToggle<Lane> toggle = this.lanes.computeIfAbsent (lane, ignored -> new AuthoritativeBooleanToggle<> ());
        final List<CoreEffect> effects = toggle.update (lane, observed.get ().booleanValue (), snapshot.monotonicTimeNanos (), pressed,
            (target, on) -> new TrackEffect (target.channelId (), new TrackEffect.Switch (target.property (), on.booleanValue ())));
        if (!toggle.pending ())
            this.lanes.remove (lane);
        return effects;
    }


    private static Optional<Boolean> observed (final Lane lane, final ControllerSnapshot snapshot)
    {
        final var bridge = snapshot.bridge ();
        return Stream.of (Stream.of (bridge.selectedTrack ()), bridge.currentTrackBank ().tracks ().stream (), bridge.sessionBank ().tracks ().stream ())
            .flatMap (tracks -> tracks).filter (track -> track.exists () && track.channelId ().equals (lane.channelId ())).findFirst ()
            .map (track -> switch (lane.property ())
            {
                case ACTIVATED -> track.activated ();
                case GROUP_EXPANDED -> track.groupExpanded ();
                case RECORD_ARMED -> track.recordArmed ();
                case MONITORING -> track.monitoring ();
                case MUTED -> track.muted ();
                case SOLOED -> track.soloed ();
            });
    }


    private record Lane (String channelId, Property property) { }
}
