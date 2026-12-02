import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/** VERSION 1: the original design. Everything lives in one ArrayList. */
public class ArrayListInventory implements Inventory {
    private final List<BenchItem> items = new ArrayList<>();

    @Override public String label() { return "ArrayList"; }

    @Override
    public void addItem(BenchItem item) {
        items.add(item);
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
        List<BenchItem> fifo = getItemsFifo(); // full copy + sort just to read the first one
        return !fifo.isEmpty() && fifo.get(0).dispatch(amount);
    }

    @Override
    public List<BenchItem> getItemsFifo() {
        List<BenchItem> sorted = new ArrayList<>(items);
        sorted.sort(Comparator.comparing(
                (BenchItem i) -> i.isPerishable() ? i.getExpirationDate() : LocalDate.MAX));
        return sorted;
    }

    @Override
    public List<BenchItem> getExpiringSoon(int daysThreshold) {
        List<BenchItem> result = new ArrayList<>();
        for (BenchItem item : items) {
            if (item.isNearingExpiration(daysThreshold) || item.isExpired()) {
                result.add(item);
            }
        }
        result.sort(Comparator.comparing(BenchItem::getExpirationDate));
        return result;
    }

    @Override public int size() { return items.size(); }

    public List<BenchItem> getItems() { return items; }

    public static void main(String[] args) {
        Supplier<Inventory> factory = ArrayListInventory::new;
        Bench.warmUp(factory);
        for (int n : Bench.parseSizes(args)) {
            Bench.printDetail(Bench.runAll(factory, n));
        }
    }
}
