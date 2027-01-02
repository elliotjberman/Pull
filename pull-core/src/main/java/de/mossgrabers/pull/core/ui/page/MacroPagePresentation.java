// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.ui.page;

import de.mossgrabers.pull.core.api.ParameterAutomation;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.ui.PageStyle;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Available macro labels and normalized read-back values, with no live parameter identities. */
public record MacroPagePresentation (List<Control> controls)
{
    public MacroPagePresentation
    {
        controls = List.copyOf (controls);
        if (controls.size () > PageStyle.COLUMNS || controls.stream ().map (Control::column).distinct ().count () != controls.size ())
            throw new IllegalArgumentException ("Macro columns must be unique and bounded");
    }

    public enum Widget { RING, TOGGLE_ON, TOGGLE_OFF }

    /** @param trackColor The color of the track this macro controls, when it is known */
    public record Control (int column, String label, String displayedValue, double value, Widget widget, boolean touched, ParameterAutomation automation, Optional<RgbColor> trackColor)
    {
        public Control
        {
            if (column < 0 || column >= PageStyle.COLUMNS) throw new IllegalArgumentException ("Macro column outside display");
            Objects.requireNonNull (label, "label");
            Objects.requireNonNull (displayedValue, "displayedValue");
            Objects.requireNonNull (widget, "widget");
            Objects.requireNonNull (automation, "automation");
            Objects.requireNonNull (trackColor, "trackColor");
            if (!Double.isFinite (value) || value < 0 || value > 1) throw new IllegalArgumentException ("Macro value must be normalized");
        }
    }
}
