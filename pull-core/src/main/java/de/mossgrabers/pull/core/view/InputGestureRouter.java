// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.view;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.*;
import de.mossgrabers.pull.core.api.event.*;
import java.util.*;

/** One core-local owner of physical lifetimes, exact input targets and parameter touch cleanup. */
public final class InputGestureRouter
{
    public static final int CAPACITY = 256;
    private static final Set<Key> CONTROLS = footprint ();
    // Null remembers a rejected/cancelled press until physical release, without retaining its view.
    private final Map<Key, Gesture> held = new LinkedHashMap<> ();
    private final Set<Gesture> gestures = new LinkedHashSet<> ();
    private final Map<ResolvedControllerAction, PendingAction> actions = new IdentityHashMap<> ();
    private final Set<ControllerView> started = Collections.newSetFromMap (new IdentityHashMap<> ());
    private final Set<ControllerView> reconciled = Collections.newSetFromMap (new IdentityHashMap<> ());
    private final List<CoreEffect> cleanup = new ArrayList<> ();
    private final Set<BridgeSubscription> emittedSubscriptions = new LinkedHashSet<> ();
    private final Set<ParameterBankId> emittedBanks = new LinkedHashSet<> ();

    public void beginEvent () { this.reconciled.clear (); }

    public CoreResult activate (final CompiledWorkspace current, final ControllerSnapshot snapshot)
    {
        this.reconcile (current, snapshot);
        return current.render (this.viewSnapshot (snapshot), List.of ());
    }

    /** Capture all physical events before page admission and before Snapback sees motion. */
    public Dispatch capture (final CoreEvent event, final CompiledWorkspace current, final ControllerSnapshot snapshot)
    {
        final Dispatch dispatch = this.admit (event, current, snapshot);
        // The shell reports a press of some buttons it still owns only as the action it runs.
        if (event instanceof ControllerActionEvent || dispatch.edge != null && dispatch.edge.phase == InputPhase.BEGIN)
            this.checkShortcuts (dispatch, current, snapshot);
        return dispatch;
    }

    /** The one place which decides what a press means together with the buttons held at that moment. */
    private void checkShortcuts (final Dispatch dispatch, final CompiledWorkspace current, final ControllerSnapshot snapshot)
    {
        final Gesture gesture = dispatch.gesture;
        final Key pressed = dispatch.edge == null ? null : dispatch.edge.key;
        final Set<ControlId> down = this.viewSnapshot (snapshot).pressedControls ();
        final Set<ControlId> used = new LinkedHashSet<> ();
        if (gesture != null)
        {
            gesture.shortcut = this.shortcut (current, pressed, down);
            gesture.resetting = gesture.shortcut == null && gesture.binding.parameterTouch && down.contains (Shortcut.DELETE);
            if (gesture.shortcut != null) used.addAll (gesture.shortcut.shortcut ().held ());
            if (gesture.resetting) used.add (Shortcut.DELETE);
        }
        final boolean button = pressed == null || pressed.kind == InputKind.BUTTON && !pressed.control.equals (Shortcut.SHIFT);
        if (button || !used.isEmpty ()) used.addAll (Shortcut.MODIFIERS);
        used.retainAll (down);
        used.remove (Shortcut.SHIFT);
        if (pressed != null) used.remove (pressed.control);
        used.forEach (control -> this.use (control, dispatch.immediateEffects));
        if (gesture == null || gesture.shortcut == null || pressed.kind == InputKind.TOUCH) return;
        gesture.receivers = dispatch.receivers = List.of ();
        if (pressed.kind == InputKind.BUTTON) this.use (pressed.control, dispatch.immediateEffects);
    }

