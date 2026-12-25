package org.example;

import org.example.game.GameMap;
import org.example.game.GameSnapshot;
import org.example.game.GameSnapshot.Phase;
import org.example.game.GameSnapshot.Winner;
import org.example.game.GameState;
import org.example.ui.GamePanel;
import org.example.ui.GamePresenter;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.text.ParseException;

public class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(Main::showWindow);
    }

    private static void showWindow() {
        GameMap map = new GameMap();
        GamePanel panel = new GamePanel(map);
        JLabel networkStatus = new JLabel("Нет подключения");
        JLabel matchStatus = new JLabel(" ", SwingConstants.CENTER);
        JLabel timerStatus = new JLabel();
        timerStatus.setFont(timerStatus.getFont().deriveFont(Font.BOLD));
        timerStatus.setVisible(false);
        JLabel towerStock = new JLabel("Башен в запасе —");
        towerStock.setFont(towerStock.getFont().deriveFont(Font.BOLD));
        JLabel baseHealth = new JLabel("HP базы —");
        baseHealth.setFont(baseHealth.getFont().deriveFont(Font.BOLD));
        JLabel fighterStock = new JLabel("Бойцов в запасе —");
        fighterStock.setFont(fighterStock.getFont().deriveFont(Font.BOLD));
        JLabel cellStatus = new JLabel("Нажми на клетку", SwingConstants.CENTER);
        SpinnerNumberModel groupSize = new SpinnerNumberModel(1, 1, GameState.FIGHTERS_PER_ROUND, 1);
        JSpinner groupSpinner = new JSpinner(groupSize);
        JLabel groupLabel = new JLabel("Бойцов за высадку");
        groupLabel.setLabelFor(groupSpinner);
        JPanel deploymentControls = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 0));
        deploymentControls.add(groupLabel);
        deploymentControls.add(groupSpinner);
        deploymentControls.setVisible(false);
        JButton connectButton = new JButton("Подключиться");
        JButton startButton = new JButton("Начать бой");
        startButton.setEnabled(false);
        JButton endRoundButton = new JButton("Завершить раунд");
        endRoundButton.setVisible(false);
        JButton newGameButton = new JButton("Новая игра");
        newGameButton.setVisible(false);

        GamePresenter presenter = new GamePresenter(
                networkStatus::setText, connectButton::setEnabled, cellStatus::setText,
                (snapshot, controls) -> {
                    panel.showState(snapshot);
                    startButton.setEnabled(controls.canStart());
                    startButton.setVisible(!controls.canEnd() && !controls.canRestart());
                    endRoundButton.setEnabled(controls.canEnd());
                    endRoundButton.setVisible(controls.canEnd());
                    newGameButton.setEnabled(controls.canRestart());
                    newGameButton.setVisible(controls.canRestart());
                    deploymentControls.setVisible(controls.canEnd());
                    if (controls.canEnd()) {
                        int available = snapshot.fightersLeft();
                        int maximum = Math.max(1, available);
                        if (groupSize.getNumber().intValue() > maximum) {
                            groupSize.setValue(maximum);
                        }
                        groupSize.setMaximum(maximum);
                        groupSpinner.setEnabled(available > 0);
                    } else {
                        groupSize.setValue(1);
                    }
                    matchStatus.setText(snapshot == null ? " " : describe(snapshot));
                    boolean battle = snapshot != null && snapshot.phase() == Phase.BATTLE;
                    timerStatus.setVisible(battle);
                    if (battle) {
                        int seconds = snapshot.secondsLeft();
                        timerStatus.setText(String.format("Осталось %02d:%02d", seconds / 60, seconds % 60));
                    }
                    String baseHp = snapshot == null ? "—" : snapshot.baseHp() + "/" + GameState.BASE_MAX_HP;
                    baseHealth.setText("HP базы " + baseHp);
                    towerStock.setText("Башен в запасе " + (snapshot == null ? "—" : snapshot.towersLeft()));
                    fighterStock.setText("Бойцов в запасе " + (snapshot == null ? "—" : snapshot.fightersLeft()));
                    if (snapshot == null) {
                        cellStatus.setText("Нажми на клетку");
                    }
                }
        );
        connectButton.addActionListener(event -> presenter.connect());
        startButton.addActionListener(event -> presenter.startBattle());
        endRoundButton.addActionListener(event -> presenter.endRound());
        newGameButton.addActionListener(event -> presenter.newGame());
        panel.addCellClickListener((x, y) -> {
            String tileName = switch (map.tileAt(x, y)) {
                case GROUND -> "земля";
                case MOUNTAIN -> "гора";
                case BASE -> "база";
                case SPAWN -> "точка высадки";
            };
            cellStatus.setText("Клетка (" + x + ", " + y + ") — " + tileName);
            if (groupSpinner.isShowing() && groupSpinner.isEnabled()) {
                try {
                    groupSpinner.commitEdit();
                } catch (ParseException exception) {
                    cellStatus.setText("Выбери доступное число бойцов");
                    return;
                }
            }
            presenter.onCellClick(x, y, groupSize.getNumber().intValue());
        });

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT));
        toolbar.add(connectButton);
        toolbar.add(startButton);
        toolbar.add(endRoundButton);
        toolbar.add(newGameButton);
        toolbar.add(networkStatus);

        JPanel header = new JPanel(new BorderLayout());
        header.add(toolbar, BorderLayout.NORTH);
        JPanel roundInfo = new JPanel(new FlowLayout(FlowLayout.CENTER, 16, 2));
        roundInfo.add(matchStatus);
        roundInfo.add(timerStatus);
        roundInfo.add(deploymentControls);
        header.add(roundInfo, BorderLayout.SOUTH);

        JLabel legend = new JLabel("Коричневый — база   |   Серый — горы   |   Голубой — высадка",
                SwingConstants.CENTER);
        JPanel matchInfo = new JPanel(new FlowLayout(FlowLayout.CENTER, 16, 2));
        matchInfo.add(baseHealth);
        matchInfo.add(towerStock);
        matchInfo.add(fighterStock);

        JPanel footer = new JPanel(new BorderLayout());
        footer.add(matchInfo, BorderLayout.NORTH);
        footer.add(cellStatus, BorderLayout.CENTER);
        footer.add(legend, BorderLayout.SOUTH);

        JFrame frame = new JFrame("Штурм базы");
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                presenter.close();
            }
        });
        frame.add(header, BorderLayout.NORTH);
        frame.add(panel, BorderLayout.CENTER);
        frame.add(footer, BorderLayout.SOUTH);
        frame.pack();
        frame.setLocationByPlatform(true);
        frame.setVisible(true);
    }

    private static String describe(GameSnapshot snapshot) {
        String phase = switch (snapshot.phase()) {
            case SETUP -> "Подготовка";
            case BATTLE -> "Бой";
            case FINISHED -> snapshot.winner() == Winner.ATTACKER
                    ? "База разрушена. Победа атакующего"
                    : "База выстояла. Победа защитника";
        };
        return "Раунд " + snapshot.round() + "/" + GameState.MAX_ROUNDS + " — " + phase
                + "   |   Игроки " + snapshot.players() + "/2";
    }
}
