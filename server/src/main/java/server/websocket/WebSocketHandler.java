package server.websocket;

import chess.ChessGame;
import chess.InvalidMoveException;
import com.google.gson.Gson;
import dataaccess.AuthDAO;
import dataaccess.DataAccessException;
import dataaccess.GameDAO;
import io.javalin.websocket.*;
import model.AuthData;
import model.GameData;
import websocket.commands.UserGameCommand;
import websocket.commands.MakeMoveCommand;
import websocket.messages.*;

import javax.xml.crypto.Data;

import java.util.Objects;

import static websocket.commands.UserGameCommand.CommandType.*;

public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler {

    private final ConnectionManager connections;
    private final AuthDAO authDAO;
    private final GameDAO gameDAO;

    public WebSocketHandler(ConnectionManager connections, AuthDAO authDAO, GameDAO gameDAO) {
        this.connections = connections;
        this.authDAO = authDAO;
        this.gameDAO = gameDAO;
    }

    @Override
    public void handleConnect(WsConnectContext ctx) {
        System.out.println("Websocket connected");
        ctx.enableAutomaticPings();
    }

    @Override
    public void handleMessage(WsMessageContext ctx) {
        var connection = new SessionConnection(ctx.session);
        UserGameCommand command = new Gson().fromJson(ctx.message(), UserGameCommand.class);

        switch (command.getCommandType()) {
            case CONNECT -> connect(command, connection);
            case MAKE_MOVE -> {
                MakeMoveCommand makeMoveCommand = new Gson().fromJson(ctx.message(), MakeMoveCommand.class);
                makeMove(makeMoveCommand, connection);
            }
            case LEAVE -> leave(command, connection);
            case RESIGN -> resign(command, connection);
        }
    }

    // MAKE CONNECTION
    private void connect(UserGameCommand command, Connection connection) {

        try{
            // validate auth token
            AuthData auth = authDAO.getAuth(command.getAuthToken());
            if (auth == null) {
                connections.sendOne(connection, new ErrorMessage("Error: Unauthorized"));
                return;
            }

            // retrieve game
            GameData game = gameDAO.getGame(command.getGameID());
            if (game == null) {
                connections.sendOne(connection, new ErrorMessage("Error: Game does not exist"));
                return;
            }

            // find player role
            ConnectionType connectionType = findPlayerConnectionType (auth, game);

            // make connection
            connections.add(command.getGameID(), connection);

            // load game
            LoadGameMessage loadGameMessage = new LoadGameMessage(game.game());
            connections.sendOne(connection, loadGameMessage);

            // notify
            String username = auth.username();
            String connectionMessage = switch (connectionType) {
                case WHITE_PLAYER -> username + " joined the game as WHITE.";
                case BLACK_PLAYER -> username + " joined the game as BLACK.";
                case OBSERVER -> username + " joined the game as an OBSERVER.";
            };
            NotificationMessage notificationMessage = new NotificationMessage(connectionMessage);
            connections.broadcastAll(command.getGameID(), connection, notificationMessage);

        } catch (DataAccessException exception) {
            connections.sendOne(connection, new ErrorMessage("Error: Database failure"));
        }
    }

    // MAKE MOVE
    private void makeMove(MakeMoveCommand command, Connection connection) {
        try {
            // validate auth token
            AuthData auth = authDAO.getAuth(command.getAuthToken());
            if (auth == null) {
                connections.sendOne(connection, new ErrorMessage("Error: Unauthorized"));
                return;
            }

            // retrieve game
            GameData game = gameDAO.getGame(command.getGameID());
            if (game == null) {
                connections.sendOne(connection, new ErrorMessage("Error: Game does not exist"));
                return;
            }

            // find player role
            ConnectionType connectionType = findPlayerConnectionType (auth, game);

            // check for observer
            if (connectionType == ConnectionType.OBSERVER) {
                connections.sendOne(connection,
                        new ErrorMessage("Error: Observers cannot make moves"));
                return;
            }

            // check game state
            if (game.game().isGameOver()) {
                connections.sendOne(connection, new ErrorMessage("Error: Game Already Over. No Moves can be made."));
                return;
            }

            // check turn
            ChessGame.TeamColor currentTurn = game.game().getTeamTurn();
            if (connectionType == ConnectionType.WHITE_PLAYER && currentTurn == ChessGame.TeamColor.BLACK) {
                connections.sendOne(connection, new ErrorMessage("Error: Moving out of turn"));
                return;
            } else if (connectionType == ConnectionType.BLACK_PLAYER && currentTurn == ChessGame.TeamColor.WHITE) {
                connections.sendOne(connection, new ErrorMessage("Error: Moving out of turn"));
                return;
            }

            // attempt move
            game.game().makeMove(command.getMove());

            // check game status
            ChessGame.TeamColor nextTurn = game.game().getTeamTurn();
            String gameStatusMessage = null;
            if (game.game().isInCheckmate(nextTurn)) {
                game.game().setGameOver(true);
                gameStatusMessage = "Game ends by checkmate" + "\n ----- " + auth.username() + " has won the game -----";
            } else if (game.game().isInStalemate(nextTurn)) {
                game.game().setGameOver(true);
                gameStatusMessage = "Game ends by stalemate. There are no winners only losers.";
            } else if (game.game().isInCheck(nextTurn)) {
                gameStatusMessage = nextTurn + " is in check";
            }

            // update game
            gameDAO.replaceGame(game);

            // notify load game
            LoadGameMessage loadGameMessage = new LoadGameMessage(game.game());
            connections.broadcastAll(command.getGameID(), loadGameMessage);

            // notify move
            String moveMsg = auth.username() + " made " + command.getMove() + " move";
            NotificationMessage notificationMoveMessage = new NotificationMessage(moveMsg);
            connections.broadcastAll(command.getGameID(), connection, notificationMoveMessage);

            // notify game status
            if (gameStatusMessage != null) {
                NotificationMessage notificationStatusMessage = new NotificationMessage(gameStatusMessage);
                connections.broadcastAll(command.getGameID(), notificationStatusMessage);
            }

        } catch (DataAccessException exception) {
            connections.sendOne(connection, new ErrorMessage("Error: Database failure"));
        } catch (InvalidMoveException exception) {
            connections.sendOne(connection, new ErrorMessage("Error: Invalid Move"));
        }
    }

    // LEAVE GAME
    private void leave(UserGameCommand command, Connection connection) {
        try {
            // validate auth token
            AuthData auth = authDAO.getAuth(command.getAuthToken());
            if (auth == null) {
                connections.sendOne(connection, new ErrorMessage("Error: Unauthorized"));
                return;
            }

            // retrieve game
            GameData game = gameDAO.getGame(command.getGameID());
            if (game == null) {
                connections.sendOne(connection, new ErrorMessage("Error: Game does not exist"));
                return;
            }

            // find player role
            ConnectionType connectionType = findPlayerConnectionType (auth, game);

            // remove player
            if (connectionType == ConnectionType.WHITE_PLAYER) {
                GameData updatedGame = new GameData(command.getGameID(), null, game.blackUsername(), game.gameName(), game.game());
                gameDAO.replaceGame(updatedGame);
            } else if (connectionType == ConnectionType.BLACK_PLAYER) {
                GameData updatedGame = new GameData(command.getGameID(), game.whiteUsername(), null, game.gameName(), game.game());
                gameDAO.replaceGame(updatedGame);
            }

            // remove connection
            connections.remove(command.getGameID(), connection);

            // notify
            String username = auth.username();
            String connectionMessage = switch (connectionType) {
                case WHITE_PLAYER, BLACK_PLAYER -> username + " left the game";
                case OBSERVER -> username + " stopped observing";
            };
            NotificationMessage notificationMessage = new NotificationMessage(connectionMessage);
            connections.broadcastAll(command.getGameID(), notificationMessage);

        } catch (DataAccessException exception) {
            connections.sendOne(connection,
                    new ErrorMessage("Error: Database failure"));
        }
    }

    // RESIGN FROM GAME
    private void resign(UserGameCommand command, Connection connection) {
        try {
            // validate auth token
            AuthData auth = authDAO.getAuth(command.getAuthToken());
            if (auth == null) {
                connections.sendOne(connection, new ErrorMessage("Error: Unauthorized"));
                return;
            }

            // retrieve game
            GameData game = gameDAO.getGame(command.getGameID());
            if (game == null) {
                connections.sendOne(connection, new ErrorMessage("Error: Game does not exist"));
                return;
            }

            // find player role
            ConnectionType connectionType = findPlayerConnectionType (auth, game);

            // check for observer
            if (connectionType == ConnectionType.OBSERVER) {
                connections.sendOne(connection,
                        new ErrorMessage("Error: Observers cannot resign"));
                return;
            }

            // check game state
            if (game.game().isGameOver()) {
                connections.sendOne(connection,
                        new ErrorMessage("Error: Game Already Over"));
                return;
            }

            // set game state
            game.game().setGameOver(true);
            gameDAO.replaceGame(game);

            // notify
            String username = auth.username();
            String connectionMessage = username + " has resigned";
            if (connectionType == ConnectionType.BLACK_PLAYER && game.whiteUsername() != null){
                connectionMessage += "\n ----- " + game.whiteUsername() + " has won the game -----";
            } else if (connectionType == ConnectionType.WHITE_PLAYER && game.blackUsername() != null) {
                connectionMessage += "\n ----- " + game.blackUsername() + " has won the game -----";
            }
            NotificationMessage notificationMessage = new NotificationMessage(connectionMessage);
            connections.broadcastAll(command.getGameID(), notificationMessage);

        } catch (DataAccessException exception) {
            connections.sendOne(connection,
                    new ErrorMessage("Error: Database failure"));
        }
    }

    public enum ConnectionType {
        WHITE_PLAYER,
        BLACK_PLAYER,
        OBSERVER
    }

    public ConnectionType findPlayerConnectionType (AuthData auth, GameData game) {
        String username = auth.username();
        if (Objects.equals(game.whiteUsername(), username)) {
            return ConnectionType.WHITE_PLAYER;
        } else if (Objects.equals(game.blackUsername(), username)) {
            return ConnectionType.BLACK_PLAYER;
        } else {
            return ConnectionType.OBSERVER;
        }
    }

    @Override
    public void handleClose(WsCloseContext ctx) {
        System.out.println("Websocket closed");
        leave(new SessionConnection(ctx.session));
    }


    private void makeNoise(String message) {
        connections.broadcastAll(new Notification(Notification.Type.NOISE, message));
    }


}