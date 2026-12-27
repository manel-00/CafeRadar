package dev.caferadar;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Talks to a stand-in for Neon's HTTPS SQL API. */
class CafeCacheTest {
    @Test
    void sendsCredentialsAndReadsTextRows() throws Exception {
        var connection = new ArrayList<String>();
        var server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/sql", exchange -> {
            connection.add(exchange.getRequestHeaders().getFirst("Neon-Connection-String"));
            var body = """
                    {"rows":[{"id":"node/1","name":"Bean","lat":"36.8","lon":"10.18","tags":"{\\"smoking\\":\\"no\\"}"}]}
                    """.getBytes();
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            var cache = new CafeCache("jdbc:postgresql://db.example.neon.tech/app?sslmode=require", "me", "p@ss word",
                    "http://localhost:" + server.getAddress().getPort() + "/sql");
            List<Cafe> cafes = cache.within(36, 37, 10, 11);
            assertEquals(36.8, cafes.get(0).lat);
            assertEquals("no", cafes.get(0).tags.get("smoking"));
            assertEquals("postgresql://me:p%40ss%20word@db.example.neon.tech/app?sslmode=require", connection.get(0));
        } finally {
            server.stop(0);
        }
    }
}
