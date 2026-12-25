package org.example.application;

import org.example.game.GameSnapshot.Cell;

public record DeployCommand(int roundId, Cell cell, int count) implements ClientCommand {
}