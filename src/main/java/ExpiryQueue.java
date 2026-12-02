import java.time.LocalDate;
import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * Singly linked queue kept in expiry order (soonest first, non-perishables last).
 * Equal expiry dates keep arrival order, so the result matches a stable sort.
 */
public class ExpiryQueue implements Iterable<BenchItem> {
    private static class Node {
        final BenchItem item;
        final LocalDate key;
        Node next;
        Node(BenchItem item) {
            this.item = item;
            this.key = item.expiryKey();
        }
    }

    private Node head, tail;
    private int size;

    /** Ordered insert. O(1) when the item belongs at the end, otherwise O(n). */
    public void enqueue(BenchItem item) {
        Node n = new Node(item);
        if (head == null) {
            head = tail = n;
        } else if (!n.key.isBefore(tail.key)) {
            tail.next = n;
            tail = n;
        } else if (n.key.isBefore(head.key)) {
            n.next = head;
            head = n;
        } else {
            Node cur = head;
            while (cur.next != null && !cur.next.key.isAfter(n.key)) cur = cur.next;
            n.next = cur.next;
            cur.next = n;
        }
        size++;
    }

    public BenchItem peek() { return head == null ? null : head.item; }

    public BenchItem poll() {
        if (head == null) throw new NoSuchElementException();
        BenchItem item = head.item;
        head = head.next;
        if (head == null) tail = null;
        size--;
        return item;
    }

    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }

    @Override
    public Iterator<BenchItem> iterator() {
        return new Iterator<>() {
            private Node cur = head;
            public boolean hasNext() { return cur != null; }
            public BenchItem next() {
                BenchItem item = cur.item;
                cur = cur.next;
                return item;
            }
        };
    }
}