    private CompiledWorkspace.ShortcutOwner shortcut (final CompiledWorkspace current, final Key pressed, final Set<ControlId> down)
    {
        final List<ControlId> pressOrder = this.held.keySet ().stream ().map (Key::control).toList ();
        return current.shortcuts (pressed.control, pressed.kind).stream ().filter (owner -> down.containsAll (owner.shortcut ().held ()))
            .max (Comparator.<CompiledWorkspace.ShortcutOwner> comparingInt (owner -> owner.shortcut ().held ().stream ().mapToInt (pressOrder::indexOf).max ().orElseThrow ())
                .thenComparingInt (owner -> owner.shortcut ().held ().size ())).orElse (null);
    }

    /** Drop what a held button would do on its own. It still counts as held for the next press. */
    private void use (final ControlId control, final List<CoreEffect> effects)
    {
        final Gesture gesture = this.held.get (new Key (control, InputKind.BUTTON));
        if (gesture != null)
        {
            if (gesture.used) return;
            gesture.used = true;
            if (gesture.coreOwned) return;
        }
        effects.add (new ConsumeControllerButtonEffect (control));
    }

    private Dispatch admit (final CoreEvent event, final CompiledWorkspace current, final ControllerSnapshot snapshot)
    {
        final Edge edge = edge (event);
        if (edge == null)
        {
            final Key companion = companion (event);
            if (companion != null && (this.held.containsKey (companion) || event instanceof ControllerInputEvent input && input.kind () == InputKind.POLY_PRESSURE))
            {
                final Gesture gesture = this.current (companion);
                return new Dispatch (event, gesture == null ? List.of () : intersection (current.receivers (event), gesture.receivers), gesture, null, gesture == null);
            }
            return new Dispatch (event, current.receivers (event), null, null, false);
        }
        if (!CONTROLS.contains (edge.key)) return new Dispatch (event, List.of (), null, edge, true);
        final Gesture gesture;
        if (edge.phase == InputPhase.BEGIN)
        {
            if (this.held.containsKey (edge.key)) return new Dispatch (event, List.of (), null, edge, true);
            this.held.put (edge.key, null);
            final Binding binding = binding (current, edge.key, current.parameterSlots (snapshot), snapshot);
            // Exact targets stay busy through cleanup. Clip cleanup also reserves its control owner.
            final boolean busy = binding != null && this.gestures.stream ().anyMatch (previous ->
                previous.binding.target.equals (binding.target) || binding.target instanceof InputTarget.Clip &&
                previous.key.equals (edge.key) && previous.finishRevision >= 0 && previous.binding.target instanceof InputTarget.Clip);
            if (binding == null || busy || this.gestures.size () >= CAPACITY) return new Dispatch (event, List.of (), null, edge, true);
            gesture = new Gesture (edge.key, binding, !current.exclusiveOwners (press (edge.key)).isEmpty ());
            this.held.put (edge.key, gesture);
            this.gestures.add (gesture);
        }
        else
        {
            gesture = this.current (edge.key);
            if (gesture == null || gesture.used || edge.phase == InputPhase.LONG && gesture.longDelivered)
                return new Dispatch (event, List.of (), null, edge, true);
            if (edge.phase == InputPhase.LONG) gesture.longDelivered = true;
        }
        return new Dispatch (event, gesture.receivers, gesture, edge, false);
    }

    public ResolvedControllerAction resolveAction (final Dispatch dispatch, final ControllerSnapshot snapshot)
    {
        final Gesture gesture = dispatch.gesture;
        if (gesture == null || dispatch.edge == null || dispatch.edge.phase != InputPhase.BEGIN) return null;
        final CompiledWorkspace.ShortcutOwner shortcut = gesture.shortcut;
        if (shortcut == null ? gesture.binding.action == null : !shortcut.shortcut ().changesParameters ()) return null;
        if (this.actions.size () >= DesiredParameterInteraction.PENDING_ACTION_CAPACITY)
            throw new IllegalStateException ("Pending input actions exceed their bounded capacity");
        final ResolvedControllerAction action = shortcut == null ? gesture.binding.action.resolve ((ControllerInputEvent) dispatch.event, this.viewSnapshot (snapshot)) :
            ResolvedControllerAction.ofLatest (Shortcut.CHANGES_PARAMETERS, latest -> shortcut.shortcut ().action ().run (gesture.key.control, latest));
        this.actions.put (action, new PendingAction (gesture.key, gesture.binding, shortcut == null ? gesture.binding.action.view () : shortcut.view ()));
        return action;
    }

