package service;

import chess.ChessGame;
import chess.ChessMove;
import chess.InvalidMoveException;
import dataaccess.AuthDAO;
import dataaccess.DataAccessException;
import dataaccess.GameDAO;
import model.AuthData;
import model.GameData;
import org.jetbrains.annotations.NotNull;

public class WebSocketService {
    private final GameDAO gameDAO;
    private final AuthDAO authDAO;

    public WebSocketService(GameDAO gameDAO, AuthDAO authDAO) {
        this.gameDAO = gameDAO;
        this.authDAO = authDAO;
    }

    @NotNull
    private GameData checkGame(Integer gameID) throws DataAccessException {
        if (gameID == null) {
            throw new BadRequestException("Error: bad request");
        }
        GameData game = gameDAO.getGame(gameID);
        if (game == null) {
            throw new BadRequestException("Error: bad request");
        }
        return game;
    }

    @NotNull
    private AuthData checkAuth(String authToken) throws DataAccessException {
        if (authToken == null || authToken.isBlank()) {
            throw new UnauthorizedException("Error: unauthorized");
        }
        AuthData auth = authDAO.getAuth(authToken);
        if (auth == null) {
            throw new UnauthorizedException("Error: unauthorized");
        }
        return auth;
    }

    public ConnectResult connect(ConnectRequest connectRequest) throws UnauthorizedException, BadRequestException, DataAccessException {
        if (connectRequest == null) {
            throw new BadRequestException("Error: bad request");
        }
        String authToken = connectRequest.authToken();
        AuthData auth = checkAuth(authToken);

        Integer gameID = connectRequest.gameID();
        GameData game = checkGame(gameID);

        return new ConnectResult(auth.username(), game);
    }

    public MakeMoveResult makeMove(MakeMoveRequest makeMoveRequest) throws UnauthorizedException, BadRequestException, DataAccessException {
        if (makeMoveRequest == null) {
            throw new BadRequestException("Error: bad request");
        }
        ChessMove move = makeMoveRequest.move();
        if (move == null) {
            throw new BadRequestException("Error: bad request");
        }
        String authToken = makeMoveRequest.authToken();
        AuthData auth = checkAuth(authToken);

        Integer gameID = makeMoveRequest.gameID();
        GameData game = checkGame(gameID);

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

        gameDAO.updateBoard(gameID, game.game());

        return new MakeMoveResult(game, playerUsername, gameStatus);
    }

    public String resign(ResignRequest resignRequest) throws DataAccessException {
        if (resignRequest == null) {
            throw new BadRequestException("Error: bad request");
        }
        String authToken = resignRequest.authToken();
        AuthData auth = checkAuth(authToken);

        Integer gameID = resignRequest.gameID();
        GameData game = checkGame(gameID);

        if (game.game().isGameOver()) {
            throw new BadRequestException("Error: game over");
        }

        String username = auth.username();
        if (!username.equals(game.blackUsername()) && !username.equals(game.whiteUsername())) {
            throw new BadRequestException("Error: not a player");
        }

        game.game().setGameOver();
        gameDAO.updateBoard(gameID, game.game());
        return username;
    }

    public String leave(LeaveRequest leaveRequest) throws DataAccessException {
        if (leaveRequest == null) {
            throw new BadRequestException("Error: bad request");
        }
        String authToken = leaveRequest.authToken();
        AuthData auth = checkAuth(authToken);

        Integer gameID = leaveRequest.gameID();
        GameData game = checkGame(gameID);

        String username = auth.username();
        if (username.equals(game.blackUsername())) {
            gameDAO.updateGame(gameID, ChessGame.TeamColor.BLACK, null);
        } else if (username.equals(game.whiteUsername())) {
            gameDAO.updateGame(gameID, ChessGame.TeamColor.WHITE, null);
        }
        return username;
    }
}
