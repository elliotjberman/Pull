// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.ui.page;

import de.mossgrabers.pull.core.api.ParameterAutomation;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.ui.PageStyle;
import de.mossgrabers.pull.core.ui.component.VerticalMeter;
import java.util.Objects;

/**
 * One knob, pan slider or volume fader of a page, as Bitwig reports it.
 *
 * @param label The name of a knob; faders and pan sliders name themselves
 * @param value From 0 to 1
 * @param modulatedValue From 0 to 1, or -1 without modulation
 * @param displayedValue The text of a knob or fader; a pan slider writes its own from the value
 */
public record MixerControl (int column, Kind kind, String label, double value, double modulatedValue, String displayedValue, boolean enabled, ParameterAutomation automation, RgbColor color, VerticalMeter.Stereo meter)
{
    public enum Kind { KNOB, PAN, VOLUME }

    public MixerControl
    {
        if (column < 0 || column >= PageStyle.COLUMNS) throw new IllegalArgumentException ("Mixer column outside display");
        Objects.requireNonNull (kind, "kind");
        Objects.requireNonNull (label, "label");
        Objects.requireNonNull (displayedValue, "displayedValue");
        Objects.requireNonNull (automation, "automation");
        Objects.requireNonNull (color, "color");
        Objects.requireNonNull (meter, "meter");
        if (kind == Kind.KNOB && label.isBlank ()) throw new IllegalArgumentException ("A knob needs a label");
        if (!(value >= 0 && value <= 1 && (modulatedValue == -1 || modulatedValue >= 0 && modulatedValue <= 1))) throw new IllegalArgumentException ("Mixer values must be normalized");
    }

    /** A knob without a meter. */
    public static MixerControl knob (final int column, final String label, final double value, final double modulatedValue, final String displayedValue, final boolean enabled, final ParameterAutomation automation, final RgbColor color)
    {
        return new MixerControl (column, Kind.KNOB, label, value, modulatedValue, displayedValue, enabled, automation, color, VerticalMeter.Stereo.SILENT);
    }
}
