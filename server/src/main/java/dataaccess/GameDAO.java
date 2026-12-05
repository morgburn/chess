package dataaccess;

import chess.ChessGame;
import model.GameData;

import java.util.Collection;

public interface GameDAO {

    int createGame(GameData game) throws DataAccessException;

    GameData getGame(int gameID) throws DataAccessException;

    Collection<GameData> listGames() throws DataAccessException;

    void updateGame(int gameID, ChessGame.TeamColor playerColor, String username) throws DataAccessException;

    void updateBoard(int gameID, ChessGame game) throws DataAccessException;

    void clear() throws DataAccessException;

}
