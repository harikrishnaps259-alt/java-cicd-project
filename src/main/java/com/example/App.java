package com.example;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

public class App {

    public double add(double a, double b) {
        return a + b;
    }

    public double subtract(double a, double b) {
        return a - b;
    }

    public double multiply(double a, double b) {
        return a * b;
    }

    public double divide(double a, double b) {
        if (b == 0) {
            throw new IllegalArgumentException("Division by zero is not allowed.");
        }
        return a / b;
    }

    public String buildResponse() {
        return String.format(
            "Java CI/CD Calculator App is Live!%n" +
            "10 + 5 = %.1f%n" +
            "10 - 5 = %.1f%n" +
            "10 * 5 = %.1f%n" +
            "10 / 5 = %.1f%n",
            add(10, 5), subtract(10, 5), multiply(10, 5), divide(10, 5)
        );
    }

    public static HttpServer startServer(int port) throws IOException {
        App calculator = new App();
        String response = calculator.buildResponse();
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", exchange -> {
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.setExecutor(null);
        server.start();
        return server;
    }

    public static void main(String[] args) throws IOException {
        startServer(8080);
    }
}