package server;

import com.google.gson.Gson;
import dataaccess.*;
import dataaccess.sql.SQLAuthDAO;
import dataaccess.sql.SQLGameDAO;
import dataaccess.sql.SQLUserDAO;
import io.javalin.Javalin;
import io.javalin.http.Context;
import model.*;
import service.*;
import service.exceptions.AlreadyTakenException;
import service.exceptions.BadRequestException;
import service.exceptions.UnauthorizedException;

import server.websocket.ConnectionManager;
import server.websocket.WebSocketHandler;

import java.util.Map;

public class Server {

    private final Javalin javalin;
    private final ClearService clearService;
    private final UserService userService;
    private final GameService gameService;

    public Server() {

        // construct DAOs
        SQLUserDAO userDAO = new SQLUserDAO();
        SQLAuthDAO authDAO = new SQLAuthDAO();
        SQLGameDAO gameDAO = new SQLGameDAO();

        // initialize Database and Tables
        try {
            DatabaseManager.createDatabase();
            userDAO.createUsersTable();
            authDAO.createAuthsTable();
            gameDAO.createGamesTable();
        } catch (DataAccessException e) {
            throw new RuntimeException(e);
        }

        javalin = Javalin.create(config -> config.staticFiles.add("web"));

        // initialize services
        clearService = new ClearService(userDAO, authDAO, gameDAO);
        userService = new UserService(userDAO, authDAO);
        gameService = new GameService(authDAO, gameDAO);

        // initialize websocket
        ConnectionManager connections = new ConnectionManager();
        WebSocketHandler webSocketHandler = new WebSocketHandler(connections, authDAO, gameDAO);

        // routes
        javalin.post("/user", this::register);
        javalin.post("/session", this::login);
        javalin.delete("/session", this::logout);
        javalin.post("/game", this::createGame);
        javalin.get("/game", this::listGames);
        javalin.put("/game", this::joinGame);
        javalin.delete("/db", this::clear);
        javalin.ws("/ws", ws -> {
            ws.onConnect(webSocketHandler);
            ws.onMessage(webSocketHandler);
            ws.onClose(webSocketHandler);
        });

        // exception handlers
        javalin.exception(BadRequestException.class, (e, ctx) ->
                ctx.status(400).result(new Gson().toJson(Map.of("message", "Error: " + e.getMessage()))));
        javalin.exception(UnauthorizedException.class, (e, ctx) ->
                ctx.status(401).result(new Gson().toJson(Map.of("message", "Error: " + e.getMessage()))));
        javalin.exception(AlreadyTakenException.class, (e, ctx) ->
                ctx.status(403).result(new Gson().toJson(Map.of("message", "Error: " + e.getMessage()))));
        javalin.exception(DataAccessException.class, (e, ctx) ->
                ctx.status(500).result(new Gson().toJson(Map.of("message", "Error: " + e.getMessage()))));

    }

    private void register(Context ctx) throws BadRequestException, AlreadyTakenException, DataAccessException {
        RegisterRequest request = new Gson().fromJson(ctx.body(), RegisterRequest.class);
        if (request == null) {
            throw new BadRequestException("bad request");
        }
        LoginResult result = userService.register(request);
        ctx.status(200).result(new Gson().toJson(result));
    }

    private void login(Context ctx) throws BadRequestException, UnauthorizedException, DataAccessException {
        LoginRequest request = new Gson().fromJson(ctx.body(), LoginRequest.class);
        if (request == null) {
            throw new BadRequestException("bad request");
        }
        LoginResult result = userService.login(request);
        ctx.status(200).result(new Gson().toJson(result));
    }

    private void logout(Context ctx) throws UnauthorizedException, DataAccessException {
        String authToken = ctx.header("authorization");
        userService.logout(authToken);
        ctx.status(200).result("{}");
    }

    private void createGame(Context ctx) throws BadRequestException, UnauthorizedException, DataAccessException {
        String authToken = ctx.header("authorization");
        CreateGameRequest body = new Gson().fromJson(ctx.body(), CreateGameRequest.class);
        if (body == null) {
            throw new BadRequestException("bad request");
        }
        CreateGameRequest request = new CreateGameRequest(authToken, body.gameName());
        CreateGameResult result = gameService.create(request);
        ctx.status(200).result(new Gson().toJson(result));
    }

    private void listGames(Context ctx) throws UnauthorizedException, DataAccessException {
        String authToken = ctx.header("authorization");

        ListGamesResult games = gameService.list(authToken);

        ctx.status(200).result(new Gson().toJson(games));
    }

    private void joinGame(Context ctx) throws BadRequestException, UnauthorizedException, AlreadyTakenException, DataAccessException {
        String authToken = ctx.header("authorization");
        JoinGameRequest body = new Gson().fromJson(ctx.body(), JoinGameRequest.class);
        if (body == null) {
            throw new BadRequestException("bad request");
        }
        JoinGameRequest request = new JoinGameRequest(authToken, body.playerColor(), body.gameID());
        gameService.join(request);
        ctx.status(200).result("{}");
    }

    private void clear(Context ctx) throws DataAccessException{
        clearService.clear();
        ctx.status(200).result("{}");
    }

    public int run(int desiredPort) {
        javalin.start(desiredPort);
        return javalin.port();
    }

    public void stop() {
        javalin.stop();
    }
}
