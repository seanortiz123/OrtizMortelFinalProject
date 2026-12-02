import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Runs all three versions on identical data and prints one comparison table per size.
 * Usage: javac *.java && java BenchmarkMain [sizes...]   (default: 1000 10000 100000)
 */
public class BenchmarkMain {
    public static void main(String[] args) {
        List<Supplier<Inventory>> versions = List.of(
                ArrayListInventory::new,
                QueueInventory::new,
                HybridInventory::new);

        Bench.verifySame(versions);
        System.out.println("Correctness check passed: all versions return identical FIFO and expiry results.");

        System.out.println("Warming up the JVM...");
        for (Supplier<Inventory> v : versions) Bench.warmUp(v);

        for (int n : Bench.parseSizes(args)) {
            System.out.printf("%nRunning N = %,d (the linked versions load slowly at large N)...%n", n);
            List<Bench.Result> results = new ArrayList<>();
            for (Supplier<Inventory> v : versions) results.add(Bench.runAll(v, n));

            Bench.printComparison(n, results, true);
            Bench.printComparison(n, results, false);
        }
    }
}
