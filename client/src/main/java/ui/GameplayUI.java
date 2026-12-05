package ui;

import chess.*;
import client.ResponseException;
import client.WebSocketFacade;
import client.ServerMessageObserver;
import websocket.messages.*;

import java.util.Collection;
import java.util.HashSet;
import java.util.Scanner;
import java.util.Set;

import static ui.ChessClient.formated;

public class GameplayUI implements ServerMessageObserver {

    private final String authToken;
    private final int gameID;
    private final ChessGame.TeamColor playerColor;
    private final WebSocketFacade webSocket;
    private final ChessBoardDrawer drawer = new ChessBoardDrawer();

    private volatile ChessGame game;
    private boolean running = true;

    public GameplayUI(String authToken, int gameID, ChessGame.TeamColor playerColor) throws ResponseException {
        this.authToken = authToken;
        this.gameID = gameID;
        this.playerColor = playerColor;

        this.webSocket = new WebSocketFacade(
                "http://localhost:8080", this);
    }

    public void run(Scanner scanner) throws ResponseException {
        webSocket.connect(authToken, gameID);
        System.out.print("Welcome to game play \nHELP OPTIONS\n");
        System.out.println(GAME_HELP_MENU);

        while (running) {
            // parse
            printPrompt();
            String[] inputs = scanner.nextLine().trim().split("\\s+");
            try {
                handleCommand(inputs, scanner);
            } catch (ResponseException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    private void handleCommand(String[] inputs, Scanner scanner) throws ResponseException {
        String command = formated(inputs[0]);

        switch (command) {
            case "help" -> System.out.println(GAME_HELP_MENU);
            case "redraw" -> redrawBoard();
            case "leave" -> leave();
            case "move" -> makeMove(inputs, scanner);
            case "resign" -> resign(scanner);
            case "highlight" -> highlight(inputs);
            default -> System.out.println("Please input valid command.");
        }
    }

    @Override
    public void notify(ServerMessage message) {
        System.out.println();

        switch (message.getServerMessageType()) {
            case LOAD_GAME -> {
                LoadGameMessage loadGame = (LoadGameMessage) message;
                this.game = loadGame.getGame();
                redrawBoard();
            }
            case NOTIFICATION -> {
                NotificationMessage notification = (NotificationMessage) message;
                System.out.println(notification.getMessage());
            }
            case ERROR -> {
                ErrorMessage error = (ErrorMessage) message;
                System.out.println(error.getErrorMessage());
            }
        }

        printPrompt();
    }

    private void redrawBoard() {
        ChessGame.TeamColor perspective = playerColor;
        if (perspective == null) {
            perspective = ChessGame.TeamColor.WHITE;
        }
        drawer.drawBoard(game.getBoard(), perspective, null);
    }

    private void leave() throws ResponseException {
        webSocket.leave(authToken, gameID);
        webSocket.close();
        running = false;
    }

    private void makeMove(String[] inputs, Scanner scanner) throws ResponseException {
        if (inputs.length != 3) {
            System.out.println("You didn't provide the correct inputs to make a move,\n" +
                    "please try again in this format \nmove <START> <END>");
            return;
        }

        try {
            ChessPosition start = parsePosition(inputs[1]);
            ChessPosition end = parsePosition(inputs[2]);
            ChessPiece.PieceType promotion = null;
            if (needsPromotion(start, end)) {
                System.out.print("Would you like to promote to (queen, rook, bishop or knight): ");
                promotion = parsePromotion(scanner.nextLine().trim());
            }
            ChessMove move = new ChessMove(start, end, promotion);
            webSocket.makeMove(authToken, gameID, move);
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }

    }

    private void resign(Scanner scanner) throws ResponseException {
        if (playerColor == null) {
            System.out.println("Observers cannot resign.");
            return;
        }

        System.out.println("Are you sure you want to resign? (yes/no)");
        String answer = scanner.nextLine().trim().toLowerCase();

        if (answer.equals("yes")) {
            webSocket.resign(authToken, gameID);
        } else {
            System.out.println("Resignation cancelled.");
        }
    }

    private void highlight(String[] inputs){
        if (inputs.length != 2) {
            System.out.println("You didn't provide the correct inputs to make a move,\n" +
                    "please try again in this format \nhighlight <POSITION>");
            return;
        }

        try {
            // validate
            ChessPosition position = parsePosition(inputs[1]);
            Collection<ChessMove> moves = game.validMoves(position);
            if (moves == null) {
                System.out.println("No piece at that position.");
                return;
            }

            // render highlight board
            Set<ChessPosition> ends = new HashSet<>();
            ends.add(position);
            for (ChessMove move : moves) {
                ends.add(move.getEndPosition());
            }
            ChessGame.TeamColor perspective = playerColor;
            if (perspective == null) {
                perspective = ChessGame.TeamColor.WHITE;
            }
            drawer.drawBoard(game.getBoard(), perspective, ends);

        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
    }

    private void printPrompt() {
        System.out.println("\n<<" + State.IN_GAME + ">>");
    }

    private ChessPosition parsePosition(String input) {
        input = input.toLowerCase();

        if (!input.matches("[a-h][1-8]")) {
            throw new IllegalArgumentException("Invalid chess position.");
        }

        int column;
        int row = Integer.parseInt(input.substring(1, 2));

        switch (input.substring(0, 1)) {
            case "a" -> {column = 1;}
            case "b" -> {column = 2;}
            case "c" -> {column = 3;}
            case "d" -> {column = 4;}
            case "e" -> {column = 5;}
            case "f" -> {column = 6;}
            case "g" -> {column = 7;}
            case "h" -> {column = 8;}
            default -> column = 0;
        }

        return new ChessPosition(row, column);
    }

    private boolean needsPromotion(ChessPosition start, ChessPosition end) {
        ChessPiece piece = game.getBoard().getPiece(start);

        if (piece == null || piece.getPieceType() != ChessPiece.PieceType.PAWN) {
            return false;
        }

        if (piece.getTeamColor() == ChessGame.TeamColor.WHITE) {
            return end.getRow() == 8;
        }

        return end.getRow() == 1;
    }

    private ChessPiece.PieceType parsePromotion(String input) {
        return switch (input.toLowerCase().trim()) {
            case "queen" -> ChessPiece.PieceType.QUEEN;
            case "rook" -> ChessPiece.PieceType.ROOK;
            case "bishop" -> ChessPiece.PieceType.BISHOP;
            case "knight" -> ChessPiece.PieceType.KNIGHT;
            default -> throw new IllegalArgumentException(
                    "Invalid promotion piece.");
        };
    }

    private static final String GAME_HELP_MENU = """
        to see help menu      - help
        redraw the board      - redraw
        make a move           - move <START> <END>
        leave the game        - leave
        resign from the game  - resign
        highlight legal moves - highlight <POSITION>
        """;

}