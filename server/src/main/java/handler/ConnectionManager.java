package handler;

import com.google.gson.Gson;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ConnectionManager {

    private final Map<Connection, Integer> games = new ConcurrentHashMap<>();

    public void add(Connection connection, int gameID) {
        games.put(connection, gameID);
    }

    public Integer remove(Connection connection) {
        return games.remove(connection);
    }

    public void send(Connection connection, ServerMessage message) {
        if (!connection.isOpen()) {
            games.remove(connection);
            return;
        }

        String stringMessage = new Gson().toJson(message);

        try {
            connection.send(stringMessage);
        } catch (IOException e) {
            games.remove(connection);
        }
    }

    public void broadcastAll(ServerMessage message, int gameID) {
        broadcastExcept(null, message, gameID);
    }

    public void broadcastExcept(Connection excludeConnection, ServerMessage message, int gameID) {
        for (Map.Entry<Connection, Integer> entry : games.entrySet()) {
            Connection connection = entry.getKey();
            int currentGameID = entry.getValue();
            if (!connection.equals(excludeConnection) && currentGameID == gameID) {
                send(connection, message);
            }
        }
    }

}
