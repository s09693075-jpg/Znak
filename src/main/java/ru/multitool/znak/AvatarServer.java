package ru.multitool.znak;

import com.mojang.logging.LogUtils;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.slf4j.Logger;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.Executors;

public final class AvatarServer {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long MAX_SIZE = 4L * 1024L * 1024L;
    private static HttpServer server;

    public static synchronized void start() {
        stop();
        ZnakStore.Settings settings = ZnakStore.settings();
        if (!settings.avatarServer) {
            return;
        }
        try {
            Files.createDirectories(ZnakStore.avatarsDir());
            HttpServer created = HttpServer.create(new InetSocketAddress(settings.avatarPort), 0);
            created.createContext("/avatars/", AvatarServer::handle);
            created.createContext("/znak-pack.zip", AvatarServer::handlePack);
            created.setExecutor(Executors.newSingleThreadExecutor(task -> {
                Thread thread = new Thread(task, "znak-avatars");
                thread.setDaemon(true);
                return thread;
            }));
            created.start();
            server = created;
            ZnakStore.markAvatarServerStarted(true);
            LOGGER.info("Аватары значков раздаются на порту {}", settings.avatarPort);
        } catch (Exception error) {
            ZnakStore.markAvatarServerStarted(false);
            LOGGER.warn("Не удалось запустить раздачу аватаров (порт {}): {}",
                    settings.avatarPort, error.getMessage());
        }
    }

    public static synchronized void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
        ZnakStore.markAvatarServerStarted(false);
    }

    private static void handle(HttpExchange exchange) {
        try {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())
                    && !"HEAD".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.getResponseHeaders().add("Allow", "GET, HEAD");
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            String path = exchange.getRequestURI().getPath();
            if (!path.startsWith("/avatars/")) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            String name = ZnakStore.cleanFileName(path.substring("/avatars/".length()));
            if (name.isEmpty()) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }

            Path base = ZnakStore.avatarsDir().toAbsolutePath().normalize();
            Path file = base.resolve(name).normalize();
            if (!file.startsWith(base) || !Files.isRegularFile(file)) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            long size = Files.size(file);
            if (size <= 0 || size > MAX_SIZE) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }

            exchange.getResponseHeaders().add("Content-Type", contentType(name));
            exchange.getResponseHeaders().add("X-Content-Type-Options", "nosniff");
            exchange.getResponseHeaders().add("Cache-Control", "public, max-age=300");
            if ("HEAD".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.getResponseHeaders().add("Content-Length", Long.toString(size));
                exchange.sendResponseHeaders(200, -1);
                return;
            }

            exchange.sendResponseHeaders(200, size);
            try (OutputStream out = exchange.getResponseBody()) {
                Files.copy(file, out);
            }
        } catch (Exception error) {
            LOGGER.warn("Ошибка выдачи аватара", error);
        } finally {
            exchange.close();
        }
    }

    private static void handlePack(HttpExchange exchange) {
        try {
            Path pack = ZnakPack.file();
            if (pack == null || !Files.isRegularFile(pack)) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            byte[] data = Files.readAllBytes(pack);
            exchange.getResponseHeaders().add("Content-Type", "application/zip");
            exchange.getResponseHeaders().add("X-Content-Type-Options", "nosniff");
            exchange.getResponseHeaders().add("Cache-Control", "no-cache");
            exchange.sendResponseHeaders(200, data.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(data);
            }
        } catch (Exception error) {
            LOGGER.warn("Ошибка выдачи ресурспака", error);
        } finally {
            exchange.close();
        }
    }

    private static String contentType(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        return "image/png";
    }

    private AvatarServer() {
    }
}
