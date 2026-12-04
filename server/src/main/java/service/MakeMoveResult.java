package service;

import model.GameData;

public record MakeMoveResult(GameData updatedGame, String username, GameStatus status) {
    public enum GameStatus {
        CHECK,
        CHECKMATE,
        STALEMATE,
        NONE
    }
}
