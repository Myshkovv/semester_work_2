package org.example.game;

import org.example.game.GameSnapshot.Phase;
import org.example.game.GameSnapshot.Winner;

import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

final class RoundManager {
    enum TimerUpdate {
        UNCHANGED, CHANGED, TIME_UP
    }

    private static final long ATTACK_INTRO_NANOS = TimeUnit.SECONDS.toNanos(2);
    private static final long NANOS_PER_SECOND = TimeUnit.SECONDS.toNanos(1);

    private final LongSupplier nanoTime;
    private final int firstRoundId;
    private int roundId;
    private Phase phase = Phase.SETUP;
    private long phaseDeadline;
    private int secondsLeft;
    private Winner winner;

    RoundManager(int firstRoundId, LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
        this.firstRoundId = firstRoundId;
        roundId = firstRoundId;
    }

    boolean startBattle() {
        if (phase != Phase.SETUP) {
            return false;
        }
        phase = Phase.ATTACK_INTRO;
        phaseDeadline = nanoTime.getAsLong() + ATTACK_INTRO_NANOS;
        return true;
    }

    boolean endRound() {
        if (phase != Phase.BATTLE) {
            return false;
        }
        secondsLeft = 0;
        if (roundNumber() == GameState.MAX_ROUNDS) {
            finishMatch(Winner.DEFENDER);
            return true;
        }
        roundId++;
        phase = Phase.SETUP;
        return true;
    }

    TimerUpdate updateTimer() {
        if (phase == Phase.ATTACK_INTRO) {
            long now = nanoTime.getAsLong();
            if (phaseDeadline - now > 0) {
                return TimerUpdate.UNCHANGED;
            }
            phase = Phase.BATTLE;
            secondsLeft = GameState.ROUND_DURATION_SECONDS;
            phaseDeadline = now + TimeUnit.SECONDS.toNanos(GameState.ROUND_DURATION_SECONDS);
            return TimerUpdate.CHANGED;
        }

        if (phase != Phase.BATTLE) {
            return TimerUpdate.UNCHANGED;
        }
        long nanosLeft = phaseDeadline - nanoTime.getAsLong();
        if (nanosLeft <= 0) {
            return TimerUpdate.TIME_UP;
        }

        int remaining = (int) ((nanosLeft + NANOS_PER_SECOND - 1) / NANOS_PER_SECOND);
        if (remaining == secondsLeft) {
            return TimerUpdate.UNCHANGED;
        }
        secondsLeft = remaining;
        return TimerUpdate.CHANGED;
    }

    void finishMatch(Winner winner) {
        this.winner = winner;
        secondsLeft = 0;
        phase = Phase.FINISHED;
    }

    Phase phase() {
        return phase;
    }

    int roundId() {
        return roundId;
    }

    int roundNumber() {
        return roundId - firstRoundId + 1;
    }

    int secondsLeft() {
        return secondsLeft;
    }

    Winner winner() {
        return winner;
    }
}
