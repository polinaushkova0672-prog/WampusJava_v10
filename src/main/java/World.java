import java.util.*;

/** Hidden reality. The autonomous agent never asks for hazard positions. */
public final class World {
    private final int n;
    private final Set<Cell> pits;
    private final Cell wumpus, gold, start;
    private Cell position;
    private Direction direction = Direction.NORTH;
    private boolean arrow = true, wumpusAlive = true, alive = true, hasGold = false;
    private boolean bump = false, scream = false;
    private int moves = 0;

    public World(int n, double pitRatio, long seed) {
        this(n, pitRatio, seed, true);
    }

    /** Optional physical reachability; never used as information by the agent. */
    public World(int n, double pitRatio, long seed, boolean ensureReachable) {
        if (n < 3 || n > 15) throw new IllegalArgumentException("Размер должен быть 3..15");
        if (Double.isNaN(pitRatio) || pitRatio < 0 || pitRatio > 1.0)
            throw new IllegalArgumentException("Доля ям должна быть от 0 до 100%");
        int count=(int)Math.round(n*n*pitRatio);
        if (count > n*n-4)
            throw new IllegalArgumentException("Для поля " + n + "×" + n +
                " максимум " + maxPitPercent(n) + "% ям (" + (n*n-4) + " клеток)");
        this.n=n;
        this.start=new Cell(n-1,0);
        this.position=start;
        Random rng=new Random(seed);
        Set<Cell> protectedCells=new HashSet<>(start.neighbors(n));
        protectedCells.add(start);
        List<Cell> monsters=cells(); monsters.removeAll(protectedCells);
        Cell selectedW=null, selectedG=null;
        Set<Cell> selectedP=null;
        for (int attempt=0;attempt<350;attempt++) {
            Cell candidateW=monsters.get(rng.nextInt(monsters.size()));
            List<Cell> options=new ArrayList<>(candidateW.neighbors(n));
            options.remove(start);
            Cell candidateG=options.get(rng.nextInt(options.size()));
            List<Cell> available=cells(); available.removeAll(protectedCells);
            available.remove(candidateW); available.remove(candidateG);
            Collections.shuffle(available,rng);
            if (count>available.size()) continue;
            Set<Cell> candidateP=Set.copyOf(available.subList(0,count));
            if (!ensureReachable || reachable(start,candidateG,candidateW,candidateP,n)) {
                selectedW=candidateW; selectedG=candidateG; selectedP=candidateP;
                break;
            }
        }
        if (selectedP==null && ensureReachable) {
            // Constructive fallback. Gold is placed next to the start, while Wumpus is
            // one of its other neighbors. Thus a route always exists, even at the
            // theoretical maximum of N*N-4 pits. Seed still determines the layout.
            List<Cell> adjacentGold=new ArrayList<>(start.neighbors(n));
            Collections.shuffle(adjacentGold,rng);
            for (Cell candidateG:adjacentGold) {
                List<Cell> possibleW=new ArrayList<>(candidateG.neighbors(n));
                possibleW.removeAll(protectedCells);
                Collections.shuffle(possibleW,rng);
                if (possibleW.isEmpty()) continue;
                Cell candidateW=possibleW.get(0);
                List<Cell> available=cells();
                available.removeAll(protectedCells);
                available.remove(candidateW);
                if (count>available.size()) continue;
                Collections.shuffle(available,rng);
                selectedW=candidateW;
                selectedG=candidateG;
                selectedP=Set.copyOf(available.subList(0,count));
                break;
            }
        }
        if (selectedP==null) throw new IllegalArgumentException("Не удалось создать допустимую карту");
        wumpus=selectedW; gold=selectedG; pits=selectedP;
    }

    /** Exact highest integer percent for which rounded pit count fits reserved cells. */
    public static int maxPitPercent(int n) {
        if (n < 3 || n > 15) throw new IllegalArgumentException("Размер должен быть 3..15");
        int maxCount=n*n-4;  // protected starting square, two neighbors, Wumpus
        int percent=100;
        while (Math.round(n*n*percent/100.0) > maxCount) percent--;
        return percent;
    }

    /** A route avoiding pits and the living monster exists; knowledge-based success is NOT guaranteed. */
    private static boolean reachable(Cell start, Cell target, Cell monster, Set<Cell> pits, int n) {
        Deque<Cell> queue=new ArrayDeque<>();
        Set<Cell> visited=new HashSet<>();
        queue.add(start); visited.add(start);
        while (!queue.isEmpty()) {
            Cell at=queue.removeFirst();
            if (at.equals(target)) return true;
            for (Cell next:at.neighbors(n)) {
                if (!next.equals(monster) && !pits.contains(next) && visited.add(next)) queue.addLast(next);
            }
        }
        return false;
    }

