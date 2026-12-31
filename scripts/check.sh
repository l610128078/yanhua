#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
src=app/src/main/java/cn/sky/bloom
mkdir -p out/check
compiler=(javac)
if [[ -n "${ECJ_JAR:-}" ]]; then compiler=(java -jar "$ECJ_JAR" -17 -proc:none); fi
"${compiler[@]}" -encoding UTF-8 -d out/check "$src"/{PreviewAudioClock,FlightControls,FlightEffects,FlightReflection,FlightQuality,FlightArtBridge,FlightArtRuntime,FlightSharedScene,FlightCityTimeline,FlightProjectionFrame,FlightOrdinaryProgram,FlightDualView,FlightObserverView,FlightPictureInPicture,FlightDualViewBudget,FlightDualRecordingUi,FlightLandmarkMesh,FlightHudLayout,FlightRecordingUi,Flight,FlightWorld,FlightTimeline,FlightRecorderState,NewYear,GiantShow,Framing,LaunchNotice,ReleaseHistory,Subject,SparkArt,ArtCollection,ArtMix,ArtHold,MainArt,FieldAudio,GroundPlane,Foreground,Opening,Show,Flowers,Release,Mix,Presets,MicMix,Realism,FlowerInfo,Density,FlowerAudio,SettingHelp,UpdateNetwork,CityLayer,IntensityPreset,ViewControl,ScreenLayout,Quality,AudioTiming,Observation,GroundEffects,NearLayer,GroundShow,HorizonMask,SettingSections}.java tests/*.java
java -cp out/check cn.sky.bloom.FlightCheck
java -cp out/check cn.sky.bloom.FlightRuntimeCheck
java -cp out/check cn.sky.bloom.FlightWorldCheck
java -cp out/check cn.sky.bloom.FlightTimelineCheck
java -cp out/check cn.sky.bloom.FlightRecorderCheck
java -cp out/check cn.sky.bloom.RealityCheck
java -cp out/check cn.sky.bloom.ForegroundCheck
java -cp out/check cn.sky.bloom.SparkArtCheck
java -cp out/check cn.sky.bloom.SubjectCheck
java -cp out/check cn.sky.bloom.ReleaseHistoryCheck
java -cp out/check cn.sky.bloom.ArtMixCheck
java -cp out/check cn.sky.bloom.ArtHoldCheck
java -cp out/check cn.sky.bloom.MainArtCheck
java -cp out/check cn.sky.bloom.FramingCheck
java -cp out/check cn.sky.bloom.OpeningCheck
java -cp out/check cn.sky.bloom.OpeningGuideCheck
java -cp out/check cn.sky.bloom.Check
java -cp out/check cn.sky.bloom.DomeCheck
java -cp out/check cn.sky.bloom.Coverage360Check
java -cp out/check cn.sky.bloom.FieldCheck
java -cp out/check cn.sky.bloom.FlowersCheck
java -cp out/check cn.sky.bloom.ReleaseCheck
java -cp out/check cn.sky.bloom.PresetsCheck
java -cp out/check cn.sky.bloom.NewYearCheck
java -cp out/check cn.sky.bloom.SeriesCheck
java -cp out/check cn.sky.bloom.SalvoCheck
java -cp out/check cn.sky.bloom.RealismCheck
java -cp out/check cn.sky.bloom.FlowerInfoCheck
java -cp out/check cn.sky.bloom.DensityCheck
java -cp out/check cn.sky.bloom.FlowerAudioCheck
java -cp out/check cn.sky.bloom.FarVisibilityCheck
java -cp out/check cn.sky.bloom.SettingHelpCheck
java -cp out/check cn.sky.bloom.SettingSectionsCheck
java -cp out/check cn.sky.bloom.LaunchNoticeCheck
java -cp out/check cn.sky.bloom.UpdateNetworkCheck
java -cp out/check cn.sky.bloom.IntensityPresetCheck
java -cp out/check cn.sky.bloom.CityDensityCheck
java -cp out/check cn.sky.bloom.ViewControlCheck
java -cp out/check cn.sky.bloom.ScreenLayoutCheck
java -cp out/check cn.sky.bloom.QualityCheck
java -cp out/check cn.sky.bloom.TrailCheck
java -cp out/check cn.sky.bloom.AscentCheck
java -cp out/check cn.sky.bloom.TrailDensityCheck
java -cp out/check cn.sky.bloom.GiantShowCheck
java -cp out/check cn.sky.bloom.GiantMixCheck
java -cp out/check cn.sky.bloom.BottomDockCheck
java -cp out/check cn.sky.bloom.MidsummerCheck
java -cp out/check cn.sky.bloom.LandscapeCheck
java -cp out/check cn.sky.bloom.AudioSyncCheck
java -cp out/check cn.sky.bloom.ObservationCheck
java -cp out/check cn.sky.bloom.HorizonCheck
java -cp out/check cn.sky.bloom.CityScaleCheck
java -cp out/check cn.sky.bloom.TargetRangeCheck
java -cp out/check cn.sky.bloom.DownwardCheck
java -cp out/check cn.sky.bloom.CityAudioCheck
java -cp out/check cn.sky.bloom.GroundCheck
java -cp out/check cn.sky.bloom.GroundPlaneCheck

java -cp out/check cn.sky.bloom.FlightControlsCheck
java -cp out/check cn.sky.bloom.FlightEffectsCheck
java -cp out/check cn.sky.bloom.FlightQualityCheck
java -cp out/check cn.sky.bloom.FlightArtBridgeCheck
java -cp out/check cn.sky.bloom.FlightLandmarkMeshCheck
java -cp out/check cn.sky.bloom.FlightHudLayoutCheck
java -cp out/check cn.sky.bloom.FlightRecordingUiCheck

java -cp out/check cn.sky.bloom.FlightArtRuntimeCheck
java -cp out/check cn.sky.bloom.FlightMainSlotsCheck
java -cp out/check cn.sky.bloom.FlightSharedSceneCheck
java -cp out/check cn.sky.bloom.FlightDualViewCheck
java -cp out/check cn.sky.bloom.FlightObserverViewCheck
java -cp out/check cn.sky.bloom.FlightPictureInPictureCheck
java -cp out/check cn.sky.bloom.FlightDualViewBudgetCheck
java -cp out/check cn.sky.bloom.FlightDualRecordingUiCheck
java -cp out/check cn.sky.bloom.FlightCityTimelineCheck
java -cp out/check cn.sky.bloom.FlightProjectionFrameCheck
java -cp out/check cn.sky.bloom.FlightOrdinaryProgramCheck

java -cp out/check cn.sky.bloom.PreviewAudioClockCheck
