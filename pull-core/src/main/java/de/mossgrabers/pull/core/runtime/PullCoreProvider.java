// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.runtime;


import de.mossgrabers.pull.core.api.ControllerCore;
import de.mossgrabers.pull.core.api.CoreApi;
import de.mossgrabers.pull.core.api.CoreCapabilities;
import de.mossgrabers.pull.core.api.CoreDescriptor;
import de.mossgrabers.pull.core.api.CoreProvider;
import de.mossgrabers.pull.core.api.ShellCapabilities;

import java.util.Map;

/**
 * Production provider for Pull's reloadable controller behavior.
 */
public final class PullCoreProvider implements CoreProvider
{
    /** Checkpoint schema identifier. */
    public static final String STATE_SCHEMA = "pull.controller";

    /** Checkpoint schema version. */
    public static final int STATE_SCHEMA_VERSION = 6;

    private static final ShellCapabilities REQUIRED_CAPABILITIES = new ShellCapabilities (Map.ofEntries (
        Map.entry (CoreCapabilities.CONTROLLER_PAGES, Integer.valueOf (1)),
        Map.entry (CoreCapabilities.INPUT_DRUM_FILL, Integer.valueOf (1)),
        Map.entry (CoreCapabilities.SNAPSHOT_SELECTED_TRACK_CLIPS, Integer.valueOf (1)),
        Map.entry (CoreCapabilities.BINDING_CLIP_TARGET, Integer.valueOf (1)),
        Map.entry (CoreCapabilities.SNAPSHOT_CLIP_LAUNCH_SESSION, Integer.valueOf (1)),
        Map.entry (CoreCapabilities.EFFECT_CLIP_LAUNCH_HOLD, Integer.valueOf (4)),
        Map.entry (CoreCapabilities.OUTPUT_RGB_LIGHT, Integer.valueOf (7)),
        Map.entry (CoreCapabilities.OUTPUT_CONTROLLER_MAPPING, Integer.valueOf (4)),
        Map.entry (CoreCapabilities.OUTPUT_CONTROLLER_STATE, Integer.valueOf (4)),
        Map.entry (CoreCapabilities.EFFECT_NOTE_VIEW_PREFERENCE, Integer.valueOf (1)),
        Map.entry (CoreCapabilities.OUTPUT_NOTE_REPEAT, Integer.valueOf (1)),
        Map.entry (CoreCapabilities.OUTPUT_TOUCH_STRIP, Integer.valueOf (1)),
        Map.entry (CoreCapabilities.INPUT_CONTROLLER, Integer.valueOf (1)),
        Map.entry (CoreCapabilities.ROUTING_CONTROLLER_INPUT, Integer.valueOf (10)),
        Map.entry (CoreCapabilities.SNAPSHOT_CONTROLLER_BRIDGE, Integer.valueOf (18)),
        Map.entry (CoreCapabilities.EFFECT_LAUNCHER_CLIP_RANGE, Integer.valueOf (1)),
        Map.entry (CoreCapabilities.SUBSCRIPTION_CONTROLLER_BRIDGE, Integer.valueOf (1)),
        Map.entry (CoreCapabilities.EFFECT_TRANSPORT, Integer.valueOf (4)),
        Map.entry (CoreCapabilities.EFFECT_HOST_NOTIFICATION, Integer.valueOf (1)),
        Map.entry (CoreCapabilities.EFFECT_TRACK, Integer.valueOf (1)),
        Map.entry (CoreCapabilities.EFFECT_CURRENT_TRACK_BANK, Integer.valueOf (3)),
        Map.entry (CoreCapabilities.EFFECT_CONTROLLER_SETTINGS, Integer.valueOf (2)),
        Map.entry (CoreCapabilities.EFFECT_APPLICATION_UI, Integer.valueOf (1)),
        Map.entry (CoreCapabilities.EFFECT_SESSION_BANK, Integer.valueOf (5)),
        Map.entry (CoreCapabilities.EFFECT_CONTROLLER_BUTTON_CONSUMPTION, Integer.valueOf (5)),
        Map.entry (CoreCapabilities.EFFECT_DRUM_PAD, Integer.valueOf (2)),
        Map.entry (CoreCapabilities.EFFECT_NOTE_INPUT_MIDI, Integer.valueOf (2)),
        Map.entry (CoreCapabilities.SNAPSHOT_PARAMETER_TARGETS, Integer.valueOf (5)),
        Map.entry (CoreCapabilities.EFFECT_PARAMETER_TARGET, Integer.valueOf (4)),
        Map.entry (CoreCapabilities.SNAPSHOT_CONTROLLER_MAPPING_FEEDBACK, Integer.valueOf (4)),
        Map.entry (CoreCapabilities.EFFECT_CONTROLLER_MAPPING_STORAGE, Integer.valueOf (1)),
        Map.entry (CoreCapabilities.SNAPSHOT_MASTER, Integer.valueOf (1)),
        Map.entry (CoreCapabilities.EFFECT_MASTER, Integer.valueOf (3)),
        Map.entry (CoreCapabilities.OUTPUT_CONTROLLER_DISPLAY, Integer.valueOf (5)),
        Map.entry (CoreCapabilities.OUTPUT_PAD_GRID_OVERLAY, Integer.valueOf (1)),
        Map.entry (CoreCapabilities.OUTPUT_DISPLAY_OVERLAY, Integer.valueOf (1)),
        Map.entry (CoreCapabilities.RENDER_MIXER_CONTROLS, Integer.valueOf (1))));

    private static final CoreDescriptor DESCRIPTOR = new CoreDescriptor (CoreApi.VERSION, CoreBuildMetadata.load ().buildId (), STATE_SCHEMA, STATE_SCHEMA_VERSION, REQUIRED_CAPABILITIES);


    /** {@inheritDoc} */
    @Override
    public CoreDescriptor descriptor ()
    {
        return DESCRIPTOR;
    }


    /** {@inheritDoc} */
    @Override
    public ControllerCore create ()
    {
        try
        {
            return new PullControllerCore (de.mossgrabers.pull.core.runtime.curve.ControlReturnConfiguration.parse (
                de.mossgrabers.pull.core.runtime.curve.CoreConfigurationFile.read (de.mossgrabers.pull.core.runtime.curve.CoreConfigurationFile.defaultPath ())));
        }
        catch (final java.io.IOException | IllegalArgumentException failure)
        {
            final String warning = "Control return: invalid config.yaml; Custom uses Linear. " + failure.getMessage ();
            return new PullControllerCore (InterpolationCurve.LINEAR, warning.substring (0, Math.min (256, warning.length ())));
        }
    }
}
