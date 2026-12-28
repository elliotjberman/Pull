// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.view;

import de.mossgrabers.pull.core.api.ControlId;
import de.mossgrabers.pull.core.api.ControllerActionIntent;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.ControllerStateScope;
import de.mossgrabers.pull.core.api.ControllerActionId;
import de.mossgrabers.pull.core.api.PushControlIds;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.event.InputKind;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * One combination, like a hotkey: press a control while other buttons are held.
 *
 * The input router checks the list at every press. On a match it runs the action instead of what the pressed button or
 * pad normally does (a knob is still touched as usual), and none of the buttons involved does its own thing on release.
 * A view therefore only names the combination and its action. When several match, the button pressed last decides, then
 * the combination with more held buttons.
 *
 * @param held Buttons which must be down; other held buttons do not matter
 * @param kind Whether the pressed controls are buttons, pads or knob touches
 * @param pressed Any one of these controls completes the combination
 * @param changesParameters Whether the action can change what the knobs control, and so waits until Snapback has put
 *            back the ones it moved
 * @param action What to do
 */
public record Shortcut (Set<ControlId> held, InputKind kind, Set<ControlId> pressed, boolean changesParameters, Action action)
{
    static final ControlId SHIFT = PushControlIds.button ("SHIFT");
    static final ControlId DELETE = PushControlIds.button ("DELETE");
    /**
     * Pressing any other button while holding one of these cancels its own action, listed or not, like Alt on a
     * computer. Every other button keeps its action unless a listed combination uses it.
     */
    static final List<ControlId> MODIFIERS = List.of (PushControlIds.button ("SELECT"), DELETE, PushControlIds.button ("DUPLICATE"), PushControlIds.button ("STOP_CLIP"));
    static final ControllerActionIntent CHANGES_PARAMETERS = new ControllerActionIntent (ControllerActionId.NAVIGATE_SELECTED_TARGET, Set.of (ControllerStateScope.ACTIVE_PARAMETERS));

    public Shortcut
    {
        held = Set.copyOf (held);
        pressed = Set.copyOf (pressed);
        Objects.requireNonNull (kind, "kind");
        Objects.requireNonNull (action, "action");
        if (held.isEmpty () || pressed.isEmpty () || !kind.isEdge ())
            throw new IllegalArgumentException ("a shortcut needs held buttons and a control to press");
        if (kind == InputKind.BUTTON && pressed.stream ().anyMatch (held::contains))
            throw new IllegalArgumentException ("a shortcut cannot press a button it holds");
        if (kind == InputKind.TOUCH && changesParameters)
            throw new IllegalArgumentException ("touching a knob cannot change what the knobs control");
    }

    public Shortcut (final Set<ControlId> held, final InputKind kind, final Set<ControlId> pressed, final Action action)
    {
        this (held, kind, pressed, false, action);
    }

    public Shortcut changingParameters ()
    {
        return new Shortcut (this.held, this.kind, this.pressed, true, this.action);
    }

    /** Runs only while the pressed control still points at what it did when pressed. */
    @FunctionalInterface
    public interface Action
    {
        List<CoreEffect> run (ControlId pressed, ControllerSnapshot snapshot);
    }
}