    public List<CoreEffect> dispatch (final Dispatch dispatch, final ControllerSnapshot snapshot)
    {
        if (dispatch.delivered || dispatch.suppressed || dispatch.gesture != null && this.current (dispatch.gesture.key) != dispatch.gesture) return List.of ();
        dispatch.delivered = true;
        final List<CoreEffect> effects = new ArrayList<> ();
        final Gesture gesture = dispatch.gesture;
        if (gesture != null && dispatch.edge != null && gesture.binding.parameterTouch && dispatch.edge.phase == InputPhase.BEGIN)
        {
            gesture.touchAdmitted = !gesture.resetting || gesture.binding.touchAfterReset;
            gesture.automationCleanup = gesture.binding.stopAutomation;
            gesture.project = snapshot.bridge ().automation ().projectIdentity ();
            if (gesture.resetting && gesture.binding.target instanceof final InputTarget.Parameter parameter)
                effects.add (new ResetParameterEffect (parameter.reference ()));
        }
        for (final ControllerView view: dispatch.receivers)
        {
            if (dispatch.event instanceof ControllerInputEvent input && input.kind () == InputKind.RELATIVE && input.value () == 0 && !view.consumesRelativeSamples ()) continue;
            final ControllerSnapshot inputs = dispatch.event instanceof ControllerInputEvent input && input.kind () == InputKind.CHANNEL_PRESSURE ? this.groupInputSnapshot (view, snapshot) : this.viewSnapshot (snapshot);
            final List<CoreEffect> emitted = view.handle (dispatch.event, inputs);
            if (!emitted.isEmpty ()) this.retainEffectRequirements (view);
            effects.addAll (emitted);
        }
        if (gesture != null && gesture.shortcut != null && dispatch.edge != null && dispatch.edge.phase == InputPhase.BEGIN)
        {
            final List<CoreEffect> emitted = gesture.shortcut.shortcut ().action ().run (gesture.key.control, this.viewSnapshot (snapshot));
            if (!emitted.isEmpty ()) this.retainEffectRequirements (gesture.shortcut.view ());
            effects.addAll (emitted);
        }
        return List.copyOf (effects);
    }

    /** A deferred action keeps its resolved intent, but cannot outlive the binding that admitted it. */
    public List<CoreEffect> dispatchAction (final ResolvedControllerAction action, final ControllerSnapshot snapshot)
    {
        final PendingAction pending = this.actions.remove (action);
        if (pending != null && pending.cancelled) return List.of ();
        final List<CoreEffect> effects = action.dispatch (this.viewSnapshot (snapshot));
        if (pending != null && !effects.isEmpty ()) this.retainEffectRequirements (pending.view);
        return effects;
    }

    /** Every physical END retires its tail, including an already-cancelled or rejected press. */
    public void finish (final Dispatch dispatch, final ControllerSnapshot snapshot)
    {
        if (dispatch != null && dispatch.edge != null && dispatch.edge.phase == InputPhase.END && CONTROLS.contains (dispatch.edge.key))
            this.held.remove (dispatch.edge.key);
        this.finalizeReady (snapshot);
    }

    /** Cancel before a departing view is deactivated. Hidden views never receive later input/ticks. */
    public void transition (final CompiledWorkspace previous, final CompiledWorkspace next, final ControllerSnapshot snapshot)
    {
        this.synchronize (next, snapshot);
        for (final ControllerView view: previous.viewInstances ())
            if (!next.viewInstances ().contains (view)) view.deactivate ();
    }

