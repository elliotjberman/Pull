// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.shell.runtime;

import de.mossgrabers.bitwig.framework.daw.data.SlotImpl;
import de.mossgrabers.controller.ableton.push.workspace.SessionBankRegistry;
import de.mossgrabers.framework.controller.color.ColorEx;
import de.mossgrabers.framework.daw.data.ITrack;
import de.mossgrabers.framework.daw.data.IScene;
import de.mossgrabers.framework.daw.data.ISlot;
import de.mossgrabers.framework.daw.data.bank.IBank;
import de.mossgrabers.framework.daw.data.bank.ISceneBank;
import de.mossgrabers.framework.daw.data.bank.ISlotBank;
import de.mossgrabers.framework.daw.data.bank.ITrackBank;
import de.mossgrabers.pull.core.api.BankNavigationSnapshot;
import de.mossgrabers.pull.core.api.ClipLocation;
import de.mossgrabers.pull.core.api.SessionBankShape;
import de.mossgrabers.pull.core.api.SessionBankSnapshot;
import de.mossgrabers.pull.core.api.SessionClipWindowSnapshot;
import de.mossgrabers.pull.core.api.SessionSceneSnapshot;
import de.mossgrabers.pull.core.api.SessionSlotSnapshot;
import de.mossgrabers.pull.core.api.TrackSnapshot;
import de.mossgrabers.pull.core.api.effect.ClipEffect;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.effect.SceneEffect;
import de.mossgrabers.pull.core.api.effect.SetSessionBankPositionEffect;
import de.mossgrabers.pull.core.api.effect.StopSessionBankEffect;
import de.mossgrabers.pull.core.api.output.RgbColor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;


/**
 * What the active Session window shows, and changes to the clips and scenes in it. A clip or scene is
 * looked up when it is changed, so a window that scrolled or a scene that was added can never send the
 * change to another one.
 */
final class SessionBankHost
{
    private final SessionBankRegistry registry;
    private final Supplier<String> projectIdentity;
    private final Consumer<String> cleanupDiagnostic;
    /** The release each held launch still needs, and whether it was an alternative launch. */
    private final Map<CoreEffect, Boolean> launches = new LinkedHashMap<> ();

    private SessionBankSnapshot snapshot = SessionBankSnapshot.empty ();
    private TargetIdentity identity;
    private long generation;
    private PendingPosition pendingPosition;


    SessionBankHost (final SessionBankRegistry registry, final Supplier<String> projectIdentity, final Consumer<String> cleanupDiagnostic)
    {
        this.registry = Objects.requireNonNull (registry, "registry");
        this.projectIdentity = Objects.requireNonNull (projectIdentity, "projectIdentity");
        this.cleanupDiagnostic = Objects.requireNonNull (cleanupDiagnostic, "cleanupDiagnostic");
    }


    /** Sample the active eight-column Session window. */
    boolean refresh ()
    {
        return this.refresh (false);
    }


    /** Sample clips/scenes only when their separate subscription is requested. */
    boolean refresh (final boolean clipsRequested)
    {
        final TargetIdentity currentIdentity = this.captureIdentity ();
        if (this.pendingPosition != null && (!this.pendingPosition.projectIdentity ().equals (currentIdentity.projectIdentity ()) || !this.pendingPosition.shape ().equals (currentIdentity.shape ())))
            this.pendingPosition = null;
        if (!currentIdentity.equals (this.identity))
        {
            this.releaseOutstanding ();
            this.identity = currentIdentity;
            this.generation++;
        }

        final SessionBankSnapshot refreshed = this.captureSnapshot (currentIdentity, clipsRequested);
        if (refreshed.equals (this.snapshot))
            return false;
        this.snapshot = refreshed;
        return true;
    }


    SessionBankSnapshot snapshot ()
    {
        return this.snapshot;
    }


