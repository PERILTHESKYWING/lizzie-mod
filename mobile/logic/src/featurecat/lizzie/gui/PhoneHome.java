package featurecat.lizzie.gui;

import featurecat.lizzie.analysis.remote.PhoneVault;
import featurecat.lizzie.study.StudyEngine;
import java.nio.file.Path;
import java.util.function.Supplier;

/** This is the phone, so there is no other one to serve. */
final class PhoneHome {
  PhoneHome(
      StudySettings settings,
      Supplier<StudyEngine> engine,
      Supplier<Path> games,
      PhoneVault vault) {}

  void begin() {}

  void close() {}
}
