package handler;

import com.google.gson.Gson;
import io.javalin.websocket.*;
import org.jetbrains.annotations.NotNull;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;

public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler {

    private final Gson gson = new Gson();
    private final ConnectionManager connections;

    public WebSocketHandler(ConnectionManager connections) {
        this.connections = connections;
    }

    @Override
    public void handleConnect(@NotNull WsConnectContext ctx) {
        System.out.println("Websocket connected");
        ctx.enableAutomaticPings();
    }

    @Override
    public void handleMessage(@NotNull WsMessageContext ctx) throws Exception {
        UserGameCommand command = gson.fromJson(ctx.message(), UserGameCommand.class);
        SessionConnection connection = new SessionConnection(ctx.session);
        switch (command.getCommandType()) {
            case MAKE_MOVE -> {
                MakeMoveCommand makeMoveCommand = gson.fromJson(ctx.message(), MakeMoveCommand.class);
                makeMove(makeMoveCommand, connection);
            }
            case CONNECT -> connect(command, connection);
            case LEAVE -> leave(command, connection);
            case RESIGN -> resign(command, connection);
        }
    }

    private void makeMove(MakeMoveCommand makeMoveCommand, Connection connection) {
        System.out.println("MAKE_MOVE received for game " + makeMoveCommand.getGameID());
    }

    private void connect(UserGameCommand command, Connection connection) {
        System.out.println("CONNECT received for game " + command.getGameID());
    }

    private void leave(UserGameCommand command, Connection connection) {
        System.out.println("LEAVE received for game " + command.getGameID());
    }

    private void resign(UserGameCommand command, Connection connection) {
        System.out.println("RESIGN received for game " + command.getGameID());
    }

    @Override
    public void handleClose(@NotNull WsCloseContext ctx) throws Exception {
        System.out.println("closed");
    }

}
