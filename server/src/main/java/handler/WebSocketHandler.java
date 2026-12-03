package handler;

import com.google.gson.Gson;
import io.javalin.websocket.*;
import org.eclipse.jetty.websocket.api.Session;
import org.jetbrains.annotations.NotNull;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;

public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler {

    private final Gson gson = new Gson();

    @Override
    public void handleConnect(@NotNull WsConnectContext ctx) {
        System.out.println("Websocket connected");
        ctx.enableAutomaticPings();
    }

    @Override
    public void handleMessage(@NotNull WsMessageContext ctx) throws Exception {
        UserGameCommand command = gson.fromJson(ctx.message(), UserGameCommand.class);
        switch (command.getCommandType()) {
            case MAKE_MOVE -> {
                MakeMoveCommand makeMoveCommand = gson.fromJson(ctx.message(), MakeMoveCommand.class);
                makeMove(makeMoveCommand, ctx.session);
            }
            case CONNECT -> connect(command, ctx.session);
            case LEAVE -> leave(command, ctx.session);
            case RESIGN -> resign(command, ctx.session);
        }
    }

    private void makeMove(MakeMoveCommand makeMoveCommand, Session session) {
        System.out.println("MAKE_MOVE received for game " + makeMoveCommand.getGameID());
    }

    private void connect(UserGameCommand command, Session session) {
        System.out.println("CONNECT received for game " + command.getGameID());
    }

    private void leave(UserGameCommand command, Session session) {
        System.out.println("LEAVE received for game " + command.getGameID());
    }

    private void resign(UserGameCommand command, Session session) {
        System.out.println("RESIGN received for game " + command.getGameID());
    }

    @Override
    public void handleClose(@NotNull WsCloseContext ctx) throws Exception {
        System.out.println("closed");
    }

}
