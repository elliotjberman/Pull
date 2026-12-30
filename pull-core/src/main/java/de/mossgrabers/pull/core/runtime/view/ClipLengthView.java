// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.BridgeSubscription;
import de.mossgrabers.pull.core.api.ControlId;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.LauncherClipSnapshot;
import de.mossgrabers.pull.core.api.PushControlIds;
import de.mossgrabers.pull.core.api.TransportSnapshot;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.effect.RestoreLauncherClipRangeEffect;
import de.mossgrabers.pull.core.api.effect.SetLauncherClipRangeEffect;
import de.mossgrabers.pull.core.api.effect.ShowHostNotificationEffect;
import de.mossgrabers.pull.core.api.event.ControllerInputEvent;
import de.mossgrabers.pull.core.api.event.CoreEvent;
import de.mossgrabers.pull.core.api.event.InputKind;
import de.mossgrabers.pull.core.api.event.InputPhase;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.view.ControllerView;
import de.mossgrabers.pull.core.view.InputTarget;
import de.mossgrabers.pull.core.view.SurfaceArea;
import de.mossgrabers.pull.core.view.SurfaceClaim;
import de.mossgrabers.pull.core.view.ViewOutput;
import de.mossgrabers.pull.core.view.ViewProfile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;


/**
 * Loop range of the selected track's launcher clip on the full grid, with the part now playing.
 * Pads run from the top left; the upper scene keys choose whether one covers a bar, a beat or a
 * sixteenth. With Shift, a pad loops its part only until it is released, and playback goes on where
 * the clip would have been.
 */
public final class ClipLengthView implements ControllerView
{
    /** The pads in playing order. */
    private static final List<ControlId> PADS = IntStream.range (0, 64).mapToObj (pad -> PushControlIds.pad ((7 - pad / 8) * 8 + pad % 8 + 1)).toList ();
    private static final List<ControlId> SCENES = IntStream.rangeClosed (1, 8).mapToObj (scene -> PushControlIds.button ("SCENE" + scene)).toList ();
    private static final ControlId SHIFT = PushControlIds.button ("SHIFT");
    /** How many pads make up a bar, for each of the first scene keys. */
    private static final List<Integer> PADS_PER_BAR = List.of (Integer.valueOf (1), Integer.valueOf (4), Integer.valueOf (16));
    /** Bitwig reports progress in this many steps. */
    private static final int PROGRESS_STEPS = 64;
    private static final int NONE = -1;

    private static final RgbColor OFF = new RgbColor (0, 0, 0);
    private static final RgbColor GREEN = new RgbColor (0, 89, 0);
    private static final RgbColor RESOLUTION = new RgbColor (89, 29, 0);
    private static final RgbColor RESOLUTION_SELECTED = new RgbColor (255, 84, 0);

    private static final Set<BridgeSubscription> SUBSCRIPTIONS = Set.of (BridgeSubscription.LAUNCHER_CLIP, BridgeSubscription.TRANSPORT);
    private static final ViewProfile PROFILE = ViewProfile.fixed ("full",
        Stream.concat (Stream.of (new SurfaceClaim (SurfaceArea.SHIFT_MODIFIER, SurfaceClaim.Kind.OBSERVE_INPUT)),
            Stream.of (SurfaceArea.GRID_UPPER, SurfaceArea.GRID_LOWER, SurfaceArea.SCENE_KEYS_UPPER, SurfaceArea.SCENE_KEYS_LOWER)
                .flatMap (area -> Stream.of (new SurfaceClaim (area, SurfaceClaim.Kind.EXCLUSIVE_INPUT), new SurfaceClaim (area, SurfaceClaim.Kind.OUTPUT))))
            .collect (Collectors.toUnmodifiableSet ()),
        Set.of ());

    private int resolution;
    /** The first pad held, which stays one end of every range chosen until it is released. */
    private int anchor = NONE;
    private boolean anchorUsed;
    /** The pad whose part loops until it is released. */
    private int looped = NONE;


    @Override
    public String id ()
    {
        return "clip-length";
    }


    @Override
    public ViewProfile profile ()
    {
        return PROFILE;
    }


    @Override
    public Set<BridgeSubscription> bridgeSubscriptions ()
    {
        return SUBSCRIPTIONS;
    }