    void apply (final ClipEffect effect)
    {
        final ClipLocation clip = effect.clip ();
        final ISlot slot = this.slot (clip);
        if (effect.change () != ClipEffect.Action.RELEASE && (slot == null || !this.snapshot.clips ().aligned ()))
            return;
        switch (effect.change ())
        {
            case ClipEffect.Create (final int beats) ->
            {
                final ITrack track = this.track (clip.channelId ());
                if (!slot.hasContent ())
                    track.createClip (clip.scene () - track.getSlotBank ().getScrollPosition (), beats);
            }
            case ClipEffect.CopyFrom (final ClipLocation from) ->
            {
                final ISlot source = this.slot (from);
                if (source != null && source.hasContent ())
                    slot.paste (source);
            }
            case ClipEffect.Action.LAUNCH, ClipEffect.Action.LAUNCH_ALTERNATIVE ->
            {
                final boolean alternative = effect.change () == ClipEffect.Action.LAUNCH_ALTERNATIVE;
                slot.launch (true, alternative);
                this.launches.put (new ClipEffect (clip, ClipEffect.Action.RELEASE), Boolean.valueOf (alternative));
            }
            case ClipEffect.Action.RELEASE -> this.release (effect, slot == null ? null : alternative -> slot.launch (false, alternative));
            case ClipEffect.Action.SELECT -> slot.select ();
            case ClipEffect.Action.REMOVE -> slot.remove ();
            case ClipEffect.Action.RECORD -> slot.startRecording ();
            case ClipEffect.Action.BROWSE -> ((SlotImpl) slot).getSlot ().replaceInsertionPoint ().browse ();
        }
    }


    void apply (final SceneEffect effect)
    {
        final IScene scene = this.scene (effect);
        if (effect.action () != SceneEffect.Action.RELEASE && (scene == null || !this.snapshot.clips ().aligned ()))
            return;
        switch (effect.action ())
        {
            case LAUNCH, LAUNCH_ALTERNATIVE ->
            {
                final boolean alternative = effect.action () == SceneEffect.Action.LAUNCH_ALTERNATIVE;
                scene.launch (true, alternative);
                this.launches.put (new SceneEffect (effect.scene (), effect.sceneCount (), SceneEffect.Action.RELEASE), Boolean.valueOf (alternative));
            }
            case RELEASE -> this.release (effect, scene == null ? null : alternative -> scene.launch (false, alternative));
            case SELECT -> scene.select ();
            case REMOVE -> scene.remove ();
            case DUPLICATE -> scene.duplicate ();
        }
    }


    /** Each launch is released once. Without a target it is given up, never sent to what took its place. */
    private void release (final CoreEffect effect, final Consumer<Boolean> target)
    {
        final Boolean alternative = this.launches.remove (effect);
        if (alternative == null)
            return;
        if (target == null)
            this.cleanupDiagnostic.accept ("Session release unavailable: " + effect);
        else
            target.accept (alternative);
    }


    void apply (final SetSessionBankPositionEffect effect)
    {
        final ITrackBank bank = this.registry.getActiveBank ();
        if (this.pendingPosition != null || !this.isCurrent (effect.generation ()) || effect.trackPosition () >= bank.getItemCount () || effect.scenePosition () >= bank.getSceneBank ().getItemCount ())
            return;
        final PendingPosition pending = new PendingPosition (this.identity.projectIdentity (), this.identity.shape (), effect.trackPosition () < 0 ? this.identity.trackOffset () : effect.trackPosition (), effect.scenePosition () < 0 ? this.identity.sceneOffset () : effect.scenePosition ());
        try
        {
            if (effect.trackPosition () >= 0)
                bank.scrollTo (effect.trackPosition (), false);
            if (effect.scenePosition () >= 0)
                bank.getSceneBank ().scrollTo (effect.scenePosition (), false);
        }
        finally
        {
            this.pendingPosition = pending;
            this.generation++;
            this.snapshot = SessionBankSnapshot.empty ();
        }
    }


    void apply (final StopSessionBankEffect effect)
    {
        if (this.isCurrent (effect.generation ()))
            this.registry.getActiveBank ().stop (true);
    }


