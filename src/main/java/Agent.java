import java.util.*;

/** Cautious agent: uses only current position, direction and accumulated knowledge. */
public final class Agent {
    private final World world;
    private final Knowledge kb;
    private final List<String> history = new ArrayList<>();
    private final List<String> actions = new ArrayList<>();
    public List<String> actions() { return Collections.unmodifiableList(actions); }
    private String reason = "";
    // Only known after the hunter actually enters the gold room.
    private Cell discoveredGold = null;
    private Cell inferredWumpus = null;
    private final List<Cell> trail = new ArrayList<>();
    public List<Cell> trail() { return Collections.unmodifiableList(trail); }
    public Cell inferredWumpus() { return inferredWumpus; }
    public Cell discoveredGold() { return discoveredGold; }

    /** Candidate gold locations inferred from Glitter / no Glitter, known empty rooms
     * and (once proved) the rule that gold is next to the Wumpus. No hidden map access. */
    public Set<Cell> possibleGold() {
        if (world.hasGold()) return Set.of();
        if (discoveredGold != null) return Set.of(discoveredGold);
        Set<Cell> options = new TreeSet<>();
        for (int r=0; r<world.size(); r++)
            for (int c=0; c<world.size(); c++) options.add(new Cell(r,c));
        // Every previously visited cell would have revealed actual gold on entry.
        options.removeAll(kb.observations().keySet());
        options.removeAll(kb.certainPits());
        if (world.isWumpusAlive()) options.removeAll(kb.certainWumpus());
        for (Map.Entry<Cell,Percept> entry : kb.observations().entrySet()) {
            Set<Cell> neighbors = new HashSet<>(entry.getKey().neighbors(world.size()));
            if (entry.getValue().glitter()) options.retainAll(neighbors);
            else options.removeAll(neighbors);
        }
        if (inferredWumpus != null)
            options.retainAll(inferredWumpus.neighbors(world.size()));
        return Collections.unmodifiableSet(options);
    }
    public Set<Cell> certainGold() {
        Set<Cell> candidates=possibleGold();
        return candidates.size()==1 ? candidates : Set.of();
    }
    public Agent(World world) { this.world=world; this.kb = new Knowledge(world.size(), world.start()); trail.add(world.position()); observe(); }
    public Knowledge knowledge() { return kb; }
    public World world() { return world; }
    public List<String> history() { return Collections.unmodifiableList(history); }
    public String reason() { return reason; }
    private void observe() {
        if (world.isGoldHere()) discoveredGold = world.position();
        Percept p = world.sense();
        kb.record(world.position(), p);
        if (!kb.certainWumpus().isEmpty()) inferredWumpus = kb.certainWumpus().iterator().next();
        history.add("Наблюдение " + world.position().label() + ": " + p.display());
    }
    public String action(String name) {
        List<Cell> ray = new ArrayList<>();
        if (name.equals("shoot") && world.hasArrow()) {
            Cell next = world.position().move(world.direction());
            while (next.inside(world.size())) { ray.add(next); next=next.move(world.direction()); }
        }
        Cell before = world.position();
        String result = world.act(name);
        if (!world.position().equals(before)) trail.add(world.position());
        actions.add(name);
        history.add("Шаг " + world.moveCount() + ": " + name + " → " + result);
        Percept p = world.sense();
        if (name.equals("shoot") && !p.scream()) kb.missShot(ray);
        observe();
        return result;
    }
    public List<Cell> safeRoute(Cell destination) {
        Cell start = world.position();
        Deque<Cell> queue = new ArrayDeque<>(); queue.add(start);
        Map<Cell,Cell> from = new HashMap<>(); from.put(start, null);
        while (!queue.isEmpty()) {
            Cell at = queue.removeFirst();
            if (at.equals(destination)) break;
            for (Cell next : at.neighbors(world.size())) {
                if (kb.safe().contains(next) && !from.containsKey(next)) {
                    from.put(next,at); queue.addLast(next);
                }
            }
        }
        if (!from.containsKey(destination)) return List.of();
        LinkedList<Cell> path = new LinkedList<>();
        Cell current=destination;
        while (current!=null) { path.addFirst(current); current=from.get(current); }
        return path;
    }
    private Direction toward(Cell a, Cell b) {
        for (Direction d: Direction.values()) if (a.move(d).equals(b)) return d;
        throw new IllegalArgumentException("Клетки не соседние");
    }
    private String alignAndAct(Direction target, String action) {
        Direction current = world.direction();
        if (current==target) return action(action);
        if (current.left()==target) return action("left");
        return action("right");
    }
    public String step() {
        if (!world.isAlive() || world.hasGold()) { reason="Игра завершена"; return reason; }
        if (!world.isWumpusAlive() && world.isGoldHere()) {
            reason = "Золото найдено, Вампус убит: забираем золото";
            return action("grab");
        }
        // Fire only when the unique Wumpus position is logically proved and aligned along a ray.
        if (world.hasArrow() && kb.certainWumpus().size()==1) {
            Cell monster=kb.certainWumpus().iterator().next();
            for (Direction d: Direction.values()) {
                Cell p=world.position().move(d);
                while (p.inside(world.size())) {
                    if (p.equals(monster)) {
                        reason="Позиция Вампуса доказана: " + monster.label() + ". Целимся и стреляем";
                        return alignAndAct(d, "shoot");
                    }
                    p=p.move(d);
                }
            }
        }
        // If Glitter constraints prove a single gold location, prioritize a safe route.
        if (!world.isWumpusAlive() && certainGold().size()==1) {
            Cell target=certainGold().iterator().next();
            if (target.equals(world.position())) {
                reason="Золото в текущей комнате: берём его";
                return action("grab");
            }
            List<Cell> route=safeRoute(target);
            if (route.size()>1) {
                reason="Блеск и посещённые пустые клетки доказывают золото в " + target.label();
                return alignAndAct(toward(world.position(),route.get(1)),"forward");
            }
        }
        // If the gold location was physically discovered earlier, return there safely.
        if (!world.isWumpusAlive() && discoveredGold != null) {
            List<Cell> route = safeRoute(discoveredGold);
            if (route.size() > 1) {
                reason = "Возвращаемся к ранее обнаруженному золоту " + discoveredGold.label();
                return alignAndAct(toward(world.position(),route.get(1)), "forward");
            }
        }
        // The rules say gold lies in a neighboring room of the Wumpus.
        // Prioritize provably safe candidates there, without looking at the hidden map.
        if (!world.isWumpusAlive() && inferredWumpus != null) {
            List<Cell> goldRoute = List.of();
            for (Cell candidate : inferredWumpus.neighbors(world.size())) {
                if (!kb.safe().contains(candidate) || kb.observations().containsKey(candidate)) continue;
                List<Cell> route = safeRoute(candidate);
                if (!route.isEmpty() && (goldRoute.isEmpty() || route.size() < goldRoute.size())) goldRoute = route;
            }
            if (goldRoute.size() > 1) {
                Cell next = goldRoute.get(1);
                reason = "Вампус был в " + inferredWumpus.label()
                    + "; золото должно быть рядом. Проверяем безопасную клетку "
                    + goldRoute.get(goldRoute.size()-1).label();
                return alignAndAct(toward(world.position(),next), "forward");
            }
        }
        // Select closest safe, unvisited room; routes may cross previously visited rooms.
        List<Cell> bestPath=List.of();
        for (Cell cell: kb.safe()) {
            if (kb.observations().containsKey(cell)) continue;
            List<Cell> path=safeRoute(cell);
            if (!path.isEmpty() && (bestPath.isEmpty() || path.size()<bestPath.size())) bestPath=path;
        }
        if (!bestPath.isEmpty()) {
            Cell next=bestPath.get(1);
            reason="Изучаем безопасную клетку " + bestPath.get(bestPath.size()-1).label();
            return alignAndAct(toward(world.position(), next), "forward");
        }
        // Glitter indicates proximity, NOT the exact gold cell. Do not
        // target a glitter observation as though it were the gold location.
        reason="Остановка: нет новой клетки с доказанной безопасностью";
        history.add(reason);
        return reason;
    }
}
