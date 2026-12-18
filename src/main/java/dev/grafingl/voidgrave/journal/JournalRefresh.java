package dev.grafingl.voidgrave.journal;

/** Bounded polling only while the journal screen is open (including a single-page journal). */
public final class JournalRefresh {
    private int ticks;
    public boolean due() {
        if (++ticks < 40) return false;
        reset();
        return true;
    }
    public void reset() { ticks = 0; }
}
