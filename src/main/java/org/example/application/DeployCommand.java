package org.example.application;

import org.example.game.Fighter;
import org.example.game.GameSnapshot.Cell;

public record DeployCommand(int roundId, Cell cell, int count, Fighter.Type type) implements ClientCommand {
}