package server;

import com.google.gson.Gson;
import dataaccess.AuthDAO;
import dataaccess.DataAccessException;
import dataaccess.GameDAO;
import dataaccess.UserDAO;
import dataaccess.sql.SQLAuthDAO;
import dataaccess.sql.SQLGameDAO;
import dataaccess.sql.SQLUserDAO;
import handler.*;
import io.javalin.Javalin;
import service.*;

import java.util.Map;

public class Server {

    private final Javalin javalin;

    public Server() {

        // Register your endpoints and exception handlers here.
        javalin = Javalin.create(config -> config.staticFiles.add("web"))
                .exception(BadRequestException.class, (_, ctx) -> {
                    ctx.status(400);
                    ctx.contentType("application/json");
                    ctx.result(new Gson().toJson(Map.of("message", "Error: bad request")));
                })
                .exception(UnauthorizedException.class, (_, ctx) -> {
                    ctx.status(401);
                    ctx.contentType("application/json");
                    ctx.result(new Gson().toJson(Map.of("message", "Error: unauthorized")));
                })
                .exception(AlreadyTakenException.class, (_, ctx) -> {
                    ctx.status(403);
                    ctx.contentType("application/json");
                    ctx.result(new Gson().toJson(Map.of("message", "Error: already taken")));
                })
                .exception(DataAccessException.class, (exception, ctx) -> {
                    ctx.status(500);
                    ctx.contentType("application/json");
                    ctx.result(new Gson().toJson(Map.of("message", "Error: " + exception.getMessage())));
                });

        UserDAO users;
        GameDAO games;
        AuthDAO auths;
        try {
            users = new SQLUserDAO();
            games = new SQLGameDAO();
            auths = new SQLAuthDAO();
        } catch (DataAccessException e) {
            throw new RuntimeException(e);
        }

        UserService userService = new UserService(users, auths);
        UserHandler userHandler = new UserHandler(userService);

        GameService gameService = new GameService(games, auths);
        GameHandler gameHandler = new GameHandler(gameService);

        ClearService clearService = new ClearService(users, games, auths);
        ClearHandler clearHandler = new ClearHandler(clearService);

        WebSocketService webSocketService = new WebSocketService(games, auths);
        ConnectionManager connections = new ConnectionManager();
        WebSocketHandler webSocketHandler = new WebSocketHandler(webSocketService, connections);

        javalin.post("/user", userHandler::register);
        javalin.post("/session", userHandler::login);
        javalin.delete("/session", userHandler::logout);

        javalin.get("/game", gameHandler::listGames);
        javalin.post("/game", gameHandler::createGame);
        javalin.put("/game", gameHandler::joinGame);

        javalin.delete("/db", clearHandler::clear);

        javalin.ws("/ws", ws -> {
            ws.onConnect(webSocketHandler);
            ws.onMessage(webSocketHandler);
            ws.onClose(webSocketHandler);
        });

    }

    public int run(int desiredPort) {
        javalin.start(desiredPort);
        return javalin.port();
    }

    public void stop() {
        javalin.stop();
    }
}
