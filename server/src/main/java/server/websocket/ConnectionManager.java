package server.websocket;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import model.GameInfo;
import websocket.messages.ServerMessage;
import com.google.gson.Gson;
import java.util.Set;

import static java.lang.System.in;

/**
 * Tracks which player is on which game and broadcasts notifications to them.
 * Broadcasting is best effort: a failed connection is dropped and never stops the others.
 */
public class ConnectionManager {

    // set prevents duplicates
    private final Map<Integer, Set<Connection>> games = new ConcurrentHashMap<>();

    public void add(Integer gameID, Connection connection) {
        // create index if absent before accessing set and adding connection
        games.putIfAbsent(gameID, ConcurrentHashMap.newKeySet());
        games.get(gameID).add(connection);
    }

    public void remove(Connection con) {
        for (Set<Connection> connections : games.values()) {
            connections.remove(con);
        }
    }

    // remove specific connection by game
    public void remove(Integer gameID, Connection connection) {
        if (games.containsKey(gameID)) {
            games.get(gameID).remove(connection);
        }
    }

    // true broadcast to all no exceptions
    public void broadcastAll(Integer gameID, ServerMessage message) {
        broadcastAll(gameID, null, message);
    }

    public void broadcastAll(Integer gameID, Connection excludeConnection, ServerMessage message) {
        String msg = message.toJson();
        Set<Connection> connections = games.get(gameID);

        if (connections == null) {
            return;
        }

        for (Connection connection : connections) {
            if (connection.equals(excludeConnection)) {
                continue;
            }
            if (!connection.isOpen()) {
                remove(gameID, connection);
                continue;
            }
            try {
                connection.send(msg);
            } catch (IOException ex) {
                remove(gameID, connection);
            }
        }
    }

    // send to one connection
    public void sendOne(Connection connection, ServerMessage message) {
        String msg = message.toJson();

        if (connection.isOpen()) {
            try {
                connection.send(msg);
            } catch (IOException ex) {
                return;
            }

        }

    }

}
