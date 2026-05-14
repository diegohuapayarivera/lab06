package pe.utp.rpc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

public class RpcServer {

    private static final int PORT = 8080;
    private static final ObjectMapper objectMapper = new ObjectMapper();

    public static void main(String[] args) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", PORT), 0);
        server.createContext("/rpc", RpcServer::handleRpcRequest);

        server.start();

        System.out.println("Servidor RPC iniciado correctamente.");
        System.out.println("URL del servicio: http://localhost:" + PORT + "/rpc");
        System.out.println("Método remoto disponible: factorial(number)");
        System.out.println("Esperando solicitudes...");
    }

    private static void handleRpcRequest(HttpExchange exchange) throws IOException {
        // Manejar solicitud preflight de CORS
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
            exchange.getResponseHeaders().add("Access-Control-Allow-Methods", "POST, OPTIONS");
            exchange.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");
            exchange.sendResponseHeaders(204, -1);
            return;
        }

        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            Map<String, Object> response = createErrorResponse(null, -32600, "Método HTTP no permitido. Use POST.");
            sendJsonResponse(exchange, 405, response);
            return;
        }

        try {
            String requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);

            System.out.println("\nSolicitud recibida:");
            System.out.println(requestBody);

            JsonNode requestJson = objectMapper.readTree(requestBody);

            Object id = extractId(requestJson);

            String method = requestJson.has("method") ? requestJson.get("method").asText() : null;

            if (!"factorial".equals(method)) {
                Map<String, Object> response = createErrorResponse(id, -32601, "Método remoto no encontrado.");
                sendJsonResponse(exchange, 200, response);
                return;
            }

            JsonNode params = requestJson.get("params");

            if (params == null || !params.has("number")) {
                Map<String, Object> response = createErrorResponse(id, -32602, "Parámetro requerido: number.");
                sendJsonResponse(exchange, 200, response);
                return;
            }

            int number = params.get("number").asInt();

            if (number < 0) {
                Map<String, Object> response = createErrorResponse(id, -32602, "El número debe ser mayor o igual a 0.");
                sendJsonResponse(exchange, 200, response);
                return;
            }

            BigInteger result = calculateFactorial(number);

            Map<String, Object> response = createSuccessResponse(id, result.toString());

            System.out.println("Número recibido: " + number);
            System.out.println("Resultado enviado: " + result);

            sendJsonResponse(exchange, 200, response);

        } catch (Exception e) {
            System.out.println("Error interno del servidor:");
            e.printStackTrace();

            Map<String, Object> response = createErrorResponse(null, -32603, "Error interno del servidor.");
            sendJsonResponse(exchange, 500, response);
        }
    }

    private static BigInteger calculateFactorial(int number) {
        BigInteger result = BigInteger.ONE;

        for (int i = 2; i <= number; i++) {
            result = result.multiply(BigInteger.valueOf(i));
        }

        return result;
    }

    private static Object extractId(JsonNode requestJson) {
        if (requestJson.has("id") && !requestJson.get("id").isNull()) {
            return requestJson.get("id").asText();
        }

        return null;
    }

    private static Map<String, Object> createSuccessResponse(Object id, String result) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("jsonrpc", "2.0");
        response.put("result", result);
        response.put("id", id);
        return response;
    }

    private static Map<String, Object> createErrorResponse(Object id, int code, String message) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("code", code);
        error.put("message", message);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("jsonrpc", "2.0");
        response.put("error", error);
        response.put("id", id);

        return response;
    }

    private static void sendJsonResponse(HttpExchange exchange, int statusCode, Map<String, Object> response)
            throws IOException {

        String jsonResponse = objectMapper.writeValueAsString(response);
        byte[] responseBytes = jsonResponse.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.sendResponseHeaders(statusCode, responseBytes.length);

        try (OutputStream outputStream = exchange.getResponseBody()) {
            outputStream.write(responseBytes);
        }
    }
}