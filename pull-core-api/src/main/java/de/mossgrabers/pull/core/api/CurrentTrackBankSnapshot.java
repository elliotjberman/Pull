// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api;

import java.util.List;
import java.util.Objects;

/** Eight tracks from the current main/effect bank, and the main-parent cursor. */
public record CurrentTrackBankSnapshot (String bankId, int offset, List<CurrentTrackSnapshot> tracks, String cursorChannelId, boolean cursorPinned, boolean parentAvailable, BankNavigationSnapshot trackNavigation, BankNavigationSnapshot sceneNavigation, int sceneOffset)
{
    public static final int CAPACITY = 8;

    public CurrentTrackBankSnapshot
    {
        bankId = Objects.requireNonNull (bankId, "bankId");
        tracks = List.copyOf (Objects.requireNonNull (tracks, "tracks"));
        cursorChannelId = Objects.requireNonNull (cursorChannelId, "cursorChannelId");
        trackNavigation = Objects.requireNonNull (trackNavigation, "trackNavigation");
        sceneNavigation = Objects.requireNonNull (sceneNavigation, "sceneNavigation");
        if (offset < 0 || sceneOffset < 0)
            throw new IllegalArgumentException ("bank offsets cannot be negative");
        if (!tracks.isEmpty () && (tracks.size () != CAPACITY || bankId.isBlank ()))
            throw new IllegalArgumentException ("available current banks require exactly eight slots and an identity");
        if (tracks.isEmpty () && (!bankId.isEmpty () || offset != 0 || !cursorChannelId.isEmpty () || cursorPinned || parentAvailable || sceneOffset != 0 || !trackNavigation.equals (BankNavigationSnapshot.empty ()) || !sceneNavigation.equals (BankNavigationSnapshot.empty ())))
            throw new IllegalArgumentException ("unavailable current banks cannot contain state");
        if (parentAvailable && cursorChannelId.isBlank ())
            throw new IllegalArgumentException ("parent navigation requires an observed cursor");
    }

    /** Compatibility snapshot without navigation state. */
    public CurrentTrackBankSnapshot (final String bankId, final int offset, final List<CurrentTrackSnapshot> tracks, final String cursorChannelId, final boolean cursorPinned, final boolean parentAvailable)
    {
        this (bankId, offset, tracks, cursorChannelId, cursorPinned, parentAvailable, BankNavigationSnapshot.empty (), BankNavigationSnapshot.empty (), 0);
    }

    public static CurrentTrackBankSnapshot empty ()
    {
        return new CurrentTrackBankSnapshot ("", 0, List.of (), "", false, false);
    }
}