    public void reconcile (final CompiledWorkspace current, final ControllerSnapshot snapshot)
    {
        for (final ControllerView view: current.viewInstances ()) this.reconcileOnce (view, snapshot);
        this.synchronize (current, snapshot);
    }

    private void synchronize (final CompiledWorkspace current, final ControllerSnapshot snapshot)
    {
        this.finalizeReady (snapshot);
        // Idle controls have no gesture to validate. Their compiled routes are used on input.
        if (this.gestures.isEmpty () && this.actions.isEmpty ()) return;
        final Map<ControlId, ParameterSlot> slots = current.parameterSlots (snapshot);
        for (final Gesture gesture: this.gestures)
        {
            if (gesture.finishRevision >= 0) continue;
            final Binding binding = binding (current, gesture.key, slots, snapshot);
            if (!gesture.binding.sameBinding (binding)) gesture.cancelled = true;
            else
            {
                for (final ControllerView view: gesture.receivers)
                    if (!binding.receivers.contains (view))
                    {
                        final List<CoreEffect> effects = view.cancel (gesture.key.control, gesture.key.kind, gesture.binding.targets.get (view), snapshot);
                        this.cleanup.addAll (effects);
                        if (!effects.isEmpty ()) this.retainEffectRequirements (view);
                    }
                gesture.receivers = intersection (binding.receivers, gesture.receivers);
                if (gesture.receivers.isEmpty () && gesture.binding.action == null && gesture.shortcut == null && gesture.key.kind != InputKind.BUTTON) gesture.cancelled = true;
            }
        }
        for (final var pending: this.actions.entrySet ())
        {
            final PendingAction action = pending.getValue ();
            if (action.cancelled || action.binding.sameBinding (binding (current, action.key, slots, snapshot))) continue;
            action.cancelled = true;
            final List<CoreEffect> effects = pending.getKey ().cancel ();
            this.cleanup.addAll (effects);
            if (!effects.isEmpty ()) this.retainEffectRequirements (action.view);
        }
        this.finalizeReady (snapshot);
    }

    private void finalizeReady (final ControllerSnapshot snapshot)
    {
        for (final Gesture gesture: this.gestures)
        {
            if (gesture.finishRevision >= 0 || !gesture.cancelled && this.held.get (gesture.key) == gesture) continue;
            gesture.finishRevision = snapshot.revision ();
            this.held.replace (gesture.key, gesture, null);
            if (gesture.cancelled || gesture.used)
                for (final ControllerView view: gesture.receivers)
                {
                    final List<CoreEffect> effects = view.cancel (gesture.key.control, gesture.key.kind, gesture.binding.targets.get (view), snapshot);
                    this.cleanup.addAll (effects);
                    if (!effects.isEmpty ()) this.retainEffectRequirements (view);
                }
            if (gesture.automationCleanup)
            {
                final AutomationSnapshot automation = snapshot.bridge ().automation ();
                // Stopping a touch's automation write is cleanup, also required on cancellation.
                if (automation.available () && automation.stopOnTouchRelease () && automation.writingEnabled () && automation.projectIdentity ().equals (gesture.project))
                {
                    this.cleanup.add (new SetAutomationWriteEffect (gesture.project, false));
                    this.emittedSubscriptions.add (BridgeSubscription.AUTOMATION);
                }
            }
        }
        final var iterator = this.gestures.iterator ();
        while (iterator.hasNext ())
        {
            final Gesture gesture = iterator.next ();
            if (gesture.finishRevision < 0) continue;
            if (gesture.touchAdmitted && gesture.binding.target instanceof final InputTarget.Parameter parameter &&
                (snapshot.revision () <= gesture.finishRevision || snapshot.bridge ().parameters ().touchLeases ().contains (parameter.reference ()))) continue;
            if (gesture.binding.target instanceof InputTarget.Clip &&
                (snapshot.revision () <= gesture.finishRevision || snapshot.clipLaunchSessionTargets ().containsKey (gesture.key.control))) continue;
            // No resource was acquired, or a later shell sample confirms its lease was retired.
            iterator.remove ();
        }
    }

