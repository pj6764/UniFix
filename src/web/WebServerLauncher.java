package web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

/**
 * Lightweight standalone HTTP server launcher that hosts {@link LoginServlet}
 * and {@link IssueServlet} via JDK's built-in {@link HttpServer}.
 * Manages the full servlet lifecycle ({@code init()}, {@code service()}, {@code destroy()})
 * and {@code JSESSIONID} cookies for {@link HttpSession} state without requiring
 * an external Tomcat or Jetty installation.
 */
public class WebServerLauncher {

    private static final int DEFAULT_PORT = 8080;
    private static final String CONTEXT_PATH = "";

    private final HttpServer server;
    private final LoginServlet loginServlet;
    private final IssueServlet issueServlet;
    private final Map<String, Map<String, Object>> sessionStore = new ConcurrentHashMap<>();

    /**
     * Constructs and initializes the embedded server and hosted servlets on the given port.
     *
     * @param port TCP port to listen on (0 for an ephemeral port)
     * @throws IOException      if binding the server socket fails
     * @throws ServletException if servlet {@code init()} fails
     */
    public WebServerLauncher(int port) throws IOException, ServletException {
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.server.setExecutor(Executors.newCachedThreadPool());

        this.loginServlet = new LoginServlet();
        this.issueServlet = new IssueServlet();

        ServletContext context = createServletContextProxy();
        this.loginServlet.init(createServletConfigProxy("LoginServlet", context));
        this.issueServlet.init(createServletConfigProxy("IssueServlet", context));

        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/".equals(path) || "/unifix".equals(path) || "/unifix/".equals(path)) {
                redirect(exchange, "/login");
                return;
            }
            if ("/unifix/login".equals(path)) {
                redirect(exchange, "/login");
                return;
            }
            if ("/unifix/issues".equals(path)) {
                redirect(exchange, "/issues");
                return;
            }
            byte[] msg = "404 Not Found".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(404, msg.length);
            exchange.getResponseBody().write(msg);
            exchange.close();
        });

        server.createContext("/login", exchange -> dispatchToServlet(exchange, loginServlet));
        server.createContext("/issues", exchange -> dispatchToServlet(exchange, issueServlet));
    }

    /**
     * Launches the standalone UniFix Servlet container on port 8080 (or a custom port argument).
     *
     * @param args optional TCP port number
     */
    public static void main(String[] args) {
        int port = DEFAULT_PORT;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                System.err.println("[WebServerLauncher] Invalid port argument, using default " + DEFAULT_PORT);
            }
        }

        try {
            WebServerLauncher launcher = new WebServerLauncher(port);
            Runtime.getRuntime().addShutdownHook(new Thread(launcher::stop, "UniFix-Web-Shutdown"));
            launcher.start();
            System.out.println("=====================================================");
            System.out.println(" UniFix Web Companion running at:");
            System.out.println(" http://localhost:" + launcher.getPort() + "/login");
            System.out.println(" Press Ctrl+C to stop the server cleanly.");
            System.out.println("=====================================================");
        } catch (Exception e) {
            System.err.println("[WebServerLauncher ERROR] Failed to start web server: " + e.getMessage());
        }
    }

    /**
     * Starts the embedded HTTP listener.
     */
    public void start() {
        server.start();
    }

    /**
     * Stops the HTTP listener and invokes {@code destroy()} on all hosted servlets.
     */
    public void stop() {
        System.out.println("[WebServerLauncher] Shutting down embedded web server...");
        loginServlet.destroy();
        issueServlet.destroy();
        server.stop(0);
    }

    /**
     * Returns the bound server TCP port.
     *
     * @return bound port number
     */
    public int getPort() {
        return server.getAddress().getPort();
    }

    private static void redirect(HttpExchange exchange, String location) throws IOException {
        exchange.getResponseHeaders().set("Location", location);
        exchange.sendResponseHeaders(302, -1);
        exchange.close();
    }

    private void dispatchToServlet(HttpExchange exchange, HttpServlet servlet) throws IOException {
        try {
            Map<String, String> params = parseParameters(exchange);
            ResponseBuffer responseBuffer = new ResponseBuffer();
            String incomingSessionId = extractSessionId(exchange);

            HttpServletRequest req = createRequestProxy(exchange, params, incomingSessionId, responseBuffer);
            HttpServletResponse resp = createResponseProxy(responseBuffer);

            servlet.service(req, resp);

            writeHttpExchangeResponse(exchange, responseBuffer);
        } catch (Exception e) {
            byte[] errBytes = ("500 Internal Server Error: " + e.getMessage()).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(500, errBytes.length);
            exchange.getResponseBody().write(errBytes);
            exchange.close();
        }
    }

    private void writeHttpExchangeResponse(HttpExchange exchange, ResponseBuffer buffer) throws IOException {
        if (buffer.contentType != null) {
            exchange.getResponseHeaders().set("Content-Type", buffer.contentType);
        }
        if (buffer.newSessionId != null) {
            exchange.getResponseHeaders().add("Set-Cookie", "JSESSIONID=" + buffer.newSessionId + "; Path=/; HttpOnly");
        }
        if (buffer.redirectLocation != null) {
            redirect(exchange, buffer.redirectLocation);
            return;
        }

        buffer.printWriter.flush();
        byte[] body = buffer.bodyWriter.toString().getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(buffer.statusCode, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    private Map<String, String> parseParameters(HttpExchange exchange) throws IOException {
        Map<String, String> params = new HashMap<>();
        parseQueryString(exchange.getRequestURI().getRawQuery(), params);

        if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            try (InputStream is = exchange.getRequestBody()) {
                byte[] rawBody = is.readAllBytes();
                parseQueryString(new String(rawBody, StandardCharsets.UTF_8), params);
            }
        }
        return params;
    }

    private void parseQueryString(String raw, Map<String, String> target) {
        if (raw == null || raw.isEmpty()) {
            return;
        }
        for (String pair : raw.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                String val = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                target.put(key, val);
            }
        }
    }

    private String extractSessionId(HttpExchange exchange) {
        List<String> cookies = exchange.getRequestHeaders().get("Cookie");
        if (cookies == null) {
            return null;
        }
        for (String header : cookies) {
            for (String cookie : header.split(";")) {
                String trimmed = cookie.trim();
                if (trimmed.startsWith("JSESSIONID=")) {
                    return trimmed.substring("JSESSIONID=".length());
                }
            }
        }
        return null;
    }

    private HttpSession createSessionProxy(String sessionId) {
        Map<String, Object> attrs = sessionStore.computeIfAbsent(sessionId, k -> new ConcurrentHashMap<>());
        return (HttpSession) Proxy.newProxyInstance(
            HttpSession.class.getClassLoader(),
            new Class<?>[]{HttpSession.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getId":
                        return sessionId;
                    case "getAttribute":
                        return attrs.get((String) args[0]);
                    case "setAttribute":
                        attrs.put((String) args[0], args[1]);
                        return null;
                    case "removeAttribute":
                        attrs.remove((String) args[0]);
                        return null;
                    case "getAttributeNames":
                        return Collections.enumeration(attrs.keySet());
                    case "invalidate":
                        attrs.clear();
                        sessionStore.remove(sessionId);
                        return null;
                    default:
                        return defaultReturn(method.getReturnType());
                }
            }
        );
    }

    private HttpServletRequest createRequestProxy(HttpExchange exchange, Map<String, String> params,
                                                    String incomingSessionId, ResponseBuffer buffer) {
        final String[] activeSessionId = {incomingSessionId};
        return (HttpServletRequest) Proxy.newProxyInstance(
            HttpServletRequest.class.getClassLoader(),
            new Class<?>[]{HttpServletRequest.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getMethod":
                        return exchange.getRequestMethod();
                    case "getRequestURI":
                        return exchange.getRequestURI().getPath();
                    case "getContextPath":
                        return CONTEXT_PATH;
                    case "getParameter":
                        return params.get((String) args[0]);
                    case "getParameterValues":
                        String val = params.get((String) args[0]);
                        return val != null ? new String[]{val} : null;
                    case "getParameterMap":
                        Map<String, String[]> map = new HashMap<>();
                        params.forEach((k, v) -> map.put(k, new String[]{v}));
                        return map;
                    case "getHeader":
                        return exchange.getRequestHeaders().getFirst((String) args[0]);
                    case "getDateHeader":
                        return -1L;
                    case "getIntHeader":
                        return -1;
                    case "getProtocol":
                        return exchange.getProtocol();
                    case "getCharacterEncoding":
                        return StandardCharsets.UTF_8.name();
                    case "getSession":
                        boolean create = args == null || args.length == 0 || Boolean.TRUE.equals(args[0]);
                        if (activeSessionId[0] != null && sessionStore.containsKey(activeSessionId[0])) {
                            return createSessionProxy(activeSessionId[0]);
                        }
                        if (!create) {
                            return null;
                        }
                        String newId = UUID.randomUUID().toString();
                        activeSessionId[0] = newId;
                        buffer.newSessionId = newId;
                        return createSessionProxy(newId);
                    default:
                        return defaultReturn(method.getReturnType());
                }
            }
        );
    }

    private HttpServletResponse createResponseProxy(ResponseBuffer buffer) {
        return (HttpServletResponse) Proxy.newProxyInstance(
            HttpServletResponse.class.getClassLoader(),
            new Class<?>[]{HttpServletResponse.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "setContentType":
                        buffer.contentType = (String) args[0];
                        return null;
                    case "setCharacterEncoding":
                        buffer.characterEncoding = (String) args[0];
                        return null;
                    case "getCharacterEncoding":
                        return buffer.characterEncoding;
                    case "setStatus":
                        buffer.statusCode = (Integer) args[0];
                        return null;
                    case "getWriter":
                        return buffer.printWriter;
                    case "sendRedirect":
                        buffer.redirectLocation = (String) args[0];
                        buffer.statusCode = 302;
                        return null;
                    case "sendError":
                        buffer.statusCode = (Integer) args[0];
                        return null;
                    default:
                        return defaultReturn(method.getReturnType());
                }
            }
        );
    }

    private ServletContext createServletContextProxy() {
        Map<String, Object> attrs = new ConcurrentHashMap<>();
        return (ServletContext) Proxy.newProxyInstance(
            ServletContext.class.getClassLoader(),
            new Class<?>[]{ServletContext.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getContextPath":
                        return CONTEXT_PATH;
                    case "getAttribute":
                        return attrs.get((String) args[0]);
                    case "setAttribute":
                        attrs.put((String) args[0], args[1]);
                        return null;
                    default:
                        return defaultReturn(method.getReturnType());
                }
            }
        );
    }

    private ServletConfig createServletConfigProxy(String servletName, ServletContext context) {
        return (ServletConfig) Proxy.newProxyInstance(
            ServletConfig.class.getClassLoader(),
            new Class<?>[]{ServletConfig.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getServletName":
                        return servletName;
                    case "getServletContext":
                        return context;
                    case "getInitParameterNames":
                        return Collections.emptyEnumeration();
                    default:
                        return defaultReturn(method.getReturnType());
                }
            }
        );
    }

    private static Object defaultReturn(Class<?> returnType) {
        if (returnType == boolean.class) return false;
        if (returnType == int.class) return 0;
        if (returnType == long.class) return 0L;
        if (returnType == Enumeration.class) return Collections.emptyEnumeration();
        return null;
    }

    private static final class ResponseBuffer {
        int statusCode = 200;
        String contentType = "text/html; charset=UTF-8";
        String characterEncoding = StandardCharsets.UTF_8.name();
        String redirectLocation;
        String newSessionId;
        final StringWriter bodyWriter = new StringWriter();
        final PrintWriter printWriter = new PrintWriter(bodyWriter);
    }
}
