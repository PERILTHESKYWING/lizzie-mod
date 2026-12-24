package featurecat.lizzie.gui;

import featurecat.lizzie.ask.AskAi;
import java.awt.Component;
import java.io.IOException;
import java.util.Optional;

/** The language model that "Ask why" talks to, when the player has set one up. */
interface AskModels {
  /** A model whose reply can be broken off. */
  interface Talk extends AskAi.Model {
    /** Ends a reply that is still coming. */
    void stop();
  }

  /** The model as it is set up now; not for the event thread. */
  Optional<Talk> connect() throws IOException;

  /** Lets the player set one up; true when they did. */
  boolean setUp(Component parent);
}