    public CoreResult decorate (final CompiledWorkspace current, final CoreResult result, final ControllerSnapshot snapshot)
    {
        final Set<BridgeSubscription> subscriptions = new LinkedHashSet<> (result.desiredBridgeSubscriptions ().domains ());
        final Set<ParameterBankId> banks = new LinkedHashSet<> (result.desiredParameterBanks ().banks ());
        subscriptions.addAll (this.emittedSubscriptions);
        banks.addAll (this.emittedBanks);
        this.emittedSubscriptions.clear ();
        this.emittedBanks.clear ();
        final Map<ControlId, ParameterTargetRef> touches = new LinkedHashMap<> ();
        final boolean awaitingCleanup = this.gestures.stream ().anyMatch (gesture -> gesture.finishRevision >= 0);
        for (final Gesture gesture: this.gestures)
            if (gesture.touchAdmitted && gesture.binding.target instanceof final InputTarget.Parameter parameter)
            {
                subscriptions.add (BridgeSubscription.PARAMETERS);
                if (gesture.finishRevision < 0) touches.put (gesture.key.control, parameter.reference ());
            }
        final List<CoreEffect> effects = new ArrayList<> (result.effects ());
        effects.addAll (this.cleanup);
        this.cleanup.clear ();
        return new CoreResult (result.desiredOutput (), result.desiredInputRoutes (), result.desiredBridgeSubscriptions ().withDomains (subscriptions), result.desiredClipBindings (), result.desiredControllerState (), result.desiredNoteRepeat (), result.desiredControllerActions (), new DesiredParameterBanks (banks), result.desiredParameterInteraction (), new DesiredParameterTouches (touches), result.executionRequirements ().merge (new CoreExecutionRequirements (awaitingCleanup)), effects);
    }

    private static Binding binding (final CompiledWorkspace current, final Key key, final Map<ControlId, ParameterSlot> slots, final ControllerSnapshot snapshot)
    {
        final var input = press (key);
        final List<ControllerView> receivers = current.receivers (input);
        final CompiledWorkspace.ActionOwner action = current.actionOwner (input);
        // Any button can be held for a shortcut, also one no view asked for.
        if (receivers.isEmpty () && action == null && key.kind != InputKind.BUTTON) return null;
        final List<ControllerView> owners = action != null ? List.of (action.view ()) : current.exclusiveOwners (input);
        final Map<ControllerView, InputTarget> targets = new LinkedHashMap<> ();
        final Set<ControllerView> participants = new LinkedHashSet<> (receivers);
        participants.addAll (owners);
        for (final ControllerView view: participants)
        {
            InputTarget target = view.inputTarget (key.control, key.kind, snapshot);
            if (target == null) continue;
            final ParameterSlot slot = slots.get (key.control);
            if (target instanceof InputTarget.Local && key.kind == InputKind.TOUCH && slot != null && view.parameterBindings ().containsKey (key.control))
            {
                final var parameter = snapshot.bridge ().parameters ().slots ().get (slot);
                if (parameter != null) target = new InputTarget.Parameter (parameter.target ());
            }
            targets.put (view, target);
        }
        if (owners.stream ().anyMatch (owner -> !targets.containsKey (owner))) return null;
        if (targets.isEmpty ()) return key.kind != InputKind.BUTTON ? null : new Binding (List.of (), List.of (), null, new InputTarget.Local (key.control), Map.of (), false, true, true);
        final ControllerView principal = owners.isEmpty () ? targets.keySet ().iterator ().next () : owners.get (0);
        final boolean parameterTouch = key.kind == InputKind.TOUCH && principal.parameterTouchControls (snapshot).contains (key.control);
        return new Binding (receivers.stream ().filter (targets::containsKey).toList (), owners, action, targets.get (principal), Map.copyOf (targets), parameterTouch, principal.touchAfterReset (), principal.stopAutomationOnTouchRelease ());
    }

