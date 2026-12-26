package org.example.application;

import org.example.game.GameSnapshot;
import org.example.game.GameSnapshot.Phase;
import org.example.game.GameState;

public final class MatchSession {
    public enum Role {
        DEFENDER, ATTACKER
    }

    public enum Seat {
        HOST, GUEST, STANDALONE
    }

    public enum Outcome {
        APPLIED, ROLES_SWAPPED, NO_CHANGE, REJECTED
    }

    public record CommandResult(Outcome outcome, String reason) {
    }

    private static final CommandResult APPLIED = new CommandResult(Outcome.APPLIED, null);
    private static final CommandResult ROLES_SWAPPED = new CommandResult(Outcome.ROLES_SWAPPED, null);
    private static final CommandResult NO_CHANGE = new CommandResult(Outcome.NO_CHANGE, null);
    private static final CommandResult WRONG_ROLE = reject("WRONG_ROLE");

    private GameState game = new GameState();

    public CommandResult apply(Role role, Seat seat, int players, ClientCommand command) {
        if (role == null) {
            return WRONG_ROLE;
        }
        if (command.roundId() != game.roundId()) {
            return command instanceof ClientCommand.NewGame ? NO_CHANGE : reject("STALE_ROUND");
        }

        return switch (command) {
            case ClientCommand.Build build -> role == Role.DEFENDER
                    ? fromGameResult(game.build(build.cell(), build.type()).name())
                    : WRONG_ROLE;
            case ClientCommand.Remove remove -> role == Role.DEFENDER
                    ? fromGameResult(game.removeTower(remove.cell()).name())
                    : WRONG_ROLE;
            case DeployCommand deploy -> role == Role.ATTACKER
                    ? fromGameResult(game.deploy(deploy.cell(), deploy.count(), deploy.type()).name())
                    : WRONG_ROLE;
            case ClientCommand.Ready ready -> role == Role.DEFENDER ? startBattle(players) : WRONG_ROLE;
            case ClientCommand.EndRound end -> role == Role.ATTACKER ? endRound() : WRONG_ROLE;
            case ClientCommand.NewGame restart -> newGame(seat, players, restart.swapRoles());
        };
    }

    private CommandResult startBattle(int players) {
        if (players != 2) {
            return reject("WAITING_FOR_PLAYER");
        }
        return game.startBattle() ? APPLIED : reject("ALREADY_STARTED");
    }

    private CommandResult endRound() {
        return game.endRound() ? APPLIED : reject("ROUND_NOT_ACTIVE");
    }

    private CommandResult newGame(Seat seat, int players, boolean swapRoles) {
        if (seat == Seat.GUEST || (swapRoles && seat != Seat.HOST)) {
            return WRONG_ROLE;
        }
        if (game.phase() != Phase.FINISHED) {
            return reject("MATCH_NOT_FINISHED");
        }
        if (players != 2) {
            return reject("WAITING_FOR_PLAYER");
        }
        reset();
        return swapRoles ? ROLES_SWAPPED : APPLIED;
    }

    private static CommandResult fromGameResult(String result) {
        return result.equals("OK") ? APPLIED : reject(result);
    }

    private static CommandResult reject(String reason) {
        return new CommandResult(Outcome.REJECTED, reason);
    }

    public Phase phase() {
        return game.phase();
    }

    public boolean tick() {
        return game.tick();
    }

    public GameSnapshot snapshot(int players) {
        return game.snapshot(players);
    }

    public void reset() {
        game = new GameState(game.roundId() + 1);
    }
}
