package com.example;

import com.example.handlers.EmployeeHandler;
import io.vertx.core.AbstractVerticle;
import io.vertx.core.Promise;
import io.vertx.ext.auth.jwt.JWTAuth;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.handler.JWTAuthHandler;
import io.vertx.ext.jdbc.JDBCClient;

public class EmployeeRoute extends AbstractVerticle {
    private final EmployeeHandler employeeHandler;
    private final JWTAuth jwtAuth;
    private final Router masterRouter; // Reference to the main router

    public EmployeeRoute(JDBCClient dbClient, JWTAuth jwtAuth, Router masterRouter) {
        this.employeeHandler = new EmployeeHandler(dbClient);
        this.jwtAuth = jwtAuth;
        this.masterRouter = masterRouter;
    }

    @Override
    public void start(Promise<Void> startPromise) {
        // Attach the JWTAuthHandler to the master router for all employee routes.
        masterRouter.route("/api/employees/*").handler(JWTAuthHandler.create(jwtAuth));

        // Employee Routes mounted on the master router
        masterRouter.get("/api/employees").handler(employeeHandler::getAllEmployees);
        masterRouter.post("/api/employees").handler(employeeHandler::createEmployee);
        masterRouter.put("/api/employees/:id").handler(employeeHandler::updateEmployee);
        masterRouter.delete("/api/employees/:id").handler(employeeHandler::deleteEmployee);

        startPromise.complete();
    }
}
