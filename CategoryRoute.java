package com.example;

import io.vertx.core.AbstractVerticle;
import io.vertx.core.Promise;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.auth.jwt.JWTAuth;
import io.vertx.ext.jdbc.JDBCClient;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.handler.JWTAuthHandler;

public class CategoryRoute extends AbstractVerticle {

    private final JDBCClient dbClient;
    private final JWTAuth jwtAuth;
    private final Router masterRouter; // Reference to the main router

    public CategoryRoute(JDBCClient dbClient, JWTAuth jwtAuth, Router masterRouter) {
        this.dbClient = dbClient;
        this.jwtAuth = jwtAuth;
        this.masterRouter = masterRouter;
    }

    @Override
    public void start(Promise<Void> startPromise) {
        // Attach the JWTAuthHandler to the master router for all product routes.
        masterRouter.route("/api/categories/*").handler(JWTAuthHandler.create(jwtAuth));

        // API Endpoints for categorys, mounted on the master router.
        masterRouter.get("/api/categories").handler(this::getAllcategorys);
        masterRouter.post("/api/categories").handler(this::createcategory);
        masterRouter.put("/api/categories/:id").handler(this::updatecategory);
        masterRouter.delete("/api/categories/:id").handler(this::deletecategory);

        // Ensure the table exists before starting.
        createTable(startPromise);
    }

    private void createTable(Promise<Void> startPromise) {
        String sql = """
                CREATE TABLE IF NOT EXISTS category (
                    id SERIAL PRIMARY KEY,
                    name VARCHAR(255) NOT NULL,
                    code VARCHAR(255) NOT NULL,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """;

        dbClient.query(sql, res -> {
            if (res.failed()) {
                System.err.println("Failed to create category table: " + res.cause().getMessage());
                startPromise.fail(res.cause());
            } else {
                startPromise.complete();
            }
        });
    }

    private void getAllcategorys(io.vertx.ext.web.RoutingContext ctx) {
        dbClient.query("SELECT * FROM category", res -> {
            if (res.failed()) {
                ctx.fail(res.cause());
                return;
            }

            // Get the list of categorys from the database query result.
            var categorys = res.result().getRows();
            JsonArray jsonArray = new JsonArray();

            // Manually convert the LocalDateTime to a String to avoid the Jackson error.
            for (JsonObject product : categorys) {
                if (product.containsKey("created_at")) {
                    String dateTimeString = product.getString("created_at");
                    product.put("created_at", dateTimeString);
                }
                jsonArray.add(product);
            }

            ctx.response()
                    .putHeader("Content-Type", "application/json")
                    .end(jsonArray.encode());
        });
    }

    private void createcategory(io.vertx.ext.web.RoutingContext ctx) {
        System.out.println(">>>>>>>>>>>>>>>>>>>>>>>>>>>");
        JsonObject product = ctx.getBodyAsJson();

        String sql = "INSERT INTO category (name,code) VALUES (?,?)";
        JsonArray params = new JsonArray()
                .add(product.getString("name"))
                .add(product.getString("code"));

        dbClient.updateWithParams(sql, params, res -> {
            if (res.failed()) {
                ctx.fail(res.cause());
                return;
            }
            ctx.response()
                    .setStatusCode(201)
                    .putHeader("Content-Type", "application/json")
                    .end(new JsonObject().put("message", "category created successfully").encode());
        });
    }

    private void updatecategory(io.vertx.ext.web.RoutingContext ctx) {
        String id = ctx.pathParam("id");
        JsonObject product = ctx.getBodyAsJson();

        String sql = "UPDATE categorys SET name=? WHERE id=?";
        JsonArray params = new JsonArray()
                .add(product.getString("name"))
                .add(Integer.parseInt(id));

        dbClient.updateWithParams(sql, params, res -> {
            if (res.failed()) {
                ctx.fail(res.cause());
                return;
            }
            if (res.result().getUpdated() > 0) {
                ctx.response()
                        .putHeader("Content-Type", "application/json")
                        .end(new JsonObject().put("message", "category " + id + " updated successfully").encode());
            } else {
                ctx.response()
                        .setStatusCode(404)
                        .end("category not found");
            }
        });
    }

    private void deletecategory(io.vertx.ext.web.RoutingContext ctx) {
        String id = ctx.pathParam("id");
        String sql = "DELETE FROM category WHERE id=?";
        JsonArray params = new JsonArray().add(Integer.parseInt(id));

        dbClient.updateWithParams(sql, params, res -> {
            if (res.failed()) {
                ctx.fail(res.cause());
                return;
            }
            if (res.result().getUpdated() > 0) {
                ctx.response()
                        .putHeader("Content-Type", "application/json")
                        .end(new JsonObject().put("message", "category " + id + " deleted successfully").encode());
            } else {
                ctx.response()
                        .setStatusCode(404)
                        .end("category not found");
            }
        });
    }
}
