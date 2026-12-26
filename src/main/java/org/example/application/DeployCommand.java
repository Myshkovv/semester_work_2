package org.example.application;

import org.example.game.enums.FighterType;
import org.example.game.model.Cell;

public record DeployCommand(int roundId, Cell cell, int count, FighterType type) implements ClientCommand {
}
