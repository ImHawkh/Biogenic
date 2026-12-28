package biogenic;

/** Limits how much passes per period and remembers how much passed during the last second. */
public final class FlowMeter {
    private static final int SECOND = 20;

    private long period = -1;
    private int usedInPeriod;
    private long second = -1;
    private long usedInSecond;
    private long usedLastSecond;

    public int left(long time, int limit, int periodTicks) {
        long current = time / periodTicks;
        if (current != period) {
            period = current;
            usedInPeriod = 0;
        }
        return Math.max(0, limit - usedInPeriod);
    }

    /** Has to follow a call of {@link #left} in the same tick. */
    public void use(long time, int amount) {
        usedInPeriod += amount;
        turn(time);
        usedInSecond += amount;
    }

    private void turn(long time) {
        long current = time / SECOND;
        if (current != second) {
            usedLastSecond = current == second + 1 ? usedInSecond : 0;
            usedInSecond = 0;
            second = current;
        }
    }

    public long perSecond(long time) {
        turn(time);
        return usedLastSecond;
    }
}
