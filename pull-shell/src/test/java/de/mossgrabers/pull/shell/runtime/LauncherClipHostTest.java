// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.shell.runtime;

import com.bitwig.extension.callback.BooleanValueChangedCallback;
import com.bitwig.extension.controller.api.Clip;
import com.bitwig.extension.controller.api.ClipLauncherSlot;
import com.bitwig.extension.controller.api.Track;
import de.mossgrabers.framework.controller.color.ColorEx;
import de.mossgrabers.framework.daw.clip.INoteClip;
import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.SetLauncherClipRangeEffect;
import de.mossgrabers.pull.core.api.output.RgbColor;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class LauncherClipHostTest
{
    private static final TrackSnapshot AUDIO = new TrackSnapshot ("a", "Audio", 0, TrackType.AUDIO, true, true, false, false, true, true, false,
        TrackMonitorMode.OFF, false, false, false, false, true, new RgbColor (0, 135, 128));

    @Test
    void columnProgressRequiresTheExactPlayingSlotEvenWhenTheTrackIsPlaying ()
    {
        final var fixture = new Fixture ();
        final var host = fixture.host;
        assertTrue (host.sample (AUDIO).progress ().isEmpty ());
        fixture.values.put ("isPlaying", true);
        assertEquals (new LauncherClipSnapshot.Progress (0, 0), host.sample (AUDIO).progress ().orElseThrow ());
        fixture.values.put ("launcherClipProgress", 63.0 / 64);
        fixture.values.put ("launcherClipLoopCount", 3);
        assertEquals (new LauncherClipSnapshot.Progress (63, 3), host.sample (AUDIO).progress ().orElseThrow ());
        for (final double invalid: new double [] {Double.NaN, -1, 1, 0.1})
        {
            fixture.values.put ("launcherClipProgress", invalid);
            assertTrue (host.sample (AUDIO).progress ().isEmpty ());
        }
        fixture.values.put ("launcherClipProgress", 0.5);
        fixture.values.put ("isRecording", true);
        assertTrue (host.sample (AUDIO).progress ().isEmpty ());
        fixture.values.put ("isRecording", false);
        fixture.values.put ("isStopped", true);
        assertTrue (host.sample (AUDIO).progress ().isEmpty ());
        fixture.values.put ("isStopped", false);
        fixture.values.put ("channelId", "another");
        assertEquals (LauncherClipSnapshot.empty (), host.sample (AUDIO));
        fixture.values.put ("channelId", "a");
        fixture.values.put ("isGroup", true);
        assertEquals (LauncherClipSnapshot.empty (), host.sample (AUDIO));
    }

    @Test
    void changingSelectionOrDocumentAfterPreparationRevokesWritesAndNoRequestPredictsGeometry ()
    {
        final var f = new Fixture ();
        final var host = f.host;
        final var first = host.sample (AUDIO);
        final var edit = new LauncherClipHost.Range (new SetLauncherClipRangeEffect (first.target ().orElseThrow (), 2, 4));
        host.apply (edit, "other");
        f.values.put ("sceneIndex", 2);
        host.apply (edit, "a");
        f.values.put ("sceneIndex", 0);
        f.document = "other";
        host.apply (edit, "a");
        f.document = "project";
        f.observers.get ("isSelected").valueChanged (false);
        f.observers.get ("isSelected").valueChanged (true);
        host.apply (edit, "a");
        final var second = host.sample (AUDIO);
        assertNotEquals (first.target (), second.target ());
        host.apply (edit, "a");
        assertTrue (f.requests.isEmpty ());
        final var fresh = new LauncherClipHost.Range (new SetLauncherClipRangeEffect (second.target ().orElseThrow (), 2, 4));
        host.apply (fresh, "a");
        assertEquals (List.of ("setLoopStart[2.0]", "setLoopLength[4.0]", "setPlayRange[2.0, 6.0]"), f.requests);
        assertEquals (second, host.sample (AUDIO));
        f.values.put ("getLoopStart", 2.0);
        f.values.put ("getPlayStart", 2.0);
        f.values.put ("getLoopLength", 4.0);
        f.values.put ("getPlayEnd", 6.0);
        assertEquals (4, host.sample (AUDIO).loopLength ());
        assertEquals (LauncherClipSnapshot.empty (), host.sample (null));
        assertNotEquals (second.target (), host.sample (AUDIO).target ());
    }

    private static final class Fixture
    {
        final Map<String, Object> values = new HashMap<> ();
        final Map<String, BooleanValueChangedCallback> observers = new HashMap<> ();
        final List<String> requests = new ArrayList<> ();
        String document = "project";
        final LauncherClipHost host;

        Fixture ()
        {
            values.put ("channelId", "a");
            values.put ("sceneIndex", 0);
            values.put ("launcherClipProgress", 0.0);
            values.put ("launcherClipLoopCount", 0);
            values.put ("getLoopStart", 0.0);
            values.put ("getPlayStart", 0.0);
            values.put ("getLoopLength", 8.0);
            values.put ("getPlayEnd", 8.0);
            values.put ("getColor", ColorEx.BLUE);
            for (final var key: List.of ("isGroup", "isStopped", "isRecording", "isPinned", "isPlaying")) values.put (key, false);
            for (final var key: List.of ("isSelected", "hasContent", "doesExist", "isLoopEnabled")) values.put (key, true);
            this.host = new LauncherClipHost (proxy (INoteClip.class, ""), proxy (Clip.class, ""), () -> 1, () -> this.document);
        }

        private <T> T proxy (final Class<T> type, final String key)
        {
            return type.cast (Proxy.newProxyInstance (type.getClassLoader (), new Class<?> [] { type }, (self, method, args) -> {
                final String name = method.getName ();
                if (method.isAnnotationPresent (Deprecated.class)) throw new AssertionError (method);
                if ("markInterested".equals (name)) return null;
                if ("addValueObserver".equals (name)) { this.observers.put (key, (BooleanValueChangedCallback) args[0]); return null; }
                if ("get".equals (name)) return this.values.get (key);
                if ("getTrack".equals (name)) return proxy (Track.class, name);
                if ("clipLauncherSlot".equals (name)) return proxy (ClipLauncherSlot.class, name);
                if (name.startsWith ("set")) { this.requests.add (name + Arrays.toString (args)); return null; }
                if (!this.values.containsKey (name)) throw new AssertionError (method);
                return type == INoteClip.class ? this.values.get (name) : proxy (method.getReturnType (), name);
            }));
        }
    }
}
