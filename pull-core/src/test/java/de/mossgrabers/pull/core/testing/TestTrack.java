// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.testing;

import de.mossgrabers.pull.core.api.BankNavigationSnapshot;
import de.mossgrabers.pull.core.api.CurrentTrackBankSnapshot;
import de.mossgrabers.pull.core.api.TrackMeterSnapshot;
import de.mossgrabers.pull.core.api.TrackMonitorMode;
import de.mossgrabers.pull.core.api.TrackSnapshot;
import de.mossgrabers.pull.core.api.TrackType;
import de.mossgrabers.pull.core.api.output.RgbColor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;


/** Describes tracks for tests: an active instrument track unless told otherwise. */
public final class TestTrack
{
    private final String channelId;
    private String name;
    private long generation;
    private int position;
    private TrackType type = TrackType.INSTRUMENT;
    private boolean selected;
    private boolean expanded;
    private boolean notes = true;
    private boolean audio;
    private boolean active = true;
    private boolean armed;
    private TrackMonitorMode monitorMode = TrackMonitorMode.OFF;
    private boolean monitoring;
    private boolean muted;
    private boolean soloed;
    private boolean playing;
    private RgbColor color = new RgbColor (100, 50, 25);


    private TestTrack (final String channelId)
    {
        this.channelId = channelId;
        this.name = channelId;
    }


    public static TestTrack track (final String channelId) { return new TestTrack (channelId); }

    public TestTrack name (final String value) { this.name = value; return this; }
    public TestTrack generation (final long value) { this.generation = value; return this; }
    public TestTrack position (final int value) { this.position = value; return this; }
    public TestTrack type (final TrackType value) { this.type = value; return this; }
    public TestTrack selected (final boolean value) { this.selected = value; return this; }
    public TestTrack expanded (final boolean value) { this.expanded = value; return this; }
    public TestTrack holds (final boolean canHoldNotes, final boolean canHoldAudio) { this.notes = canHoldNotes; this.audio = canHoldAudio; return this; }
    public TestTrack active (final boolean value) { this.active = value; return this; }
    public TestTrack armed (final boolean value) { this.armed = value; return this; }
    public TestTrack monitor (final TrackMonitorMode mode, final boolean audible) { this.monitorMode = mode; this.monitoring = audible; return this; }
    public TestTrack muted (final boolean value) { this.muted = value; return this; }
    public TestTrack soloed (final boolean value) { this.soloed = value; return this; }
    public TestTrack playing (final boolean value) { this.playing = value; return this; }
    public TestTrack color (final RgbColor value) { this.color = value; return this; }


    public TrackSnapshot build ()
    {
        return new TrackSnapshot (this.generation, this.channelId, this.name, this.position, this.type, true, this.selected, this.expanded, this.notes, this.audio, this.active, this.armed, this.monitorMode, this.monitoring, this.muted, this.soloed, false, this.playing, this.color);
    }


    /** Eight silent slots, the given tracks first. */
    public static CurrentTrackBankSnapshot bank (final long generation, final String bankId, final int offset, final List<TrackSnapshot> tracks, final String cursor, final boolean pinned, final long parentGeneration, final boolean parentAvailable)
    {
        return bank (generation, bankId, offset, tracks, Collections.nCopies (CurrentTrackBankSnapshot.CAPACITY, TrackMeterSnapshot.silent ()), cursor, pinned, parentGeneration, parentAvailable);
    }


    /** Eight slots with the given levels, the given tracks first. */
    public static CurrentTrackBankSnapshot bank (final long generation, final String bankId, final int offset, final List<TrackSnapshot> tracks, final List<TrackMeterSnapshot> meters, final String cursor, final boolean pinned, final long parentGeneration, final boolean parentAvailable)
    {
        final List<TrackSnapshot> slots = new ArrayList<> (tracks);
        while (slots.size () < CurrentTrackBankSnapshot.CAPACITY)
            slots.add (TrackSnapshot.empty ());
        return new CurrentTrackBankSnapshot (generation, bankId, offset, slots, meters, cursor, pinned, parentGeneration, parentAvailable, BankNavigationSnapshot.empty (), BankNavigationSnapshot.empty (), 0, 0);
    }
}
