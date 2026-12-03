package web;

import dao.UserDAO;
import dao.UserDAOInterface;
import exceptions.UniFixDatabaseException;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import models.User;

import java.io.IOException;
import java.io.PrintWriter;

/**
 * Servlet handling web authentication and HttpSession management for UniFix.
 * Demonstrates the full Jakarta Servlet lifecycle: {@code init()}, {@code doGet()},
 * {@code doPost()}, and {@code destroy()}.
 */
@WebServlet(name = "LoginServlet", urlPatterns = {"/login"})
public class LoginServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private transient UserDAOInterface userDAO;

    /**
     * Initializes the servlet and prepares the {@link UserDAO} instance.
     *
     * @throws ServletException if initialization fails
     */
    @Override
    public void init() throws ServletException {
        super.init();
        this.userDAO = new UserDAO();
        System.out.println("[LoginServlet] init() - LoginServlet initialized.");
    }

    /**
     * Handles HTTP GET requests for rendering the login page or logging out.
     *
     * @param req  HTTP request
     * @param resp HTTP response
     * @throws ServletException if servlet processing fails
     * @throws IOException      if writing the response fails
     */
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        System.out.println("[LoginServlet] doGet() - Handling GET " + req.getRequestURI());

        String action = req.getParameter("action");
        if ("logout".equalsIgnoreCase(action)) {
            HttpSession existingSession = req.getSession(false);
            if (existingSession != null) {
                existingSession.invalidate();
            }
            renderLoginPage(req, resp, null, "You have been logged out safely.");
            return;
        }

        HttpSession session = req.getSession(false);
        if (session != null && session.getAttribute("user") != null) {
            resp.sendRedirect(safeContextPath(req) + "/issues");
            return;
        }

        renderLoginPage(req, resp, null, null);
    }

    /**
     * Handles HTTP POST login form submissions, authenticates credentials via
     * {@link UserDAO}, and binds the authenticated {@link User} to {@link HttpSession}.
     *
     * @param req  HTTP request containing {@code email} and {@code password}
     * @param resp HTTP response
     * @throws ServletException if servlet processing fails
     * @throws IOException      if writing the response fails
     */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        System.out.println("[LoginServlet] doPost() - Processing login form submission");

        String email = req.getParameter("email");
        String password = req.getParameter("password");

        if (email == null || email.trim().isEmpty() || password == null || password.trim().isEmpty()) {
            renderLoginPage(req, resp, "Please enter both email and password.", null);
            return;
        }

        try {
            User user = userDAO.authenticate(email.trim(), password.trim());
            if (user != null) {
                HttpSession session = req.getSession(true);
                session.setAttribute("user", user);
                resp.sendRedirect(safeContextPath(req) + "/issues");
            } else {
                renderLoginPage(req, resp, "Invalid email or password.", null);
            }
        } catch (UniFixDatabaseException e) {
            renderLoginPage(req, resp, "Database error during authentication: " + e.getMessage(), null);
        }
    }

    /**
     * Releases resources when the servlet is taken out of service.
     */
    @Override
    public void destroy() {
        System.out.println("[LoginServlet] destroy() - LoginServlet destroyed.");
        super.destroy();
    }

    private void renderLoginPage(HttpServletRequest req, HttpServletResponse resp,
                                 String errorMsg, String infoMsg) throws IOException {
        resp.setContentType("text/html; charset=UTF-8");
        String contextPath = safeContextPath(req);

        PrintWriter out = resp.getWriter();
        out.println("<!DOCTYPE html>");
        out.println("<html lang='en'><head><meta charset='UTF-8'>");
        out.println("<title>UniFix Web Portal - Login</title>");
        out.println("<style>");
        out.println("body{font-family:'Segoe UI',Arial,sans-serif;background:#f4f6f9;margin:0;display:flex;justify-content:center;align-items:center;min-height:100vh;}");
        out.println(".card{background:#fff;padding:32px;border-radius:8px;box-shadow:0 4px 16px rgba(0,0,0,0.08);width:380px;}");
        out.println("h1{margin:0 0 6px;color:#184c78;font-size:26px;text-align:center;}");
        out.println("p.sub{margin:0 0 20px;color:#646e78;font-size:13px;text-align:center;}");
        out.println("label{display:block;margin:12px 0 5px;font-weight:600;font-size:13px;color:#333;}");
        out.println("input{width:100%;padding:9px 10px;border:1px solid #cbd5e1;border-radius:5px;box-sizing:border-box;font-size:14px;}");
        out.println("button{width:100%;margin-top:18px;padding:11px;background:#1e64c8;color:#fff;border:none;border-radius:5px;font-size:14px;font-weight:700;cursor:pointer;}");
        out.println("button:hover{background:#1652aa;}");
        out.println(".err{background:#fdecea;color:#b91c1c;padding:10px;border-radius:5px;font-size:13px;margin-bottom:12px;}");
        out.println(".info{background:#e8f5e9;color:#1b5e20;padding:10px;border-radius:5px;font-size:13px;margin-bottom:12px;}");
        out.println(".hint{margin-top:16px;font-size:12px;color:#6b7280;text-align:center;line-height:1.5;}");
        out.println("</style></head><body><div class='card'>");
        out.println("<h1>UniFix Web Portal</h1>");
        out.println("<p class='sub'>Crowdsourced Campus Issue Resolution</p>");

        if (errorMsg != null) {
            out.println("<div class='err'>" + escapeHtml(errorMsg) + "</div>");
        }
        if (infoMsg != null) {
            out.println("<div class='info'>" + escapeHtml(infoMsg) + "</div>");
        }

        out.println("<form method='POST' action='" + contextPath + "/login'>");
        out.println("<label for='email'>Campus Email</label>");
        out.println("<input type='email' id='email' name='email' value='alice@college.edu' required>");
        out.println("<label for='password'>Password</label>");
        out.println("<input type='password' id='password' name='password' value='student123' required>");
        out.println("<button type='submit'>Sign In</button>");
        out.println("</form>");
        out.println("<div class='hint'>Admin: admin@college.edu / admin123<br>Student: alice@college.edu / student123</div>");
        out.println("</div></body></html>");
        out.flush();
    }

    private static String safeContextPath(HttpServletRequest req) {
        String cp = req.getContextPath();
        return cp == null ? "" : cp;
    }

    private static String escapeHtml(String input) {
        if (input == null) {
            return "";
        }
        return input.replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace("\"", "&quot;");
    }
}
