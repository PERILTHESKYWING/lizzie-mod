package featurecat.lizzie.phone;

/** A place on the internet where notes for others can be left. */
@FunctionalInterface
interface Meeting {
  /** Leaves a note for whoever listens to {@code topic}; may be called from any thread. */
  void leave(String topic, byte[] note);

  /** Who picks up the notes for this computer. */
  @FunctionalInterface
  interface Guest {
    /**
     * @param at where the note lay, and where an answer finds its writer
     */
    void take(Meeting at, byte[] note);
  }
}
