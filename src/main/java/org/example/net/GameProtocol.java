package org.example.net;

import org.example.application.ClientCommand;
import org.example.application.DeployCommand;
import org.example.application.ServerEvent;
import org.example.application.enums.RejectionReason;
import org.example.application.enums.Role;
import org.example.application.enums.Seat;
import org.example.game.enums.FighterType;
import org.example.game.enums.Phase;
import org.example.game.enums.TowerType;
import org.example.game.enums.Winner;
import org.example.game.model.Cell;
import org.example.game.model.Fighter;
import org.example.game.model.GameSnapshot;
import org.example.game.model.Tower;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

public final class GameProtocol {
    private GameProtocol() {
    }

    static String encodeCommand(ClientCommand command) {
        return switch (command) {
            case ClientCommand.Build build -> encodeCellCommand("BUILD", build.roundId(), build.cell())
                    + " " + build.type().name();
            case ClientCommand.Remove remove -> encodeCellCommand("REMOVE", remove.roundId(), remove.cell());
            case DeployCommand deploy -> encodeCellCommand("DEPLOY", deploy.roundId(), deploy.cell())
                    + " " + deploy.count() + " " + deploy.type().name();
            case ClientCommand.Ready ready -> "READY " + ready.roundId();
            case ClientCommand.EndRound end -> "END_ROUND " + end.roundId();
            case ClientCommand.NewGame restart -> "NEW_GAME " + restart.roundId()
                    + (restart.swapRoles() ? " SWAP" : "");
        };
    }

    private static String encodeCellCommand(String type, int roundId, Cell cell) {
        return type + " " + roundId + " " + cell.x() + " " + cell.y();
    }

    static ClientCommand decodeCommand(String line) {
        String[] parts = line.split(" ");
        if (parts.length == 0) {
            throw new CommandFormatException(RejectionReason.UNKNOWN_COMMAND);
        }

        try {
            return switch (parts[0]) {
                case "BUILD" -> decodeBuild(parts);
                case "REMOVE" -> new ClientCommand.Remove(decodeRoundId(parts, 4), decodeCell(parts, 2));
                case "DEPLOY" -> decodeDeploy(parts);
                case "READY" -> new ClientCommand.Ready(decodeRoundId(parts, 2));
                case "END_ROUND" -> new ClientCommand.EndRound(decodeRoundId(parts, 2));
                case "NEW_GAME" -> decodeNewGame(parts);
                default -> throw new CommandFormatException(RejectionReason.UNKNOWN_COMMAND);
            };
        } catch (CommandFormatException exception) {
            throw exception;
        } catch (IllegalArgumentException exception) {
            throw new CommandFormatException(RejectionReason.BAD_COMMAND);
        }
    }

    private static ClientCommand.Build decodeBuild(String[] parts) {
        int roundId = decodeRoundId(parts, parts.length == 5 ? 5 : 4);
        TowerType type = parts.length == 5 ? TowerType.valueOf(parts[4]) : TowerType.BASIC;
        return new ClientCommand.Build(roundId, decodeCell(parts, 2), type);
    }

    private static DeployCommand decodeDeploy(String[] parts) {
        if (parts.length < 4 || parts.length > 6) {
            throw new CommandFormatException(RejectionReason.BAD_COMMAND);
        }
        int roundId = Integer.parseInt(parts[1]);
        Cell cell = decodeCell(parts, 2);
        int count = parts.length >= 5 ? Integer.parseInt(parts[4]) : 1;
        FighterType type = parts.length == 6 ? FighterType.valueOf(parts[5]) : FighterType.BASIC;
        return new DeployCommand(roundId, cell, count, type);
    }

    private static ClientCommand.NewGame decodeNewGame(String[] parts) {
        if (parts.length == 3 && parts[2].equals("SWAP")) {
            return new ClientCommand.NewGame(decodeRoundId(parts, 3), true);
        }
        return new ClientCommand.NewGame(decodeRoundId(parts, 2));
    }

    private static int decodeRoundId(String[] parts, int expectedLength) {
        if (parts.length != expectedLength) {
            throw new CommandFormatException(RejectionReason.BAD_COMMAND);
        }
        return Integer.parseInt(parts[1]);
    }

    static final class CommandFormatException extends IllegalArgumentException {
        private final RejectionReason reason;

        CommandFormatException(RejectionReason reason) {
            super(reason.name());
            this.reason = reason;
        }

        RejectionReason reason() {
            return reason;
        }
    }

    static ServerEvent decodeServerEvent(String line) {
        String[] parts = line.split(" ");
        if (parts.length == 0) {
            throw new IllegalArgumentException("Пустой ответ сервера");
        }

        return switch (parts[0]) {
            case "STATE" -> new ServerEvent.StateUpdated(decodeState(parts));
            case "ROLE" -> decodeRole(parts);
            case "REJECT" -> new ServerEvent.Rejected(decodeRejectionReason(decodeArgument(parts)));
            default -> throw new IllegalArgumentException("Неизвестный ответ сервера");
        };
    }

