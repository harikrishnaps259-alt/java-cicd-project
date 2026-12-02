package com.example;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.*;

class AppTest {

    App calculator = new App();

    @Test
    void testAddition() {
        assertEquals(15, calculator.add(10, 5));
    }

    @Test
    void testSubtraction() {
        assertEquals(5, calculator.subtract(10, 5));
    }

    @Test
    void testMultiplication() {
        assertEquals(50, calculator.multiply(10, 5));
    }

    @Test
    void testDivision() {
        assertEquals(2.0, calculator.divide(10, 5));
    }

    @Test
    void testDivisionByZero() {
        assertThrows(IllegalArgumentException.class,
            () -> calculator.divide(10, 0));
    }

    @Test
    void testServerResponds() throws Exception {
        HttpServer server = App.startServer(0);   // 0 = any free port
        try {
            int port = server.getAddress().getPort();
            HttpRequest request = HttpRequest
                .newBuilder(URI.create("http://localhost:" + port + "/"))
                .build();

            HttpResponse<String> response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.ofString());

            assertEquals(200, response.statusCode());
           assertTrue(response.body().contains("Java CI/CD Calculator App is Live!"));
assertTrue(response.body().contains("10 + 5 = 15.0"));
assertTrue(response.body().contains("10 - 5 = 5.0"));
assertTrue(response.body().contains("10 * 5 = 50.0"));
assertTrue(response.body().contains("10 / 5 = 2.0"));
        } finally {
            server.stop(0);
        }
    }
}