    /** Core view input projection: a cancelled physical tail is no longer an active modifier.
     * Only input sets change; host values, target identities and the ingress snapshot stay intact.
     */
    ControllerSnapshot viewSnapshot (final ControllerSnapshot snapshot)
    {
        final Set<ControlId> suppressed = new LinkedHashSet<> ();
        for (final Key key: this.held.keySet ())
            if (this.current (key) == null) suppressed.add (key.control);
        if (suppressed.isEmpty ()) return snapshot;
        final Set<ControlId> pressed = new LinkedHashSet<> (snapshot.pressedControls ());
        final Set<ControlId> touched = new LinkedHashSet<> (snapshot.touchedControls ());
        pressed.removeAll (suppressed);
        touched.removeAll (suppressed);
        return inputSnapshot (snapshot, pressed, touched);
    }

    private static ControllerSnapshot inputSnapshot (final ControllerSnapshot snapshot, final Set<ControlId> pressed, final Set<ControlId> touched)
    {
        return new ControllerSnapshot (snapshot.revision (), snapshot.monotonicTimeNanos (), snapshot.capabilities (), snapshot.bridge (), snapshot.clipCatalog (), snapshot.armedClipTargets (), snapshot.clipLaunchSessionTargets (), snapshot.activeClipLaunchOwner (), pressed, touched);
    }

    /** Channel pressure describes a group: expose only pads still admitted to this receiver.
     * The host domains are unchanged; raw physical pressed state remains in the ingress snapshot.
     */
    private ControllerSnapshot groupInputSnapshot (final ControllerView view, final ControllerSnapshot snapshot)
    {
        final Set<ControlId> admitted = new LinkedHashSet<> ();
        for (final Gesture gesture: this.gestures)
            if (gesture.key.kind == InputKind.PAD && gesture.receivers.contains (view) && this.current (gesture.key) == gesture) admitted.add (gesture.key.control);
        return inputSnapshot (snapshot, admitted, this.viewSnapshot (snapshot).touchedControls ());
    }

    private Gesture current (final Key key)
    {
        final Gesture gesture = this.held.get (key);
        return gesture == null || gesture.cancelled ? null : gesture;
    }

