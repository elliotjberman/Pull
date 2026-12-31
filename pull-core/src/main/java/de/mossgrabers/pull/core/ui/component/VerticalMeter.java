// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.ui.component;

import de.mossgrabers.pull.core.api.output.DisplayCommand;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.ui.PageStyle;
import java.util.List;

/** Bottom-up level meter with supplied geometry and optional threshold colors, a line at the recent peak and a cap once it clipped. */
public final class VerticalMeter
{
    public static final double LINE_HEIGHT = 2;
    public static final double CAP_HEIGHT = 4;
    public static final RgbColor CLIPPED = new RgbColor (255, 0, 0);

    public record Style (double width, double height) { }
    public record Band (double start, double end, RgbColor color) { }
    public record Stereo (Reading left, Reading right) { public static final Stereo SILENT = new Stereo (Reading.SILENT, Reading.SILENT); }

    /** The level now and the loudest recent one, both from 0 to 1. */
    public record Reading (double level, double peak, boolean clipped)
    {
        public static final Reading SILENT = new Reading (0, 0, false);

        public Reading
        {
            if (!(level >= 0 && level <= peak && peak <= 1)) throw new IllegalArgumentException ("Meter levels must be normalized and never above their peak");
        }
    }

    private VerticalMeter () { }

    public static void append (final List<DisplayCommand> commands, final double left, final double top, final Reading reading, final RgbColor accent, final RgbColor background, final Style style)
    {
        append (commands, left, top, reading, background, List.of (new Band (0, 1, accent)), style);
    }

    public static void append (final List<DisplayCommand> commands, final double left, final double top, final Reading reading, final RgbColor background, final List<Band> bands, final Style style)
    {
        commands.add (new DisplayCommand.Rectangle (left, top, style.width (), style.height (), background));
        for (final Band band: bands)
        {
            final double end = Math.min (reading.level (), band.end ());
            if (end > band.start ())
                commands.add (new DisplayCommand.Rectangle (left, top + style.height () * (1 - end), style.width (), style.height () * (end - band.start ()), band.color ()));
        }
        // Idle noise would leave a line at the bottom of every meter.
        if (reading.peak () * style.height () > 2 * LINE_HEIGHT)
            commands.add (new DisplayCommand.Rectangle (left, top + style.height () * (1 - reading.peak ()), style.width (), LINE_HEIGHT, PageStyle.WHITE));
        if (reading.clipped ())
            commands.add (new DisplayCommand.Rectangle (left, top, style.width (), CAP_HEIGHT, CLIPPED));
    }
}
