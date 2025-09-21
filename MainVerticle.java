package com.example;

import com.example.config.AuthConfig;
import io.vertx.core.AbstractVerticle;
import io.vertx.core.Promise;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.auth.jwt.JWTAuth;
import io.vertx.ext.auth.jwt.JWTAuthOptions;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.handler.BodyHandler;
import io.vertx.ext.web.handler.CorsHandler;
import io.vertx.ext.web.handler.JWTAuthHandler;
import io.vertx.ext.jdbc.JDBCClient;
import io.vertx.core.http.HttpMethod;
import java.util.Base64;
import java.util.Set;

public class MainVerticle extends AbstractVerticle {

    public static void main(String[] args) {
        Vertx vertx = Vertx.vertx();
        vertx.deployVerticle(new MainVerticle());
    }

    @Override
    public void start(Promise<Void> startPromise) {
        // Create the single master router for the application.
        Router masterRouter = Router.router(vertx);

        // Configure and apply CORS handling for all routes.
        masterRouter.route().handler(CorsHandler.create("*")
                .allowedMethods(Set.of(HttpMethod.GET, HttpMethod.POST, HttpMethod.PUT, HttpMethod.DELETE))
                .allowedHeaders(Set.of("Content-Type", "Authorization"))
                .exposedHeaders(Set.of("Authorization")));

        // Use BodyHandler to parse the request body for all routes.
        masterRouter.route().handler(BodyHandler.create());

        // Deploy the PostgreSQL verticle to get the shared database client.
        vertx.deployVerticle(new PostgreSQLVerticle())
                .compose(id -> {
                    JDBCClient dbClient = PostgreSQLVerticle.getSharedDbClient();

                    // Configure JWT authentication.
                    String encodedSecret = Base64.getUrlEncoder().withoutPadding()
                            .encodeToString(AuthConfig.JWT_SECRET.getBytes());
                    JWTAuth jwtAuth = JWTAuth.create(vertx,
                            new JWTAuthOptions().addJwk(new JsonObject()
                                    .put("kty", "oct")
                                    .put("k", encodedSecret)
                                    .put("alg", "HS256")));

                    // Create a JWT auth handler to protect authenticated routes.
                    JWTAuthHandler jwtAuthHandler = JWTAuthHandler.create(jwtAuth);

                    // Now, deploy all other verticles. They will use the masterRouter.
                    return vertx.deployVerticle(new AuthVerticle(dbClient, jwtAuth, masterRouter))
                            .compose(authId -> vertx.deployVerticle(new EmployeeRoute(dbClient, jwtAuth, masterRouter)))
                            .compose(employeeId -> vertx
                                    .deployVerticle(new ProductRoute(dbClient, jwtAuth, masterRouter)))
                            .compose(productId -> vertx
                                    .deployVerticle(new CategoryRoute(dbClient, jwtAuth, masterRouter)));
                })
                .onComplete(res -> {
                    if (res.succeeded()) {
                        // Start a single HTTP server on port 8080 and attach the master router.
                        vertx.createHttpServer()
                                .requestHandler(masterRouter)
                                .listen(8080, http -> {
                                    if (http.succeeded()) {
                                        System.out.println("HTTP server started on port 8080");
                                        startPromise.complete();
                                    } else {
                                        startPromise.fail(http.cause());
                                    }
                                });
                    } else {
                        startPromise.fail(res.cause());
                    }
                });
    }
}
