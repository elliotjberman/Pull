// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.testing;

import de.mossgrabers.pull.core.api.ParameterAutomation;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.ui.component.VerticalMeter;
import de.mossgrabers.pull.core.ui.page.MixerControl;
import java.util.List;

/** The same observed values drive the renderer regression and the shared visual catalog. */
public final class MixerTextStressFixture
{
    public static final RgbColor ACCENT = new RgbColor (10, 80, 140);
    /** The left side holds its peak, the right side clipped. */
    public static final VerticalMeter.Stereo METER = new VerticalMeter.Stereo (new VerticalMeter.Reading (0.25, 0.5, false), new VerticalMeter.Reading (0.5, 0.75, true));

    private MixerTextStressFixture () { }

    public static List<MixerControl> controls ()
    {
        return List.of (
            new MixerControl (0, MixerControl.Kind.VOLUME, "", 0.5, -1, "+3.0 dB", true, ParameterAutomation.NONE, ACCENT, METER),
            new MixerControl (1, MixerControl.Kind.PAN, "", 0.75, -1, "23 R", true, ParameterAutomation.NONE, ACCENT, VerticalMeter.Stereo.SILENT),
            knob (2, "Very Long Project Macro Name", 0.6, "-123.456 dB"),
            knob (3, "Positive Decimal Decibels", 0.4, "+123.456 dB"),
            knob (4, "Very Long Frequency Parameter", 0.7, "+12345.678 kHz"),
            knob (5, "Very Long Millisecond Value", 0.3, "-9876.543 ms"),
            knob (6, "Fine Tune Hundredths", 0.8, "+100.000 ct"),
            knob (7, "Boolean Macro With Long Name", 1, "On"));
    }

    private static MixerControl knob (final int column, final String label, final double value, final String displayedValue)
    {
        return MixerControl.knob (column, label, value, -1, displayedValue, true, ParameterAutomation.NONE, ACCENT);
    }
}
