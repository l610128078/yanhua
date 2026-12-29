package cn.sky.bloom;

import java.util.Arrays;
import java.util.List;

/**
 * One adapter per virtual scene generation. The existing scene owner schedules
 * events, chooses artwork and advances particles/audio once. Publish its frame
 * to both projections, including after a view swap. Never advance Flight or
 * run a mix cursor from a view. Recreate on replay or a configuration change.
 */
final class FlightSharedScene {
  static final class Config {
    final int flower, density, coverage, field, observation;
    final int arrangement, cadence, color, preset, heightIndex, rangeIndex, elevationIndex;
    final long flowerMask;
    final int newYearMask;
    final boolean newYearEnabled, fullNewYear;
    final boolean fullCircle, ordinaryEnabled;
    final float targetRange, eyeHeight;
    final FlightArtBridge.CitySelection city;
    final FlightArtBridge.GiantSelection giant;
    final List<FlightArtBridge.Work> mixed;
    final FlightArtBridge.Work mainText, mainImage;

    private Config(int[] o, FlightArtBridge.Selection art) {
      flower=o[0];
      arrangement=Observation.value(o,1,1,3);
      cadence=Observation.value(o,4,1,3);
      color=art.colorIndex;
      preset=Presets.active(o)==null ? 0 : o[Presets.PRESET];
      heightIndex=o[11];
      rangeIndex=o[2];
      elevationIndex=Observation.value(o,14,0,4);
      flowerMask=flower==Flowers.CUSTOM ? Flowers.mask(o) : 0;
      // Keep the raw selection even when Show suppresses aerial playback.
      // Only the low 48 bits can feed the ordinary custom flower bag.
      newYearMask=NewYear.selection(o);
      fullNewYear=art.ordinaryAllowed && Presets.newYear(o);
      newYearEnabled=fullNewYear || (art.ordinaryAllowed && newYearMask!=0);
      ordinaryEnabled=art.ordinaryAllowed && !fullNewYear
          && (flower!=Flowers.CUSTOM || flowerMask!=0);
      density=Density.level(o);
      coverage=Observation.value(o,13,0,5);
      fullCircle=coverage>=3;
      field=Show.field(o);
      observation=Observation.mode(o);
      targetRange=Show.targetRange(o);
      eyeHeight=Observation.eye(o);
      giant=art.giant;
      city=art.city;
      mixed=art.mixedWorks();
      mainText=art.mainText();
      mainImage=art.mainImage();
    }
  }

  /** No per-view event copies, mutable Show shells or scheduler handles. */
  static final class Frame {
    final Config config;
    final FlightWorld.Snapshot world;
    final List<FlightWorld.Cue> events;

    private Frame(Config config, FlightWorld.Snapshot world) {
      this.config=config;
      this.world=world;
      events=world.activeCues;
    }
  }

  private final FlightWorld.Scene scene;
  private final Config config;
  // Only the owner uses this selection to resolve works on logical slots.
  final FlightArtBridge.Selection selection;
  private Frame last;

  FlightSharedScene(FlightWorld.Scene scene, int[] options, ArtCollection library) {
    if(scene==null || options==null || options.length<=11)
      throw new IllegalArgumentException("scene and legacy Show options required");
    this.scene=scene;
    // Preserve missing optional keys. Padding old arrays changes city defaults.
    int[] o=Arrays.copyOf(options,Math.min(options.length,GiantShow.SPARKS+1));
    if(o[0]!=Flowers.CUSTOM && (o[0]<0 || o[0]>=Flowers.names.length+Flowers.group.length))
      throw new IllegalArgumentException("unknown flower");
    if(o[2]<0 || o[2]>=Show.RANGE.length || o[11]<0 || o[11]>=Show.HEIGHT.length
        || (o.length>14 && (o[14]<0 || o[14]>3))
        || (o.length>15 && (o[15]<0 || o[15]>=Show.FIELD.length)))
      throw new IllegalArgumentException("invalid range, height or field");
    selection=FlightArtBridge.capture(library,o);
    config=new Config(o,selection);
  }

  /** Render-owner thread only. Pass the returned immutable value to readers.
   * A world may add cues at the same time, so cache by identity, not time. */
  Frame publish(FlightWorld.Snapshot snapshot) {
    if(snapshot==null || snapshot.scene!=scene
        || (last!=null && snapshot.elapsedUs<last.world.elapsedUs))
      throw new IllegalArgumentException("foreign or stale world snapshot");
    if(last==null || last.world!=snapshot) last=new Frame(config,snapshot);
    return last;
  }
}
