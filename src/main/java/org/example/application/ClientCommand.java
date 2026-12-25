package org.example.application;

import org.example.game.GameSnapshot.Cell;

public sealed interface ClientCommand permits ClientCommand.Build, ClientCommand.Remove, DeployCommand,
        ClientCommand.Ready, ClientCommand.EndRound, ClientCommand.NewGame {
    int roundId();

    record Build(int roundId, Cell cell) implements ClientCommand {
    }

    record Remove(int roundId, Cell cell) implements ClientCommand {
    }

    record Ready(int roundId) implements ClientCommand {
    }

    record EndRound(int roundId) implements ClientCommand {
    }

    record NewGame(int roundId) implements ClientCommand {
    }
}
