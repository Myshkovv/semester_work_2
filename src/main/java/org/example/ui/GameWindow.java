package org.example.ui;

import org.example.game.GameMap;
import org.example.game.GameSnapshot;
import org.example.game.GameSnapshot.Phase;
import org.example.game.GameSnapshot.Winner;
import org.example.game.GameState;
import org.example.presentation.GamePresenter;
import org.example.presentation.GameView;
import org.example.presentation.SidebarState;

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

public final class GameWindow implements GameView {
    private final GamePanel panel = new GamePanel(new GameMap());
    private final MatchBanner banner = new MatchBanner(panel);
    private final BattleSidebar sidebar = new BattleSidebar();
    private final ConnectionMenu menu;
    private final CardLayout cards = new CardLayout();
    private final JPanel screens = new JPanel(cards);

    private final JLabel networkStatus = new JLabel();
    private final JLabel matchStatus = new JLabel(" ", SwingConstants.CENTER);
    private final JLabel timerStatus = new JLabel();
    private final JLabel baseHealth = new JLabel("HP базы —");
    private final JLabel cellStatus = new JLabel(" ", SwingConstants.CENTER);
    private final JButton startButton = new JButton("Начать бой");
    private final JButton endRoundButton = new JButton("Завершить раунд");
    private final JButton newGameButton = new JButton("Новая игра");
    private final JButton swapRolesButton = new JButton("Поменяться ролями");

    public GameWindow(int defaultPort) {
        menu = new ConnectionMenu(defaultPort);
        screens.add(menu, "menu");
        screens.add(createGameScreen(), "game");
    }

    public void show(GamePresenter presenter) {
        bindActions(presenter);
        JFrame frame = new JFrame("Штурм базы");
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                presenter.close();
            }
        });
        frame.setContentPane(screens);
        frame.pack();
        frame.setLocationByPlatform(true);
        frame.setVisible(true);
    }

    private void bindActions(GamePresenter presenter) {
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
    }

    private JPanel createGameScreen() {
        JPanel gameScreen = new JPanel(new BorderLayout());
        gameScreen.add(createHeader(), BorderLayout.NORTH);
        gameScreen.add(sidebar, BorderLayout.WEST);
        gameScreen.add(banner.view(), BorderLayout.CENTER);
        return gameScreen;
    }

    private JPanel createHeader() {
        timerStatus.setFont(timerStatus.getFont().deriveFont(Font.BOLD));
        timerStatus.setVisible(false);
        baseHealth.setFont(baseHealth.getFont().deriveFont(Font.BOLD));
        swapRolesButton.setToolTipText("Поменять роли и начать новую игру");
        startButton.setEnabled(false);
        startButton.setVisible(false);
        endRoundButton.setVisible(false);
        newGameButton.setVisible(false);
        swapRolesButton.setVisible(false);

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
        return header;
    }

    @Override
    public void showStatus(String status) {
        menu.showStatus(status);
        networkStatus.setText(status);
    }

    @Override
    public void setConnectionEnabled(boolean enabled) {
        menu.setConnectionEnabled(enabled);
    }

    @Override
    public void showNotice(String message) {
        cellStatus.setText(message);
    }

    @Override
    public void showAnnouncement(Announcement announcement) {
        banner.showAnnouncement(announcement);
    }

    @Override
    public void showGame(GameSnapshot snapshot, RoundControls controls, SidebarState sidebarState) {
        panel.showState(snapshot);
        cards.show(screens, snapshot == null ? "menu" : "game");
        setAvailable(startButton, controls.canStart());
        setAvailable(endRoundButton, controls.canEnd());
        setAvailable(newGameButton, controls.canRestart());
        setAvailable(swapRolesButton, controls.canSwapRoles());
        sidebar.showState(sidebarState);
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
    }

    private static void setAvailable(JButton button, boolean available) {
        button.setEnabled(available);
        button.setVisible(available);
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
