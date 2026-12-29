// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.effect.SetLauncherClipRangeEffect;
import de.mossgrabers.pull.core.api.effect.ShowHostNotificationEffect;
import de.mossgrabers.pull.core.api.event.*;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.view.*;

import java.util.*;
import java.util.stream.IntStream;

import static de.mossgrabers.pull.core.view.SurfaceClaim.Kind.*;

/** Clip Length's top-left-first range editor. Its lights follow launcher observations only. */
final class ClipTimelineView implements ControllerView
{
    private static final ViewProfile PROFILE = ViewProfile.fixed ("clip-timeline", Set.of (
        new SurfaceClaim (SurfaceArea.GRID_UPPER, EXCLUSIVE_INPUT), new SurfaceClaim (SurfaceArea.GRID_LOWER, EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.GRID_UPPER, OUTPUT), new SurfaceClaim (SurfaceArea.GRID_LOWER, OUTPUT),
        new SurfaceClaim (SurfaceArea.SCENE_KEYS_UPPER, EXCLUSIVE_INPUT), new SurfaceClaim (SurfaceArea.SCENE_KEYS_LOWER, EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.SCENE_KEYS_UPPER, OUTPUT), new SurfaceClaim (SurfaceArea.SCENE_KEYS_LOWER, OUTPUT)), Set.of ());
    private static final Set<BridgeSubscription> SUBSCRIPTIONS = Set.of (BridgeSubscription.LAUNCHER_CLIP, BridgeSubscription.SELECTED_TRACK,
        BridgeSubscription.TRANSPORT, BridgeSubscription.CONTROLLER_LAYOUT);
    private static final List<ControlId> PADS = IntStream.range (0, 64).mapToObj (i -> PushControlIds.pad (57 - 8 * (i / 8) + i % 8)).toList ();
    private static final List<ControlId> SCENES = IntStream.rangeClosed (1, 8).mapToObj (i -> PushControlIds.button ("SCENE" + i)).toList ();
    private static final int [] PER_BAR = {1, 4, 16};
    private static final RgbColor OFF = new RgbColor (0, 0, 0);
    private static final RgbColor RESOLUTION = new RgbColor (110, 44, 0);
    private static final RgbColor SELECTED = new RgbColor (255, 84, 0);
    private static final RgbColor GREEN = new RgbColor (0, 255, 40);
    private static final RgbColor WHITE = new RgbColor (255, 255, 255);

    private int resolution;
    private int anchor = -1;
    private boolean extended;
    private Optional<LauncherClipSnapshot.Target> editing = Optional.empty ();
    private LauncherClipSnapshot previous = LauncherClipSnapshot.empty ();
    private enum Wrap { ALIGNED, COUNT_FIRST, POSITION_FIRST }

    private Wrap wrap = Wrap.ALIGNED;
    private boolean moving;

    @Override public String id () { return "clip-timeline"; }
    @Override public ViewProfile profile () { return PROFILE; }
    @Override public Set<BridgeSubscription> bridgeSubscriptions () { return SUBSCRIPTIONS; }

    @Override
    public void deactivate ()
    {
        this.editing = Optional.empty ();
        this.previous = LauncherClipSnapshot.empty ();
        this.moving = false;
        this.anchor = -1;
    }

    private double beatsPerPad (final ControllerSnapshot snapshot)
    {
        final var transport = snapshot.bridge ().transport ();
        return transport.available () ? 4.0 * transport.numerator () / transport.denominator () / PER_BAR[this.resolution] : 0;
    }

    private static LauncherClipSnapshot selected (final ControllerSnapshot snapshot)
    {
        final var bridge = snapshot.bridge ();
        final var track = bridge.selectedTrack ();
        final var clip = bridge.launcherClip ();
        if (!track.exists () || !track.canHoldAudio () || track.group () || clip.target ().isEmpty () ||
            !track.channelId ().equals (clip.target ().get ().channelId ()) || !DesiredNoteInputTranslation.silent ().equals (bridge.layout ().appliedNoteTranslation ()))
            return LauncherClipSnapshot.empty ();
        return clip;
    }

    @Override
    public void reconcile (final ControllerSnapshot snapshot)
    {
        final var clip = selected (snapshot);
        if (!clip.target ().equals (this.editing))
        {
            this.anchor = -1;
            this.editing = clip.target ();
        }
        final var transport = snapshot.bridge ().transport ();
        // A newly selected column can still show the preceding slot's progress. Wait for
        // movement under one coherent target and range, including on entry mid-loop.
        if (!transport.playing () || !transport.engineActive () || !snapshot.bridge ().selectedTrack ().clipPlaying () ||
            clip.progress ().isEmpty () || !clip.looped () || clip.playStart () != clip.loopStart () || clip.playStop () != clip.loopStart () + clip.loopLength ())
        {
            this.moving = false;
            this.previous = LauncherClipSnapshot.empty ();
            return;
        }
        if (!clip.target ().equals (this.previous.target ()) || clip.loopStart () != this.previous.loopStart () || clip.loopLength () != this.previous.loopLength ())
        {
            this.moving = false;
            this.wrap = Wrap.ALIGNED;
        }
        else
            this.observeMotion (this.previous.progress ().orElseThrow (), clip.progress ().orElseThrow ());
        this.previous = clip;
    }

