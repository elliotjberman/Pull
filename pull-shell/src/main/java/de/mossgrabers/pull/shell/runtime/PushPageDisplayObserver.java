// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.shell.runtime;

import de.mossgrabers.controller.ableton.push.controller.PushControlSurface;
import de.mossgrabers.framework.daw.IModel;
import de.mossgrabers.pull.core.api.*;

/** Copies only the active installed page's bounded state; never invokes its drawing or input. */
final class PushPageDisplayObserver
{
    private final PushEditingPageObserver editing = new PushEditingPageObserver ();

    ControllerPageDisplaySnapshot capture (final PushControlSurface surface, final IModel model, final String noteOwner)
    {
        final var mode = surface.getModeManager ().getActiveID ();
        final ControllerPageDisplayState state = mode == null ? new ControllerPageDisplayState.Empty () : switch (mode)
        {
            case BROWSER, FIXED, REPEAT_NOTE, ADD_TRACK -> PushOptionPageObserver.capture (surface, model);
            case DEVICE_LAYER_DETAILS, TRACK_DETAILS, CROSSFADER -> PushDevicePageObserver.capture (surface, model);
            case CLIP, NOTE, REC_ARM, GROOVE -> this.editing.capture (surface, model);
            default -> new ControllerPageDisplayState.Empty ();
        };
        return new ControllerPageDisplaySnapshot (mode == null ? "" : mode.name (), state instanceof final EditingPageState.Note note ? note.withParameterOwner (noteOwner) : state);
    }
}
