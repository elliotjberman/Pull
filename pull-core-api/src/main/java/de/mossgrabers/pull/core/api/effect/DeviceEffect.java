// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.api.effect;

import de.mossgrabers.pull.core.api.DeviceLocation;

import java.util.Objects;

/**
 * One change to one device beside the selected one, or to the selected one itself. The shell looks
 * the device up when it applies the change and does nothing if the chain looks different by then.
 * Like every effect it is a request; only a later snapshot shows the result.
 */
public record DeviceEffect (DeviceLocation device, Change change) implements CoreEffect
{
    public DeviceEffect
    {
        Objects.requireNonNull (device, "device");
        Objects.requireNonNull (change, "change");
        if (device.index () < 0)
            throw new IllegalArgumentException ("a device change must name a device");
    }

    /** What to change. */
    public sealed interface Change permits Switch, SelectPage, EnterChain, Action { }

    /** Turn a property on or off. */
    public record Switch (Property property, boolean on) implements Change
    {
        public Switch { Objects.requireNonNull (property, "property"); }
    }

    /** Put another parameter page on the knobs. Only the selected device has one. */
    public record SelectPage (int page) implements Change { }

    /** Go to the first device of a chain inside the selected device. */
    public record EnterChain (String name) implements Change
    {
        public EnterChain { Objects.requireNonNull (name, "name"); }
    }

    public enum Property
    {
        ENABLED,
        EXPANDED,
        PARAMETERS_VISIBLE,
        /** Keep following this device when another one is selected. Only for the selected device. */
        PINNED,
        WINDOW_OPEN
    }

    public enum Action implements Change
    {
        SELECT,
        DUPLICATE,
        REMOVE,
        MOVE_LEFT,
        MOVE_RIGHT,
        /** Go to the device around the selected one. */
        SELECT_PARENT,
        /** Select the first layer of the selected device, unless it already has a selected one. */
        SELECT_LAYER
    }
}
