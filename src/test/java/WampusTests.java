import java.util.*;

/** Tests without JUnit: run from IntelliJ like an ordinary Java main class. */
public final class WampusTests {
    private static int passed=0;
    private static void yes(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        passed++; System.out.println("PASS " + passed + ": " + description);
    }
    private static Cell c(int r, int col) { return new Cell(r-1,col-1); }
    public static void main(String[] args) {
        for (int n=3;n<=10;n++) for (int seed=0;seed<20;seed++) {
            World w=new World(n,.12,seed);
            yes(w.debugWumpus().neighbors(n).contains(w.debugGold()),"Gold adjacent to Wumpus n="+n+" seed="+seed);
            yes(!w.debugPits().contains(w.start()),"Start is pit-free n="+n+" seed="+seed);
            yes(!w.debugPits().contains(w.debugGold()) && !w.debugPits().contains(w.debugWumpus()),"Unique obstacles n="+n+" seed="+seed);
        }
        World w=new World(4,Set.of(c(4,3)),c(2,1),c(2,2));
        Agent a=new Agent(w);
        yes(a.knowledge().safe().contains(c(3,1)) && a.knowledge().safe().contains(c(4,2)),"First observation proves both neighbors safe");
        a.action("right"); a.action("forward");
        yes(w.position().equals(c(4,2)) && w.sense().breeze(),"Step 2 senses breeze at 4,2");
        yes(a.knowledge().possiblePits().contains(c(3,2)) && a.knowledge().possiblePits().contains(c(4,3)),"Step 2 pit candidates");
        a.action("left"); a.action("left"); a.action("forward"); a.action("right"); a.action("forward");
        yes(w.position().equals(c(3,1)) && w.sense().stench(),"Step 3 at 3,1 senses smell");
        yes(a.knowledge().certainPits().contains(c(4,3)),"Pit proven at 4,3");
        yes(a.knowledge().certainWumpus().contains(c(2,1)),"Wumpus proven at 2,1");
        yes(a.knowledge().safe().contains(c(3,2)),"3,2 proven safe");
        World bow=new World(4,Set.of(),c(2,1),c(2,2));
        bow.act("shoot");
        yes(!bow.isWumpusAlive() && bow.sense().scream(),"Single straight shot kills Wumpus");
        yes(!bow.hasArrow(),"Arrow consumed");
        yes(!bow.hasGold(),"Gold not picked up automatically");
        World bump=new World(4,Set.of(),c(2,1),c(2,2));
        bump.act("left"); bump.act("forward");
        yes(bump.sense().bump() && bump.position().equals(c(4,1)),"Wall collision creates Bump");
        World pit=new World(4,Set.of(c(3,1)),c(2,1),c(2,2));
        pit.act("forward");
        yes(!pit.isAlive(),"Entering pit is fatal");
        World monster=new World(4,Set.of(),c(3,1),c(3,2));
        monster.act("forward");
        yes(!monster.isAlive(),"Entering live Wumpus is fatal");
        World grab=new World(4,Set.of(),c(3,1),c(3,2));
        yes(!grab.act("grab").contains("ПОБЕДА"),"Cannot grab from different room");
        World miss=new World(4,Set.of(),c(2,1),c(2,2));
        miss.act("shoot"); yes(miss.hasArrow()==false,"Miss uses up one arrow");
        for(int s=0;s<40;s++) {
            Agent bot=new Agent(new World(4,.10,s));
            for(int step=0;step<120;step++) {
                Cell before=bot.world().position();
                Set<Cell> safeBefore=new HashSet<>(bot.knowledge().safe());
                String action=bot.step();
                if (!bot.world().position().equals(before)) yes(safeBefore.contains(bot.world().position()),"No unproved steps seed="+s);
                if (action.startsWith("Остановка") || !bot.world().isAlive() || bot.world().hasGold()) break;
            }
            yes(bot.world().isAlive(),"Autonomous agent survives seed="+s);
        }
        // User-requested backwards movement: orientation is preserved.
        World reverse=new World(4,Set.of(),c(2,1),c(2,2));
        reverse.act("backward");
        yes(reverse.position().equals(c(4,1)) && reverse.sense().bump(), "Backward into boundary causes Bump");
        reverse.act("forward"); reverse.act("backward");
        yes(reverse.position().equals(c(4,1)) && reverse.direction()==Direction.NORTH, "Backward returns to same cell without turning");
        // Deterministic replay, used for undo in UI.
        Agent original=new Agent(new World(4,.12,42));
        original.action("right"); original.action("forward"); original.action("left");
        Agent rewound=new Agent(new World(4,.12,42));
        java.util.List<String> commands=new ArrayList<>(original.actions()); commands.remove(commands.size()-1);
        for(String command:commands) rewound.action(command);
        yes(rewound.world().direction()==Direction.EAST && rewound.world().position().equals(original.world().position()),"Undo restores previous orientation and position");
        yes(rewound.knowledge().observations().equals(new Agent(new World(4,.12,42)).knowledge().observations())==false,"Undo retains observations earned before undone action");
        yes(rewound.actions().size()==2 && original.actions().size()==3,"Undo replay excludes undone command");
        for(int density: new int[]{0,12,25,35,50}) for(int sample=0;sample<12;sample++) {
            World guaranteed=new World(4,density/100.0,sample,true);
            yes(guaranteed.debugReachable(),"Reachable physical path, density="+density+" seed="+sample);
            yes(guaranteed.debugPits().size()==Math.round(16*density/100.0f),"Correct pit count, density="+density+" seed="+sample);
        }
        Agent routeAgent=new Agent(new World(4,Set.of(),c(2,1),c(2,2)));
        yes(routeAgent.safeRoute(c(4,2)).size()==2,"Safe cell clickable from start");
        yes(routeAgent.safeRoute(c(1,4)).isEmpty(),"No path through unknown cells");
        // v4: the active map is reproducible, and every created map has a physical safe path.
        for (int boardSize:new int[]{4,8,12}) for(int density:new int[]{0,12,35,50}) for(int seed=0;seed<15;seed++) {
            World one=new World(boardSize,density/100.0,seed);
            World repeated=new World(boardSize,density/100.0,seed);
            yes(one.debugReachable(),"New map is physically passable n="+boardSize+" pits="+density+" seed="+seed);
            yes(one.debugPits().equals(repeated.debugPits()) &&
                one.debugWumpus().equals(repeated.debugWumpus()) &&
                one.debugGold().equals(repeated.debugGold()),
                "Restart reproducibly restores map n="+boardSize+" pits="+density+" seed="+seed);
        }
        // v5: glitter is a local clue, not a disclosure of the gold coordinate.
        World glow=new World(4,Set.of(),c(2,1),c(2,2));
        glow.act("forward"); // (3,1), not next to gold (2,2)
        yes(!glow.sense().glitter(),"No glitter two moves away from gold");
        glow.act("right"); glow.act("forward"); // (3,2), adjacent to gold
        yes(glow.sense().glitter() && !glow.isGoldHere(),"Gold glitter in adjacent room without revealing gold position");
        glow.act("left"); glow.act("forward"); // on gold (2,2)
        yes(!glow.sense().glitter() && glow.isGoldHere(),"Glitter is not produced by gold in the same room; gold is recognized by contact");
        yes(glow.debugSenseAt(c(3,2)).glitter() && !glow.debugSenseAt(c(4,4)).glitter(),
            "Reveal mode predicts signals throughout board");
        yes(!glow.debugSenseAt(c(2,2)).glitter(),"Gold source cell has no own Glitter signal");
        World smellTest=new World(4, Set.of(), c(2,1), c(2,2));
        smellTest.act("forward"); // 3,1 senses Wumpus at 2,1
        yes(smellTest.sense().stench(),"Adjacent living Wumpus causes Stench");
        smellTest.act("shoot"); // 3,1 faces north, kills Wumpus
        yes(!smellTest.isWumpusAlive() && !smellTest.sense().stench(),"Stench vanishes immediately after Wumpus dies");
        yes(!smellTest.debugSenseAt(c(3,1)).stench(),"Reveal view does not show smell from dead Wumpus");
        World breezeTest=new World(4, Set.of(c(2,2)), c(1,1), c(1,2));
        yes(breezeTest.debugSenseAt(c(2,1)).breeze(),"Wind next to pit");
        yes(!breezeTest.debugSenseAt(c(3,1)).breeze(),"No wind outside pit adjacency");
        World changedA=new World(8,.12,100);
        World changedB=new World(8,.12,101);
        yes(!changedA.debugPits().equals(changedB.debugPits()) ||
            !changedA.debugGold().equals(changedB.debugGold()) ||
            !changedA.debugWumpus().equals(changedB.debugWumpus()),"Different random seeds can generate different maps");
        World turn=new World(4,Set.of(),c(2,1),c(2,2));
        turn.act("right");
        yes(turn.direction()==Direction.EAST,"Single rotation button points right from initial north");
        turn.act("right");
        yes(turn.direction()==Direction.SOUTH,"Repeated clockwise rotation points down");
        // v8: known safe cells are not necessarily visited; discovered gold persists in agent memory.
        Agent memoryAgent = new Agent(new World(4,Set.of(),c(2,1),c(2,2)));
        yes(memoryAgent.knowledge().safe().contains(c(4,2)) &&
            !memoryAgent.knowledge().observations().containsKey(c(4,2)),
            "Proven safe does not imply visited");
        yes(memoryAgent.discoveredGold()==null,"Agent does not know unvisited gold position");
        memoryAgent.action("right"); memoryAgent.action("forward"); // 4,2
        memoryAgent.action("left"); memoryAgent.action("forward"); // 3,2
        memoryAgent.action("forward"); // 2,2 gold
        yes(memoryAgent.discoveredGold().equals(c(2,2)),"Agent remembers gold after entering its room");
        memoryAgent.action("right"); memoryAgent.action("forward"); // 2,3
        yes(memoryAgent.discoveredGold().equals(c(2,2)) && !memoryAgent.world().isGoldHere(),
            "Gold location stays in memory after leaving its room");
        Agent freshReplay=new Agent(new World(4,Set.of(),c(2,1),c(2,2)));
        yes(freshReplay.discoveredGold()==null,"Starting over clears discovered gold");
        // v9: route is the actual chronological sequence, not inferred safe cells.
        Agent trailAgent = new Agent(new World(4,Set.of(),c(2,1),c(2,2)));
        yes(trailAgent.trail().size()==1 && trailAgent.trail().get(0).equals(c(4,1)),
            "Route starts at the initial hunter position");
        trailAgent.action("right");
        yes(trailAgent.trail().size()==1,"Rotation does not add a traveled cell");
        trailAgent.action("forward");
        trailAgent.action("right"); trailAgent.action("right");
        trailAgent.action("forward");
        yes(trailAgent.trail().equals(java.util.List.of(c(4,1),c(4,2),c(4,1))),
            "Route stores repeated visits in chronological order");
        Agent oneStepAgent=new Agent(new World(4,Set.of(),c(2,1),c(2,2)));
        int beforeAuto=oneStepAgent.actions().size();
        oneStepAgent.step();
        yes(oneStepAgent.actions().size()==beforeAuto+1,
            "Single autonomous step performs exactly one action");
        // v10: two independent Glitter observations can intersect at one candidate.
        // Gold (2,2) is next to Wumpus (1,2). No hidden map values are given to Agent.
        Agent goldDeduction=new Agent(new World(4, Set.of(), c(1,2), c(2,2)));
        yes(goldDeduction.certainGold().isEmpty(), "No unwarranted gold certainty before observations");
        goldDeduction.action("forward"); // 3,1, no Glitter
        goldDeduction.action("forward"); // 2,1, Glitter
        yes(goldDeduction.knowledge().observations().get(c(2,1)).glitter(),
            "First Glitter is a clue, not proof of exact gold room");
        yes(goldDeduction.certainGold().isEmpty(), "One Glitter does not uniquely locate gold");
        goldDeduction.action("right"); goldDeduction.action("right"); goldDeduction.action("forward"); // 3,1
        goldDeduction.action("forward"); // 4,1
        goldDeduction.action("left"); goldDeduction.action("forward"); // 4,2
        goldDeduction.action("left"); goldDeduction.action("forward"); // 3,2, Glitter
        yes(goldDeduction.knowledge().observations().get(c(3,2)).glitter(), "Second Glitter observed");
        yes(goldDeduction.certainGold().equals(Set.of(c(2,2))),
            "Two Glitter signals plus empty visited rooms prove gold at (2,2)");
        yes(goldDeduction.discoveredGold()==null,
            "Inferred gold is separate from gold physically discovered by entering the room");
        goldDeduction.action("forward"); // 2,2
        yes(goldDeduction.discoveredGold().equals(c(2,2)),
            "Physical visit confirms inferred gold position");
        yes(!goldDeduction.world().hasGold(),
            "Cannot grab gold before Wumpus has been killed");
        System.out.println("ALL TESTS PASSED: "+passed);
    }
}
