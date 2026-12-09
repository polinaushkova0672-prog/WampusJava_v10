import java.util.*;

/** Coordinates: row and column are zero-based internally, one-based in UI. */
public record Cell(int row, int col) implements Comparable<Cell> {
    public boolean inside(int n) { return row >= 0 && row < n && col >= 0 && col < n; }
    public List<Cell> neighbors(int n) {
        List<Cell> result = new ArrayList<>();
        for (Direction d : Direction.values()) {
            Cell next = move(d);
            if (next.inside(n)) result.add(next);
        }
        return result;
    }
    public Cell move(Direction d) { return new Cell(row + d.dr, col + d.dc); }
    public String label() { return "(" + (row + 1) + "," + (col + 1) + ")"; }
    @Override public int compareTo(Cell other) {
        int r = Integer.compare(row, other.row);
        return r == 0 ? Integer.compare(col, other.col) : r;
    }
}
