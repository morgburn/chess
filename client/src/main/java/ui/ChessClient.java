package ui;

import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPiece;
import chess.ChessPosition;
import client.ResponseException;
import client.ServerFacade;
import client.ServerMessageObserver;
import model.GameData;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.util.*;

import static ui.BoardUI.displayBoard;
import static ui.BoardUI.displayHighlightedBoard;
import static ui.EscapeSequences.*;

public class ChessClient implements ServerMessageObserver {
    private final ServerFacade server;
    private State state = State.LOGGED_OUT;
    private List<GameData> listedGames = new ArrayList<>();
    private int gameID;
    private ChessGame.TeamColor inGameColor = null;
    private ChessGame loadedGame;
    private Scanner scanner = new Scanner(System.in);

    public ChessClient(int port) {
        server = new ServerFacade(port);
    }

    public void run() {
        System.out.println("♕ Welcome to 240 Chess. ♕");
        System.out.print(help());

        var result = "";
        while (!result.equals("quit")) {
            printPrompt();
            String line = scanner.nextLine();

            try {
                result = eval(line);
                System.out.print(SET_TEXT_COLOR_GREEN + result);
            } catch (Throwable e) {
                System.out.print("Something went wrong. Please try again.");
            }
        }
        System.out.print(RESET_TEXT_COLOR);
        System.out.println();
    }

    private String eval(String input) {
        String[] tokens = input.split(" +");
        String cmd = (tokens.length > 0) ? tokens[0].toLowerCase(Locale.ROOT) : "help";
        String[] params = Arrays.copyOfRange(tokens, 1, tokens.length);
        if (state == State.IN_GAME) {
            return evalInGame(cmd, params);
        }
        return switch (cmd) {
            case "register" -> register(params);
            case "login" -> login(params);
            case "create" -> createGame(params);
            case "list" -> listGames();
            case "join" -> joinGame(params);
            case "observe" -> observeGame(params);
            case "logout" -> logout();
            case "quit" -> "quit";
            default -> help();
        };
    }

    private String evalInGame(String cmd, String[] params) {
        return switch (cmd) {
            case "redraw" -> redrawChessBoard();
            case "leave" -> leaveGame();
            case "move" -> makeMove(params);
            case "resign" -> resign();
            case "highlight" -> highlightLegalMoves(params);
            default -> help();
        };
    }

    private void printPrompt() {
        System.out.print("\n" + RESET_TEXT_COLOR + "[" + state + "] >>> " + SET_TEXT_COLOR_GREEN);
    }

    private String register(String... params) {
        if (state == State.LOGGED_IN) {
            return "You are logged in. Logout to perform this command.";
        }
        if (params.length == 3) {
            try {
                server.register(params[0], params[1], params[2]);
                state = State.LOGGED_IN;
                return "Registered and logged in as " + params[0] + "\n" + help();
            } catch (ResponseException exception) {
                if (exception.statusCode() == 403) {
                    return "Username already taken.";
                } else {
                    return "Something went wrong. Try again.";
                }
            }
        }
        return "Expected: <USERNAME> <PASSWORD> <EMAIL>";
    }

    private String login(String... params) {
        if (state == State.LOGGED_IN) {
            return "You are logged in. Logout to perform this command.";
        }
        if (params.length == 2) {
            try {
                server.login(params[0], params[1]);
                state = State.LOGGED_IN;
                return "Logged in as " + params[0] + "\n" + help();
            } catch (ResponseException exception) {
                if (exception.statusCode() == 401) {
                    return "Wrong username or password";
                } else {
                    return "Something went wrong. Try again.";
                }
            }
        }
        return "Expected: <USERNAME> <PASSWORD>";
    }

    private String createGame(String... params) {
        if (state == State.LOGGED_OUT) {
            return "You must log in.";
        }
        if (params.length == 1) {
            try {
                server.createGame(params[0]);
                return "Created game: " + params[0];
            } catch (ResponseException exception) {
                return "Something went wrong. Try again.";
            }
        }
        return "Expected: <NAME>";
    }

    private String listGames() {
        if (state == State.LOGGED_OUT) {
            return "You must log in.";
        }
        try {
            Collection<GameData> games = server.listGames();
            listedGames = new ArrayList<>(games);
            if (games.isEmpty()) {
                return "No games have been created.";
            }
            var result = new StringBuilder();
            int gameNumber = 1;
            for (GameData game : listedGames) {
                result.append(gameNumber).append(". Game Name: ").append(game.gameName())
                        .append(" | White Player: ").append(usernameDisplay(game.whiteUsername()))
                        .append(" | Black Player: ").append(usernameDisplay(game.blackUsername()))
                        .append("\n");
                gameNumber++;
            }
            return result.toString();
        } catch (ResponseException exception) {
            return "Something went wrong. Try again.";
        }
    }

    private String usernameDisplay(String username) {
        return Objects.requireNonNullElse(username, "Open");
    }

