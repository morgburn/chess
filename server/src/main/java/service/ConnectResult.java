package service;

import model.GameData;

public record ConnectResult(String username, GameData game) {
}
