package web;

import dao.IssueDAO;
import dao.IssueDAOInterface;
import exceptions.DuplicateVoteException;
import exceptions.UniFixDatabaseException;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import models.Issue;
import models.User;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.List;
import java.util.Map;

/**
 * Servlet providing the web companion portal for viewing, reporting, upvoting,
 * and updating campus issues. Reuses {@link IssueDAO} and validates user sessions
 * via {@link HttpSession}.
 */
@WebServlet(name = "IssueServlet", urlPatterns = {"/issues"})
public class IssueServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private transient IssueDAOInterface issueDAO;

    /**
     * Initializes the servlet and instantiates {@link IssueDAO}.
     *
     * @throws ServletException if initialization fails
     */
    @Override
    public void init() throws ServletException {
        super.init();
        this.issueDAO = new IssueDAO();
        System.out.println("[IssueServlet] init() - IssueServlet initialized.");
    }

    /**
     * Handles HTTP GET requests to render the issue dashboard with live metrics
     * and optional category/status filters.
     *
     * @param req  HTTP request
     * @param resp HTTP response
     * @throws ServletException if servlet processing fails
     * @throws IOException      if writing the response fails
     */
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        System.out.println("[IssueServlet] doGet() - Handling GET " + req.getRequestURI());

        HttpSession session = req.getSession(false);
        User currentUser = session != null ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            resp.sendRedirect(safeContextPath(req) + "/login");
            return;
        }

        String categoryFilter = req.getParameter("category");
        String statusFilter = req.getParameter("status");

        String flashMsg = (String) session.getAttribute("flashMessage");
        String flashErr = (String) session.getAttribute("flashError");
        session.removeAttribute("flashMessage");
        session.removeAttribute("flashError");

        try {
            List<Issue> issues = issueDAO.getFilteredIssues(categoryFilter, statusFilter, true);
            Map<String, Integer> statusCounts = issueDAO.getIssueCountByStatus();
            String topCategory = issueDAO.getTopCategory();
            renderDashboardPage(req, resp, currentUser, issues, statusCounts, topCategory,
                categoryFilter, statusFilter, flashMsg, flashErr);
        } catch (UniFixDatabaseException e) {
            resp.setContentType("text/html; charset=UTF-8");
            PrintWriter out = resp.getWriter();
            out.println("<html><body><h2>Database Error</h2><p>" + escapeHtml(e.getMessage()) + "</p></body></html>");
            out.flush();
        }
    }

    /**
     * Handles HTTP POST form submissions for creating issues, upvoting issues,
     * updating status (Admin only), and deleting resolved/duplicate issues (Admin only).
     *
     * @param req  HTTP request containing {@code action} and form fields
     * @param resp HTTP response
     * @throws ServletException if servlet processing fails
     * @throws IOException      if redirecting fails
     */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        System.out.println("[IssueServlet] doPost() - Handling POST action=" + req.getParameter("action"));

        HttpSession session = req.getSession(false);
        User currentUser = session != null ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            resp.sendRedirect(safeContextPath(req) + "/login");
            return;
        }

        String action = req.getParameter("action");
        if (action == null) {
            action = "";
        }

        try {
            switch (action) {
                case "create":
                    handleCreateIssue(req, session, currentUser);
                    break;
                case "upvote":
                    handleUpvoteIssue(req, session, currentUser);
                    break;
                case "updateStatus":
                    handleUpdateStatus(req, session, currentUser);
                    break;
                case "delete":
                    handleDeleteIssue(req, session, currentUser);
                    break;
                default:
                    session.setAttribute("flashError", "Unknown action requested.");
                    break;
            }
        } catch (DuplicateVoteException ex) {
            session.setAttribute("flashError", ex.getMessage());
        } catch (UniFixDatabaseException ex) {
            session.setAttribute("flashError", "Database error: " + ex.getMessage());
        } catch (NumberFormatException ex) {
            session.setAttribute("flashError", "Invalid issue ID format.");
        }

        resp.sendRedirect(safeContextPath(req) + "/issues");
    }

    /**
     * Releases resources when the servlet is destroyed.
     */
    @Override
    public void destroy() {
        System.out.println("[IssueServlet] destroy() - IssueServlet destroyed.");
        super.destroy();
    }

    private void handleCreateIssue(HttpServletRequest req, HttpSession session, User currentUser)
            throws UniFixDatabaseException {
        String title = req.getParameter("title");
        String category = req.getParameter("category");
        String location = req.getParameter("location");
        String description = req.getParameter("description");

        if (isBlank(title) || isBlank(category) || isBlank(location) || isBlank(description)) {
            session.setAttribute("flashError", "All fields are required to report an issue.");
            return;
        }

        Issue issue = new Issue(title.trim(), category.trim(), location.trim(), description.trim(), currentUser.getUserId());
        if (issueDAO.createIssue(issue)) {
            session.setAttribute("flashMessage", "Issue #" + issue.getIssueId() + " reported successfully.");
        } else {
            session.setAttribute("flashError", "Failed to create issue.");
        }
    }

    private void handleUpvoteIssue(HttpServletRequest req, HttpSession session, User currentUser)
            throws DuplicateVoteException, UniFixDatabaseException {
        int issueId = Integer.parseInt(req.getParameter("issueId"));
        if (issueDAO.upvoteIssue(issueId, currentUser.getUserId())) {
            session.setAttribute("flashMessage", "Upvoted Issue #" + issueId + " successfully.");
        }
    }

    private void handleUpdateStatus(HttpServletRequest req, HttpSession session, User currentUser)
            throws UniFixDatabaseException {
        if (!currentUser.isAdmin()) {
            session.setAttribute("flashError", "Only administrators can change issue statuses.");
            return;
        }
        int issueId = Integer.parseInt(req.getParameter("issueId"));
        String status = req.getParameter("status");
        if (isBlank(status)) {
            session.setAttribute("flashError", "Status value cannot be empty.");
            return;
        }
        if (issueDAO.updateIssueStatus(issueId, status.trim())) {
            session.setAttribute("flashMessage", "Issue #" + issueId + " status updated to " + status.trim() + ".");
        } else {
            session.setAttribute("flashError", "Could not update Issue #" + issueId + ".");
        }
    }

    private void handleDeleteIssue(HttpServletRequest req, HttpSession session, User currentUser)
            throws UniFixDatabaseException {
        if (!currentUser.isAdmin()) {
            session.setAttribute("flashError", "Only administrators can delete issues.");
            return;
        }
        int issueId = Integer.parseInt(req.getParameter("issueId"));
        if (issueDAO.deleteIssue(issueId)) {
            session.setAttribute("flashMessage", "Deleted Issue #" + issueId + ".");
        } else {
            session.setAttribute("flashError", "Could not delete Issue #" + issueId + ".");
        }
    }

    private void renderDashboardPage(HttpServletRequest req, HttpServletResponse resp, User currentUser,
                                     List<Issue> issues, Map<String, Integer> counts, String topCategory,
                                     String categoryFilter, String statusFilter,
                                     String flashMsg, String flashErr) throws IOException {
        resp.setContentType("text/html; charset=UTF-8");
        String contextPath = safeContextPath(req);
        PrintWriter out = resp.getWriter();

        out.println("<!DOCTYPE html><html lang='en'><head><meta charset='UTF-8'>");
        out.println("<title>UniFix Web Portal - Issues</title>");
        out.println("<style>");
        out.println("body{font-family:'Segoe UI',Arial,sans-serif;background:#f4f6f9;margin:0;padding:24px;color:#1f2937;}");
        out.println(".container{max-width:1100px;margin:0 auto;}");
        out.println(".header{background:#fff;padding:16px 20px;border-radius:8px;display:flex;justify-content:space-between;align-items:center;box-shadow:0 1px 4px rgba(0,0,0,0.06);}");
        out.println(".header h1{margin:0;font-size:20px;color:#184c78;}");
        out.println(".btn{display:inline-block;padding:7px 14px;border-radius:5px;border:none;font-size:13px;font-weight:600;cursor:pointer;text-decoration:none;}");
        out.println(".btn-primary{background:#1e64c8;color:#fff;} .btn-success{background:#198754;color:#fff;}");
        out.println(".btn-danger{background:#dc3545;color:#fff;} .btn-secondary{background:#e5e7eb;color:#1f2937;}");
        out.println(".stats{display:grid;grid-template-columns:repeat(5,1fr);gap:12px;margin:16px 0;}");
        out.println(".stat-card{background:#fff;padding:12px 14px;border-radius:6px;border-left:4px solid #1e64c8;box-shadow:0 1px 3px rgba(0,0,0,0.05);}");
        out.println(".stat-card span{display:block;font-size:11px;color:#6b7280;font-weight:700;text-transform:uppercase;}");
        out.println(".stat-card strong{font-size:18px;color:#111827;}");
        out.println(".panel{background:#fff;padding:16px 20px;border-radius:8px;margin-bottom:16px;box-shadow:0 1px 4px rgba(0,0,0,0.06);}");
        out.println("table{width:100%;border-collapse:collapse;font-size:13px;}");
        out.println("th,td{padding:10px 8px;border-bottom:1px solid #e5e7eb;text-align:left;vertical-align:middle;}");
        out.println("th{background:#f1f5f9;font-weight:700;}");
        out.println(".alert-ok{background:#e8f5e9;color:#1b5e20;padding:10px 14px;border-radius:6px;margin:12px 0;}");
        out.println(".alert-err{background:#fdecea;color:#b91c1c;padding:10px 14px;border-radius:6px;margin:12px 0;}");
        out.println("input,select,textarea{padding:7px 9px;border:1px solid #cbd5e1;border-radius:4px;font-size:13px;}");
        out.println("</style></head><body><div class='container'>");

        // Header
        out.println("<div class='header'>");
        out.println("<div><h1>UniFix Web Companion (" + escapeHtml(currentUser.getRole()) + ")</h1>");
        out.println("<small>Signed in as <strong>" + escapeHtml(currentUser.getName()) + "</strong> (" + escapeHtml(currentUser.getEmail()) + ")</small></div>");
        out.println("<a class='btn btn-danger' href='" + contextPath + "/login?action=logout'>Logout</a>");
        out.println("</div>");

        // Flash alerts
        if (flashMsg != null) {
            out.println("<div class='alert-ok'>" + escapeHtml(flashMsg) + "</div>");
        }
        if (flashErr != null) {
            out.println("<div class='alert-err'>" + escapeHtml(flashErr) + "</div>");
        }

        // Summary strip
        out.println("<div class='stats'>");
        out.println("<div class='stat-card'><span>Total</span><strong>" + counts.getOrDefault("TOTAL", 0) + "</strong></div>");
        out.println("<div class='stat-card'><span>Pending</span><strong>" + counts.getOrDefault("PENDING", 0) + "</strong></div>");
        out.println("<div class='stat-card'><span>In Progress</span><strong>" + counts.getOrDefault("IN_PROGRESS", 0) + "</strong></div>");
        out.println("<div class='stat-card'><span>Resolved</span><strong>" + counts.getOrDefault("RESOLVED", 0) + "</strong></div>");
        out.println("<div class='stat-card'><span>Top Category</span><strong>" + escapeHtml(topCategory) + "</strong></div>");
        out.println("</div>");

        // Filter bar
        out.println("<div class='panel'><form method='GET' action='" + contextPath + "/issues' style='display:flex;gap:10px;align-items:center;'>");
        out.println("<strong>Filter:</strong>");
        out.println("<select name='category'>");
        for (String cat : new String[]{"All", "Hostel", "Mess", "IT", "Sanitation", "Infrastructure"}) {
            String selected = cat.equalsIgnoreCase(categoryFilter) ? " selected" : "";
            out.println("<option value='" + cat + "'" + selected + ">" + cat + "</option>");
        }
        out.println("</select>");
        out.println("<select name='status'>");
        for (String st : new String[]{"All", "PENDING", "IN_PROGRESS", "RESOLVED"}) {
            String selected = st.equalsIgnoreCase(statusFilter) ? " selected" : "";
            out.println("<option value='" + st + "'" + selected + ">" + st + "</option>");
        }
        out.println("</select>");
        out.println("<button class='btn btn-primary' type='submit'>Apply Filter</button>");
        out.println("<a class='btn btn-secondary' href='" + contextPath + "/issues'>Reset</a>");
        out.println("</form></div>");

        // Issues table
        out.println("<div class='panel'><table><thead><tr>");
        out.println("<th>ID</th><th>Upvotes</th><th>Title & Description</th><th>Category</th><th>Location</th><th>Status</th><th>Reporter</th><th>Actions</th>");
        out.println("</tr></thead><tbody>");

        for (Issue issue : issues) {
            out.println("<tr>");
            out.println("<td>#" + issue.getIssueId() + "</td>");
            out.println("<td><strong>" + issue.getUpvotes() + "</strong></td>");
            out.println("<td><strong>" + escapeHtml(issue.getTitle()) + "</strong><br><small>" + escapeHtml(issue.getDescription()) + "</small></td>");
            out.println("<td>" + escapeHtml(issue.getCategory()) + "</td>");
            out.println("<td>" + escapeHtml(issue.getLocation()) + "</td>");
            out.println("<td><strong>" + escapeHtml(issue.getStatus()) + "</strong></td>");
            out.println("<td>" + escapeHtml(issue.getCreatorName()) + "</td>");
            out.println("<td>");
            out.println("<form method='POST' action='" + contextPath + "/issues' style='display:inline;margin-right:4px;'>");
            out.println("<input type='hidden' name='action' value='upvote'>");
            out.println("<input type='hidden' name='issueId' value='" + issue.getIssueId() + "'>");
            out.println("<button class='btn btn-success' type='submit'>Upvote</button>");
            out.println("</form>");

            if (currentUser.isAdmin()) {
                out.println("<form method='POST' action='" + contextPath + "/issues' style='display:inline-flex;gap:4px;margin-top:4px;'>");
                out.println("<input type='hidden' name='action' value='updateStatus'>");
                out.println("<input type='hidden' name='issueId' value='" + issue.getIssueId() + "'>");
                out.println("<select name='status'>");
                for (String st : new String[]{"PENDING", "IN_PROGRESS", "RESOLVED"}) {
                    String sel = st.equalsIgnoreCase(issue.getStatus()) ? " selected" : "";
                    out.println("<option value='" + st + "'" + sel + ">" + st + "</option>");
                }
                out.println("</select>");
                out.println("<button class='btn btn-primary' type='submit'>Update</button>");
                out.println("</form>");
                out.println("<form method='POST' action='" + contextPath + "/issues' style='display:inline;margin-left:4px;'>");
                out.println("<input type='hidden' name='action' value='delete'>");
                out.println("<input type='hidden' name='issueId' value='" + issue.getIssueId() + "'>");
                out.println("<button class='btn btn-danger' type='submit'>Delete</button>");
                out.println("</form>");
            }
            out.println("</td></tr>");
        }
        out.println("</tbody></table></div>");

        // Report Issue Form
        out.println("<div class='panel'><h3 style='margin-top:0;'>Report a New Campus Issue</h3>");
        out.println("<form method='POST' action='" + contextPath + "/issues' style='display:grid;grid-template-columns:1fr 1fr;gap:10px;'>");
        out.println("<input type='hidden' name='action' value='create'>");
        out.println("<input type='text' name='title' placeholder='Issue Title' required>");
        out.println("<select name='category'><option>Hostel</option><option>Mess</option><option>IT</option><option>Sanitation</option><option>Infrastructure</option></select>");
        out.println("<input type='text' name='location' placeholder='Location (e.g., Block C Lab 2)' required>");
        out.println("<input type='text' name='description' placeholder='Detailed problem description' required>");
        out.println("<div><button class='btn btn-primary' type='submit'>Submit Issue</button></div>");
        out.println("</form></div>");

        out.println("</div></body></html>");
        out.flush();
    }

    private static boolean isBlank(String val) {
        return val == null || val.trim().isEmpty();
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
