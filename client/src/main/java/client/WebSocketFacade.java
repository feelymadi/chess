package client;

import com.google.gson.Gson;
import jakarta.websocket.*;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;

//need to extend Endpoint for websocket to work properly
public class WebSocketFacade extends Endpoint {

    Session session;
    private final ServerMessageObserver observer;

    public WebSocketFacade(String url, ServerMessageObserver observer) throws ResponseException {

        try {
            url = url.replace("http", "ws");
            URI socketURI = new URI(url + "/ws");
            this.observer = observer;

            WebSocketContainer container = ContainerProvider.getWebSocketContainer();
            this.session = container.connectToServer(this, socketURI);

            // incoming
            this.session.addMessageHandler(String.class, message -> {
                Gson gson = new Gson();

                ServerMessage serverMessage =
                        gson.fromJson(message, ServerMessage.class);

                switch (serverMessage.getServerMessageType()) {
                    case LOAD_GAME ->
                    {
                        LoadGameMessage loadGameMessage = gson.fromJson(message, LoadGameMessage.class);
                        observer.notify(loadGameMessage);
                    }
                    case NOTIFICATION ->
                    {
                        NotificationMessage notificationMessage = gson.fromJson(message, NotificationMessage.class);
                        observer.notify(notificationMessage);
                    }
                    case ERROR ->
                    {
                        ErrorMessage errorMessage = gson.fromJson(message, ErrorMessage.class);
                        observer.notify(errorMessage);
                    }
                }

            });


        } catch (DeploymentException | IOException | URISyntaxException ex) {
            throw new ResponseException(ResponseException.Code.ServerError, ex.getMessage());
        }
    }

    //Endpoint requires this method, but you don't have to do anything
    @Override
    public void onOpen(Session session, EndpointConfig endpointConfig) {
    }



}