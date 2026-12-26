package org.example.presentation;

import org.example.game.GameSnapshot;

public interface GameView {
    record RoundControls(boolean canStart, boolean canEnd, boolean canRestart, boolean canSwapRoles) {
    }

    enum AnnouncementStyle {
        ROUND, ATTACK, VICTORY, DEFEAT
    }

    record Announcement(String text, AnnouncementStyle style) {
    }

    void showStatus(String status);

    void setConnectionEnabled(boolean enabled);

    void showNotice(String message);

    void showGame(GameSnapshot snapshot, RoundControls controls, SidebarState sidebar);

    void showAnnouncement(Announcement announcement);
}
