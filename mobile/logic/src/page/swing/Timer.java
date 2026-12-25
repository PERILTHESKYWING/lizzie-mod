package page.swing;

import java.util.ArrayList;
import java.util.List;
import org.teavm.jso.browser.Window;
import page.awt.event.ActionEvent;
import page.awt.event.ActionListener;

public class Timer {
  private final List<ActionListener> actions = new ArrayList<>();
  private int delay;
  private int first;
  private boolean repeats = true;
  private boolean running;
  private int waiting;

  public Timer(int delay, ActionListener action) {
    this.delay = delay;
    first = delay;
    if (action != null) actions.add(action);
  }

  public void addActionListener(ActionListener action) {
    actions.add(action);
  }

  public void setRepeats(boolean repeats) {
    this.repeats = repeats;
  }

  public void setInitialDelay(int millis) {
    first = millis;
  }

  public void setDelay(int millis) {
    delay = millis;
  }

  public boolean isRunning() {
    return running;
  }

  public void start() {
    if (running) return;
    running = true;
    waiting = Window.setTimeout(this::ring, first);
  }

  public void stop() {
    if (!running) return;
    running = false;
    Window.clearTimeout(waiting);
  }

  public void restart() {
    stop();
    start();
  }

  private void ring() {
    if (repeats) waiting = Window.setTimeout(this::ring, delay);
    else running = false;
    ActionEvent event = new ActionEvent(this);
    for (ActionListener action : List.copyOf(actions)) action.actionPerformed(event);
  }
}