    public boolean debugReachable() { return reachable(start,gold,wumpus,pits,n); }

    /** Fixed world for repeatable tests. */
    public World(int n, Set<Cell> pits, Cell wumpus, Cell gold) {
        if (n < 3 || n > 15) throw new IllegalArgumentException("Размер должен быть 3..15");
        this.n = n;
        this.start = new Cell(n - 1, 0);
        this.position = start;
        if (!wumpus.inside(n) || !gold.inside(n) || !wumpus.neighbors(n).contains(gold)
                || wumpus.equals(start) || gold.equals(start) || pits.contains(wumpus)
                || pits.contains(gold) || pits.contains(start)) {
            throw new IllegalArgumentException("Некорректная тестовая карта");
        }
        for (Cell cell : pits) if (!cell.inside(n)) throw new IllegalArgumentException("Яма за пределами карты");
        this.wumpus = wumpus;
        this.gold = gold;
        this.pits = Set.copyOf(pits);
    }

    private List<Cell> cells() {
        List<Cell> result = new ArrayList<>();
        for (int r=0; r<n; r++) for (int c=0; c<n; c++) result.add(new Cell(r,c));
        return result;
    }
    public int size() { return n; }
    public Cell position() { return position; }
    public Cell start() { return start; }
    public Direction direction() { return direction; }
    public boolean hasArrow() { return arrow; }
    public boolean isWumpusAlive() { return wumpusAlive; }
    public boolean isAlive() { return alive; }
    public boolean hasGold() { return hasGold; }
    public int moveCount() { return moves; }
    public int pitCount() { return pits.size(); }
    /** DEBUG ONLY: never call from Agent or Knowledge. */
    public Set<Cell> debugPits() { return pits; }
    /** DEBUG ONLY: never call from Agent or Knowledge. */
    public Cell debugWumpus() { return wumpus; }
    /** DEBUG ONLY: never call from Agent or Knowledge. */
    public Cell debugGold() { return gold; }

    public Percept sense() {
        List<Cell> adj = position.neighbors(n);
        return new Percept(wumpusAlive && adj.contains(wumpus),
            adj.stream().anyMatch(pits::contains),
            adj.contains(gold), bump, scream);
    }

    /** Contact with gold is observable only when the hunter stands on it. */
    public boolean isGoldHere() { return position.equals(gold); }

    /** For REVEAL mode only. Never use this method in Agent or Knowledge. */
    public Percept debugSenseAt(Cell cell) {
        List<Cell> near = cell.neighbors(n);
        return new Percept(wumpusAlive && near.contains(wumpus),
            near.stream().anyMatch(pits::contains),
            near.contains(gold), false, false);
    }
    public String act(String action) {
        if (!alive || hasGold) return "Игра окончена";
        bump = false;
        scream = false;
        moves++;
        switch (action) {
            case "left" -> { direction = direction.left(); return "Поворот налево"; }
            case "right" -> { direction = direction.right(); return "Поворот направо"; }
            case "forward", "backward" -> {
                Direction travel = action.equals("backward") ? direction.left().left() : direction;
                Cell next = position.move(travel);
                if (!next.inside(n)) { bump = true; return "Bump: стена в направлении движения"; }
                position = next;
                if (pits.contains(next)) { alive = false; return "Поражение: охотник попал в яму"; }
                if (wumpusAlive && wumpus.equals(next)) { alive = false; return "Поражение: охотник встретил Вампуса"; }
                return "Переход в " + position.label();
            }
            case "shoot" -> {
                if (!arrow) return "Стрела уже потрачена";
                arrow = false;
                Cell aim = position.move(direction);
                while (aim.inside(n)) {
                    if (wumpusAlive && aim.equals(wumpus)) {
                        wumpusAlive = false; scream = true; return "Scream: Вампус убит";
                    }
                    aim = aim.move(direction);
                }
                return "Стрела не попала";
            }
            case "grab" -> {
                if (!wumpusAlive && position.equals(gold)) {
                    hasGold = true; return "ПОБЕДА: золото взято";
                }
                return "Нельзя взять золото: нужно находиться на золоте и сначала убить Вампуса";
            }
            default -> throw new IllegalArgumentException("Неизвестная команда " + action);
        }
    }
}