    @Override
    public InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot)
    {
        if (!PADS.contains (control))
            return ControllerView.super.inputTarget (control, kind, snapshot);
        final LauncherClipSnapshot clip = snapshot.bridge ().launcherClip ();
        return clip.exists () && snapshot.bridge ().transport ().available () ? new InputTarget.Context (control, "launcher-clip", clip.channelId () + "/" + clip.sceneIndex ()) : null;
    }


    @Override
    public List<CoreEffect> cancel (final ControlId control, final InputKind kind, final InputTarget target, final ControllerSnapshot snapshot)
    {
        if (kind != InputKind.PAD)
            return List.of ();
        final int pad = PADS.indexOf (control);
        if (pad == this.anchor)
            this.releaseAnchor ();
        return pad == this.looped ? this.releaseLoop () : List.of ();
    }


    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        if (!(event instanceof final ControllerInputEvent input))
            return List.of ();
        if (input.kind () == InputKind.BUTTON && input.phase () == InputPhase.BEGIN)
            return this.selectResolution (SCENES.indexOf (input.controlId ()));
        if (input.kind () != InputKind.PAD)
            return List.of ();
        final int pad = PADS.indexOf (input.controlId ());
        return switch (input.phase ())
        {
            case BEGIN -> this.pressPad (pad, snapshot);
            case END -> pad == this.looped ? this.releaseLoop () : this.releasePad (pad, snapshot);
            default -> List.of ();
        };
    }


    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final Map<ControlId, RgbColor> lights = new LinkedHashMap<> ();
        for (int scene = 0; scene < SCENES.size (); scene++)
            lights.put (SCENES.get (scene), scene >= PADS_PER_BAR.size () ? OFF : scene == this.resolution ? RESOLUTION_SELECTED : RESOLUTION);
        for (final ControlId pad: PADS)
            lights.put (pad, OFF);

        final LauncherClipSnapshot clip = snapshot.bridge ().launcherClip ();
        final TransportSnapshot transport = snapshot.bridge ().transport ();
        if (!clip.exists () || !transport.available ())
            return new ViewOutput (lights, Map.of ());

        final double quartersPerPad = this.quartersPerPad (transport);
        final int end = (int) Math.ceil (Math.min (PADS.size () * quartersPerPad, clip.loopStart () + clip.loopLength ()) / quartersPerPad);
        for (int pad = (int) (Math.max (0, clip.loopStart ()) / quartersPerPad); pad < end; pad++)
            lights.put (PADS.get (pad), clip.color ());

        final double playing = transport.playing () ? playPosition (clip) / quartersPerPad : NONE;
        if (playing >= 0 && playing < PADS.size () && (playing % 1 < 0.5 || !this.pulses (clip, quartersPerPad)))
            lights.put (PADS.get ((int) playing), GREEN);
        return new ViewOutput (lights, Map.of ());
    }


    /**
     * Whether the playing pad is green for the first half of its bar or beat only. A sixteenth is too
     * short for that, and in a long clip a progress step can skip half a pad.
     */
    private boolean pulses (final LauncherClipSnapshot clip, final double quartersPerPad)
    {
        return this.resolution < PADS_PER_BAR.size () - 1 && progressLength (clip) / PROGRESS_STEPS <= quartersPerPad / 2;
    }


    private List<CoreEffect> selectResolution (final int scene)
    {
        if (scene < 0 || scene >= PADS_PER_BAR.size ())
            return List.of ();
        this.resolution = scene;
        return List.of (new ShowHostNotificationEffect ("1/" + PADS_PER_BAR.get (scene)));
    }


    private List<CoreEffect> pressPad (final int pad, final ControllerSnapshot snapshot)
    {
        if (this.anchor != NONE)
            return List.of ();
        if (!snapshot.pressedControls ().contains (SHIFT))
        {
            if (this.looped == NONE)
                this.anchor = pad;
            return List.of ();
        }
        final LauncherClipSnapshot clip = snapshot.bridge ().launcherClip ();
        if (!clip.playing () || !clip.loopEnabled () || !snapshot.bridge ().transport ().playing ())
            return List.of ();
        this.looped = pad;
        return this.setRange (pad, 1, true, snapshot);
    }


    /** Releasing another pad sets the range up to it; the first pad alone sets a range of one pad. */
    private List<CoreEffect> releasePad (final int pad, final ControllerSnapshot snapshot)
    {
        if (this.anchor == NONE)
            return List.of ();
        final int first = Math.min (this.anchor, pad);
        final int count = Math.max (this.anchor, pad) - first + 1;
        if (pad != this.anchor)
            this.anchorUsed = true;
        else
        {
            final boolean used = this.anchorUsed;
            this.releaseAnchor ();
            if (used)
                return List.of ();
        }
        return this.setRange (first, count, false, snapshot);
    }


    private List<CoreEffect> setRange (final int first, final int count, final boolean temporary, final ControllerSnapshot snapshot)
    {
        final LauncherClipSnapshot clip = snapshot.bridge ().launcherClip ();
        final double quartersPerPad = this.quartersPerPad (snapshot.bridge ().transport ());
        return List.of (new SetLauncherClipRangeEffect (clip.channelId (), clip.sceneIndex (), first * quartersPerPad, count * quartersPerPad, temporary));
    }


    private List<CoreEffect> releaseLoop ()
    {
        this.looped = NONE;
        return List.of (new RestoreLauncherClipRangeEffect ());
    }


    private void releaseAnchor ()
    {
        this.anchor = NONE;
        this.anchorUsed = false;
    }


    private double quartersPerPad (final TransportSnapshot transport)
    {
        return 4.0 * transport.numerator () / transport.denominator () / PADS_PER_BAR.get (this.resolution).intValue ();
    }


    /** Where the clip plays, in quarter notes from its start, or a negative value while that is unknown. */
    private static double playPosition (final LauncherClipSnapshot clip)
    {
        if (!clip.playing ())
            return NONE;
        final double position = progressStart (clip) + clip.progress () * progressLength (clip);
        if (!clip.loopEnabled ())
            return position;
        // Progress is rounded down, which can put a repeat just before the loop.
        if (clip.loopCount () > 0)
            return Math.max (position, clip.loopStart ());
        // A clip that starts inside its loop reports no progress until its first steps are played.
        return position < clip.playStart () ? NONE : position;
    }


    /** Bitwig measures from the play start if it lies before the loop, on every repeat. */
    private static double progressStart (final LauncherClipSnapshot clip)
    {
        return clip.loopEnabled () ? Math.min (clip.playStart (), clip.loopStart ()) : clip.playStart ();
    }


    private static double progressLength (final LauncherClipSnapshot clip)
    {
        return (clip.loopEnabled () ? clip.loopStart () + clip.loopLength () : clip.playStop ()) - progressStart (clip);
    }
}
