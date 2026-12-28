package featurecat.lizzie.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.ExtraMode;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.enginegame.EngineParticipantIdentity;
import featurecat.lizzie.gui.EngineData;
import featurecat.lizzie.gui.LizzieFrame;
import featurecat.lizzie.gui.Menu;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Saving the engine list while engines of it are running. */
class EngineCatalogRefreshTest {
  private final Config config = Lizzie.config;
  private final Leelaz primary = Lizzie.leelaz;
  private final Leelaz secondary = Lizzie.leelaz2;
  private final EngineManager manager = Lizzie.engineManager;
  private final LizzieFrame frame = Lizzie.frame;
  private final Menu menu = LizzieFrame.menu;
  private final featurecat.lizzie.gui.BottomToolbar toolbar = LizzieFrame.toolbar;
  private final featurecat.lizzie.gui.JFontMenu engineMenu = Menu.engineMenu;
  private final boolean empty = EngineManager.isEmpty;
  private final int engineNo = EngineManager.currentEngineNo;
  private final int engineNo2 = EngineManager.currentEngineNo2;

  @BeforeEach
  void install() throws Exception {
    java.lang.reflect.Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    unsafe.setAccessible(true);
    Lizzie.config = (Config) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(Config.class);
    Lizzie.config.extraMode = ExtraMode.Normal;
    Lizzie.config.uiConfig = new JSONObject();
    Lizzie.config.leelazConfig = new JSONObject();
    Lizzie.frame = null;
    LizzieFrame.menu = null;
    LizzieFrame.toolbar = null;
    Menu.engineMenu = null;
    EngineManager.isEmpty = false;
    EngineManager.currentEngineNo = 0;
    EngineManager.currentEngineNo2 = -1;
  }

  @AfterEach
  void restore() {
    Lizzie.config = config;
    Lizzie.setPrimaryEngine(primary);
    Lizzie.leelaz2 = secondary;
    Lizzie.engineManager = manager;
    Lizzie.frame = frame;
    LizzieFrame.menu = menu;
    LizzieFrame.toolbar = toolbar;
    Menu.engineMenu = engineMenu;
    EngineManager.isEmpty = empty;
    EngineManager.currentEngineNo = engineNo;
    EngineManager.currentEngineNo2 = engineNo2;
  }

  @Test
  void aDeletedEngineThatWasRunningIsStopped() throws Exception {
    RunningEngine main = new RunningEngine("main");
    RunningEngine preloaded = new RunningEngine("preloaded");
    Catalog catalog = new Catalog(List.of(main, preloaded));
    catalog.saved = entries("main");

    catalog.refreshEngineCatalog();

    assertEquals(1, catalog.engineList.size());
    assertSame(main, catalog.engineList.get(0));
    assertTrue(main.isStarted());
    assertFalse(preloaded.isStarted());
    assertEquals(List.of(), catalog.switched);
  }

  @Test
  void theSecondEngineStartsAnewWithItsNewCommand() throws Exception {
    Lizzie.config.extraMode = ExtraMode.Double_Engine;
    RunningEngine main = new RunningEngine("main");
    RunningEngine second = new RunningEngine("second");
    Catalog catalog = new Catalog(List.of(main, second));
    Lizzie.leelaz2 = second;
    EngineManager.currentEngineNo2 = 1;
    catalog.saved = entries("main", "second");
    catalog.saved.get(1).commands = "another command";

    catalog.refreshEngineCatalog();

    assertFalse(second.isStarted());
    assertEquals(List.of("1 false"), catalog.switched);
  }

  @Test
  void aRunningEngineKeepsTheSizeAndKomiItsProcessHas() throws Exception {
    RunningEngine main = new RunningEngine("main");
    main.width = 9;
    main.height = 9;
    main.komi = 5.5f;
    Catalog catalog = new Catalog(List.of(main));
    catalog.saved = entries("main");

    catalog.refreshEngineCatalog();

    assertEquals(9, main.width);
    assertEquals(9, main.height);
    assertEquals(5.5f, main.komi);
    assertEquals(19, main.oriWidth);
  }

  @Test
  void twoNamesForOneCommandAreTwoEnginesBeforeEitherWasStarted() throws Exception {
    ArrayList<EngineData> saved = entries("first", "second");
    saved.get(1).commands = "first";

    EngineManager started = new EngineManager(Lizzie.config, -1, false, saved, Leelaz::new);

    assertEquals(
        0, started.resolveEngineGameParticipant(new EngineParticipantIdentity("first", "first")));
    assertEquals(
        1, started.resolveEngineGameParticipant(new EngineParticipantIdentity("first", "second")));
  }

  @Test
  void shuttingDownAnEngineWhereNoneRunsDoesNothing() throws Exception {
    Catalog catalog = new Catalog(List.of(new RunningEngine("main")));
    EngineManager.currentEngineNo = -1;
    Lizzie.leelaz2 = null;

    catalog.killThisEngines();
    catalog.killThisEngines2();

    assertTrue(catalog.engineList.get(0).isStarted());
  }

  private static ArrayList<EngineData> entries(String... names) {
    ArrayList<EngineData> entries = new ArrayList<>();
    for (String name : names) {
      EngineData entry = new EngineData();
      entry.id = name;
      entry.name = name;
      entry.commands = name;
      entry.width = 19;
      entry.height = 19;
      entry.komi = 7.5f;
      entry.index = entries.size();
      entry.ip = "";
      entry.port = "";
      entry.userName = "";
      entry.gtpConfigurationProfile = new JSONObject();
      entries.add(entry);
    }
    return entries;
  }

  private static final class Catalog extends EngineManager {
    private ArrayList<EngineData> saved;
    private final List<String> switched = new ArrayList<>();

    private Catalog(List<Leelaz> engines) {
      super(new ArrayList<>(engines));
      Lizzie.engineManager = this;
      Lizzie.setPrimaryEngine(engines.get(0));
    }

    @Override
    protected ArrayList<EngineData> loadEngineCatalogSnapshot() {
      return saved;
    }

    @Override
    protected Leelaz createUnstartedEngine(EngineData entry) {
      try {
        RunningEngine engine = new RunningEngine(entry.name);
        engine.started = false;
        return engine;
      } catch (Exception failure) {
        throw new IllegalStateException(failure);
      }
    }

    @Override
    public boolean switchEngineIfAvailable(int index, boolean isMain) {
      switched.add(index + " " + isMain);
      return true;
    }
  }

  private static final class RunningEngine extends Leelaz {
    private RunningEngine(String name) throws Exception {
      super(name);
      savedEntryId = name;
      oriEngineCommand = name;
      oriEnginename = name;
      oriWidth = 19;
      oriHeight = 19;
      ip = "";
      port = "";
      userName = "";
      started = true;
      isLoaded = true;
    }

    @Override
    public String getEngineName(int index) {
      return oriEnginename;
    }

    @Override
    public void normalQuit() {
      started = false;
    }

    @Override
    public void notPondering() {}

    @Override
    public void clearBestMoves() {}
  }
}
