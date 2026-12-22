// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.ControlId;
import de.mossgrabers.pull.core.api.ControllerActionIntent;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.event.ControllerInputEvent;
import de.mossgrabers.pull.core.api.event.CoreEvent;
import de.mossgrabers.pull.core.api.event.InputKind;
import de.mossgrabers.pull.core.api.event.InputPhase;
import de.mossgrabers.pull.core.view.ResolvedControllerAction;

import java.util.ArrayList;
import java.util.List;


/**
 * The unfinished button presses of one view.
 *
 * Snapback can hold a press back until the parameters it moved are restored. By then the button may be up, or pressed
 * again. A press therefore captures what it means as each edge arrives and adds that as a step. Steps run in order:
 * immediately once Snapback has let the press through, otherwise as soon as it does. The input router bounds both held
 * and waiting presses.
 */
final class ButtonPresses
{
    private final List<Press> open = new ArrayList<> ();

    /** Start a press from its BEGIN and get the action that lets it through. */
    ResolvedControllerAction begin (final ControlId control, final ControllerActionIntent intent, final Press press)
    {
        press.control = control;
        this.open.add (press);
        return ResolvedControllerAction.ofLatest (intent, latest -> {
            if (!this.open.contains (press)) return List.of ();
            press.admitted = true;
            return this.advance (press, latest);
        }).onCancellation (() -> {
            this.cancel (press);
            return List.of ();
        });
    }

    /** Deliver LONG and END to the press they belong to; other events do nothing. */
    List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        if (!(event instanceof final ControllerInputEvent input) || input.kind () != InputKind.BUTTON || input.phase () != InputPhase.LONG && input.phase () != InputPhase.END)
            return List.of ();
        final Press press = this.held (input.controlId ());
        if (press == null) return List.of ();
        final List<CoreEffect> effects = new ArrayList<> ();
        if (input.phase () == InputPhase.LONG)
        {
            press.longSeen = true;
            effects.addAll (press.onLong (snapshot));
        }
        else
        {
            press.released = true;
            effects.addAll (press.onRelease (snapshot));
        }
        effects.addAll (this.advance (press, snapshot));
        return effects;
    }

    /** Drop the press currently holding a button. */
    void cancel (final ControlId control)
    {
        final Press press = this.held (control);
        if (press != null) this.cancel (press);
    }

    /** Drop every press without undoing anything; the view is leaving. */
    void clear () { this.open.clear (); }

    private void cancel (final Press press)
    {
        if (this.open.remove (press)) press.onCancel ();
    }

    private Press held (final ControlId control)
    {
        for (final Press press: this.open)
            if (!press.released && press.control.equals (control)) return press;
        return null;
    }

    private List<CoreEffect> advance (final Press press, final ControllerSnapshot latest)
    {
        if (!press.admitted) return List.of ();
        if (press.released) this.open.remove (press);
        final List<Step> ready = List.copyOf (press.steps);
        press.steps.clear ();
        final List<CoreEffect> effects = new ArrayList<> ();
        for (final Step step: ready) effects.addAll (step.run (latest));
        return effects;
    }

    /** One part of a press. It reads host state at the moment it runs. */
    @FunctionalInterface
    interface Step { List<CoreEffect> run (ControllerSnapshot latest); }

    /** One physical press. The edge methods return only effects that cannot wait, such as consuming a held modifier. */
    static class Press
    {
        private final List<Step> steps = new ArrayList<> ();
        private ControlId control;
        private boolean admitted;
        private boolean longSeen;
        private boolean released;

        /** A press whose only meaning was captured at BEGIN and takes effect on release. */
        static Press onRelease (final Step step)
        {
            return new Press ()
            {
                @Override
                List<CoreEffect> onRelease (final ControllerSnapshot snapshot)
                {
                    this.then (step);
                    return List.of ();
                }
            };
        }

        List<CoreEffect> onLong (final ControllerSnapshot snapshot) { return List.of (); }
        List<CoreEffect> onRelease (final ControllerSnapshot snapshot) { return List.of (); }
        /** The button was taken away; undo what this press already did. */
        void onCancel () { }

        final boolean longSeen () { return this.longSeen; }

        final Press then (final Step step)
        {
            this.steps.add (step);
            return this;
        }
    }
}
