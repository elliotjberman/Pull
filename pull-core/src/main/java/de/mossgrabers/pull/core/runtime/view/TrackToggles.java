// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.effect.TrackEffect;
import de.mossgrabers.pull.core.api.effect.TrackEffect.Property;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;


/**
 * Flips on/off properties of any track. Every view shares one instance and only calls {@link #press};
 * the always-present {@link SelectedTrackMuteSoloView} sends waiting presses.
 */
final class TrackToggles extends Toggles<TrackToggles.Lane>
{
    /** Flip one property of one track. */
    List<CoreEffect> press (final String channelId, final Property property, final ControllerSnapshot snapshot)
    {
        return this.press (new Lane (channelId, property), snapshot);
    }


    @Override
    CoreEffect change (final Lane lane, final boolean on)
    {
        return new TrackEffect (lane.channelId (), new TrackEffect.Switch (lane.property (), on));
    }


    @Override
    Optional<Boolean> observed (final Lane lane, final ControllerSnapshot snapshot)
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


    record Lane (String channelId, Property property) { }
}
