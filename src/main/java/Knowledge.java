import java.util.*;

/** Knowledge is inferred ONLY from visited cells, percepts and shooting outcomes. */
public final class Knowledge {
    private final int n;
    private final Cell start;
    private final Map<Cell, Percept> observations = new TreeMap<>();
    private final Set<Cell> missedShot = new HashSet<>();
    private boolean wumpusDead = false;
    private Set<Cell> safe = Set.of(), possiblePits = Set.of(), certainPits = Set.of();
    private Set<Cell> possibleWumpus = Set.of(), certainWumpus = Set.of();
    private List<String> explanations = List.of();
    private Cell lastObserved;

    public Knowledge(int n, Cell start) { this.n = n; this.start = start; }
    public Map<Cell, Percept> observations() { return Collections.unmodifiableMap(observations); }
    public Set<Cell> safe() { return Collections.unmodifiableSet(safe); }
    public Set<Cell> possiblePits() { return Collections.unmodifiableSet(possiblePits); }
    public Set<Cell> certainPits() { return Collections.unmodifiableSet(certainPits); }
    public Set<Cell> possibleWumpus() { return Collections.unmodifiableSet(possibleWumpus); }
    public Set<Cell> certainWumpus() { return Collections.unmodifiableSet(certainWumpus); }
    public boolean wumpusDead() { return wumpusDead; }
    public List<String> explanations() { return explanations; }
    public void missShot(Collection<Cell> ray) { missedShot.addAll(ray); infer(); }

    public void record(Cell at, Percept p) {
        Percept old = observations.get(at);
        // Preserve historic stench (can disappear after death) and breeze; bump/scream are transient.
        if (old != null) p = new Percept(old.stench() || p.stench(), old.breeze() || p.breeze(),
            old.glitter() || p.glitter(), p.bump(), p.scream());
        observations.put(at, p);
        lastObserved = at;
        if (p.scream()) wumpusDead = true;
        infer();
    }

    private Set<Cell> allCells() {
        Set<Cell> all = new HashSet<>();
        for (int r=0; r<n; r++) for (int c=0; c<n; c++) all.add(new Cell(r,c));
        return all;
    }

    private boolean pitModel(List<Set<Cell>> constraints, Set<Cell> knownNotPit, Set<Cell> forceTrue, Set<Cell> forceFalse) {
        Set<Cell> forbidden = new HashSet<>(knownNotPit);
        forbidden.addAll(forceFalse);
        for (Cell cell : forceTrue) if (forbidden.contains(cell)) return false;
        for (Set<Cell> clause : constraints) {
            if (!Collections.disjoint(clause, forceTrue)) continue;
            boolean possible = false;
            for (Cell cell : clause) if (!forbidden.contains(cell)) { possible = true; break; }
            if (!possible) return false;
        }
        // All remaining clauses are positive. They can simultaneously be satisfied by
        // putting pits in every non-forbidden cell, so no exponential search is needed.
        return true;
    }

