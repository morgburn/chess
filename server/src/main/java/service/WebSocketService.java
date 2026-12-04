package service;

import dataaccess.AuthDAO;
import dataaccess.DataAccessException;
import dataaccess.GameDAO;
import model.AuthData;
import model.GameData;

public class WebSocketService {
    private final GameDAO gameDAO;
    private final AuthDAO authDAO;

    public WebSocketService(GameDAO gameDAO, AuthDAO authDAO) {
        this.gameDAO = gameDAO;
        this.authDAO = authDAO;
    }

    public ConnectResult connect(ConnectRequest connectRequest) throws UnauthorizedException, BadRequestException, DataAccessException {
        if (connectRequest == null) {
            throw new BadRequestException("Error: bad request");
        }
        String authToken = connectRequest.authToken();
        if (authToken == null || authToken.isBlank()) {
            throw new UnauthorizedException("Error: unauthorized");
        }
        AuthData auth = authDAO.getAuth(authToken);
        if (auth == null) {
            throw new UnauthorizedException("Error: unauthorized");
        }
        Integer gameID = connectRequest.gameID();
        if (gameID == null) {
            throw new BadRequestException("Error: bad request");
        }
        GameData game = gameDAO.getGame(gameID);
        if (game == null) {
            throw new BadRequestException("Error: bad request");
        }

        return new ConnectResult(auth.username(), game);
    }
}
