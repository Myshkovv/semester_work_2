package org.example.ui;

import org.example.presentation.GameView.Announcement;
import org.example.presentation.GameView.AnnouncementStyle;

import javax.swing.JComponent;
import javax.swing.JLayer;
import javax.swing.Timer;
import javax.swing.plaf.LayerUI;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

final class MatchBanner extends LayerUI<GamePanel> {
    private static final int ANNOUNCEMENT_MILLIS = 2_000;
    private static final Color PANEL = new Color(21, 33, 25, 238);
    private static final Color SHADOW = new Color(0, 0, 0, 105);
    private static final Color GOLD = new Color(255, 215, 132);
    private static final Color ATTACK = new Color(255, 169, 105);
    private static final Color VICTORY = new Color(186, 239, 157);
    private static final Color DEFEAT = new Color(255, 153, 144);

    private final JLayer<GamePanel> view;
    private final Timer hideTimer;
    private Announcement announcement;

    MatchBanner(GamePanel board) {
        view = new JLayer<>(board, this);
        hideTimer = new Timer(ANNOUNCEMENT_MILLIS, event -> showAnnouncement(null));
        hideTimer.setRepeats(false);
    }

    JLayer<GamePanel> view() {
        return view;
    }

    void showAnnouncement(Announcement next) {
        hideTimer.stop();
        announcement = next;
        if (next != null && next.style() == AnnouncementStyle.ROUND) {
            hideTimer.start();
        }
        view.repaint();
    }

    @Override
    public void paint(Graphics graphics, JComponent component) {
        super.paint(graphics, component);
        if (announcement == null) {
            return;
        }
        Graphics2D canvas = (Graphics2D) graphics.create();
        try {
            canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            canvas.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            float fontSize = Math.clamp(component.getWidth() / 14f, 16f, 52f);
            canvas.setFont(view.getView().getFont().deriveFont(Font.BOLD, fontSize));
            FontMetrics metrics = canvas.getFontMetrics();
            String text = announcement.text();
            int padding = Math.max(12, Math.round(fontSize * 0.7f));
            int width = metrics.stringWidth(text) + 2 * padding;
            int height = metrics.getHeight() + padding;
            int x = (component.getWidth() - width) / 2;
            int y = (component.getHeight() - height) / 2;
            int baseline = y + (height - metrics.getHeight()) / 2 + metrics.getAscent();
            Color accent = switch (announcement.style()) {
                case ROUND -> GOLD;
                case ATTACK -> ATTACK;
                case VICTORY -> VICTORY;
                case DEFEAT -> DEFEAT;
            };
            canvas.setColor(SHADOW);
            canvas.fillRoundRect(x, y + 5, width, height, 16, 16);
            canvas.setColor(PANEL);
            canvas.fillRoundRect(x, y, width, height, 16, 16);
            canvas.setColor(accent);
            canvas.setStroke(new BasicStroke(2f));
            canvas.drawRoundRect(x, y, width, height, 16, 16);
            canvas.drawString(text, x + padding, baseline);
        } finally {
            canvas.dispose();
        }
    }
}
