import java.lang.management.ManagementFactory;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;

/** Shared timing harness. All times are in nanoseconds (System.nanoTime). */
public final class Bench {
    public static final long SEED = 42L;
    private static final int WARMUP = 50;   // untimed calls so the JIT can settle
    private static final int TRIALS = 100;  // timed calls per operation

    /** Keeps results alive so the JIT cannot remove the work being timed. */
    public static volatile Object sink;

    public record Stats(int trials, double mean, long median, long min, long max, long p95) {
        static Stats of(long[] samples) {
            long[] s = samples.clone();
            Arrays.sort(s);
            double sum = 0;
            for (long v : s) sum += v;
            int p95 = (int) Math.min(s.length - 1, Math.ceil(s.length * 0.95) - 1);
            return new Stats(s.length, sum / s.length, s[s.length / 2], s[0], s[s.length - 1], s[p95]);
        }
    }

    public record Result(String label, int n, LinkedHashMap<String, Stats> stats, double allocKb) {}

    private Bench() {}

    // ---------- data ----------

    /** Same seed gives the same items. 70% perishable, expiry from 5 days ago to 365 days ahead. */
    public static List<BenchItem> generate(int n, long seed, String prefix) {
        Random r = new Random(seed);
        LocalDate today = LocalDate.now();
        String[] cats = {"Food Pack", "Medical Supply", "Rescue Gear"};
        List<BenchItem> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            boolean perishable = r.nextInt(100) < 70;
            LocalDate exp = perishable ? today.plusDays(r.nextInt(371) - 5) : null;
            list.add(new BenchItem(prefix + i, cats[i % 3], 1000 + r.nextInt(500), exp));
        }
        return list;
    }

    public static int[] parseSizes(String[] args) {
        if (args.length == 0) return new int[]{1_000, 10_000, 100_000};
        return Arrays.stream(args).mapToInt(Integer::parseInt).toArray();
    }

    // ---------- timing ----------

    private static long timerOverheadNs() {
        long best = Long.MAX_VALUE;
        for (int r = 0; r < 5; r++) {
            long t0 = System.nanoTime();
            long x = 0;
            for (int i = 0; i < 100_000; i++) x += System.nanoTime();
            long per = (System.nanoTime() - t0) / 100_000;
            sink = x;
            best = Math.min(best, per);
        }
        return best;
    }

    private static Stats measure(long overhead, Runnable op) {
        for (int i = 0; i < WARMUP; i++) op.run();
        long[] s = new long[TRIALS];
        for (int i = 0; i < TRIALS; i++) {
            long t0 = System.nanoTime();
            op.run();
            long t1 = System.nanoTime();
            s[i] = Math.max(0, t1 - t0 - overhead);
        }
        return Stats.of(s);
    }

    /** Bytes this thread has allocated so far. Includes temporary garbage such as ArrayList regrowth. */
    private static long allocatedBytes() {
        com.sun.management.ThreadMXBean mx = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        return mx.getThreadAllocatedBytes(Thread.currentThread().getId());
    }

    /** Small untimed run so the JIT has compiled the code paths before real measuring. */
    public static void warmUp(Supplier<Inventory> factory) {
        runAll(factory, 1_000);
    }

    public static Result runAll(Supplier<Inventory> factory, int n) {
        long overhead = timerOverheadNs();
        LinkedHashMap<String, Stats> out = new LinkedHashMap<>();

        // 1) Load N items, one addItem call at a time (fewer trials for big N: ordered insert is O(n))
        int loadTrials = n <= 1_000 ? 30 : n <= 10_000 ? 10 : 2;
        long[] loadNs = new long[loadTrials];
        for (int t = 0; t < loadTrials; t++) {
            List<BenchItem> data = generate(n, SEED, "Item-");
            Inventory fresh = factory.get();
            long t0 = System.nanoTime();
            for (BenchItem it : data) fresh.addItem(it);
            loadNs[t] = System.nanoTime() - t0;
            sink = fresh;
        }
        out.put("load all N items (total)", Stats.of(loadNs));

        // 2) Working inventory, plus bytes allocated while loading it (exact, via ThreadMXBean)
        List<BenchItem> data = generate(n, SEED, "Item-");
        long allocBefore = allocatedBytes();
        final Inventory inv = factory.get();
        for (BenchItem it : data) inv.addItem(it);
        double allocKb = (allocatedBytes() - allocBefore) / 1024.0;

        // 3) Operations
        Random r = new Random(SEED + 7);
        int calls = WARMUP + TRIALS;
        String[] names = new String[calls];
        for (int i = 0; i < calls; i++) names[i] = "item-" + r.nextInt(n); // lower case tests equalsIgnoreCase
        List<BenchItem> fresh = generate(calls, SEED + 1, "New-");

        int[] k = {0};
        out.put("findItem (random hit)", measure(overhead, () -> sink = inv.findItem(names[k[0]++])));
        k[0] = 0;
        out.put("addItem (1 item)", measure(overhead, () -> inv.addItem(fresh.get(k[0]++))));
        k[0] = 0;
        out.put("dispatchItem (by name)", measure(overhead, () -> sink = inv.dispatchItem(names[k[0]++], 1)));
        out.put("dispatchNextFifo", measure(overhead, () -> sink = inv.dispatchNextFifo(1)));
        out.put("getItemsFifo", measure(overhead, () -> sink = inv.getItemsFifo()));
        out.put("getExpiringSoon(7)", measure(overhead, () -> sink = inv.getExpiringSoon(7)));
        out.put("getExpiringSoon(30)", measure(overhead, () -> sink = inv.getExpiringSoon(30)));

        return new Result(inv.label(), n, out, allocKb);
    }

    // ---------- correctness ----------

    /** All versions must give identical orderings after identical operations. */
    public static void verifySame(List<Supplier<Inventory>> factories) {
        String ref = null, refLabel = null;
        for (Supplier<Inventory> f : factories) {
            Inventory inv = f.get();
            for (BenchItem it : generate(2_000, SEED, "Item-")) inv.addItem(it);
            for (int i = 0; i < 50; i++) inv.dispatchItem("item-" + (i * 7), 3);
            inv.dispatchNextFifo(2);
            for (BenchItem it : generate(50, SEED + 1, "New-")) inv.addItem(it);
            String sig = signature(inv.getItemsFifo()) + "|" + signature(inv.getExpiringSoon(7))
                    + "|" + signature(inv.getExpiringSoon(30));
            if (ref == null) {
                ref = sig;
                refLabel = inv.label();
            } else if (!ref.equals(sig)) {
                throw new IllegalStateException(inv.label() + " output differs from " + refLabel);
            }
        }
    }

    private static String signature(List<BenchItem> list) {
        StringBuilder sb = new StringBuilder();
        for (BenchItem i : list) sb.append(i.getName()).append(':').append(i.getQuantity()).append(',');
        return sb.toString();
    }

    // ---------- printing ----------

    public static void printDetail(Result r) {
        System.out.printf("%n=== %s | N = %,d | times in ns ===%n", r.label(), r.n());
        System.out.printf("%-26s %7s %16s %16s %14s %16s %16s%n",
                "Operation", "Trials", "Mean", "Median", "Min", "Max", "P95");
        for (Map.Entry<String, Stats> e : r.stats().entrySet()) {
            Stats s = e.getValue();
            System.out.printf("%-26s %7d %,16.0f %,16d %,14d %,16d %,16d%n",
                    e.getKey(), s.trials(), s.mean(), s.median(), s.min(), s.max(), s.p95());
        }
        System.out.printf("Memory allocated while loading: %,.0f KB%n", r.allocKb());
    }

    public static void printComparison(int n, List<Result> results, boolean useMedian) {
        System.out.printf("%n=== N = %,d | %s time in ns (lower is better) ===%n", n, useMedian ? "MEDIAN" : "MEAN");
        StringBuilder header = new StringBuilder(String.format("%-26s", "Operation"));
        for (Result r : results) header.append(String.format(" %16s", r.label()));
        header.append(String.format(" %10s", "Fastest"));
        System.out.println(header);

        for (String op : results.get(0).stats().keySet()) {
            StringBuilder row = new StringBuilder(String.format("%-26s", op));
            int best = 0;
            double bestVal = Double.MAX_VALUE;
            for (int i = 0; i < results.size(); i++) {
                Stats s = results.get(i).stats().get(op);
                double v = useMedian ? s.median() : s.mean();
                row.append(String.format(" %,16.0f", v));
                if (v < bestVal) { bestVal = v; best = i; }
            }
            row.append(String.format(" %10s", results.get(best).label()));
            System.out.println(row);
        }
        StringBuilder mem = new StringBuilder(String.format("%-26s", "load allocation (KB)"));
        int best = 0;
        for (int i = 0; i < results.size(); i++) {
            mem.append(String.format(" %,16.0f", results.get(i).allocKb()));
            if (results.get(i).allocKb() < results.get(best).allocKb()) best = i;
        }
        mem.append(String.format(" %10s", results.get(best).label()));
        System.out.println(mem);
    }
}
