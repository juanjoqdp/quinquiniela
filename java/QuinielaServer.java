import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class QuinielaServer {

    private static final int PUERTO = 8081;
    private static final String[] SIGNOS = {"1", "X", "2"};

    public static void main(String[] args) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(PUERTO), 0);

        server.createContext("/", QuinielaServer::servirRecursos);
        server.createContext("/api/generar", QuinielaServer::generarCombinacion);

        server.setExecutor(null);
        System.out.println("Servidor arrancado en http://localhost:" + PUERTO);
        server.start();
    }

    private static void servirRecursos(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(405, -1);
            return;
        }

        String ruta = exchange.getRequestURI().getPath();

        if ("/intro.mp4".equals(ruta)) {
            enviarArchivo(exchange, Path.of("intro.mp4"), "video/mp4");
            return;
        }

        if ("/logo.png".equals(ruta)) {
            enviarArchivo(exchange, Path.of("logo.png"), "image/png");
            return;
        }

        enviarArchivo(exchange, Path.of("index.html"), "text/html; charset=UTF-8");
    }

    private static void enviarArchivo(HttpExchange exchange, Path archivo, String contentType) throws IOException {
        if (!Files.exists(archivo)) {
            exchange.sendResponseHeaders(404, -1);
            return;
        }

        byte[] bytes = Files.readAllBytes(archivo);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void generarCombinacion(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(405, -1);
            return;
        }

        String body;
        try (InputStream is = exchange.getRequestBody()) {
            body = new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }

        List<String> partidos = extraerPartidosJson(body);
        List<String> resultadosJson = new ArrayList<>();

        for (int i = 0; i < partidos.size(); i++) {
            String signo = SIGNOS[ThreadLocalRandom.current().nextInt(SIGNOS.length)];
            String partidoEscapado = escaparJson(partidos.get(i));
            resultadosJson.add(
                    String.format("{\"partido\":\"%s\",\"signo\":\"%s\"}", partidoEscapado, signo)
            );
        }

        String respuestaJson = "{\"resultados\":[" + String.join(",", resultadosJson) + "]}";
        byte[] out = respuestaJson.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(200, out.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(out);
        }
    }

    private static List<String> extraerPartidosJson(String json) {
        List<String> partidos = new ArrayList<>();
        Matcher arrayMatcher = Pattern.compile("\"partidos\"\\s*:\\s*\\[(.*?)\\]", Pattern.DOTALL).matcher(json);
        if (!arrayMatcher.find()) {
            return partidos;
        }

        String contenidoArray = arrayMatcher.group(1);
        Matcher itemMatcher = Pattern.compile("\"((?:\\\\.|[^\"\\\\])*)\"").matcher(contenidoArray);
        while (itemMatcher.find()) {
            String valor = itemMatcher.group(1)
                    .replace("\\\"", "\"")
                    .replace("\\\\", "\\");
            if (!valor.isBlank()) {
                partidos.add(valor.trim());
            }
        }
        return partidos;
    }

    private static String escaparJson(String texto) {
        return texto.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}