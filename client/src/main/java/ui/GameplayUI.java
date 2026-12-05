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

    private void redrawBoard() {
        ChessGame.TeamColor perspective = playerColor;
        if (perspective == null) {
            perspective = ChessGame.TeamColor.WHITE;
        }
        drawer.drawBoard(game.getBoard(), perspective);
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