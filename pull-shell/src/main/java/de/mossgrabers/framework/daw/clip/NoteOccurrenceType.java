// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.framework.daw.clip;

/**
 * The different types of note occurrences.
 *
 * @author Jürgen Moßgraber
 */
public enum NoteOccurrenceType
{
    /** Always mode. */
    ALWAYS,
    /** On first mode. */
    FIRST,
    /** Never first mode. */
    NOT_FIRST,
    /** With previous mode. */
    PREV,
    /** Without previous mode. */
    NOT_PREV,
    /** With previous channel. */
    PREV_CHANNEL,
    /** Without previous channel. */
    NOT_PREV_CHANNEL,
    /** With previous key mode. */
    PREV_KEY,
    /** Without previous key mode. */
    NOT_PREV_KEY,
    /** Fill on mode. */
    FILL,
    /** Fill off mode. */
    NOT_FILL;


    /**
     * Lookup an note occurrence mode.
     *
     * @param value The value of the mode
     * @return The mode
     */
    public static NoteOccurrenceType lookup (final String value)
    {
        return NoteOccurrenceType.valueOf (value);
    }
}