    private static ServerEvent.RoleAssigned decodeRole(String[] parts) {
        if (parts.length == 3) {
            return new ServerEvent.RoleAssigned(Role.valueOf(parts[1]), Seat.valueOf(parts[2]));
        }
        return new ServerEvent.RoleAssigned(Role.valueOf(decodeArgument(parts)), Seat.STANDALONE);
    }

    private static String decodeArgument(String[] parts) {
        if (parts.length != 2 || parts[1].isEmpty()) {
            throw new IllegalArgumentException("Некорректный ответ сервера");
        }
        return parts[1];
    }

    private static RejectionReason decodeRejectionReason(String code) {
        try {
            return RejectionReason.valueOf(code);
        } catch (IllegalArgumentException exception) {
            return RejectionReason.UNRECOGNIZED;
        }
    }

    static String encodeHello(String hostTicket) {
        return hostTicket == null ? "HELLO 2" : "HELLO 2 HOST " + hostTicket;
    }

    static String encodeRole(Role role, Seat seat) {
        return "ROLE " + role.name() + (seat == Seat.STANDALONE ? "" : " " + seat.name());
    }

    static String encodeRejection(RejectionReason reason) {
        return "REJECT " + reason.name();
    }

    static String encodeServerEvent(ServerEvent event) {
        return switch (event) {
            case ServerEvent.RoleAssigned assigned -> encodeRole(assigned.role(), assigned.seat());
            case ServerEvent.StateUpdated state -> encodeState(state.snapshot());
            case ServerEvent.Rejected rejected -> encodeRejection(rejected.reason());
        };
    }

    public static String encodeState(GameSnapshot snapshot) {
        StringJoiner line = new StringJoiner(" ");
        line.add("STATE");
        line.add(snapshot.phase().name());
        line.add(Integer.toString(snapshot.roundId()));
        line.add(Integer.toString(snapshot.round()));
        line.add(Integer.toString(snapshot.players()));
        line.add(Integer.toString(snapshot.defenderCoins()));
        line.add(Integer.toString(snapshot.attackerCoins()));
        line.add(Integer.toString(snapshot.baseHp()));
        line.add(Integer.toString(snapshot.secondsLeft()));
        line.add(snapshot.winner() == null ? "-" : snapshot.winner().name());
        StringJoiner fighters = new StringJoiner(";").setEmptyValue("-");
        for (Fighter fighter : snapshot.fighters()) {
            fighters.add(encodePiece(fighter.cell(), fighter.hp(), fighter.type().name()));
        }
        line.add(fighters.toString());
        for (Tower tower : snapshot.towers().values()) {
            line.add(encodePiece(tower.cell(), tower.hp(), tower.type().name()));
        }
        return line.toString();
    }

    public static GameSnapshot decodeState(String message) {
        return decodeState(message.split(" "));
    }

    private static GameSnapshot decodeState(String[] parts) {
        if (parts.length < 11 || !parts[0].equals("STATE")) {
            throw new IllegalArgumentException("Некорректный снимок");
        }

        Map<Cell, Tower> towers = new HashMap<>();
        for (int i = 11; i < parts.length; i++) {
            String[] fields = splitPiece(parts[i]);
            Cell cell = decodeCell(fields);
            towers.put(cell, new Tower(cell, TowerType.valueOf(fields[3]), Integer.parseInt(fields[2])));
        }

        return new GameSnapshot(
                Phase.valueOf(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]),
                Integer.parseInt(parts[4]), Integer.parseInt(parts[5]), Integer.parseInt(parts[6]),
                Integer.parseInt(parts[7]), Integer.parseInt(parts[8]),
                parts[9].equals("-") ? null : Winner.valueOf(parts[9]), decodeFighters(parts[10]), towers
        );
    }

    private static String encodePiece(Cell cell, int hp, String type) {
        return cell.x() + "," + cell.y() + "," + hp + "," + type;
    }

    private static List<Fighter> decodeFighters(String value) {
        if (value.equals("-")) {
            return List.of();
        }
        return Arrays.stream(value.split(";", -1)).map(GameProtocol::decodeFighter).toList();
    }

    private static Fighter decodeFighter(String value) {
        String[] fields = splitPiece(value);
        return new Fighter(decodeCell(fields), FighterType.valueOf(fields[3]), Integer.parseInt(fields[2]));
    }

    private static Cell decodeCell(String[] fields) {
        return decodeCell(fields, 0);
    }

    private static Cell decodeCell(String[] fields, int start) {
        return new Cell(Integer.parseInt(fields[start]), Integer.parseInt(fields[start + 1]));
    }

    private static String[] splitPiece(String value) {
        String[] fields = value.split(",", -1);
        if (fields.length != 4) {
            throw new IllegalArgumentException("Некорректные координаты, HP или тип фигуры");
        }
        return fields;
    }
}
