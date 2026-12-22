// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.api;

import java.util.List;


/** Observed musical scale choices. Layouts alternate vertical and horizontal variants of one family. */
public record ScaleSettingsSnapshot (boolean available, List<String> scales, int scale, List<String> roots, int root, boolean chromatic, String range, List<String> layouts, int layout)
{
    public ScaleSettingsSnapshot
    {
        scales = List.copyOf (scales);
        roots = List.copyOf (roots);
        layouts = List.copyOf (layouts);
        if (scales.size () > 128 || available && (roots.size () != 12 || layouts.size () != 12 || !selects (scales, scale) || !selects (roots, root) || !selects (layouts, layout)))
            throw new IllegalArgumentException ("Invalid scale settings");
    }

    public static ScaleSettingsSnapshot empty () { return new ScaleSettingsSnapshot (false, List.of (), 0, List.of (), 0, false, "", List.of (), 0); }

    private static boolean selects (final List<String> names, final int index) { return index >= 0 && index < names.size (); }
}
