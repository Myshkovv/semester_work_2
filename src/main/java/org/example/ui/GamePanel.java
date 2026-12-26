package org.example.ui;

import org.example.game.GameMap;
import org.example.game.GameState;
import org.example.game.enums.FighterType;
import org.example.game.enums.Phase;
import org.example.game.enums.Tile;
import org.example.game.model.Cell;
import org.example.game.model.Fighter;
import org.example.game.model.GameSnapshot;
import org.example.game.model.Tower;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

public final class GamePanel extends JPanel {
    private static final Color SPAWN = new Color(83, 182, 255, 145);
    private static final Color RANGE_TINT = new Color(255, 215, 108, 76);
    private static final Color GRID = new Color(15, 55, 30, 65);
    private static final Color HP_EMPTY = new Color(55, 58, 52);
    private static final Color HP_FILL = new Color(255, 60, 90);
    private static final Color FIRE_OUTER = new Color(245, 83, 24);
    private static final Color FIRE_INNER = new Color(255, 204, 66);
    private static final int[] FIRE_X = {6, 4, 7, 9, 13, 12, 17, 17, 21, 20, 16, 10};
    private static final int[] FIRE_Y = {22, 17, 11, 14, 10, 5, 9, 14, 12, 19, 22, 23};
    private static final int[] FLAME_CORE_X = {10, 8, 11, 13, 15, 18, 16};
    private static final int[] FLAME_CORE_Y = {22, 18, 15, 18, 13, 19, 22};
    private static final long HIT_DURATION_NANOS = TimeUnit.MILLISECONDS.toNanos(500);

    private final GameMap map;
    private final Cell base;
    private final BufferedImage grassSprite = GameSprites.load("grass.png");
    private final BufferedImage mountainSprite = GameSprites.load("mountain.png");
    private final BufferedImage baseSprite = GameSprites.load("base.png");
    private Set<Cell> coveredCells = Set.of();

    private final Map<Cell, Long> fireEndTimes = new HashMap<>();
    private final Timer effectTimer = new Timer(25, event -> updateHitEffects());
    private GameSnapshot snapshot;

    public GamePanel(GameMap map) {
        this.map = map;
        this.base = findBase(map);
        setPreferredSize(new Dimension(650, 650));
    }

    public void showState(GameSnapshot next) {
        if (next == null || snapshot == null
                || next.roundId() != snapshot.roundId() || next.phase() == Phase.SETUP) {
            fireEndTimes.clear();
            effectTimer.stop();
        } else if (snapshot.phase() == Phase.BATTLE) {
            recordHits(snapshot, next);
        }
        coveredCells = findCoveredCells(next);
        snapshot = next;
        repaint();
    }

    private void recordHits(GameSnapshot previous, GameSnapshot current) {
        long endTime = System.nanoTime() + HIT_DURATION_NANOS;
        if (current.baseHp() < previous.baseHp()) {
            fireEndTimes.put(base, endTime);
        }
        previous.towers().forEach((cell, oldTower) -> {
            Tower newTower = current.towers().get(cell);
            if (newTower == null || newTower.hp() < oldTower.hp()) {
                fireEndTimes.put(cell, endTime);
            }
        });
        if (!fireEndTimes.isEmpty() && !effectTimer.isRunning()) {
            effectTimer.start();
        }
    }

    private Set<Cell> findCoveredCells(GameSnapshot next) {
        if (next == null || next.towers().isEmpty()) {
            return Set.of();
        }
        Set<Cell> cells = new HashSet<>();
        for (Tower tower : next.towers().values()) {
            int range = tower.type().range();
            for (int y = Math.max(0, tower.cell().y() - range);
                 y <= Math.min(map.height() - 1, tower.cell().y() + range); y++) {
                for (int x = Math.max(0, tower.cell().x() - range);
                     x <= Math.min(map.width() - 1, tower.cell().x() + range); x++) {
                    Cell cell = new Cell(x, y);
                    if (tower.covers(cell)) {
                        cells.add(cell);
                    }
                }
            }
        }
        return cells;
    }

