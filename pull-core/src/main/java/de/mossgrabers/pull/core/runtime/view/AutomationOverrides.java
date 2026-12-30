// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.AutomationSnapshot;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.ParameterAutomation;
import de.mossgrabers.pull.core.api.ParameterTargetIdentitySnapshot;
import de.mossgrabers.pull.core.api.ParameterTargetSnapshot;
import de.mossgrabers.pull.core.api.SelectedDeviceSnapshot;
import de.mossgrabers.pull.core.api.effect.AdjustParameterValueEffect;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.effect.ResetParameterEffect;
import de.mossgrabers.pull.core.api.effect.SetParameterNormalizedValueEffect;
import de.mossgrabers.pull.core.api.effect.SetParameterValueEffect;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Automated parameters which were taken over from the controller. Bitwig only reports that something
 * in the project is overridden, not what. A parameter counts once it was changed here during playback
 * and a later snapshot reports an override. Overrides made anywhere else stay unknown.
 */
public final class AutomationOverrides
{
    private static final long CONFIRMATION_NANOS = 1_000_000_000L;

    private final Map<ParameterTargetIdentitySnapshot, Long> changed = new HashMap<> ();
    private final Set<ParameterTargetIdentitySnapshot> overridden = new HashSet<> ();
    private String project = "";


    /** Confirm recent changes, or forget everything once Bitwig reports no override. */
    public void observe (final ControllerSnapshot snapshot)
    {
        final AutomationSnapshot automation = snapshot.bridge ().automation ();
        if (!this.project.equals (automation.projectIdentity ()))
        {
            this.project = automation.projectIdentity ();
            this.changed.clear ();
            this.overridden.clear ();
        }
        // A change Bitwig did not answer must not claim an override made elsewhere later.
        this.changed.values ().removeIf (at -> snapshot.monotonicTimeNanos () - at.longValue () > CONFIRMATION_NANOS);
        if (automation.overrideActive ())
        {
            this.overridden.addAll (this.changed.keySet ());
            this.changed.clear ();
        }
        else
            this.overridden.clear ();
    }


    /** Note every parameter these outgoing effects change, whichever page or gesture sent them. */
    public void submitted (final List<CoreEffect> effects, final ControllerSnapshot snapshot)
    {
        for (final CoreEffect effect: effects)
        {
            final var target = switch (effect)
            {
                case final AdjustParameterValueEffect change -> change.target ();
                case final SetParameterValueEffect change -> change.target ();
                case final SetParameterNormalizedValueEffect change -> change.target ();
                case final ResetParameterEffect change -> change.target ();
                default -> null;
            };
            if (target != null)
                this.changed (snapshot.bridge ().parameters ().targetOrNull (target), snapshot);
        }
    }


    /** The controller changes this parameter. */
    public void changed (final ParameterTargetSnapshot target, final ControllerSnapshot snapshot)
    {
        // Bitwig only overrides during playback. While stopped, play returns to the automation.
        // Without an identity, a parameter could not be told apart from others later.
        if (target == null || !target.automated () || target.identity ().domain ().isBlank () || !snapshot.bridge ().transport ().playing ())
            return;
        if (snapshot.bridge ().automation ().writingEnabled ())
            this.overridden.remove (key (target, snapshot));
        else
            this.changed.put (key (target, snapshot), Long.valueOf (snapshot.monotonicTimeNanos ()));
    }


    ParameterAutomation of (final ParameterTargetSnapshot target, final ControllerSnapshot snapshot)
    {
        if (!target.automated ())
            return ParameterAutomation.NONE;
        if (snapshot.bridge ().automation ().writingEnabled () && snapshot.bridge ().transport ().playing () && snapshot.bridge ().parameters ().touchLeases ().contains (target.target ()))
            return ParameterAutomation.WRITING;
        return this.overridden.contains (key (target, snapshot)) ? ParameterAutomation.OVERRIDDEN : ParameterAutomation.ACTIVE;
    }


    /** The same parameter after its device page was opened again, which gives its device a new owner. */
    private static ParameterTargetIdentitySnapshot key (final ParameterTargetSnapshot target, final ControllerSnapshot snapshot)
    {
        final ParameterTargetIdentitySnapshot identity = target.identity ();
        final SelectedDeviceSnapshot device = snapshot.bridge ().selectedDevice ();
        final String owner = identity.ownerId ().equals (device.parameterOwnerId ()) ? device.location ().toString () : identity.ownerId ();
        return new ParameterTargetIdentitySnapshot (identity.domain (), owner, identity.page (), identity.index ());
    }
}
