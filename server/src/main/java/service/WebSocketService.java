package service;

import chess.ChessGame;
import chess.ChessMove;
import chess.InvalidMoveException;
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

    public MakeMoveResult makeMove(MakeMoveRequest makeMoveRequest) throws DataAccessException {
        if (makeMoveRequest == null) {
            throw new BadRequestException("Error: bad request");
        }
        ChessMove move = makeMoveRequest.move();
        if (move == null) {
            throw new BadRequestException("Error: bad request");
        }
        String authToken = makeMoveRequest.authToken();
        if (authToken == null || authToken.isBlank()) {
            throw new UnauthorizedException("Error: unauthorized");
        }
        AuthData auth = authDAO.getAuth(authToken);
        if (auth == null) {
            throw new UnauthorizedException("Error: unauthorized");
        }
        Integer gameID = makeMoveRequest.gameID();
        if (gameID == null) {
            throw new BadRequestException("Error: bad request");
        }
        GameData game = gameDAO.getGame(gameID);
        if (game == null) {
            throw new BadRequestException("Error: bad request");
        }
        if (game.game().isGameOver()) {
            throw new BadRequestException("Error: game over");
        }

        String playerUsername = auth.username();
        ChessGame.TeamColor playerColor;
        if (playerUsername.equals(game.whiteUsername())) {
            playerColor = ChessGame.TeamColor.WHITE;
        } else if (playerUsername.equals(game.blackUsername())) {
            playerColor = ChessGame.TeamColor.BLACK;
        } else {
            throw new BadRequestException("Error: not a player");
        }

        if (playerColor != game.game().getTeamTurn()) {
            throw new BadRequestException("Error: not your turn");
        }

        try {
            game.game().makeMove(move);
        } catch (InvalidMoveException e) {
            throw new BadRequestException("Error: invalid move");
        }

        ChessGame.TeamColor newTeamTurn = game.game().getTeamTurn();
        MakeMoveResult.GameStatus gameStatus;
        if (game.game().isInCheckmate(newTeamTurn)) {
            gameStatus = MakeMoveResult.GameStatus.CHECKMATE;
            game.game().setGameOver();
        } else if (game.game().isInCheck(newTeamTurn)) {
            gameStatus = MakeMoveResult.GameStatus.CHECK;
        } else if (game.game().isInStalemate(newTeamTurn)) {
            gameStatus = MakeMoveResult.GameStatus.STALEMATE;
            game.game().setGameOver();
        } else {
            gameStatus = MakeMoveResult.GameStatus.NONE;
        }

        gameDAO.updateGame(gameID, playerColor, playerUsername);

        return new MakeMoveResult(game, playerUsername, gameStatus);
    }
}
