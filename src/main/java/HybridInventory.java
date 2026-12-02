import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * VERSION 3: hybrid. The ArrayList stays the main store (display, CSV saving,
 * name lookup). The queue holds the same objects and only answers
 * ordering questions (FIFO view, expiry alerts, next dispatch).
 */
public class HybridInventory implements Inventory {
    private final List<BenchItem> items = new ArrayList<>();
    private final ExpiryQueue queue = new ExpiryQueue();

    @Override public String label() { return "Hybrid"; }

    @Override
    public void addItem(BenchItem item) {
        items.add(item);      // O(1)
        queue.enqueue(item);  // ordered insert
    }

    @Override
    public Optional<BenchItem> findItem(String itemName) {
        return items.stream()
                .filter(i -> i.getName().equalsIgnoreCase(itemName))
                .findFirst();
    }

    @Override
    public boolean dispatchItem(String itemName, int amount) {
        Optional<BenchItem> found = findItem(itemName);
        return found.isPresent() && found.get().dispatch(amount);
    }

    @Override
    public boolean dispatchNextFifo(int amount) {
        BenchItem head = queue.peek();
        return head != null && head.dispatch(amount);
    }

    @Override
    public List<BenchItem> getItemsFifo() {
        List<BenchItem> result = new ArrayList<>(queue.size());
        for (BenchItem item : queue) result.add(item);
        return result;
    }

    @Override
    public List<BenchItem> getExpiringSoon(int daysThreshold) {
        LocalDate cutoff = LocalDate.now().plusDays(daysThreshold);
        List<BenchItem> result = new ArrayList<>();
        for (BenchItem item : queue) {
            if (!item.isPerishable() || item.getExpirationDate().isAfter(cutoff)) break;
            result.add(item);
        }
        return result;
    }

    @Override public int size() { return items.size(); }

    public List<BenchItem> getItems() { return items; }

    public static void main(String[] args) {
        Supplier<Inventory> factory = HybridInventory::new;
        Bench.warmUp(factory);
        for (int n : Bench.parseSizes(args)) {
            Bench.printDetail(Bench.runAll(factory, n));
        }
    }
}
