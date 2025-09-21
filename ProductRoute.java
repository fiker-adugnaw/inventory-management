package com.example;

import io.vertx.core.AbstractVerticle;
import io.vertx.core.Promise;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.auth.jwt.JWTAuth;
import io.vertx.ext.jdbc.JDBCClient;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.handler.JWTAuthHandler;

public class ProductRoute extends AbstractVerticle {

    private final JDBCClient dbClient;
    private final JWTAuth jwtAuth;
    private final Router masterRouter; // Reference to the main router

    public ProductRoute(JDBCClient dbClient, JWTAuth jwtAuth, Router masterRouter) {
        this.dbClient = dbClient;
        this.jwtAuth = jwtAuth;
        this.masterRouter = masterRouter;
    }

    @Override
    public void start(Promise<Void> startPromise) {
        // Attach the JWTAuthHandler to the master router for all product routes.
        masterRouter.route("/api/products/*").handler(JWTAuthHandler.create(jwtAuth));

        // API Endpoints for Products, mounted on the master router.
        masterRouter.get("/api/products").handler(this::getAllProducts);
        masterRouter.post("/api/products").handler(this::createProduct);
        masterRouter.put("/api/products/:id").handler(this::updateProduct);
        masterRouter.delete("/api/products/:id").handler(this::deleteProduct);

        // Ensure the table exists before starting.
        createTable(startPromise);
    }

    private void createTable(Promise<Void> startPromise) {
        String sql = """
                CREATE TABLE IF NOT EXISTS products (
                    id SERIAL PRIMARY KEY,
                    name VARCHAR(255) NOT NULL,
                    sku VARCHAR(255) UNIQUE NOT NULL,
                    category VARCHAR(255),
                    unit VARCHAR(50),
                    stock INT NOT NULL,
                    price DECIMAL(10, 2) NOT NULL,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """;

        dbClient.query(sql, res -> {
            if (res.failed()) {
                System.err.println("Failed to create products table: " + res.cause().getMessage());
                startPromise.fail(res.cause());
            } else {
                startPromise.complete();
            }
        });
    }

    private void getAllProducts(io.vertx.ext.web.RoutingContext ctx) {
        dbClient.query("SELECT * FROM products", res -> {
            if (res.failed()) {
                ctx.fail(res.cause());
                return;
            }

            // Get the list of products from the database query result.
            var products = res.result().getRows();
            JsonArray jsonArray = new JsonArray();

            // Manually convert the LocalDateTime to a String to avoid the Jackson error.
            for (JsonObject product : products) {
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

    private void createProduct(io.vertx.ext.web.RoutingContext ctx) {
        JsonObject product = ctx.getBodyAsJson();

        String sql = "INSERT INTO products (name, sku, category, unit, stock, price) VALUES (?, ?, ?, ?, ?, ?)";
        JsonArray params = new JsonArray()
                .add(product.getString("name"))
                .add(product.getString("sku"))
                .add(product.getString("category"))
                .add(product.getString("unit"))
                .add(product.getInteger("stock"))
                .add(product.getDouble("price"));

        dbClient.updateWithParams(sql, params, res -> {
            if (res.failed()) {
                ctx.fail(res.cause());
                return;
            }
            ctx.response()
                    .setStatusCode(201)
                    .putHeader("Content-Type", "application/json")
                    .end(new JsonObject().put("message", "Product created successfully").encode());
        });
    }

    private void updateProduct(io.vertx.ext.web.RoutingContext ctx) {
        String id = ctx.pathParam("id");
        JsonObject product = ctx.getBodyAsJson();

        String sql = "UPDATE products SET name=?, sku=?, category=?, unit=?, stock=?, price=? WHERE id=?";
        JsonArray params = new JsonArray()
                .add(product.getString("name"))
                .add(product.getString("sku"))
                .add(product.getString("category"))
                .add(product.getString("unit"))
                .add(product.getInteger("stock"))
                .add(product.getDouble("price"))
                .add(Integer.parseInt(id));

        dbClient.updateWithParams(sql, params, res -> {
            if (res.failed()) {
                ctx.fail(res.cause());
                return;
            }
            if (res.result().getUpdated() > 0) {
                ctx.response()
                        .putHeader("Content-Type", "application/json")
                        .end(new JsonObject().put("message", "Product " + id + " updated successfully").encode());
            } else {
                ctx.response()
                        .setStatusCode(404)
                        .end("Product not found");
            }
        });
    }

    private void deleteProduct(io.vertx.ext.web.RoutingContext ctx) {
        String id = ctx.pathParam("id");
        String sql = "DELETE FROM products WHERE id=?";
        JsonArray params = new JsonArray().add(Integer.parseInt(id));

        dbClient.updateWithParams(sql, params, res -> {
            if (res.failed()) {
                ctx.fail(res.cause());
                return;
            }
            if (res.result().getUpdated() > 0) {
                ctx.response()
                        .putHeader("Content-Type", "application/json")
                        .end(new JsonObject().put("message", "Product " + id + " deleted successfully").encode());
            } else {
                ctx.response()
                        .setStatusCode(404)
                        .end("Product not found");
            }
        });
    }
}
