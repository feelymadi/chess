package server.websocket;

import chess.ChessGame;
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
            String username = auth.username();
            ConnectionType connectionType;
            if (Objects.equals(game.whiteUsername(), username)) {
                connectionType = ConnectionType.WHITE_PLAYER;
            } else if (Objects.equals(game.blackUsername(), username)) {
                connectionType = ConnectionType.BLACK_PLAYER;
            } else {
                connectionType = ConnectionType.OBSERVER;
            }

            // make connection
            connections.add(command.getGameID(), connection);

            // load game
            LoadGameMessage loadGameMessage = new LoadGameMessage(game.game());
            connections.sendOne(connection, loadGameMessage);

            // notify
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

    public enum ConnectionType {
        WHITE_PLAYER,
        BLACK_PLAYER,
        OBSERVER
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