    private static Cell findBase(GameMap map) {
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                if (map.tileAt(x, y) == Tile.BASE) {
                    return new Cell(x, y);
                }
            }
        }
        throw new IllegalStateException("На карте нет базы");
    }

    private void updateHitEffects() {
        long now = System.nanoTime();
        fireEndTimes.values().removeIf(endTime -> now - endTime >= 0);
        if (fireEndTimes.isEmpty()) {
            effectTimer.stop();
        }
        repaint();
    }

    public void addCellClickListener(BiConsumer<Integer, Integer> onCellClick) {
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                Rectangle board = boardBounds();
                if (SwingUtilities.isLeftMouseButton(event) && board.contains(event.getPoint())) {
                    int cellSize = board.width / map.width();
                    int x = (event.getX() - board.x) / cellSize;
                    int y = (event.getY() - board.y) / cellSize;
                    onCellClick.accept(x, y);
                }
            }
        });
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);

        Rectangle board = boardBounds();
        int cellSize = board.width / map.width();
        if (cellSize == 0) {
            return;
        }

        Graphics2D canvas = (Graphics2D) graphics.create();
        try {
            canvas.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            drawBoard(canvas, board, cellSize);
            if (snapshot != null) {
                for (Fighter fighter : snapshot.fighters()) {
                    Cell cell = fighter.cell();
                    int left = board.x + cell.x() * cellSize;
                    int top = board.y + cell.y() * cellSize;
                    int height = fighter.type() == FighterType.HEAVY ? cellSize * 7 / 10 : cellSize * 3 / 5;
                    drawSprite(canvas, GameSprites.fighter(fighter.type()), left, top, cellSize, height);
                    drawHealth(canvas, left, top, cellSize, fighter.hp(), fighter.type().maxHp());
                }
            }

            long now = System.nanoTime();
            fireEndTimes.forEach((cell, endTime) -> {
                long remaining = endTime - now;
                if (remaining > 0) {
                    int left = board.x + cell.x() * cellSize;
                    int top = board.y + cell.y() * cellSize;
                    float opacity = Math.min(1f, (float) remaining / HIT_DURATION_NANOS);
                    drawFire(canvas, left, top, cellSize, opacity);
                }
            });
        } finally {
            canvas.dispose();
        }
    }

    private void drawBoard(Graphics2D canvas, Rectangle board, int cellSize) {
        Map<Cell, Tower> towers = snapshot == null ? Map.of() : snapshot.towers();
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                int left = board.x + x * cellSize;
                int top = board.y + y * cellSize;
                Cell cell = new Cell(x, y);
                Tile tile = map.tileAt(x, y);
                canvas.drawImage(grassSprite, left, top, cellSize, cellSize, null);
                if (tile == Tile.SPAWN) {
                    canvas.setColor(SPAWN);
                    canvas.fillRect(left, top, cellSize, cellSize);
                }
                if (coveredCells.contains(cell)) {
                    canvas.setColor(RANGE_TINT);
                    canvas.fillRect(left, top, cellSize, cellSize);
                }
                canvas.setColor(GRID);
                canvas.drawRect(left, top, cellSize - 1, cellSize - 1);

                if (tile == Tile.MOUNTAIN) {
                    drawSprite(canvas, mountainSprite, left, top, cellSize, cellSize - 3);
                } else if (tile == Tile.BASE) {
                    drawSprite(canvas, baseSprite, left, top, cellSize, cellSize - 2);
                    int baseHp = snapshot == null ? GameState.BASE_MAX_HP : snapshot.baseHp();
                    drawHealth(canvas, left, top, cellSize, baseHp, GameState.BASE_MAX_HP);
                }

                Tower tower = towers.get(cell);
                if (tower != null) {
                    drawSprite(canvas, GameSprites.tower(tower.type()), left, top, cellSize, cellSize - 2);
                    drawHealth(canvas, left, top, cellSize, tower.hp(), tower.type().maxHp());
                }
            }
        }
    }

    private static void drawSprite(Graphics2D canvas, BufferedImage sprite, int left, int top,
                                   int cellSize, int maxHeight) {
        double scale = Math.min((double) cellSize / sprite.getWidth(),
                (double) Math.max(1, maxHeight) / sprite.getHeight());
        int width = Math.max(1, (int) Math.round(sprite.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(sprite.getHeight() * scale));
        canvas.drawImage(sprite, left + (cellSize - width) / 2, top + (cellSize - height) / 2,
                width, height, null);
    }

    private static void drawFire(Graphics2D canvas, int left, int top, int cellSize, float opacity) {
        Graphics2D fire = (Graphics2D) canvas.create(left, top, cellSize, cellSize);
        try {
            fire.scale(cellSize / 24.0, cellSize / 24.0);
            fire.setComposite(AlphaComposite.SrcOver.derive(opacity));
            fire.setColor(FIRE_OUTER);
            fire.fillPolygon(FIRE_X, FIRE_Y, FIRE_X.length);
            fire.setColor(FIRE_INNER);
            fire.fillPolygon(FLAME_CORE_X, FLAME_CORE_Y, FLAME_CORE_X.length);
        } finally {
            fire.dispose();
        }
    }

    private void drawHealth(Graphics graphics, int left, int top, int cellSize, int hp, int maxHp) {
        if (cellSize < 12) {
            return;
        }
        int width = cellSize * 3 / 4;
        int x = left + (cellSize - width) / 2;
        int y = top + 2;
        int height = Math.max(2, cellSize / 10);

        graphics.setColor(HP_EMPTY);
        graphics.fillRect(x, y, width, height);
        graphics.setColor(HP_FILL);
        graphics.fillRect(x, y, width * hp / maxHp, height);
    }

    private Rectangle boardBounds() {
        int cellSize = Math.min(getWidth() / map.width(), getHeight() / map.height());
        int boardWidth = cellSize * map.width();
        int boardHeight = cellSize * map.height();
        return new Rectangle(
                (getWidth() - boardWidth) / 2,
                (getHeight() - boardHeight) / 2,
                boardWidth,
                boardHeight
        );
    }
}
