package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import javax.swing.JCheckBox;
import javax.swing.JTextField;
import org.junit.jupiter.api.Test;

class AutoPlayLimitTest {
  @Test
  void aTickedTimeWithoutANumberIsNoLimit() throws Exception {
    BottomToolbar toolbar = newInstallation();
    assertFalse(AutoPlayLimit.isSet(toolbar), "the engine would never play its move");

    toolbar.txtAutoPlayTime.setText("0");
    assertFalse(AutoPlayLimit.isSet(toolbar));

    toolbar.txtAutoPlayTime.setText("2");
    assertTrue(AutoPlayLimit.isSet(toolbar));

    toolbar.chkAutoPlayTime.setSelected(false);
    assertFalse(AutoPlayLimit.isSet(toolbar), "a number next to an empty box is not used");
  }

  @Test
  void visitsAreALimitToo() throws Exception {
    BottomToolbar toolbar = newInstallation();
    toolbar.chkAutoPlayFirstPlayouts.setSelected(true);
    toolbar.txtAutoPlayFirstPlayouts.setText("800");
    assertTrue(AutoPlayLimit.isSet(toolbar));

    toolbar = newInstallation();
    toolbar.chkAutoPlayPlayouts.setSelected(true);
    toolbar.txtAutoPlayPlayouts.setText("1 000");
    assertTrue(AutoPlayLimit.isSet(toolbar));
  }

  /** The time is ticked from the start and its field is empty. */
  private static BottomToolbar newInstallation() throws Exception {
    Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    BottomToolbar toolbar =
        (BottomToolbar) ((sun.misc.Unsafe) field.get(null)).allocateInstance(BottomToolbar.class);
    toolbar.chkAutoPlayTime = new JCheckBox("", true);
    toolbar.txtAutoPlayTime = new JTextField();
    toolbar.chkAutoPlayPlayouts = new JCheckBox();
    toolbar.txtAutoPlayPlayouts = new JTextField();
    toolbar.chkAutoPlayFirstPlayouts = new JCheckBox();
    toolbar.txtAutoPlayFirstPlayouts = new JTextField();
    return toolbar;
  }
}
