package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import javax.swing.JCheckBox;
import javax.swing.JTextField;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

class AutoPlayLimitTest {
  private BottomToolbar toolbar;

  @BeforeEach
  void toolbarAsItStarts() throws Exception {
    Field unsafe = Unsafe.class.getDeclaredField("theUnsafe");
    unsafe.setAccessible(true);
    toolbar = (BottomToolbar) ((Unsafe) unsafe.get(null)).allocateInstance(BottomToolbar.class);
    toolbar.chkAutoPlayTime = new JCheckBox("", true);
    toolbar.txtAutoPlayTime = new JTextField();
    toolbar.chkAutoPlayPlayouts = new JCheckBox();
    toolbar.txtAutoPlayPlayouts = new JTextField();
    toolbar.chkAutoPlayFirstPlayouts = new JCheckBox();
    toolbar.txtAutoPlayFirstPlayouts = new JTextField();
  }

  @Test
  void aTickedTimeWithoutANumberIsNoLimit() {
    AutoPlayLimit.ensure(toolbar, 8);

    assertTrue(toolbar.chkAutoPlayTime.isSelected());
    assertEquals("8", toolbar.txtAutoPlayTime.getText());
  }

  @Test
  void theLimitsThePlayerSetStay() {
    toolbar.chkAutoPlayTime.setSelected(false);
    toolbar.chkAutoPlayPlayouts.setSelected(true);
    toolbar.txtAutoPlayPlayouts.setText("500");

    AutoPlayLimit.ensure(toolbar, 8);

    assertFalse(toolbar.chkAutoPlayTime.isSelected());
    assertEquals("", toolbar.txtAutoPlayTime.getText());

    toolbar.chkAutoPlayTime.setSelected(true);
    toolbar.txtAutoPlayTime.setText("3");
    AutoPlayLimit.ensure(toolbar, 8);
    assertEquals("3", toolbar.txtAutoPlayTime.getText());
  }
}
