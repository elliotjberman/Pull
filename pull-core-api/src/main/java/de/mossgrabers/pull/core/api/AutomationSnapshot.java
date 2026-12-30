// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api;

import java.util.Objects;


/**
 * Current project's unified Automation Write state and the user's touch-release preference.
 *
 * @param overrideActive True while any parameter in the project overrides its automation. The host
 *            does not say which one
 */
public record AutomationSnapshot (String projectIdentity, boolean writingEnabled, boolean stopOnTouchRelease, AutomationWriteMode mode, boolean overrideActive)
{
    private static final AutomationSnapshot EMPTY = new AutomationSnapshot ("", false, false);


    public AutomationSnapshot
    {
        projectIdentity = Objects.requireNonNull (projectIdentity, "projectIdentity");
        mode = Objects.requireNonNull (mode, "mode");
        if (projectIdentity.isBlank () && (writingEnabled || stopOnTouchRelease || overrideActive || mode != AutomationWriteMode.UNKNOWN))
            throw new IllegalArgumentException ("unavailable automation state must be empty");
    }


    public AutomationSnapshot (final String projectIdentity, final boolean writingEnabled, final boolean stopOnTouchRelease)
    {
        this (projectIdentity, writingEnabled, stopOnTouchRelease, AutomationWriteMode.UNKNOWN, false);
    }


    public boolean available ()
    {
        return !this.projectIdentity.isBlank ();
    }


    public static AutomationSnapshot empty ()
    {
        return EMPTY;
    }
}
