package org.example.application;

import org.example.application.enums.Outcome;
import org.example.application.enums.RejectionReason;
import org.example.application.enums.Role;
import org.example.application.enums.Seat;
import org.example.game.GameState;
import org.example.game.enums.BuildResult;
import org.example.game.enums.DeployResult;
import org.example.game.enums.Phase;
import org.example.game.enums.RemoveResult;
import org.example.game.model.GameSnapshot;

public final class MatchSession {
    public record CommandResult(Outcome outcome, RejectionReason reason) {
    }

    private static final CommandResult APPLIED = new CommandResult(Outcome.APPLIED, null);
    private static final CommandResult ROLES_SWAPPED = new CommandResult(Outcome.ROLES_SWAPPED, null);
    private static final CommandResult NO_CHANGE = new CommandResult(Outcome.NO_CHANGE, null);
    private static final CommandResult WRONG_ROLE = reject(RejectionReason.WRONG_ROLE);

    private GameState game = new GameState();

    public CommandResult apply(Role role, Seat seat, int players, ClientCommand command) {
        if (role == null) {
            return WRONG_ROLE;
        }
        if (command.roundId() != game.roundId()) {
            return command instanceof ClientCommand.NewGame ? NO_CHANGE : reject(RejectionReason.STALE_ROUND);
        }

        return switch (command) {
            case ClientCommand.Build build -> role == Role.DEFENDER
                    ? fromGameResult(game.build(build.cell(), build.type()))
                    : WRONG_ROLE;
            case ClientCommand.Remove remove -> role == Role.DEFENDER
                    ? fromGameResult(game.removeTower(remove.cell()))
                    : WRONG_ROLE;
            case DeployCommand deploy -> role == Role.ATTACKER
                    ? fromGameResult(game.deploy(deploy.cell(), deploy.count(), deploy.type()))
                    : WRONG_ROLE;
            case ClientCommand.Ready ready -> role == Role.DEFENDER ? startBattle(players) : WRONG_ROLE;
            case ClientCommand.EndRound end -> role == Role.ATTACKER ? endRound() : WRONG_ROLE;
            case ClientCommand.NewGame restart -> newGame(seat, players, restart.swapRoles());
        };
    }

    private CommandResult startBattle(int players) {
        if (players != 2) {
            return reject(RejectionReason.WAITING_FOR_PLAYER);
        }
        return game.startBattle() ? APPLIED : reject(RejectionReason.ALREADY_STARTED);
    }

    private CommandResult endRound() {
        return game.endRound() ? APPLIED : reject(RejectionReason.ROUND_NOT_ACTIVE);
    }

    private CommandResult newGame(Seat seat, int players, boolean swapRoles) {
        if (seat == Seat.GUEST || (swapRoles && seat != Seat.HOST)) {
            return WRONG_ROLE;
        }
        if (game.phase() != Phase.FINISHED) {
            return reject(RejectionReason.MATCH_NOT_FINISHED);
        }
        if (players != 2) {
            return reject(RejectionReason.WAITING_FOR_PLAYER);
        }
        reset();
        return swapRoles ? ROLES_SWAPPED : APPLIED;
    }

    private static CommandResult fromGameResult(BuildResult result) {
        return switch (result) {
            case OK -> APPLIED;
            case BUILD_ONLY_IN_SETUP -> reject(RejectionReason.BUILD_ONLY_IN_SETUP);
            case INVALID_CELL -> reject(RejectionReason.INVALID_CELL);
            case OCCUPIED -> reject(RejectionReason.OCCUPIED);
            case NO_TOWERS -> reject(RejectionReason.NO_TOWERS);
        };
    }

    private static CommandResult fromGameResult(RemoveResult result) {
        return switch (result) {
            case OK -> APPLIED;
            case NO_TOWER -> reject(RejectionReason.NO_TOWER);
            case TOWER_CONFIRMED -> reject(RejectionReason.TOWER_CONFIRMED);
        };
    }

    private static CommandResult fromGameResult(DeployResult result) {
        return switch (result) {
            case OK -> APPLIED;
            case BATTLE_NOT_STARTED -> reject(RejectionReason.BATTLE_NOT_STARTED);
            case INVALID_SPAWN -> reject(RejectionReason.INVALID_SPAWN);
            case INVALID_GROUP_SIZE -> reject(RejectionReason.INVALID_GROUP_SIZE);
            case SPAWN_OCCUPIED -> reject(RejectionReason.SPAWN_OCCUPIED);
            case NO_FIGHTERS -> reject(RejectionReason.NO_FIGHTERS);
            case NOT_ENOUGH_SPAWNS -> reject(RejectionReason.NOT_ENOUGH_SPAWNS);
        };
    }

    private static CommandResult reject(RejectionReason reason) {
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