    /** Submit exact releases before rebinding; a void API return is not playback acknowledgement. */
    void releaseOutstanding ()
    {
        RuntimeException failure = null;
        for (final CoreEffect release: List.copyOf (this.launches.keySet ()))
        {
            try
            {
                if (release instanceof final ClipEffect clip)
                    this.apply (clip);
                else
                    this.apply ((SceneEffect) release);
            }
            catch (final RuntimeException exception)
            {
                if (failure == null)
                    failure = exception;
                else
                    failure.addSuppressed (exception);
            }
        }
        if (failure != null)
            throw failure;
    }


    /** Retire abandoned host requests even if best-effort release submission fails. */
    void invalidate ()
    {
        try
        {
            this.releaseOutstanding ();
        }
        finally
        {
            this.pendingPosition = null;
            this.identity = null;
            this.generation++;
            this.snapshot = SessionBankSnapshot.empty ();
        }
    }


    private boolean isCurrent (final long generation)
    {
        return generation == this.generation && this.captureIdentity ().equals (this.identity);
    }


    /** The slot at a location, or null if the window does not show it. A slot in a scene that does not exist yet has no position. */
    private ISlot slot (final ClipLocation location)
    {
        final ITrack track = this.sameScenes (location.sceneCount ()) ? this.track (location.channelId ()) : null;
        if (track == null)
            return null;
        final ISlotBank slots = track.getSlotBank ();
        final int row = location.scene () - slots.getScrollPosition ();
        if (row < 0 || row >= this.registry.getActiveShape ().scenes ())
            return null;
        final ISlot slot = slots.getItem (row);
        return slot.getPosition () == location.scene () || !slot.doesExist () && slot.getPosition () < 0 ? slot : null;
    }


    private IScene scene (final SceneEffect effect)
    {
        final ISceneBank scenes = this.registry.getActiveBank ().getSceneBank ();
        final int row = effect.scene () - scenes.getScrollPosition ();
        if (!this.sameScenes (effect.sceneCount ()) || row < 0 || row >= this.registry.getActiveShape ().scenes ())
            return null;
        final IScene scene = scenes.getItem (row);
        return scene.doesExist () && scene.getPosition () == effect.scene () ? scene : null;
    }


    private ITrack track (final String channelId)
    {
        for (int index = 0; index < this.registry.getActiveShape ().tracks (); index++)
        {
            final ITrack track = this.registry.getActiveBank ().getItem (index);
            if (track.doesExist () && channelId.equals (track.getChannelID ()))
                return track;
        }
        return null;
    }


    /** Scene positions only match while the project and its number of scenes are the same. */
    private boolean sameScenes (final int sceneCount)
    {
        return this.identity != null && this.identity.projectIdentity ().equals (this.projectIdentity.get ()) && sceneCount == this.registry.getActiveBank ().getSceneBank ().getItemCount ();
    }


    private SessionBankSnapshot captureSnapshot (final TargetIdentity currentIdentity, final boolean clipsRequested)
    {
        final ITrackBank bank = this.registry.getActiveBank ();
        final List<TrackSnapshot> tracks = new ArrayList<> (currentIdentity.shape ().tracks ());
        for (int index = 0; index < currentIdentity.shape ().tracks (); index++)
        {
            tracks.add (TrackSnapshots.capture (bank.getItem (index)));
        }
        final SessionClipWindowSnapshot clips = clipsRequested ? this.captureClips (currentIdentity, tracks) : SessionClipWindowSnapshot.empty ();
        return new SessionBankSnapshot (this.generation, currentIdentity.shape (), currentIdentity.trackOffset (), currentIdentity.sceneOffset (), tracks, clips);
    }


