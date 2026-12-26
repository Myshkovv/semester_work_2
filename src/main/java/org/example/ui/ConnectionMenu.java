package org.example.ui;

import org.example.application.enums.Role;
import org.example.presentation.GamePresenter;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.text.ParseException;

final class ConnectionMenu extends JPanel {
    private static final Color BACKGROUND = new Color(22, 38, 29);
    private static final Color CARD = new Color(34, 55, 42);
    private static final Color BORDER = new Color(79, 104, 77);
    private static final Color TEXT = new Color(246, 238, 216);

    private final JLabel status = label("Создай игру или подключись к хосту");
    private final JSpinner port;
    private final JComboBox<String> hostRole = new JComboBox<>(new String[]{"Защитник", "Атакующий"});
    private final JTextField address = new JTextField("127.0.0.1", 14);
    private final JButton hostButton = new JButton("Создать игру");
    private final JButton connectButton = new JButton("Подключиться");

    ConnectionMenu(int defaultPort) {
        super(new GridBagLayout());
        port = new JSpinner(new SpinnerNumberModel(defaultPort, 1, 65535, 1));
        setBackground(BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        JPanel content = new JPanel();
        content.setOpaque(false);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));

        JLabel title = label("Штурм базы");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 42f));
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        content.add(title);
        content.add(Box.createVerticalStrut(26));

        JLabel portLabel = label("Порт сервера");
        portLabel.setLabelFor(port);
        port.setEditor(new JSpinner.NumberEditor(port, "0"));
        port.setPreferredSize(new Dimension(95, port.getPreferredSize().height));
        JPanel portRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        portRow.setOpaque(false);
        portRow.add(portLabel);
        portRow.add(port);
        content.add(portRow);
        content.add(Box.createVerticalStrut(14));

        JPanel actions = new JPanel(new GridLayout(1, 2, 14, 0));
        actions.setOpaque(false);
        actions.add(actionCard("Роль хоста", hostRole, hostButton));
        actions.add(actionCard("Адрес хоста", address, connectButton));
        content.add(actions);
        content.add(Box.createVerticalStrut(14));

        status.setHorizontalAlignment(SwingConstants.CENTER);
        status.setAlignmentX(Component.CENTER_ALIGNMENT);
        content.add(status);
        add(content);
    }

    private static JPanel actionCard(String text, JComponent input, JButton button) {
        JPanel card = new JPanel(new BorderLayout(0, 10));
        card.setBackground(CARD);
        card.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(BORDER),
                BorderFactory.createEmptyBorder(16, 20, 16, 20)));
        JLabel name = label(text);
        name.setLabelFor(input);
        card.add(name, BorderLayout.NORTH);
        card.add(input, BorderLayout.CENTER);
        card.add(button, BorderLayout.SOUTH);
        return card;
    }

    private static JLabel label(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(TEXT);
        return label;
    }

    public void bind(GamePresenter presenter) {
        hostButton.addActionListener(event -> {
            int value = readPort();
            if (value > 0) {
                Role role = hostRole.getSelectedIndex() == 0 ? Role.DEFENDER : Role.ATTACKER;
                presenter.host(value, role);
            }
        });
        connectButton.addActionListener(event -> {
            String host = address.getText().trim();
            if (host.isEmpty()) {
                showStatus("Введи адрес хоста");
                return;
            }
            int value = readPort();
            if (value > 0) {
                presenter.connect(host, value);
            }
        });
        address.addActionListener(event -> connectButton.doClick());
    }

    void showStatus(String text) {
        status.setText(text);
    }

    void setConnectionEnabled(boolean enabled) {
        port.setEnabled(enabled);
        hostRole.setEnabled(enabled);
        address.setEnabled(enabled);
        hostButton.setEnabled(enabled);
        connectButton.setEnabled(enabled);
    }

    private int readPort() {
        try {
            port.commitEdit();
            return ((Number) port.getValue()).intValue();
        } catch (ParseException exception) {
            showStatus("Укажи порт от 1 до 65535");
            return -1;
        }
    }
}
