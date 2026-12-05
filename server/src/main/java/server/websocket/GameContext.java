package server.websocket;

import model.AuthData;
import model.GameData;

public record GameContext(
        AuthData auth,
        GameData game,
        WebSocketHandler.ConnectionType connectionType) {
}