    private String joinGame(String... params) {
        if (state == State.LOGGED_OUT) {
            return "You must log in.";
        }
        if (params.length == 2) {
            try {
                ChessGame.TeamColor color = ChessGame.TeamColor.valueOf(params[1].toUpperCase());
                int gameNumber = Integer.parseInt(params[0]);

                if (gameNumber < 1 || gameNumber > listedGames.size()) {
                    return "Please provide a valid game ID number. Type list to see all game numbers.";
                }

                int joinedGameID = listedGames.get(gameNumber - 1).gameID();
                server.joinGame(color, joinedGameID);
                server.webSocketConnect(this);
                inGameColor = color;
                gameID = joinedGameID;
                state = State.IN_GAME;
                server.connect(joinedGameID);
                return "Joined game as " + color + "\n";
            } catch (IllegalArgumentException ex) {
                return "Please provide a valid game ID and chess color.";
            } catch (ResponseException ex) {
                if (ex.statusCode() == 403) {
                    return "Color is already taken.";
                } else {
                    return "Something went wrong. Try again.";
                }
            } catch (Exception e) {
                return "Failed to connect.";
            }
        }
        return "Expected: <ID> [WHITE|BLACK]";
    }

    private String observeGame(String... params) {
        if (state == State.LOGGED_OUT) {
            return "You must log in.";
        }
        if (params.length == 1) {
            try {
                int gameNumber = Integer.parseInt(params[0]);
                if (gameNumber < 1 || gameNumber > listedGames.size()) {
                    return "Invalid game ID number.";
                }
                GameData observingGame = listedGames.get(gameNumber - 1);
                server.webSocketConnect(this);
                gameID = observingGame.gameID();
                inGameColor = null;
                state = State.IN_GAME;
                server.connect(gameID);
                return "You are observing " + observingGame.gameName() + "\n";
            } catch (NumberFormatException e) {
                return "Please provide a valid game ID number. Type list to see all game numbers.";
            } catch (Exception e) {
                return "Failed to connect.";
            }
        }
        return "Expected: <ID>";
    }

    private String logout() {
        if (state == State.LOGGED_OUT) {
            return "You must log in.";
        }
        try {
            server.logout();
            state = State.LOGGED_OUT;
            listedGames.clear();
            return "You have logged out.";
        } catch (ResponseException exception) {
            if (exception.statusCode() == 401) {
                state = State.LOGGED_OUT;
                listedGames.clear();
                return "You have logged out.";
            }
            return "Something went wrong. Try again.";
        }
    }

    private String redrawChessBoard() {
        if (inGameColor == ChessGame.TeamColor.BLACK) {
            return "\n" + displayBoard(loadedGame.getBoard(), ChessGame.TeamColor.BLACK);
        }
        return "\n" + displayBoard(loadedGame.getBoard(), ChessGame.TeamColor.WHITE);
    }

    private String leaveGame() {
        try {
            server.leave(gameID);
            inGameColor = null;
            loadedGame = null;
            gameID = 0;
            state = State.LOGGED_IN;
            return "You have left the game.";
        } catch (IOException e) {
            return "Could not leave the game.";
        }
    }

    private String makeMove(String... params) {
        if (params.length == 2 || params.length == 3) {
            try {
                String startInput = params[0];
                String endInput = params[1];

                ChessPosition startPosition = convertChessPosition(startInput);
                ChessPosition endPosition = convertChessPosition(endInput);
                if (startPosition == null || endPosition == null) {
                    return "Please enter valid moves.";
                }

                ChessMove move;
                if (params.length == 3) {
                    try {
                        ChessPiece.PieceType promotionPiece = ChessPiece.PieceType.valueOf(params[2].toUpperCase());
                        move = new ChessMove(startPosition, endPosition, promotionPiece);
                    } catch (IllegalArgumentException e) {
                        return "Not a valid promotion piece.";
                    }
                } else {
                    move = new ChessMove(startPosition, endPosition, null);
                }
                server.makeMove(gameID, move);
                return "Move sent.";
            } catch (IOException e) {
                return "Unable to make move.";
            }
        }
        return "Expected: <start> <end> [promotion]";
    }

    private String resign() {
        System.out.println("Are you sure you want to resign? (yes/no)");
        String line = scanner.nextLine();
        if (line.toLowerCase(Locale.ROOT).trim().equals("yes")) {
            try {
                server.resign(gameID);
                return "You have resigned from the game.";

            } catch (IOException e) {
                return "Could not resign.";
            }
        } else {
            return "Resignation cancelled.";
        }
    }

