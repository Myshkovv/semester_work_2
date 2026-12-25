package org.example.ui;

import org.example.game.Fighter;
import org.example.game.GameMap;
import org.example.game.GameSnapshot;
import org.example.game.GameSnapshot.Cell;
import org.example.game.Tower;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

public final class GamePanel extends JPanel {
    private static final Color GROUND = new Color(211, 226, 190);
    private static final Color MOUNTAIN = new Color(106, 112, 121);
    private static final Color BASE = new Color(193, 124, 61);
    private static final Color SPAWN = new Color(88, 158, 195);
    private static final Color GRID = new Color(77, 94, 77);
    private static final Color TOWER = new Color(63, 53, 105);
    private static final Color FIGHTER = new Color(192, 49, 68);
    private static final Color HP_EMPTY = new Color(55, 58, 52);
    private static final Color HP_FILL = new Color(49, 160, 87);

    private final GameMap map;
    private Map<Cell, Tower> towers = Map.of();
    private List<Fighter> fighters = List.of();

    public GamePanel(GameMap map) {
        this.map = map;
        setPreferredSize(new Dimension(720, 720));
    }

    public void showState(GameSnapshot snapshot) {
        towers = snapshot == null ? Map.of() : snapshot.towers();
        fighters = snapshot == null ? List.of() : snapshot.fighters();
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

        int inset = cellSize / 5;
        int size = cellSize - 2 * inset;
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                int left = board.x + x * cellSize;
                int top = board.y + y * cellSize;

                graphics.setColor(switch (map.tileAt(x, y)) {
                    case GROUND -> GROUND;
                    case MOUNTAIN -> MOUNTAIN;
                    case BASE -> BASE;
                    case SPAWN -> SPAWN;
                });
                graphics.fillRect(left, top, cellSize, cellSize);
                graphics.setColor(GRID);
                graphics.drawRect(left, top, cellSize - 1, cellSize - 1);

                Cell cell = new Cell(x, y);
                Tower tower = towers.get(cell);
                if (tower != null) {
                    graphics.setColor(TOWER);
                    graphics.fillRect(left + inset, top + inset, size, size);
                    drawHealth(graphics, left, top, cellSize, tower.hp(), Tower.MAX_HP);
                }
            }
        }

        for (Fighter fighter : fighters) {
            int left = board.x + fighter.cell().x() * cellSize;
            int top = board.y + fighter.cell().y() * cellSize;
            graphics.setColor(FIGHTER);
            graphics.fillOval(left + inset, top + inset, size, size);
            drawHealth(graphics, left, top, cellSize, fighter.hp(), Fighter.MAX_HP);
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