    private SessionClipWindowSnapshot captureClips (final TargetIdentity currentIdentity, final List<TrackSnapshot> tracks)
    {
        final ITrackBank bank = this.registry.getActiveBank ();
        final ISceneBank sceneBank = bank.getSceneBank ();
        final SessionBankShape shape = currentIdentity.shape ();
        final List<SessionSceneSnapshot> scenes = new ArrayList<> (shape.scenes ());
        boolean aligned = bank.getScrollPosition () >= 0 && sceneBank.getScrollPosition () >= 0;
        for (int row = 0; row < shape.scenes (); row++)
        {
            final IScene scene = sceneBank.getItem (row);
            if (!scene.doesExist ())
            {
                scenes.add (SessionSceneSnapshot.empty ());
                continue;
            }
            final int position = scene.getPosition ();
            aligned &= position == currentIdentity.sceneOffset () + row;
            if (position < 0)
                scenes.add (SessionSceneSnapshot.empty ());
            else
                scenes.add (new SessionSceneSnapshot (true, position, scene.getName (128), scene.isSelected (), toRgb (scene.getColor ())));
        }
        final List<SessionSlotSnapshot> slots = new ArrayList<> (shape.tracks () * shape.scenes ());
        for (int column = 0; column < shape.tracks (); column++)
        {
            final TrackSnapshot track = tracks.get (column);
            final ISlotBank slotBank = track.exists () ? bank.getItem (column).getSlotBank () : null;
            if (track.exists ())
                aligned &= track.position () == currentIdentity.trackOffset () + column && slotBank.getScrollPosition () == currentIdentity.sceneOffset ();
            for (int row = 0; row < shape.scenes (); row++)
            {
                final ISlot slot = slotBank == null ? null : slotBank.getItem (row);
                if (slot == null || !slot.doesExist ())
                {
                    slots.add (SessionSlotSnapshot.empty ());
                    continue;
                }
                final int position = slot.getPosition ();
                aligned &= position == currentIdentity.sceneOffset () + row;
                if (position < 0)
                    slots.add (SessionSlotSnapshot.empty ());
                else
                    slots.add (new SessionSlotSnapshot (true, position, slot.getName (128), slot.hasContent (), slot.isSelected (), slot.isMuted (), slot.isPlaying (), slot.isRecording (), slot.isPlayingQueued (), slot.isRecordingQueued (), slot.isStopQueued (), toRgb (slot.getColor ())));
            }
        }
        if (this.pendingPosition != null)
        {
            if (aligned && this.pendingPosition.trackOffset () == currentIdentity.trackOffset () && this.pendingPosition.sceneOffset () == currentIdentity.sceneOffset ())
                this.pendingPosition = null;
            else
                aligned = false;
        }
        return new SessionClipWindowSnapshot (shape, aligned, slots, scenes, captureNavigation (bank), captureNavigation (sceneBank));
    }


    private static BankNavigationSnapshot captureNavigation (final IBank<?> bank)
    {
        return new BankNavigationSnapshot (Math.max (0, bank.getItemCount ()), bank.canScrollBackwards (), bank.canScrollForwards (), bank.canScrollPageBackwards (), bank.canScrollPageForwards ());
    }


    private TargetIdentity captureIdentity ()
    {
        final SessionBankShape shape = this.registry.getActiveShape ();
        final ITrackBank bank = this.registry.getActiveBank ();
        final List<String> channelIds = new ArrayList<> (shape.tracks ());
        for (int index = 0; index < shape.tracks (); index++)
        {
            final ITrack track = bank.getItem (index);
            channelIds.add (track.doesExist () ? track.getChannelID () : "");
        }
        return new TargetIdentity (Objects.requireNonNullElse (this.projectIdentity.get (), ""), shape, Math.max (0, bank.getScrollPosition ()), Math.max (0, bank.getSceneBank ().getScrollPosition ()), channelIds);
    }


    static RgbColor toRgb (final ColorEx color)
    {
        final ColorEx checked = Objects.requireNonNullElse (color, ColorEx.BLACK);
        return RgbColor.ofNormalized (checked.getRed (), checked.getGreen (), checked.getBlue ());
    }


    private record PendingPosition (String projectIdentity, SessionBankShape shape, int trackOffset, int sceneOffset) { }


    private record TargetIdentity (String projectIdentity, SessionBankShape shape, int trackOffset, int sceneOffset, List<String> channelIds)
    {
        private TargetIdentity
        {
            shape = Objects.requireNonNull (shape, "shape");
            channelIds = List.copyOf (Objects.requireNonNull (channelIds, "channelIds"));
        }
    }
}