    private String highlightLegalMoves(String... params) {
        if (params.length == 1) {
            ChessPosition piecePosition = convertChessPosition(params[0]);
            if (piecePosition == null) {
                return "Please enter valid position.";
            }
            if (loadedGame.getBoard().getPiece(piecePosition) == null) {
                return "No piece at input position.";
            }

            Collection<ChessMove> validMoves = loadedGame.validMoves(piecePosition);
            Collection<ChessPosition> validPositions = new ArrayList<>();
            for (ChessMove move : validMoves) {
                validPositions.add(move.getEndPosition());
            }
            validPositions.add(piecePosition);

            if (inGameColor == ChessGame.TeamColor.BLACK) {
                return "\n" + displayHighlightedBoard(loadedGame.getBoard(), ChessGame.TeamColor.BLACK, validPositions);
            }
            return "\n" + displayHighlightedBoard(loadedGame.getBoard(), ChessGame.TeamColor.WHITE, validPositions);
        }
        return "Expected: <position>";
    }

    private ChessPosition convertChessPosition(String input) {
        if (input.length() != 2) {
            return null;
        }

        List<Character> columns = new ArrayList<>(List.of('a', 'b', 'c', 'd', 'e', 'f', 'g', 'h'));
        Character columnChar = input.toLowerCase().charAt(0);

        if (!columns.contains(columnChar)) {
            return null;
        }

        int col = columns.indexOf(columnChar) + 1;
        int row = input.charAt(1) - '0';

        if (row < 1 || row > 8) {
            return null;
        }

        return new ChessPosition(row, col);
    }

    private String help() {
        if (state == State.LOGGED_OUT) {
            return SET_TEXT_COLOR_BLUE + "register <USERNAME> <PASSWORD> <EMAIL>"
                    + SET_TEXT_COLOR_MAGENTA + " - create an account\n"
                    + SET_TEXT_COLOR_BLUE + "login <USERNAME> <PASSWORD>"
                    + SET_TEXT_COLOR_MAGENTA + " - play chess\n"
                    + SET_TEXT_COLOR_BLUE + "quit"
                    + SET_TEXT_COLOR_MAGENTA + " - exit\n"
                    + SET_TEXT_COLOR_BLUE + "help"
                    + SET_TEXT_COLOR_MAGENTA + " - display possible command options\n";
        } if (state == State.LOGGED_IN) {
            return SET_TEXT_COLOR_BLUE + "create <NAME>"
                    + SET_TEXT_COLOR_MAGENTA + " - create a new game\n"
                    + SET_TEXT_COLOR_BLUE + "list"
                    + SET_TEXT_COLOR_MAGENTA + " - list all games\n"
                    + SET_TEXT_COLOR_BLUE + "join <ID> [WHITE|BLACK]"
                    + SET_TEXT_COLOR_MAGENTA + " - join a game\n"
                    + SET_TEXT_COLOR_BLUE + "observe <ID>"
                    + SET_TEXT_COLOR_MAGENTA + " - observe a game\n"
                    + SET_TEXT_COLOR_BLUE + "logout"
                    + SET_TEXT_COLOR_MAGENTA + " - stop playing chess\n"
                    + SET_TEXT_COLOR_BLUE + "quit"
                    + SET_TEXT_COLOR_MAGENTA + " - exit\n"
                    + SET_TEXT_COLOR_BLUE + "help"
                    + SET_TEXT_COLOR_MAGENTA + " - display possible command options\n";
        }
        return SET_TEXT_COLOR_BLUE + "redraw"
                + SET_TEXT_COLOR_MAGENTA + " - redraw the current chessboard\n"
                + SET_TEXT_COLOR_BLUE + "leave"
                + SET_TEXT_COLOR_MAGENTA + " - leave the game\n"
                + SET_TEXT_COLOR_BLUE + "move <start> <end> [promotion]"
                + SET_TEXT_COLOR_MAGENTA + " - make a move. If a pawn is promoted, indicate the promotion piece\n"
                + SET_TEXT_COLOR_BLUE + "resign"
                + SET_TEXT_COLOR_MAGENTA + " - forfeit the game\n"
                + SET_TEXT_COLOR_BLUE + "highlight <position>"
                + SET_TEXT_COLOR_MAGENTA + " - highlight the possible moves for a piece at the given position\n"
                + SET_TEXT_COLOR_BLUE + "help"
                + SET_TEXT_COLOR_MAGENTA + " - display possible command options\n";
    }

    @Override
    public void notify(ServerMessage message) {
        switch (message.getServerMessageType()) {
            case LOAD_GAME -> {
                LoadGameMessage loadGameMessage = (LoadGameMessage) message;
                loadedGame = loadGameMessage.getGame();
                if (inGameColor == ChessGame.TeamColor.BLACK) {
                    System.out.println("\n" + displayBoard(loadedGame.getBoard(), ChessGame.TeamColor.BLACK));
                } else {
                    System.out.println("\n" + displayBoard(loadedGame.getBoard(), ChessGame.TeamColor.WHITE));
                }
            }
            case NOTIFICATION -> {
                NotificationMessage notificationMessage = (NotificationMessage) message;
                System.out.println("\n" + notificationMessage.getMessage());
            }
            case ERROR -> {
                ErrorMessage errorMessage = (ErrorMessage) message;
                System.out.println("\n" + SET_TEXT_COLOR_RED + errorMessage.getErrorMessage());
            }
        }
        printPrompt();
    }
}
