package org.example.ui;

import org.example.game.GameMap;
import org.example.game.GameSnapshot;
import org.example.game.GameSnapshot.Phase;
import org.example.game.GameSnapshot.Winner;
import org.example.game.GameState;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.text.ParseException;

public final class GameWindow {
    public void show() {
        GameMap map = new GameMap();
        GamePanel panel = new GamePanel(map);
        MatchBanner banner = new MatchBanner(panel);
        BattleSidebar sidebar = new BattleSidebar();
        ConnectionMenu menu = new ConnectionMenu();
        CardLayout cards = new CardLayout();
        JPanel screens = new JPanel(cards);
        JLabel networkStatus = new JLabel();
        JLabel matchStatus = new JLabel(" ", SwingConstants.CENTER);
        JLabel timerStatus = new JLabel();
        timerStatus.setFont(timerStatus.getFont().deriveFont(Font.BOLD));
        timerStatus.setVisible(false);
        JLabel baseHealth = new JLabel("HP базы —");
        baseHealth.setFont(baseHealth.getFont().deriveFont(Font.BOLD));
        JLabel cellStatus = new JLabel(" ", SwingConstants.CENTER);
        JButton startButton = new JButton("Начать бой");
        startButton.setEnabled(false);
        startButton.setVisible(false);
        JButton endRoundButton = new JButton("Завершить раунд");
        endRoundButton.setVisible(false);
        JButton newGameButton = new JButton("Новая игра");
        newGameButton.setVisible(false);
        JButton swapRolesButton = new JButton("Поменяться ролями");
        swapRolesButton.setToolTipText("Поменять роли и начать новую игру");
        swapRolesButton.setVisible(false);

        GamePresenter presenter = new GamePresenter(
                status -> {
                    menu.showStatus(status);
                    networkStatus.setText(status);
                },
                menu::setConnectionEnabled, cellStatus::setText,
                (snapshot, controls) -> {
                    panel.showState(snapshot);
                    cards.show(screens, snapshot == null ? "menu" : "game");
                    startButton.setEnabled(controls.canStart());
                    startButton.setVisible(controls.canStart());
                    endRoundButton.setEnabled(controls.canEnd());
                    endRoundButton.setVisible(controls.canEnd());
                    newGameButton.setEnabled(controls.canRestart());
                    newGameButton.setVisible(controls.canRestart());
                    swapRolesButton.setEnabled(controls.canSwapRoles());
                    swapRolesButton.setVisible(controls.canSwapRoles());
                    sidebar.showState(snapshot, controls.role());
                    matchStatus.setText(snapshot == null ? " " : describe(snapshot));
                    boolean battle = snapshot != null && snapshot.phase() == Phase.BATTLE;
                    timerStatus.setVisible(battle);
                    if (battle) {
                        int seconds = snapshot.secondsLeft();
                        timerStatus.setText(String.format("Осталось %02d:%02d", seconds / 60, seconds % 60));
                    }
                    String baseHp = snapshot == null ? "—" : snapshot.baseHp() + "/" + GameState.BASE_MAX_HP;
                    baseHealth.setText("HP базы " + baseHp);
                    if (snapshot == null) {
                        cellStatus.setText(" ");
                    }
                }, banner::showAnnouncement
        );
        menu.bind(presenter);
        startButton.addActionListener(event -> presenter.startBattle());
        endRoundButton.addActionListener(event -> presenter.endRound());
        newGameButton.addActionListener(event -> presenter.newGame());
        swapRolesButton.addActionListener(event -> presenter.swapRolesAndStart());
        panel.addCellClickListener((x, y) -> {
            cellStatus.setText(" ");
            try {
                presenter.onCellClick(x, y, sidebar.readGroupSize(), sidebar.selectedTower(), sidebar.selectedFighter());
            } catch (ParseException exception) {
                cellStatus.setText("Выбери доступное число бойцов");
            }
        });

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT));
        toolbar.add(startButton);
        toolbar.add(endRoundButton);
        toolbar.add(newGameButton);
        toolbar.add(swapRolesButton);
        toolbar.add(networkStatus);

        JPanel header = new JPanel(new BorderLayout());
        header.add(toolbar, BorderLayout.NORTH);
        JPanel roundInfo = new JPanel(new FlowLayout(FlowLayout.CENTER, 16, 2));
        roundInfo.add(matchStatus);
        roundInfo.add(timerStatus);
        roundInfo.add(baseHealth);
        header.add(roundInfo, BorderLayout.CENTER);
        header.add(cellStatus, BorderLayout.SOUTH);

        JFrame frame = new JFrame("Штурм базы");
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                presenter.close();
            }
        });
        JPanel gameScreen = new JPanel(new BorderLayout());
        gameScreen.add(header, BorderLayout.NORTH);
        gameScreen.add(sidebar, BorderLayout.WEST);
        gameScreen.add(banner.view(), BorderLayout.CENTER);
        screens.add(menu, "menu");
        screens.add(gameScreen, "game");
        frame.setContentPane(screens);
        frame.pack();
        frame.setLocationByPlatform(true);
        frame.setVisible(true);
    }

    private static String describe(GameSnapshot snapshot) {
        String phase = switch (snapshot.phase()) {
            case SETUP -> "Подготовка";
            case ATTACK_INTRO -> "Начало атаки";
            case BATTLE -> "Бой";
            case FINISHED -> snapshot.winner() == Winner.ATTACKER
                    ? "База разрушена. Победа атакующего"
                    : "База выстояла. Победа защитника";
        };
        return "Раунд " + snapshot.round() + "/" + GameState.MAX_ROUNDS + " — " + phase
                + "   |   Игроки " + snapshot.players() + "/2";
    }
}
