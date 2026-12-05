package client;

import com.google.gson.Gson;
import jakarta.websocket.*;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.net.URI;

public class WebSocketCommunicator extends Endpoint {

    private final Gson gson = new Gson();
    private Session session;
    private ServerMessageObserver observer;

    public WebSocketCommunicator(ServerMessageObserver observer) throws Exception {
        this.observer = observer;
        URI uri = new URI("ws://localhost:8080/ws");
        WebSocketContainer container = ContainerProvider.getWebSocketContainer();
        this.session = container.connectToServer(this, uri);

        this.session.addMessageHandler(new MessageHandler.Whole<String>() {
            public void onMessage(String message) {
                ServerMessage serverMessage = gson.fromJson(message, ServerMessage.class);
                switch (serverMessage.getServerMessageType()) {
                    case LOAD_GAME -> {
                        LoadGameMessage loadGameMessage = gson.fromJson(message, LoadGameMessage.class);
                        observer.notify(loadGameMessage);
                    }
                    case ERROR -> {
                        ErrorMessage errorMessage = gson.fromJson(message, ErrorMessage.class);
                        observer.notify(errorMessage);
                    }
                    case NOTIFICATION -> {
                        NotificationMessage notificationMessage = gson.fromJson(message, NotificationMessage.class);
                        observer.notify(notificationMessage);
                    }
                }
            }
        });
    }

    public void send(UserGameCommand command) throws IOException {
        String json = gson.toJson(command);
        this.session.getBasicRemote().sendText(json);
    }

    @Override
    public void onOpen(Session session, EndpointConfig endpointConfig) {}
}
