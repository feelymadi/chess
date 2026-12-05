package ui;

import chess.*;
import client.ResponseException;
import client.WebSocketFacade;
import client.ServerMessageObserver;
import websocket.messages.*;
import java.util.Scanner;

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
        System.out.println(GAME_HELP_MENU);

        while (running) {
            // parse
            System.out.print("<<" + State.IN_GAME  + ">> ");
            String[] inputs = scanner.nextLine().trim().split("\\s+");
            try {
                handleCommand(inputs);
            } catch (ResponseException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    private void handleCommand(String[] inputs) throws ResponseException {
        String command = formated(inputs[0]);

        switch (command) {
            case "help" -> System.out.println(GAME_HELP_MENU);
            case "redraw" -> redrawBoard();
            case "leave" -> leave();
            case "move" -> makeMove(inputs);
            case "resign" -> resign();
            case "highlight" -> highlight(inputs);
            default -> System.out.println("Please input valid command.");
        }
    }

    @Override
    public void notify(ServerMessage message) {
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
    }

    private void leave() throws ResponseException {
        webSocket.leave(authToken, gameID);
        webSocket.close();
        running = false;
    }

    private void makeMove(String[] inputs) throws ResponseException {
        if (inputs.length != 3) {
            System.out.println("You didn't provide the correct inputs to create a game," +
                    "please try again in this format \n move <START> <END>");
            return;
        }

        try {
            ChessPosition start = parsePosition(inputs[1]);
            ChessPosition end = parsePosition(inputs[2]);
            ChessMove move = new ChessMove(start, end, null);
            webSocket.makeMove(authToken, gameID, move);
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }

    }

    private void resign() throws ResponseException {
        webSocket.resign(authToken, gameID);
        webSocket.close();
        running = false;
    }

    private void redrawBoard() {
        ChessGame.TeamColor perspective = playerColor;
        if (perspective == null) {
            perspective = ChessGame.TeamColor.WHITE;
        }
        drawer.drawBoard(game.getBoard(), perspective);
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
        }

        return new ChessPosition(row, column);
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