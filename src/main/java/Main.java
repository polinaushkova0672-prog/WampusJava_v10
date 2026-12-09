import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.*;

/** Java Swing UI, plain Java project: no Maven, Gradle or third-party libraries required. */
public final class Main extends JFrame {
    private Agent agent;
    private JPanel board;
    private JScrollPane boardScroll;
    private JTextArea status, log;
    private JSpinner size, pits, autoSteps;
    private JLabel pitLimitLabel;
    private int mapSize, mapPits;
    private long mapSeed;
    private JCheckBox reveal;
    private JLabel info;
    private final Deque<Integer> undoMarks=new ArrayDeque<>();
    private JLabel facingLabel;
    private final java.util.Random newMapRandom=new java.util.Random();
    private JLabel legend;
    private boolean gameOverAnnounced=false;
    private Set<Cell> previouslyCertain=new HashSet<>();
    private Set<Cell> flashingCells=new HashSet<>();
    private javax.swing.Timer highlightTimer;
    private javax.swing.Timer autoTimer;
    private JButton playButton, pauseButton;
    private int remainingAutoSteps;
    private JSpinner autoDelay;

    public Main() {
        super("World of Wampus — лабораторная Java");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1200,800);
        setMinimumSize(new Dimension(950,650));
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(10,10));
        JPanel root = new JPanel(new BorderLayout(10,10));
        root.setBorder(new EmptyBorder(12,12,12,12));
        add(root);
        JPanel top=new JPanel(new FlowLayout(FlowLayout.LEFT,8,4));
        size=new JSpinner(new SpinnerNumberModel(4,3,15,1));
        pits=new JSpinner(new SpinnerNumberModel(12,0,100,1));
        reveal=new JCheckBox("Показать скрытый мир (отладка)");
        top.add(new JLabel("Размер N:")); top.add(size);
        top.add(new JLabel("Ямы %:")); top.add(pits);
        pitLimitLabel=new JLabel(); top.add(pitLimitLabel);
        size.addChangeListener(e -> updatePitLimit());
        updatePitLimit();
        JButton restart=new JButton("Новая игра"); restart.addActionListener(e->newGame()); top.add(restart);
        JButton replay=new JButton("Начать заново"); replay.addActionListener(e->replayMap()); top.add(replay);
        reveal.addActionListener(e->refresh()); top.add(reveal);
        JButton help=new JButton("Как пользоваться?"); help.addActionListener(e->showHelp());
        root.add(top,BorderLayout.NORTH);
        board=new JPanel();
        boardScroll=new JScrollPane(board);
        boardScroll.getViewport().addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent e) { updateBoardSize(); }
        });
        boardScroll.setBorder(BorderFactory.createTitledBorder("Карта знаний (строка, столбец)"));
        status=new JTextArea(); status.setEditable(false); status.setFont(new Font(Font.MONOSPACED,Font.PLAIN,12));
        log=new JTextArea(); log.setEditable(false); log.setFont(new Font(Font.MONOSPACED,Font.PLAIN,12));
        JPanel right=new JPanel(new GridLayout(2,1,5,5));
        JScrollPane kscroll=new JScrollPane(status); kscroll.setBorder(BorderFactory.createTitledBorder("База знаний и логический вывод"));
        JScrollPane lscroll=new JScrollPane(log); lscroll.setBorder(BorderFactory.createTitledBorder("Журнал действий и измерений"));
        right.add(kscroll); right.add(lscroll);
        JSplitPane split=new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,boardScroll,right);
        split.setResizeWeight(.48); root.add(split,BorderLayout.CENTER);
        JPanel bottom=new JPanel(new BorderLayout(5,5));
        JPanel controls=new JPanel(new GridLayout(2,1,2,2));
        JPanel manual=new JPanel(new FlowLayout(FlowLayout.CENTER,7,2));
        JPanel arrows=new JPanel(new BorderLayout(2,2));
        JPanel middle=new JPanel(new FlowLayout(FlowLayout.CENTER,2,0));
        JButton up=new JButton("↑"), left=new JButton("←"), down=new JButton("↓"), rightArrow=new JButton("→");
        up.setToolTipText("Перейти на одну клетку вверх");
        left.setToolTipText("Перейти на одну клетку влево");
        down.setToolTipText("Перейти на одну клетку вниз");
        rightArrow.setToolTipText("Перейти на одну клетку вправо");
        up.addActionListener(e->moveAbsolute(Direction.NORTH));
        down.addActionListener(e->moveAbsolute(Direction.SOUTH));
        left.addActionListener(e->moveAbsolute(Direction.WEST));
        rightArrow.addActionListener(e->moveAbsolute(Direction.EAST));
        arrows.add(up,BorderLayout.NORTH);
        middle.add(left); middle.add(down); middle.add(rightArrow);
        arrows.add(middle,BorderLayout.CENTER);
        manual.add(arrows); manual.add(help);
        facingLabel=new JLabel("Направление: ↑"); facingLabel.setFont(facingLabel.getFont().deriveFont(Font.BOLD,14f));
        manual.add(facingLabel);
        for (String[] option: new String[][]{{"Повернуть ↻","right"},{"Выстрел","shoot"},{"Взять золото","grab"}}) {
            JButton b=new JButton(option[0]); b.addActionListener(e->handle(option[1])); manual.add(b);
        }
        JPanel automatic=new JPanel(new FlowLayout(FlowLayout.CENTER,7,2));
        JButton undo=new JButton("↶ Отменить действие"); undo.addActionListener(e->undo()); automatic.add(undo);
        JButton step=new JButton("STEP — мой шаг вперёд"); step.addActionListener(e->handle("forward")); automatic.add(step);
        autoSteps=new JSpinner(new SpinnerNumberModel(10,1,10000,1));
        automatic.add(new JLabel("Автошагов:")); automatic.add(autoSteps);
        JButton autoSingle=new JButton("Шаг агента");
        autoSingle.setToolTipText("Одно решение агента: поворот, ход, выстрел или взятие золота");
        autoSingle.addActionListener(e->handle("auto-one")); automatic.add(autoSingle);
        autoDelay=new JSpinner(new SpinnerNumberModel(600,200,2000,100));
        automatic.add(new JLabel("Интервал (мс):")); automatic.add(autoDelay);
        playButton=new JButton("▶ Автопрохождение");
        playButton.addActionListener(e->startAuto()); automatic.add(playButton);
        pauseButton=new JButton("⏸ Пауза");
        pauseButton.setEnabled(false);
        pauseButton.addActionListener(e->stopAuto("Автопрохождение приостановлено"));
        automatic.add(pauseButton);
        controls.add(manual); controls.add(automatic);
        bottom.add(controls,BorderLayout.CENTER);
        JPanel footer=new JPanel(new GridLayout(2,1,2,2));
        legend=new JLabel("Stench — запах | Breeze — ветерок | Glitter — блеск | Bump — стена | Scream — крик | none — нет сигнала");
        legend.setBorder(new EmptyBorder(3,5,3,5));
        footer.add(legend);
        info=new JLabel(" "); info.setBorder(new EmptyBorder(3,5,3,5)); footer.add(info);
        bottom.add(footer,BorderLayout.SOUTH);
        installKeyboard();
        root.add(bottom,BorderLayout.SOUTH);
        newGame();
        SwingUtilities.invokeLater(this::showHelp);
    }
    private void installKeyboard() {
        JComponent surface=getRootPane();
        for (Direction d: Direction.values()) {
            String name="move-"+d.name();
            surface.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke("pressed "+switch(d) {
                    case NORTH->"UP"; case SOUTH->"DOWN"; case EAST->"RIGHT"; case WEST->"LEFT";
                }),name);
            surface.getActionMap().put(name,new AbstractAction() {
                @Override public void actionPerformed(java.awt.event.ActionEvent e) { moveAbsolute(d); }
            });
        }
        surface.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
            .put(KeyStroke.getKeyStroke("control Z"),"undo");
        surface.getActionMap().put("undo",new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { undo(); }
        });
    }
    private void showHelp() {
        String msg="УПРАВЛЕНИЕ\n"+
            "• Стрелки на клавиатуре или внизу окна — движение на одну клетку в указанную сторону.\n"+
            "• STEP — один ручной шаг вперёд (куда смотрит охотник).\n"+
            "• Шаг агента — одно автоматическое действие с обновлением карты.\n"+
            "• Автопрохождение — действия агента по одному с паузой между ними.\n"+
            "• Интервал (мс) — скорость показа; Пауза останавливает процесс.\n"+
            "• Клик по безопасной (OK) клетке — пройти к ней по безопасному маршруту.\n"+
            "• Клик по неизвестной соседней клетке — рискнуть и сделать один шаг.\n"+
            "• Клик по далёкой неизвестной клетке запрещён.\n"+
            "• Отменить / Ctrl+Z — откат последнего ручного действия или маршрута.\n"+
            "• Начать заново — тот же мир с самого начала.\n"+
            "• Новая игра — новая случайная карта с заданным размером и процентом ям.\n"+
            "• Повернуть ↻ — повернуться на 90 градусов по часовой стрелке.\n"+
            "• Направление взгляда показано стрелкой около охотника и над кнопками.\n"+
            "• Красный фон — яма или живой Вампус; жёлтый — подозрение; зелёный — только посещённые клетки.\n"+
            "• Безопасные непосещённые клетки белые с OK; посещённые — зелёные.\n"+
            "• Номера в клетках показывают последовательность посещений.\n"+
            "• Найденное золото остаётся на карте знаний после ухода из клетки.\n"+
            "• Масштаб поля и значков подбирается автоматически при изменении окна.\n"+
            "• Максимальный процент ям вычисляется по размеру карты и показан сверху.\n"+
            "• Каждая новая карта имеет физический безопасный путь к золоту.\n"+
            "Это НЕ гарантирует, что агент логически сможет доказать этот путь.\n\n"+
            "ДАТЧИКИ по порядку: Stench (запах), Breeze (ветерок), Glitter (блеск),\n"+
            "Bump (стена), Scream (крик убитого Вампуса). none — отсутствие сигнала.\n"+
            "OK — безопасно; P? / W? — возможно; P! / W! — доказано.\n"+
            "Для победы требуется убить Вампуса одной стрелой и взять золото.\n"+
            "Автоагент не рискует, но ручные движения могут быть опасны.";
        JTextArea content=new JTextArea(msg); content.setEditable(false); content.setOpaque(false);
        content.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,13));
        JOptionPane.showMessageDialog(this,content,"Первый запуск: инструкция",JOptionPane.INFORMATION_MESSAGE);
    }
    private void updatePitLimit() {
        int n=((Number)size.getValue()).intValue();
        pitLimitLabel.setText("(макс. " + World.maxPitPercent(n) + "%)");
    }

    private void newGame() {
        stopAuto(null);
        try {
            int requestedSize=(Integer)size.getValue();
            int requestedPits;
            try {
                pits.commitEdit();
                requestedPits=((Number)pits.getValue()).intValue();
            } catch (java.text.ParseException ex) {
                String raw=((JSpinner.DefaultEditor)pits.getEditor()).getTextField().getText().trim();
                JOptionPane.showMessageDialog(this,"Некорректный процент ям: " + raw + ". Введите целое число.","Настройка ям",JOptionPane.WARNING_MESSAGE);
                return;
            }
            int maximum=World.maxPitPercent(requestedSize);
            if (requestedPits < 0 || requestedPits > maximum) {
                JOptionPane.showMessageDialog(this,"Для поля " + requestedSize + "×" + requestedSize +
                    " допустимо от 0 до " + maximum + "% ям. Вы указали " + requestedPits + "%.",
                    "Настройка ям",JOptionPane.WARNING_MESSAGE);
                return;
            }
            World next=null;
            long nextSeed=0;
            // Different layouts are preferred; for tiny highly constrained boards this is best-effort.
            for(int tryIndex=0;tryIndex<32;tryIndex++) {
                long proposedSeed=newMapRandom.nextLong();
                World candidate=new World(requestedSize,requestedPits/100.0,proposedSeed);
                if(agent==null || requestedSize!=mapSize || requestedPits!=mapPits ||
                    !sameLayout(agent.world(), candidate)) {
                    next=candidate; nextSeed=proposedSeed; break;
                }
                next=candidate; nextSeed=proposedSeed;
            }
            mapSize=requestedSize; mapPits=requestedPits; mapSeed=nextSeed;
            startWorld(next,"Новая случайная проходимая карта создана");
        } catch (RuntimeException ex) { JOptionPane.showMessageDialog(this,ex.getMessage(),"Ошибка генерации",JOptionPane.ERROR_MESSAGE); }
    }
    private static boolean sameLayout(World a, World b) {
        return a.debugPits().equals(b.debugPits()) && a.debugWumpus().equals(b.debugWumpus())
            && a.debugGold().equals(b.debugGold());
    }
    private void startWorld(World world, String message) {
        agent=new Agent(world);
        undoMarks.clear(); gameOverAnnounced=false;
        previouslyCertain.clear(); flashingCells.clear();
        if(highlightTimer!=null) highlightTimer.stop();
        info.setText(message); info.setForeground(Color.BLACK);
        refresh();
    }
    private void replayMap() {
        stopAuto(null);
        if(agent==null) return;
        startWorld(new World(mapSize,mapPits/100.0,mapSeed),"Та же карта начата заново; знания очищены");
    }
    private void undo() {
        stopAuto(null);
        if (agent==null || undoMarks.isEmpty()) {
            info.setText("Отменять нечего: вы на первом шаге"); return;
        }
        int keep=undoMarks.pop();
        java.util.List<String> previous=new ArrayList<>(agent.actions().subList(0,keep));
        Agent restored=new Agent(new World(mapSize,mapPits/100.0,mapSeed));
        for (String a:previous) restored.action(a);
        agent=restored; gameOverAnnounced=false;
        info.setText("Действие отменено: позиция, стрела, карта и память восстановлены.");
        refresh();
    }
    private void checkpoint() { undoMarks.push(agent.actions().size()); }
    private String faceAndMove(Direction desired) {
        Direction facing=agent.world().direction();
        if (facing.left()==desired) agent.action("left");
        else if (facing.right()==desired) agent.action("right");
        else if (facing!=desired) { agent.action("right"); agent.action("right"); }
        return agent.action("forward");
    }
    private void moveAbsolute(Direction direction) {
        stopAuto(null);
        if (agent==null || !agent.world().isAlive() || agent.world().hasGold()) return;
        checkpoint();
        String result=faceAndMove(direction);
        info.setText("Ручной ход: "+result);
        refresh(); announceEnd();
    }
    private void clickCell(Cell target) {
        stopAuto(null);
        if (!agent.world().isAlive() || agent.world().hasGold()) return;
        Cell current=agent.world().position();
        if (target.equals(current)) { info.setText("Вы уже в этой клетке"); return; }
        java.util.List<Cell> route=agent.safeRoute(target);
        boolean safe=agent.knowledge().safe().contains(target);
        if (!safe && !current.neighbors(agent.world().size()).contains(target)) {
            info.setText("Неизвестная клетка: можно рискнуть только одним соседним шагом"); return;
        }
        if (safe && route.isEmpty()) {
            info.setText("К этой безопасной клетке ещё нет известного безопасного пути"); return;
        }
        checkpoint();
        java.util.List<Cell> steps=safe?route.subList(1,route.size()):java.util.List.of(target);
        for(Cell next: steps) {
            Direction toward=null;
            for(Direction d:Direction.values()) if(agent.world().position().move(d).equals(next)) toward=d;
            if(toward==null) break;
            faceAndMove(toward);
            if(!agent.world().isAlive()) break;
        }
        info.setText("Ручной маршрут: "+agent.world().position().label());
        refresh(); announceEnd();
    }
    private void announceEnd() {
        World w=agent.world();
        if(gameOverAnnounced) return;
        if(!w.isAlive()) {
            gameOverAnnounced=true;
            info.setForeground(new Color(170,35,35));
            info.setText("☠ ИГРА ОКОНЧЕНА — охотник погиб. Можно отменить ход или повторить карту.");
            JOptionPane.showMessageDialog(this,"Охотник погиб. Нажмите «Отменить действие» или «Повторить карту».",
                "Игра окончена",JOptionPane.ERROR_MESSAGE);
        } else if (w.hasGold()) {
            gameOverAnnounced=true;
            info.setForeground(new Color(25,120,55));
            info.setText("★ ПОБЕДА: золото получено после победы над Вампусом!");
            JOptionPane.showMessageDialog(this,"Победа! Вампус убит, золото получено.",
                "Победа",JOptionPane.INFORMATION_MESSAGE);
        }
    }
    private void stopAuto(String message) {
        if (autoTimer != null) {
            autoTimer.stop();
            autoTimer=null;
        }
        if (playButton != null) playButton.setEnabled(true);
        if (pauseButton != null) pauseButton.setEnabled(false);
        if (message != null && info != null) info.setText(message);
    }

    private void startAuto() {
        if (agent==null || !agent.world().isAlive() || agent.world().hasGold()) return;
        stopAuto(null);
        remainingAutoSteps=((Number)autoSteps.getValue()).intValue();
        int delay=((Number)autoDelay.getValue()).intValue();
        playButton.setEnabled(false);
        pauseButton.setEnabled(true);
        // Swing Timer fires on the EDT, repainting after each individual decision.
        autoTimer=new javax.swing.Timer(delay, e -> {
            if (remainingAutoSteps<=0 || !agent.world().isAlive() || agent.world().hasGold()) {
                stopAuto("Автопрохождение завершено");
                announceEnd();
                return;
            }
            String result=autoAction();
            remainingAutoSteps--;
            if (result.startsWith("Остановка") || !agent.world().isAlive()
                    || agent.world().hasGold() || remainingAutoSteps==0) {
                stopAuto(result.startsWith("Остановка") ? result : null);
                announceEnd();
            }
        });
        autoTimer.setInitialDelay(0);
        autoTimer.start();
    }

    private String autoAction() {
        checkpoint();
        String result=agent.step();
        if (!undoMarks.isEmpty() && agent.actions().size()==undoMarks.peek()) undoMarks.pop();
        info.setForeground(Color.BLACK);
        info.setText("Решение агента: " + agent.reason() + " | " + result);
        refresh();
        announceEnd();
        return result;
    }

    private void handle(String command) {
        stopAuto(null);
        if (agent==null) return;
        if(!agent.world().isAlive() || agent.world().hasGold()) { announceEnd();return; }
        if (command.equals("auto-one")) {
            autoAction();
            return;
        }
        checkpoint();
        String result=agent.action(command);
        info.setForeground(Color.BLACK);
        info.setText("Ручное действие: " + result);
        refresh(); announceEnd();
    }
    private void refresh() {
        if (agent == null) return;
        World w = agent.world();
        Knowledge kb = agent.knowledge();
        int n = w.size();
        boolean debug = reveal.isSelected();
        Set<Cell> known = kb.observations().keySet();
        java.util.Map<Cell, java.util.List<Integer>> trailVisits = new HashMap<>();
        java.util.List<Cell> actualTrail=agent.trail();
        for (int stepIndex=0;stepIndex<actualTrail.size();stepIndex++)
            trailVisits.computeIfAbsent(actualTrail.get(stepIndex), unused->new ArrayList<>()).add(stepIndex);

        Set<Cell> certainNow = new HashSet<>(kb.certainPits());
        if (w.isWumpusAlive()) certainNow.addAll(kb.certainWumpus());
        Set<Cell> newlyCertain = new HashSet<>(certainNow);
        newlyCertain.removeAll(previouslyCertain);
        previouslyCertain = certainNow;
        if (!newlyCertain.isEmpty()) {
            flashingCells.addAll(newlyCertain);
            if (highlightTimer != null) highlightTimer.stop();
            highlightTimer = new javax.swing.Timer(950, e -> {
                flashingCells.clear();
                highlightTimer.stop();
                refresh();
            });
            highlightTimer.setRepeats(false);
            highlightTimer.start();
        }

        board.removeAll();
        board.setLayout(new GridLayout(n, n, 2, 2));
        board.setBackground(new Color(62, 83, 110));
        for (int r = 0; r < n; r++) for (int c = 0; c < n; c++) {
            Cell cell = new Cell(r, c);
            boolean visited = known.contains(cell);
            boolean knownPit = kb.certainPits().contains(cell);
            boolean knownMonster = w.isWumpusAlive() && kb.certainWumpus().contains(cell);
            boolean pitQuestion = kb.possiblePits().contains(cell) && !knownPit;
            boolean monsterQuestion = w.isWumpusAlive() && kb.possibleWumpus().contains(cell)
                && !knownMonster && !kb.safe().contains(cell) && !knownPit
                && kb.observations().entrySet().stream().anyMatch(e ->
                    e.getValue().stench() && e.getKey().neighbors(n).contains(cell));
            boolean uncertain = pitQuestion || monsterQuestion;
            boolean actualPit = debug && w.debugPits().contains(cell);
            boolean actualMonster = debug && w.isWumpusAlive() && w.debugWumpus().equals(cell);
            boolean deadMonster = !w.isWumpusAlive() && cell.equals(agent.inferredWumpus());
            boolean showPit = knownPit || actualPit;
            boolean showMonster = knownMonster || actualMonster;
            // Gold stays on the knowledge map once physically discovered,
            // but is not disclosed merely by adjacent Glitter signals.
            boolean showGold = !w.hasGold() && ((debug && w.debugGold().equals(cell))
                || cell.equals(agent.discoveredGold()));

            // In normal mode signals are shown only after visiting a cell.
            // In debug mode signals throughout the field are visible.
            Percept signals = debug ? w.debugSenseAt(cell) : kb.observations().get(cell);
            boolean breeze = signals != null && signals.breeze() && !showPit && !showMonster;
            boolean stench = signals != null && signals.stench() && w.isWumpusAlive() && !showPit && !showMonster;
            boolean glitter = signals != null && signals.glitter() && !showPit && !showMonster;
            boolean anySignal = breeze || stench || glitter;

            StringBuilder label = new StringBuilder("<html><center><font size='-2'>")
                .append(cell.label()).append("</font><br>");
            if (w.position().equals(cell)) label.append("<font color='#2359bf'><b>H ")
                .append(w.direction().sign).append("</b></font> ");
            java.util.List<Integer> visits=trailVisits.get(cell);
            if (visits != null) {
                label.append("<font color='#305F9B'>шаг ");
                label.append(visits.get(visits.size()-1));
                if (visits.size()>1) label.append(" (×").append(visits.size()).append(")");
                label.append("</font> ");
            }
            if (visited) label.append("visited ");
            if (agent.certainGold().contains(cell) && !showGold)
                label.append("<font color='#a57910'><b>G!</b></font> ");
            if (kb.safe().contains(cell)) label.append("<font color='green'>OK</font> ");
            if (knownPit) label.append("<font color='red'><b>P!</b></font> ");
            else if (pitQuestion) label.append("<b>P?</b> ");
            if (knownMonster) label.append("<font color='red'><b>W!</b></font> ");
            if (deadMonster) label.append("<font color='gray'><b>W †</b></font> ");
            else if (monsterQuestion) label.append("<b>W?</b> ");
            label.append("</center></html>");

            JPanel tile = new JPanel(new BorderLayout());
            JLabel caption = new JLabel(label.toString(), SwingConstants.CENTER);
            caption.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
            tile.add(caption, BorderLayout.CENTER);
            if (showPit || showMonster || deadMonster || showGold || anySignal) {
                JPanel pictures = new JPanel() {
                    @Override protected void paintComponent(Graphics graphics) {
                        super.paintComponent(graphics);
                        Graphics2D g = (Graphics2D) graphics.create();
                        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                            RenderingHints.VALUE_ANTIALIAS_ON);
                        int count = (showPit ? 1 : 0) + (showMonster || deadMonster ? 1 : 0)
                            + (showGold ? 1 : 0) + (breeze ? 1 : 0)
                            + (stench ? 1 : 0) + (glitter ? 1 : 0);
                        // Fit all symbols into narrow cells without clipping at any zoom level.
                        double factor = Math.max(0.1, Math.min(3.0, Math.min(
                            (getWidth() - 6.0) / Math.max(1, count * 32.0),
                            (getHeight() - 4.0) / 32.0)));
                        g.scale(factor, factor);
                        int x = (int)((getWidth() / factor - count * 32) / 2);
                        if (showPit) {
                            g.setColor(new Color(120, 90, 65)); g.fillOval(x - 2, 3, 34, 23);
                            g.setColor(new Color(27, 29, 42)); g.fillOval(x + 1, 6, 28, 17);
                            x += 32;
                        }
                        if (showMonster || deadMonster) {
                            g.setColor(deadMonster ? new Color(130, 130, 130) : new Color(104, 58, 132));
                            g.fillRoundRect(x + 1, 7, 28, 22, 11, 11);
                            g.fillPolygon(new int[]{x+3,x+9,x+12}, new int[]{12,0,12}, 3);
                            g.fillPolygon(new int[]{x+18,x+22,x+27}, new int[]{12,0,12}, 3);
                            g.setColor(new Color(255, 225, 120));
                            if (deadMonster) {
                                g.setColor(new Color(55,55,55));
                                g.drawLine(x+7,14,x+12,20); g.drawLine(x+12,14,x+7,20);
                                g.drawLine(x+19,14,x+24,20); g.drawLine(x+24,14,x+19,20);
                            } else {
                                g.fillOval(x+7,14,6,6); g.fillOval(x+19,14,6,6);
                            }
                            x += 32;
                        }
                        if (showGold) {
                            g.setColor(new Color(150, 105, 12));
                            g.fillRoundRect(x, 8, 29, 18, 6, 6);
                            g.setColor(new Color(249, 194, 35)); g.fillOval(x, 3, 29, 15);
                            g.setColor(new Color(255, 225, 105)); g.drawOval(x+3,5,23,10);
                            x += 32;
                        }
                        if (breeze) {
                            g.setColor(new Color(43, 141, 188));
                            g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND,
                                BasicStroke.JOIN_ROUND));
                            g.drawArc(x+2,5,25,11,185,205);
                            g.drawArc(x+5,13,23,9,190,205);
                            g.drawArc(x+1,21,21,8,175,185);
                            x += 32;
                        }
                        if (stench) {
                            g.setColor(new Color(154, 113, 169, 185));
                            g.fillOval(x+3,15,18,12); g.fillOval(x+12,10,18,16);
                            g.fillOval(x+8,4,11,13);
                            g.setColor(new Color(116,75,130));
                            g.drawArc(x+9,0,10,13,80,190);
                            x += 32;
                        }
                        if (glitter) {
                            g.setColor(new Color(231, 173, 23));
                            g.setStroke(new BasicStroke(2.3f));
                            g.drawLine(x+16,2,x+16,27); g.drawLine(x+4,14,x+28,14);
                            g.drawLine(x+8,6,x+24,22); g.drawLine(x+8,22,x+24,6);
                        }
                        g.dispose();
                    }
                };
                pictures.setOpaque(false);
                pictures.setPreferredSize(new Dimension(40, 34));
                tile.add(pictures, BorderLayout.SOUTH);
            }
            tile.setOpaque(true);
            Color background;
            if (flashingCells.contains(cell)) background = new Color(255, 238, 165);
            else if (showPit || showMonster) background = new Color(255, 216, 216);
            else if (deadMonster) background = new Color(225, 225, 225);
            else if (w.position().equals(cell)) background = new Color(209, 226, 253);
            else if (uncertain) background = new Color(255, 247, 206);
            else if (visited) background = new Color(205, 237, 214);
            else if (kb.safe().contains(cell)) background = new Color(233, 248, 237);
            else if (debug && anySignal) background = new Color(255, 247, 206);
            else background = Color.WHITE;
            tile.setBackground(background);
            tile.setBorder(BorderFactory.createLineBorder(new Color(150, 160, 170)));
            tile.setToolTipText("Клетка " + cell.label() +
                (uncertain ? " — есть гипотеза об опасности" :
                 anySignal ? " — обнаружен признак" : " — нажмите для перемещения"));
            tile.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            java.awt.event.MouseAdapter listener = new java.awt.event.MouseAdapter() {
                @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                    clickCell(cell);
                }
            };
            tile.addMouseListener(listener);
            caption.addMouseListener(listener);
            for (Component comp : tile.getComponents())
                if (comp != caption) comp.addMouseListener(listener);
            board.add(tile);
        }
        facingLabel.setText("Направление выстрела: " + w.direction().sign);
        status.setText("Позиция: " + w.position().label() + " " + w.direction().sign + "\n" +
            "Стрела: " + (w.hasArrow() ? "есть" : "нет") + "\n" +
            "Вампус: " + (w.isWumpusAlive() ? "жив" : "убит") + "\n" +
            "Гипотезы о золоте: " + Knowledge.labels(agent.possibleGold()) + "\n" +
            "Золото доказано: " + Knowledge.labels(agent.certainGold()) + "\n" +
            "Состояние: " + (!w.isAlive() ? "поражение" : w.hasGold() ? "ПОБЕДА" : "игра идёт") + "\n" +
            "Измерение: " + w.sense().display() + "\n" +
            "Порядок: Stench(запах), Breeze(ветерок),\n" +
            "Glitter(блеск в соседней с золотом клетке), Bump(стена), Scream(крик)\n" +
            "none = сигнала нет\n\n" +
            String.join("\n", kb.explanations()));
        status.setCaretPosition(0); // Show current explanation from its beginning after each step.
        log.setText(String.join("\n", agent.history()));
        log.setCaretPosition(log.getDocument().getLength());
        if (w.isAlive() && !w.hasGold()) info.setForeground(Color.BLACK);
        board.revalidate();
        board.repaint();
        SwingUtilities.invokeLater(this::updateBoardSize);
    }
    private void updateBoardSize() {
        if (board == null || boardScroll == null || agent == null) return;
        int n=agent.world().size();
        Dimension view=boardScroll.getViewport().getExtentSize();
        if (view.width < 50 || view.height < 50) return;
        int pixels=Math.max(28, Math.min(180, Math.min((view.width-5)/n, (view.height-5)/n)));
        Dimension target=new Dimension(n*pixels,n*pixels);
        if (!target.equals(board.getPreferredSize())) {
            board.setPreferredSize(target);
        }
        // Keep the icon area proportional to the cell size, including on resize.
        int iconHeight=Math.max(14,Math.min(88,(int)Math.round(pixels*0.42)));
        for (Component component:board.getComponents()) {
            if (!(component instanceof JPanel tile)) continue;
            BorderLayout layout=(BorderLayout)tile.getLayout();
            Component picture=layout.getLayoutComponent(BorderLayout.SOUTH);
            if (picture != null && picture.getPreferredSize().height != iconHeight)
                picture.setPreferredSize(new Dimension(pixels,iconHeight));
        }
        board.revalidate();
        board.repaint();
    }
    public static void main(String[] args) {
        SwingUtilities.invokeLater(()->new Main().setVisible(true));
    }
}
