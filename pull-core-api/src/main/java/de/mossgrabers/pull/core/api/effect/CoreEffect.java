// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api.effect;

/**
 * A validated, one-shot action requested from the stable shell.
 */
public sealed interface CoreEffect permits SetDrumWindowPositionEffect, SetCurrentParameterValueEffect, SessionActionEffect, CopySessionClipEffect, CreateSessionClipEffect, SetSessionBankPositionEffect, SetApplicationLayoutEffect, ToggleApplicationPanelEffect, SetArrangerBooleanEffect, SetMixerBooleanEffect, CurrentTrackNavigationEffect, SetControllerBooleanSettingEffect, SetControllerIntegerSettingEffect, SetControllerModeSettingEffect, SetTransportSettingEffect, SetPreRollEffect, SetAutomationModeEffect, ResetAutomationOverridesEffect, CurrentTrackActionEffect, NavigateTrackParentEffect, SetCurrentTrackBooleanEffect, SetCurrentTrackMonitorEffect, ProjectHistoryEffect, SetParameterNormalizedValueEffect, AcquireParameterTouchEffect, SetParameterEnabledEffect, TapTempoEffect, SetDrumBankPositionEffect, ShowHostNotificationEffect, SetAutomationWriteEffect, AdjustParameterValueEffect, ConsumeControllerButtonEffect, NavigateProjectEffect, PressClipTargetEffect, ProjectFileActionEffect, ReleaseClipTargetsEffect, ResetParameterEffect, SelectDrumPadEffect, SelectSessionTrackEffect, SelectedTrackActionEffect, SendNoteInputMidiEffect, SetControllerMappingStorageEffect, SetDrumPadBooleanEffect, SetDrumPadValueEffect, SetNoteViewPreferenceEffect, SetParameterValueEffect, SetProjectEngineEffect, SetProjectTransportStateEffect, SetSelectedTrackBooleanEffect, SetSelectedTrackMonitorEffect, SetSelectedTrackColorEffect, SetSelectedTrackValueEffect, SetTransportStateEffect, SetTransportValueEffect, StopSessionBankEffect, StopSessionTrackEffect
{
    // Marker interface for API-owned effects
}
