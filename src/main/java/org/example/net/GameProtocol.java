package org.example.net;

import org.example.game.Fighter;
import org.example.game.GameSnapshot;
import org.example.game.GameSnapshot.Cell;
import org.example.game.GameSnapshot.Phase;
import org.example.game.GameSnapshot.Winner;
import org.example.game.Tower;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

public final class GameProtocol {
    private GameProtocol() {
    }

    public static String encodeState(GameSnapshot snapshot) {
        StringJoiner line = new StringJoiner(" ");
        line.add("STATE");
        line.add(snapshot.phase().name());
        line.add(Integer.toString(snapshot.roundId()));
        line.add(Integer.toString(snapshot.round()));
        line.add(Integer.toString(snapshot.players()));
        line.add(Integer.toString(snapshot.towersLeft()));
        line.add(Integer.toString(snapshot.fightersLeft()));
        line.add(Integer.toString(snapshot.baseHp()));
        line.add(Integer.toString(snapshot.secondsLeft()));
        line.add(snapshot.winner() == null ? "-" : snapshot.winner().name());
        StringJoiner fighters = new StringJoiner(";").setEmptyValue("-");
        for (Fighter fighter : snapshot.fighters()) {
            fighters.add(encodePiece(fighter.cell(), fighter.hp()));
        }
        line.add(fighters.toString());
        for (Tower tower : snapshot.towers().values()) {
            line.add(encodePiece(tower.cell(), tower.hp()));
        }
        return line.toString();
    }

    public static GameSnapshot decodeState(String message) {
        String[] parts = message.split(" ");
        if (parts.length < 11 || !parts[0].equals("STATE")) {
            throw new IllegalArgumentException("Некорректный снимок");
        }

        Map<Cell, Tower> towers = new HashMap<>();
        for (int i = 11; i < parts.length; i++) {
            String[] fields = splitPiece(parts[i]);
            Cell cell = decodeCell(fields);
            towers.put(cell, new Tower(cell, Integer.parseInt(fields[2])));
        }

        return new GameSnapshot(
                Phase.valueOf(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]),
                Integer.parseInt(parts[4]), Integer.parseInt(parts[5]), Integer.parseInt(parts[6]),
                Integer.parseInt(parts[7]), Integer.parseInt(parts[8]),
                parts[9].equals("-") ? null : Winner.valueOf(parts[9]), decodeFighters(parts[10]), towers
        );
    }

    private static String encodePiece(Cell cell, int hp) {
        return cell.x() + "," + cell.y() + "," + hp;
    }

    private static List<Fighter> decodeFighters(String value) {
        if (value.equals("-")) {
            return List.of();
        }
        return Arrays.stream(value.split(";", -1)).map(GameProtocol::decodeFighter).toList();
    }

    private static Fighter decodeFighter(String value) {
        String[] fields = splitPiece(value);
        return new Fighter(decodeCell(fields), Integer.parseInt(fields[2]));
    }

    private static Cell decodeCell(String[] fields) {
        return new Cell(Integer.parseInt(fields[0]), Integer.parseInt(fields[1]));
    }

    private static String[] splitPiece(String value) {
        String[] fields = value.split(",", -1);
        if (fields.length != 3) {
            throw new IllegalArgumentException("Некорректные координаты или HP");
        }
        return fields;
    }
}
