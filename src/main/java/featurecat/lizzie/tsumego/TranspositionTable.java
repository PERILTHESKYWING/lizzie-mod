package featurecat.lizzie.tsumego;

/**
 * Fixed-size hash table of proof and disproof numbers. Two slots per bucket; a new entry replaces
 * the one of the two that took less search.
 */
final class TranspositionTable {
  private final long[] keys;
  private final int[] pn;
  private final int[] dn;
  private final int[] work;
  private final int[] epochs;
  private final int mask;
  private int epoch = 1;

  /**
   * @param log2Buckets the table holds {@code 2 << log2Buckets} entries
   */
  TranspositionTable(int log2Buckets) {
    int buckets = 1 << log2Buckets;
    keys = new long[buckets * 2];
    pn = new int[buckets * 2];
    dn = new int[buckets * 2];
    work = new int[buckets * 2];
    epochs = new int[buckets * 2];
    mask = buckets - 1;
  }

  private int bucket(long key) {
    return (int) (SearchBoard.mix(key) & mask) * 2;
  }

  static final long MISSING = Long.MIN_VALUE;

  static long pack(int p, int d) {
    return ((long) p << 32) | (d & 0xFFFFFFFFL);
  }

  static int pn(long packed) {
    return (int) (packed >> 32);
  }

  static int dn(long packed) {
    return (int) packed;
  }

  /** Returns {@link #pack packed} (pn, dn), or {@link #MISSING}. Key 0 is never stored. */
  long get(long key) {
    if (key == 0) {
      return MISSING;
    }
    int b = bucket(key);
    if (keys[b] == key) {
      return pack(pn[b], dn[b]);
    }
    if (keys[b + 1] == key) {
      return pack(pn[b + 1], dn[b + 1]);
    }
    return MISSING;
  }

  /** Nodes searched below the entry so far, 0 when missing. */
  int work(long key) {
    if (key == 0) {
      return 0;
    }
    int b = bucket(key);
    if (keys[b] == key) {
      return work[b];
    }
    if (keys[b + 1] == key) {
      return work[b + 1];
    }
    return 0;
  }

  int count() {
    int n = 0;
    for (long k : keys) {
      if (k != 0) {
        n++;
      }
    }
    return n;
  }

  /** Starts a new search: entries stored from now on are told apart from older ones. */
  void nextEpoch() {
    epoch++;
  }

  /** True when {@code key} is stored and was last written before the current {@link #nextEpoch}. */
  boolean older(long key) {
    if (key == 0) {
      return false;
    }
    int b = bucket(key);
    if (keys[b] == key) {
      return epochs[b] != epoch;
    }
    if (keys[b + 1] == key) {
      return epochs[b + 1] != epoch;
    }
    return false;
  }

  void clear() {
    java.util.Arrays.fill(keys, 0);
  }

  void put(long key, int p, int d, long addedWork) {
    if (key == 0) {
      return;
    }
    int b = bucket(key);
    int slot;
    if (keys[b] == key) {
      slot = b;
    } else if (keys[b + 1] == key) {
      slot = b + 1;
    } else if (keys[b] == 0) {
      slot = b;
    } else if (keys[b + 1] == 0) {
      slot = b + 1;
    } else {
      // Keep the entry that took more search; never drop the new one, the caller relies on it.
      slot = work[b] <= work[b + 1] ? b : b + 1;
    }
    long w = keys[slot] == key ? work[slot] + addedWork : addedWork;
    keys[slot] = key;
    pn[slot] = p;
    dn[slot] = d;
    work[slot] = (int) Math.min(Integer.MAX_VALUE, w);
    epochs[slot] = epoch;
  }
}
