package org.example.ui;

import org.example.application.MatchSession.Role;
import org.example.game.Fighter;
import org.example.game.GameSnapshot;
import org.example.game.GameSnapshot.Phase;
import org.example.game.GameState;
import org.example.game.Tower;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JToggleButton;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.Insets;
import java.awt.image.BufferedImage;
import java.text.ParseException;
import java.util.EnumMap;
import java.util.Map;

final class BattleSidebar extends JPanel {
    private static final Color SURFACE = new Color(34, 55, 42);
    private static final Color BORDER = new Color(79, 104, 77);
    private static final Color TEXT = new Color(246, 238, 216);
    private static final Color GOLD = new Color(255, 215, 132);

    private final JLabel balance = label("—");
    private final CardLayout cards = new CardLayout();
    private final JPanel choices = new JPanel(cards);
    private final Map<Tower.Type, JToggleButton> towerButtons = new EnumMap<>(Tower.Type.class);
    private final Map<Fighter.Type, JToggleButton> fighterButtons = new EnumMap<>(Fighter.Type.class);
    private final SpinnerNumberModel groupSize = new SpinnerNumberModel(1, 1, GameState.MAX_DEPLOY_GROUP, 1);
    private final JSpinner groupSpinner = new JSpinner(groupSize);
    private final JPanel deployment = new JPanel(new BorderLayout(0, 6));
    private GameSnapshot snapshot;
    private Role role;