    public void infer() {
        Set<Cell> all = allCells();
        Set<Cell> visited = new HashSet<>(observations.keySet()); visited.add(start);
        Set<Cell> noPit = new HashSet<>(visited);
        Set<Cell> noW = new HashSet<>(visited); noW.addAll(missedShot);
        List<Set<Cell>> pitClauses = new ArrayList<>();
        List<Set<Cell>> smellClauses = new ArrayList<>();
        for (var entry : observations.entrySet()) {
            Set<Cell> adj = new HashSet<>(entry.getKey().neighbors(n));
            Percept p = entry.getValue();
            if (p.breeze()) pitClauses.add(adj); else noPit.addAll(adj);
            if (p.stench()) smellClauses.add(adj);
            else if (!wumpusDead) noW.addAll(adj);
        }
        Set<Cell> frontier = new HashSet<>();
        for (Set<Cell> clause : pitClauses) frontier.addAll(clause);
        frontier.removeAll(noPit);
        Set<Cell> mayPit = new HashSet<>(), mustPit = new HashSet<>();
        boolean consistent = pitModel(pitClauses, noPit, Set.of(), Set.of());
        if (consistent) for (Cell cell : frontier) {
            if (pitModel(pitClauses, noPit, Set.of(cell), Set.of())) mayPit.add(cell);
            if (!pitModel(pitClauses, noPit, Set.of(), Set.of(cell))) mustPit.add(cell);
        }
        possiblePits = mayPit;
        certainPits = mustPit;
        Set<Cell> wChoices = new HashSet<>(all);
        wChoices.removeAll(noW);
        if (!wumpusDead) for (Set<Cell> clause : smellClauses) wChoices.retainAll(clause);
        if (wumpusDead) wChoices.clear();
        possibleWumpus = wChoices;
        certainWumpus = wChoices.size() == 1 ? Set.copyOf(wChoices) : Set.of();
        // Only rooms proven pit-free and Wumpus-free are safe; unobserved rooms are unknown.
        Set<Cell> proven = new HashSet<>(noPit);
        if (!wumpusDead) proven.retainAll(noW);
        proven.addAll(visited);
        proven.removeAll(certainPits);
        proven.removeAll(certainWumpus);
        safe = proven;
        List<String> notes = new ArrayList<>();
        if (!consistent) notes.add("ОШИБКА: наблюдения о ямах несовместимы");
        if (lastObserved != null) {
            Percept p = observations.get(lastObserved);
            Set<Cell> neighbors = new TreeSet<>(lastObserved.neighbors(n));
            notes.add("ЛОГИЧЕСКИЙ ВЫВОД после наблюдения " + lastObserved.label() + ":");
            if (p.breeze()) {
                Set<Cell> candidates = new TreeSet<>(neighbors);
                candidates.removeAll(noPit);
                if (candidates.isEmpty()) {
                    notes.add("  Ветерок обнаружен, но все соседние клетки уже исключены как ямы: проверьте противоречие.");
                } else {
                    notes.add("  Есть ветерок: хотя бы одна из клеток " + labels(candidates) + " содержит яму.");
                }
            } else {
                notes.add("  Ветерка нет: в соседних клетках " + labels(neighbors) + " ям нет.");
            }
            if (wumpusDead) {
                notes.add("  Вампус убит: его запах больше не означает текущую опасность.");
            } else if (p.stench()) {
                Set<Cell> candidates = new TreeSet<>(neighbors);
                candidates.retainAll(possibleWumpus);
                notes.add("  Есть запах: Вампус может находиться в " + labels(candidates) + ".");
            } else {
                notes.add("  Запаха нет: в соседних клетках " + labels(neighbors) + " живого Вампуса нет.");
            }
            Set<Cell> adjacentSafe = new TreeSet<>(neighbors);
            adjacentSafe.retainAll(safe);
            if (!adjacentSafe.isEmpty()) notes.add("  Безопасные соседние клетки: " + labels(adjacentSafe) + ".");
            if (!certainPits.isEmpty()) notes.add("  Из совокупности наблюдений доказаны ямы: " + labels(certainPits) + ".");
            if (!certainWumpus.isEmpty()) notes.add("  Из совокупности наблюдений доказан Вампус: " + labels(certainWumpus) + ".");
        }
        notes.add("--- Накопленные наблюдения ---");
        for (var e : observations.entrySet()) {
            notes.add(e.getKey().label() + ": " + e.getValue().display());
        }
        notes.add("Безопасные: " + labels(safe));
        notes.add("Возможные ямы: " + labels(possiblePits));
        notes.add("Доказанные ямы: " + labels(certainPits));
        notes.add(wumpusDead ? "Вампус убит" : "Возможный Вампус: " + labels(possibleWumpus));
        explanations = List.copyOf(notes);
    }
    public static String labels(Collection<Cell> set) {
        if (set.isEmpty()) return "нет";
        return set.stream().sorted().map(Cell::label).reduce((a,b)->a+", "+b).orElse("нет");
    }
}
