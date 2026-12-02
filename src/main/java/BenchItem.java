import java.time.LocalDate;

/** Lightweight stand-in for the project's Item class (same expiry rules). */
public class BenchItem {
    private final String name;
    private final String category;
    private int quantity;
    private final LocalDate expirationDate; // null means non-perishable

    public BenchItem(String name, String category, int quantity, LocalDate expirationDate) {
        this.name = name;
        this.category = category;
        this.quantity = quantity;
        this.expirationDate = expirationDate;
    }

    public String getName() { return name; }
    public String getCategory() { return category; }
    public int getQuantity() { return quantity; }
    public LocalDate getExpirationDate() { return expirationDate; }

    public boolean dispatch(int amount) {
        if (amount <= 0 || amount > quantity) return false;
        quantity -= amount;
        return true;
    }

    public boolean isPerishable() { return expirationDate != null; }

    public boolean isExpired() {
        return isPerishable() && expirationDate.isBefore(LocalDate.now());
    }

    public boolean isNearingExpiration(int daysThreshold) {
        if (!isPerishable() || isExpired()) return false;
        return !expirationDate.isAfter(LocalDate.now().plusDays(daysThreshold));
    }

    /** Sort key for FIFO order: non-perishables go last. */
    public LocalDate expiryKey() {
        return isPerishable() ? expirationDate : LocalDate.MAX;
    }
}
