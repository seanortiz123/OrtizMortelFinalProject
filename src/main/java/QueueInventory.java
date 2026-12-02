import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/** VERSION 2: full migration. The expiry-ordered linked queue is the only store. */
public class QueueInventory implements Inventory {
    private final ExpiryQueue queue = new ExpiryQueue();

    @Override public String label() { return "Queue"; }

    @Override
    public void addItem(BenchItem item) {
        queue.enqueue(item); // ordered insert
    }

    @Override
    public Optional<BenchItem> findItem(String itemName) {
        for (BenchItem item : queue) {          // no random access, so walk the nodes
            if (item.getName().equalsIgnoreCase(itemName)) return Optional.of(item);
        }
        return Optional.empty();
    }

    @Override
    public boolean dispatchItem(String itemName, int amount) {
        Optional<BenchItem> found = findItem(itemName);
        return found.isPresent() && found.get().dispatch(amount);
    }

    @Override
    public boolean dispatchNextFifo(int amount) {
        BenchItem head = queue.peek();           // O(1), already in order
        return head != null && head.dispatch(amount);
    }

    @Override
    public List<BenchItem> getItemsFifo() {
        List<BenchItem> result = new ArrayList<>(queue.size());
        for (BenchItem item : queue) result.add(item); // O(n), no sort
        return result;
    }

    @Override
    public List<BenchItem> getExpiringSoon(int daysThreshold) {
        LocalDate cutoff = LocalDate.now().plusDays(daysThreshold);
        List<BenchItem> result = new ArrayList<>();
        for (BenchItem item : queue) {
            if (!item.isPerishable() || item.getExpirationDate().isAfter(cutoff)) break; // early exit
            result.add(item);
        }
        return result;
    }

    @Override public int size() { return queue.size(); }

    public static void main(String[] args) {
        Supplier<Inventory> factory = QueueInventory::new;
        Bench.warmUp(factory);
        for (int n : Bench.parseSizes(args)) {
            Bench.printDetail(Bench.runAll(factory, n));
        }
    }
}
