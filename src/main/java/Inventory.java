import java.util.List;
import java.util.Optional;

/** Common operations so all three versions can be tested the same way. */
public interface Inventory {
    String label();
    void addItem(BenchItem item);
    Optional<BenchItem> findItem(String name);
    boolean dispatchItem(String name, int amount);
    /** Dispatches from the item that should go out first (soonest expiry). */
    boolean dispatchNextFifo(int amount);
    List<BenchItem> getItemsFifo();
    List<BenchItem> getExpiringSoon(int daysThreshold);
    int size();
}
