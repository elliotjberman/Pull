// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.BankNavigationSnapshot;
import de.mossgrabers.pull.core.api.BridgeSubscription;
import de.mossgrabers.pull.core.api.ControlId;
import de.mossgrabers.pull.core.api.ControllerActionBinding;
import de.mossgrabers.pull.core.api.ControllerActionId;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.ControllerStateScope;
import de.mossgrabers.pull.core.api.PushControlIds;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.effect.CurrentTrackNavigationEffect;
import de.mossgrabers.pull.core.api.effect.CurrentTrackNavigationEffect.Operation;
import de.mossgrabers.pull.core.api.event.ControllerInputEvent;
import de.mossgrabers.pull.core.api.event.CoreEvent;
import de.mossgrabers.pull.core.api.event.InputKind;
import de.mossgrabers.pull.core.api.event.InputPhase;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.view.ControllerView;
import de.mossgrabers.pull.core.view.ResolvedControllerAction;
import de.mossgrabers.pull.core.view.SurfaceArea;
import de.mossgrabers.pull.core.view.SurfaceClaim;
import de.mossgrabers.pull.core.view.ViewOutput;
import de.mossgrabers.pull.core.view.ViewProfile;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Fixed arrow policy; the Session grid's page buttons are a separate surface. */
public class NavigationView implements ControllerView
{
    public enum Horizontal { MIXER, SESSION, INERT }

    private static final ControlId LEFT = PushControlIds.button ("ARROW_LEFT");
    private static final ControlId RIGHT = PushControlIds.button ("ARROW_RIGHT");
    private static final ControlId UP = PushControlIds.button ("ARROW_UP");
    private static final ControlId DOWN = PushControlIds.button ("ARROW_DOWN");
    private static final ControlId SHIFT = PushControlIds.button ("SHIFT");
    private static final RgbColor ON = new RgbColor (60, 60, 60);
    private static final RgbColor OFF = new RgbColor (0, 0, 0);
    private final Horizontal horizontal;
    private final ViewProfile profile;
    private final Set<ControllerActionBinding> actions;

    public NavigationView (final Horizontal horizontal)
    {
        this.horizontal = java.util.Objects.requireNonNull (horizontal, "horizontal");
        this.profile = ViewProfile.fixed (horizontal.name (), Set.of (
            new SurfaceClaim (SurfaceArea.NAVIGATION_ARROWS, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
            new SurfaceClaim (SurfaceArea.NAVIGATION_ARROWS, SurfaceClaim.Kind.OUTPUT),
            new SurfaceClaim (SurfaceArea.SHIFT_MODIFIER, SurfaceClaim.Kind.OBSERVE_INPUT)), Set.of ());
        final ControllerActionId action = horizontal == Horizontal.SESSION ? ControllerActionId.NAVIGATE_SELECTED_TARGET : ControllerActionId.SELECT_PARAMETER_PAGE;
        this.actions = Set.of (
            new ControllerActionBinding (LEFT, InputKind.BUTTON, action, Set.of (ControllerStateScope.ACTIVE_PARAMETERS)),
            new ControllerActionBinding (RIGHT, InputKind.BUTTON, action, Set.of (ControllerStateScope.ACTIVE_PARAMETERS)));
    }

    @Override public String id () { return "navigation-arrows"; }
    @Override public ViewProfile profile () { return this.profile; }
    @Override public Set<BridgeSubscription> bridgeSubscriptions () { return Set.of (BridgeSubscription.CURRENT_TRACK_BANK); }
    @Override public Set<ControllerActionBinding> actionBindings () { return this.actions; }

    @Override
    public ResolvedControllerAction resolveAction (final ControllerActionBinding binding, final ControllerInputEvent input, final ControllerSnapshot snapshot)
    {
        final List<CoreEffect> effects = this.horizontal (RIGHT.equals (input.controlId ()), snapshot.pressedControls ().contains (SHIFT), snapshot);
        return ResolvedControllerAction.of (binding.intent (), () -> effects);
    }

    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        if (!(event instanceof final ControllerInputEvent input) || input.kind () != InputKind.BUTTON || input.phase () != InputPhase.BEGIN)
            return List.of ();
        final boolean shift = snapshot.pressedControls ().contains (SHIFT);
        if (UP.equals (input.controlId ()))
            return scroll (shift ? Operation.SCENE_PAGE_PREVIOUS : Operation.SCENE_SCROLL_PREVIOUS, snapshot);
        if (DOWN.equals (input.controlId ()))
            return scroll (shift ? Operation.SCENE_PAGE_NEXT : Operation.SCENE_SCROLL_NEXT, snapshot);
        return List.of ();
    }


    /** What left or right does on this page. */
    List<CoreEffect> horizontal (final boolean right, final boolean shift, final ControllerSnapshot snapshot)
    {
        if (this.horizontal == Horizontal.INERT)
            return List.of ();
        if (shift)
            return scroll (right ? Operation.TRACK_PAGE_NEXT : Operation.TRACK_PAGE_PREVIOUS, snapshot);
        return scroll (right ? Operation.TRACK_SCROLL_NEXT : Operation.TRACK_SCROLL_PREVIOUS, snapshot);
    }


    /** Whether left or right leads anywhere. */
    boolean canGo (final boolean right, final boolean shift, final ControllerSnapshot snapshot)
    {
        final BankNavigationSnapshot tracks = snapshot.bridge ().currentTrackBank ().trackNavigation ();
        return this.horizontal != Horizontal.INERT && (right ? shift ? tracks.nextPage () : tracks.nextItem () : shift ? tracks.previousPage () : tracks.previousItem ());
    }


    private static List<CoreEffect> scroll (final Operation operation, final ControllerSnapshot snapshot)
    {
        final String bank = snapshot.bridge ().currentTrackBank ().bankId ();
        return bank.isEmpty () ? List.of () : List.of (new CurrentTrackNavigationEffect (bank, operation));
    }


    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final boolean shift = snapshot.pressedControls ().contains (SHIFT);
        final BankNavigationSnapshot scenes = snapshot.bridge ().currentTrackBank ().sceneNavigation ();
        return new ViewOutput (Map.of (
            LEFT, color (this.canGo (false, shift, snapshot)),
            RIGHT, color (this.canGo (true, shift, snapshot)),
            UP, color (shift ? scenes.previousPage () : scenes.previousItem ()),
            DOWN, color (shift ? scenes.nextPage () : scenes.nextItem ())), Map.of ());
    }


    private static RgbColor color (final boolean enabled) { return enabled ? ON : OFF; }
}