    private void reconcileOnce (final ControllerView view, final ControllerSnapshot snapshot)
    {
        if (!this.reconciled.add (view)) return;
        if (!this.started.contains (view) && this.started.size () >= CAPACITY)
            throw new IllegalStateException ("Core view registry exceeds its capacity");
        if (this.started.add (view)) view.start (this.viewSnapshot (snapshot)); else view.reconcile (this.viewSnapshot (snapshot));
    }
    private void retainEffectRequirements (final ControllerView view) { this.emittedSubscriptions.addAll (view.bridgeSubscriptions ()); this.emittedBanks.addAll (view.parameterBanks ()); }
    private static List<ControllerView> intersection (final List<ControllerView> current, final List<ControllerView> original) { return original.stream ().filter (current::contains).toList (); }
    private static ControllerInputEvent press (final Key key) { return new ControllerInputEvent (0, 0, key.control, key.kind, InputPhase.BEGIN, 1); }
    private static Key companion (final CoreEvent event)
    {
        final ControlId control;
        final InputKind kind;
        if (event instanceof final ParameterMutationEvent mutation) { control = mutation.controlId (); kind = InputKind.TOUCH; }
        else if (event instanceof final ControllerInputEvent input)
        {
            control = input.controlId ();
            kind = switch (input.kind ()) { case RELATIVE, ABSOLUTE -> InputKind.TOUCH; case POLY_PRESSURE -> InputKind.PAD; default -> null; };
        }
        else return null;
        final Key key = kind == null ? null : new Key (control, kind);
        return key != null && CONTROLS.contains (key) ? key : null;
    }
    private static Edge edge (final CoreEvent event)
    {
        if (event instanceof final ControllerInputEvent input && input.kind ().isEdge ()) return new Edge (new Key (input.controlId (), input.kind ()), input.phase ());
        if (event instanceof final ButtonInputEvent input) return new Edge (new Key (input.controlId (), CONTROLS.contains (new Key (input.controlId (), InputKind.BUTTON)) ? InputKind.BUTTON : InputKind.PAD), input.pressed () ? InputPhase.BEGIN : InputPhase.END);
        if (event instanceof final TouchInputEvent input) return new Edge (new Key (input.controlId (), InputKind.TOUCH), input.touched () ? InputPhase.BEGIN : InputPhase.END);
        return null;
    }
    private static Set<Key> footprint ()
    {
        final Set<Key> keys = new LinkedHashSet<> ();
        for (final SurfaceArea area: SurfaceArea.values ()) for (final InputKind kind: area.inputKinds ()) if (kind.isEdge ()) for (final ControlId control: area.controls ()) keys.add (new Key (control, kind));
        return Set.copyOf (keys);
    }
    private record Key (ControlId control, InputKind kind) { }
    private record Edge (Key key, InputPhase phase) { }
    private record Binding (List<ControllerView> receivers, List<ControllerView> owners, CompiledWorkspace.ActionOwner action, InputTarget target, Map<ControllerView, InputTarget> targets, boolean parameterTouch, boolean touchAfterReset, boolean stopAutomation)
    {
        boolean sameOwner (final Binding other) { return other != null && this.owners.equals (other.owners) && Objects.equals (this.action, other.action); }
        boolean sameBinding (final Binding other) { return this.sameOwner (other) && this.target.equals (other.target) && this.parameterTouch == other.parameterTouch && this.targets.entrySet ().stream ().allMatch (entry -> !other.targets.containsKey (entry.getKey ()) || entry.getValue ().equals (other.targets.get (entry.getKey ()))); }
    }
    public static final class Dispatch
    {
        private final CoreEvent event;
        private List<ControllerView> receivers;
        private final Gesture gesture;
        private final Edge edge;
        private final boolean suppressed;
        private final List<CoreEffect> immediateEffects = new ArrayList<> ();
        private boolean delivered;
        private Dispatch (final CoreEvent event, final List<ControllerView> receivers, final Gesture gesture, final Edge edge, final boolean suppressed)
        { this.event = event; this.receivers = receivers; this.gesture = gesture; this.edge = edge; this.suppressed = suppressed; }
        public boolean suppressed () { return this.suppressed; }
        /** What this press does to the buttons held with it, even if its own action waits. */
        public List<CoreEffect> immediateEffects () { return List.copyOf (this.immediateEffects); }
    }
    private static final class Gesture
    {
        private final Key key;
        private final Binding binding;
        private final boolean coreOwned;
        private List<ControllerView> receivers;
        private CompiledWorkspace.ShortcutOwner shortcut;
        private boolean resetting;
        // A shortcut took this press over, so its release does nothing.
        private boolean used;
        private boolean cancelled;
        private boolean longDelivered;
        private boolean touchAdmitted;
        private boolean automationCleanup;
        private String project = "";
        private long finishRevision = -1;
        private Gesture (final Key key, final Binding binding, final boolean coreOwned) { this.key = key; this.binding = binding; this.coreOwned = coreOwned; this.receivers = binding.receivers; }
    }
    private static final class PendingAction
    {
        private final Key key;
        private final Binding binding;
        private final ControllerView view;
        private boolean cancelled;
        private PendingAction (final Key key, final Binding binding, final ControllerView view) { this.key = key; this.binding = binding; this.view = view; }
    }
}