    BattleSidebar() {
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBackground(SURFACE);
        setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, BORDER),
                BorderFactory.createEmptyBorder(18, 14, 14, 14)));

        JLabel coins = label("Монеты");
        coins.setAlignmentX(Component.CENTER_ALIGNMENT);
        add(coins);
        balance.setForeground(GOLD);
        balance.setFont(balance.getFont().deriveFont(Font.BOLD, 32f));
        balance.setAlignmentX(Component.CENTER_ALIGNMENT);
        add(balance);
        add(Box.createVerticalStrut(18));

        JPanel towerChoices = card();
        ButtonGroup towers = new ButtonGroup();
        addTower(towerChoices, towers, Tower.Type.BASIC, "Башня");
        addTower(towerChoices, towers, Tower.Type.WATCH, "Дозорная башня");
        towerButtons.get(Tower.Type.BASIC).setSelected(true);
        choices.add(towerChoices, Role.DEFENDER.name());

        JPanel fighterChoices = card();
        ButtonGroup fighters = new ButtonGroup();
        addFighter(fighterChoices, fighters, Fighter.Type.BASIC, "Боец");
        addFighter(fighterChoices, fighters, Fighter.Type.HEAVY, "Тяжёлый боец");
        fighterButtons.get(Fighter.Type.BASIC).setSelected(true);
        choices.add(fighterChoices, Role.ATTACKER.name());

        choices.setAlignmentX(Component.CENTER_ALIGNMENT);
        choices.setPreferredSize(new Dimension(154, 198));
        choices.setMaximumSize(choices.getPreferredSize());
        add(choices);
        add(Box.createVerticalStrut(14));

        JLabel groupLabel = label("Бойцов за высадку");
        groupLabel.setLabelFor(groupSpinner);
        deployment.setOpaque(false);
        deployment.setAlignmentX(Component.CENTER_ALIGNMENT);
        deployment.setMaximumSize(new Dimension(154, 56));
        deployment.add(groupLabel, BorderLayout.NORTH);
        deployment.add(groupSpinner, BorderLayout.CENTER);
        deployment.setVisible(false);
        add(deployment);
        add(Box.createVerticalGlue());
    }

    void showState(GameSnapshot next, Role nextRole) {
        snapshot = next;
        role = nextRole;
        if (next != null && nextRole != null) {
            cards.show(choices, nextRole.name());
            balance.setText(Integer.toString(nextRole == Role.DEFENDER ? next.defenderCoins() : next.attackerCoins()));
        } else {
            balance.setText("—");
        }
        updateControls();
    }

    private void updateControls() {
        boolean building = snapshot != null && role == Role.DEFENDER && snapshot.phase() == Phase.SETUP;
        boolean deploying = snapshot != null && role == Role.ATTACKER && snapshot.phase() == Phase.BATTLE;
        towerButtons.forEach((type, button) -> button.setEnabled(building && snapshot.defenderCoins() >= type.price()));
        fighterButtons.forEach((type, button) -> button.setEnabled(deploying && snapshot.attackerCoins() >= type.price()));

        Fighter.Type selected = selectedFighter();
        int affordable = deploying && selected != null ? snapshot.attackerCoins() / selected.price() : 0;
        int maximum = Math.clamp(affordable, 1, GameState.MAX_DEPLOY_GROUP);
        if (groupSize.getNumber().intValue() > maximum) {
            groupSize.setValue(maximum);
        }
        groupSize.setMaximum(maximum);
        deployment.setVisible(deploying);
        groupSpinner.setEnabled(affordable > 0);
    }

    Tower.Type selectedTower() {
        return role == Role.DEFENDER ? selected(towerButtons) : null;
    }

    Fighter.Type selectedFighter() {
        return role == Role.ATTACKER ? selected(fighterButtons) : null;
    }

    int readGroupSize() throws ParseException {
        if (groupSpinner.isEnabled()) {
            groupSpinner.commitEdit();
        }
        return groupSize.getNumber().intValue();
    }

    private static <T> T selected(Map<T, JToggleButton> buttons) {
        for (var entry : buttons.entrySet()) {
            if (entry.getValue().isSelected()) {
                return entry.getKey();
            }
        }
        return null;
    }

    private void addTower(JPanel card, ButtonGroup group, Tower.Type type, String name) {
        JToggleButton button = choice(name, type.price(), "Дальность " + type.range(),
                type.maxHp(), type.damage(), GameSprites.tower(type));
        group.add(button);
        card.add(button);
        towerButtons.put(type, button);
    }

    private void addFighter(JPanel card, ButtonGroup group, Fighter.Type type, String name) {
        JToggleButton button = choice(name, type.price(), "HP " + type.maxHp() + " · Урон " + type.damage(),
                type.maxHp(), type.damage(), GameSprites.fighter(type));
        group.add(button);
        card.add(button);
        fighterButtons.put(type, button);
        button.addActionListener(event -> updateControls());
    }

    private static JPanel card() {
        JPanel panel = new JPanel(new GridLayout(2, 1, 0, 8));
        panel.setOpaque(false);
        return panel;
    }

    private static JToggleButton choice(String name, int price, String stats, int hp, int damage,
                                         BufferedImage sprite) {
        JToggleButton button = new JToggleButton(choiceLabel(name, price, stats, true), icon(sprite));
        button.addPropertyChangeListener("enabled", event ->
                button.setText(choiceLabel(name, price, stats, button.isEnabled())));
        button.setMargin(new Insets(4, 4, 4, 4));
        button.setHorizontalTextPosition(SwingConstants.CENTER);
        button.setVerticalTextPosition(SwingConstants.BOTTOM);
        button.setToolTipText(name + " · HP " + hp + " · урон " + damage);
        return button;
    }

    private static String choiceLabel(String name, int price, String stats, boolean enabled) {
        String color = enabled ? "#192e22" : "#43594b";
        return "<html><center><font color='" + color + "'><b>" + name + "</b><br>" + price
                + " монет<br>" + stats + "</font></center></html>";
    }

    private static JLabel label(String text) {
        JLabel label = new JLabel(text, SwingConstants.CENTER);
        label.setForeground(TEXT);
        return label;
    }

    private static ImageIcon icon(BufferedImage sprite) {
        int height = 32;
        int width = Math.max(1, Math.round((float) sprite.getWidth() * height / sprite.getHeight()));
        return new ImageIcon(sprite.getScaledInstance(width, height, Image.SCALE_REPLICATE));
    }
}
