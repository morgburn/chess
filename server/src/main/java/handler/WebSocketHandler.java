package handler;

import chess.ChessGame;
import chess.ChessMove;
import com.google.gson.Gson;
import dataaccess.DataAccessException;
import io.javalin.websocket.*;
import model.GameData;
import org.jetbrains.annotations.NotNull;
import service.*;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler {

    private final Gson gson = new Gson();
    private final ConnectionManager connections;
    private final WebSocketService webSocketService;

    public WebSocketHandler(WebSocketService webSocketService, ConnectionManager connections) {
        this.webSocketService = webSocketService;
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
        try {
            switch (command.getCommandType()) {
                case MAKE_MOVE -> {
                    MakeMoveCommand makeMoveCommand = gson.fromJson(ctx.message(), MakeMoveCommand.class);
                    makeMove(makeMoveCommand, connection);
                }
                case CONNECT -> connect(command, connection);
                case LEAVE -> leave(command, connection);
                case RESIGN -> resign(command, connection);
            }
        } catch (Exception e) {
            connections.send(connection, new ErrorMessage("Error: " + e.getMessage()));
        }
    }

    private void makeMove(MakeMoveCommand makeMoveCommand, Connection connection) throws DataAccessException {
        String authToken = makeMoveCommand.getAuthToken();
        Integer gameID = makeMoveCommand.getGameID();
        ChessMove move = makeMoveCommand.getMove();

        MakeMoveRequest makeMoveRequest = new MakeMoveRequest(authToken, gameID, move);
        MakeMoveResult makeMoveResult = webSocketService.makeMove(makeMoveRequest);
        connections.broadcastAll(new LoadGameMessage(makeMoveResult.updatedGame().game()), gameID);

        String username = makeMoveResult.username();
        NotificationMessage moveMessage = new NotificationMessage(username + " made move: " + move);
        connections.broadcastExcept(connection, moveMessage, gameID);

        ChessGame.TeamColor teamTurn = makeMoveResult.updatedGame().game().getTeamTurn();
        String teamTurnUsername;
        if (teamTurn == ChessGame.TeamColor.WHITE) {
            teamTurnUsername = makeMoveResult.updatedGame().whiteUsername();
        } else {
            teamTurnUsername = makeMoveResult.updatedGame().blackUsername();
        }

        NotificationMessage statusMessage = null;
        switch (makeMoveResult.status()) {
            case CHECK -> statusMessage = new NotificationMessage(teamTurnUsername + " is in check");
            case CHECKMATE -> statusMessage = new NotificationMessage(teamTurnUsername + " is in checkmate. Game over.");
            case STALEMATE -> statusMessage = new NotificationMessage("Stalemate. Game over.");
        }
        if (!makeMoveResult.status().equals(MakeMoveResult.GameStatus.NONE)) {
            connections.broadcastAll(statusMessage, gameID);
        }

    }

    private void connect(UserGameCommand command, Connection connection) throws DataAccessException {
        String authToken = command.getAuthToken();
        Integer gameID = command.getGameID();

        ConnectRequest connectRequest = new ConnectRequest(authToken, gameID);
        ConnectResult connectResult = webSocketService.connect(connectRequest);
        connections.add(connection, gameID);
        connections.send(connection, new LoadGameMessage(connectResult.game().game()));

        String username = connectResult.username();
        GameData game = connectResult.game();
        NotificationMessage message;
        if (username.equals(game.whiteUsername())) {
            message = new NotificationMessage(username + " joined as white");
        } else if (username.equals(game.blackUsername())) {
            message = new NotificationMessage(username + " joined as black");
        } else {
            message = new NotificationMessage(username + " is observing");
        }
        connections.broadcastExcept(connection, message, gameID);
    }

    private void leave(UserGameCommand command, Connection connection) throws DataAccessException {
        String authToken = command.getAuthToken();
        Integer gameID = command.getGameID();

        LeaveRequest leaveRequest = new LeaveRequest(authToken, gameID);
        String pastUsername = webSocketService.leave(leaveRequest);
        connections.broadcastExcept(connection, new NotificationMessage(pastUsername + " left the game."), gameID);
        connections.remove(connection);
    }

    private void resign(UserGameCommand command, Connection connection) throws DataAccessException {
        String authToken = command.getAuthToken();
        Integer gameID = command.getGameID();

        ResignRequest resignRequest = new ResignRequest(authToken, gameID);
        String resignedUsername = webSocketService.resign(resignRequest);
        connections.broadcastAll(new NotificationMessage(resignedUsername + " has resigned. Game over."), gameID);
    }

    @Override
    public void handleClose(@NotNull WsCloseContext ctx) throws Exception {
        SessionConnection connection = new SessionConnection(ctx.session);
        connections.remove(connection);
    }

}