    // The two host values are independent. The count can increment even before the
    // final position step. Keep drawing the reported step until the position wraps.
    private void observeMotion (final LauncherClipSnapshot.Progress before, final LauncherClipSnapshot.Progress now)
    {
        if (now.equals (before)) return;
        final int count = now.loops () - before.loops ();
        if (count < 0 || count > 1)
        {
            this.moving = false;
            this.wrap = Wrap.ALIGNED;
        }
        else if (now.step () < before.step ())
        {
            this.moving = count == 1 || this.wrap == Wrap.COUNT_FIRST;
            this.wrap = this.moving ? Wrap.ALIGNED : Wrap.POSITION_FIRST;
        }
        else if (count == 1 && this.wrap == Wrap.POSITION_FIRST)
        {
            this.moving = true;
            this.wrap = Wrap.ALIGNED;
        }
        else
        {
            if (now.step () > before.step ()) this.moving = true;
            if (count == 1) this.wrap = Wrap.COUNT_FIRST;
            else if (this.wrap == Wrap.POSITION_FIRST) this.wrap = Wrap.ALIGNED;
        }
    }

    @Override
    public InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot)
    {
        if (kind != InputKind.PAD)
            return ControllerView.super.inputTarget (control, kind, snapshot);
        final var clip = selected (snapshot);
        final double width = this.beatsPerPad (snapshot);
        if (clip.target ().isEmpty () || width <= 0)
            return null;
        return new InputTarget.Context (control, "launcher-clip", clip.target ().get ().generation () + "/" + width);
    }

    @Override
    public List<CoreEffect> cancel (final ControlId control, final InputKind kind, final InputTarget target, final ControllerSnapshot snapshot)
    {
        if (kind == InputKind.PAD) this.anchor = -1;
        return List.of ();
    }

    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        if (!(event instanceof final ControllerInputEvent input)) return List.of ();
        if (input.kind () == InputKind.BUTTON && input.phase () == InputPhase.BEGIN)
        {
            final int scene = SCENES.indexOf (input.controlId ());
            if (scene >= 0 && scene < PER_BAR.length)
            {
                this.resolution = scene;
                return List.of (new ShowHostNotificationEffect ("1/" + PER_BAR[scene]));
            }
        }
        if (input.kind () != InputKind.PAD) return List.of ();
        final int pad = PADS.indexOf (input.controlId ());
        final var clip = selected (snapshot);
        final double width = this.beatsPerPad (snapshot);
        if (pad < 0 || clip.target ().isEmpty () || width <= 0) return List.of ();
        if (input.phase () == InputPhase.BEGIN && this.anchor < 0)
        {
            this.anchor = pad;
            this.extended = false;
        }
        if (input.phase () != InputPhase.END || this.anchor < 0) return List.of ();
        final int first = Math.min (this.anchor, pad);
        final int length = Math.abs (this.anchor - pad) + 1;
        if (this.anchor == pad)
        {
            this.anchor = -1;
            if (this.extended) return List.of ();
        }
        else this.extended = true;
        return List.of (new SetLauncherClipRangeEffect (clip.target ().get (), first * width, length * width));
    }

    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final var clip = selected (snapshot);
        final double width = this.beatsPerPad (snapshot);
        final Map<ControlId, RgbColor> lights = new LinkedHashMap<> (96);
        for (int i = 0; i < 64; i++)
        {
            final boolean inLoop = width > 0 && clip.target ().isPresent () && i * width < clip.loopStart () + clip.loopLength () && (i + 1) * width > clip.loopStart ();
            lights.put (PADS.get (i), inLoop ? clip.color () : OFF);
        }
        if (this.moving && width > 0 && clip.equals (this.previous))
            markPlaying (lights, clip, width);
        for (int i = 0; i < SCENES.size (); i++)
            lights.put (SCENES.get (i), i == this.resolution ? SELECTED : i < PER_BAR.length ? RESOLUTION : OFF);
        return new ViewOutput (lights, Map.of ());
    }

    private static void markPlaying (final Map<ControlId, RgbColor> lights, final LauncherClipSnapshot clip, final double width)
    {
        // Test the whole 1/64 interval. A code crossing a pad boundary cannot identify
        // a pad. A code crossing just the midpoint can still show a solid play marker.
        final int step = clip.progress ().orElseThrow ().step ();
        final double start = (clip.loopStart () + clip.loopLength () * (step / 64.0)) / width;
        final double end = (clip.loopStart () + clip.loopLength () * ((step + 1) / 64.0)) / width;
        final int pad = (int) Math.floor (start);
        if (pad < 0 || pad >= PADS.size () || end > pad + 1 || end <= start) return;
        final var color = clip.color ();
        final RgbColor marker = color.green () > color.red () + 60 && color.green () > color.blue () + 60 ? WHITE : GREEN;
        // The second half returns to the clip color. A single step covering the
        // whole pad keeps the marker visible until the next pad.
        if (start < pad + 0.5)
            lights.put (PADS.get (pad), marker);
    }
}
