package dao;

import config.DatabaseConnection;
import exceptions.DuplicateVoteException;
import exceptions.UniFixDatabaseException;
import models.Issue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Data Access Object for Issue entities.
 * Handles issue reporting, retrieval, status updates, analytical queries,
 * and synchronized transactional upvoting.
 */
public class IssueDAO implements IssueDAOInterface {

    /**
     * Dedicated monitor lock to prevent race conditions when multiple threads
     * attempt concurrent upvotes on campus issues.
     */
    private static final Object VOTE_LOCK = new Object();

    /**
     * Creates a new campus issue and automatically registers the creator's initial upvote in a transaction.
     *
     * @param issue Issue object to insert
     * @return true if successfully created, false otherwise
     * @throws UniFixDatabaseException if a database or transaction error occurs
     */
    @Override
    public boolean createIssue(Issue issue) throws UniFixDatabaseException {
        String insertIssueSql = "INSERT INTO issues (title, category, location, description, status, upvotes, created_by) " +
                                "VALUES (?, ?, ?, ?, ?, ?, ?)";
        String insertUpvoteSql = "INSERT INTO issue_upvotes (issue_id, user_id) VALUES (?, ?)";

        Connection conn = DatabaseConnection.getConnectionOrThrow();

        boolean originalAutoCommit = true;
        try {
            originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);

            int generatedIssueId = -1;
            try (PreparedStatement stmt = conn.prepareStatement(insertIssueSql, Statement.RETURN_GENERATED_KEYS)) {
                stmt.setString(1, issue.getTitle().trim());
                stmt.setString(2, issue.getCategory().trim());
                stmt.setString(3, issue.getLocation().trim());
                stmt.setString(4, issue.getDescription().trim());
                stmt.setString(5, issue.getStatus() != null ? issue.getStatus() : "PENDING");
                stmt.setInt(6, 1);
                stmt.setInt(7, issue.getCreatedBy());

                int affected = stmt.executeUpdate();
                if (affected == 0) {
                    conn.rollback();
                    return false;
                }

                try (ResultSet rs = stmt.getGeneratedKeys()) {
                    if (rs.next()) {
                        generatedIssueId = rs.getInt(1);
                        issue.setIssueId(generatedIssueId);
                    }
                }
            }

            if (generatedIssueId > 0 && issue.getCreatedBy() > 0) {
                try (PreparedStatement upvoteStmt = conn.prepareStatement(insertUpvoteSql)) {
                    upvoteStmt.setInt(1, generatedIssueId);
                    upvoteStmt.setInt(2, issue.getCreatedBy());
                    upvoteStmt.executeUpdate();
                }
            }

            conn.commit();
            return true;
        } catch (SQLException e) {
            try {
                conn.rollback();
            } catch (SQLException rbEx) {
                System.err.println("[IssueDAO ERROR] Rollback failed during createIssue: " + rbEx.getMessage());
            }
            throw new UniFixDatabaseException("Failed to create issue: " + e.getMessage(), e);
        } finally {
            try {
                conn.setAutoCommit(originalAutoCommit);
            } catch (SQLException e) {
                System.err.println("[IssueDAO ERROR] Failed to restore autoCommit: " + e.getMessage());
            }
        }
    }

    /**
     * Checks if a user has already upvoted an issue.
     *
     * @param issueId Target issue ID
     * @param userId  Current user ID
     * @return true if user already voted, false otherwise
     * @throws UniFixDatabaseException if a database error occurs
     */
    @Override
    public boolean hasUserUpvoted(int issueId, int userId) throws UniFixDatabaseException {
        String sql = "SELECT 1 FROM issue_upvotes WHERE issue_id = ? AND user_id = ?";
        Connection conn = DatabaseConnection.getConnectionOrThrow();

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, issueId);
            stmt.setInt(2, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new UniFixDatabaseException("Failed to check upvote status: " + e.getMessage(), e);
        }
    }

    /**
     * Atomically upvotes an issue by adding a record to {@code issue_upvotes} and
     * incrementing {@code issues.upvotes} inside a synchronized JDBC transaction.
     *
     * @param issueId Target issue ID
     * @param userId  Current user ID
     * @return true if upvoted successfully
     * @throws DuplicateVoteException  if the user has already upvoted this issue
     * @throws UniFixDatabaseException if a database or transaction error occurs
     */
    @Override
    public boolean upvoteIssue(int issueId, int userId) throws DuplicateVoteException, UniFixDatabaseException {
        synchronized (VOTE_LOCK) {
            if (hasUserUpvoted(issueId, userId)) {
                throw new DuplicateVoteException(issueId, userId);
            }

            String insertUpvoteSql = "INSERT INTO issue_upvotes (issue_id, user_id) VALUES (?, ?)";
            String incrementSql = "UPDATE issues SET upvotes = upvotes + 1 WHERE issue_id = ?";

            Connection conn = DatabaseConnection.getConnectionOrThrow();

            boolean originalAutoCommit = true;
            try {
                originalAutoCommit = conn.getAutoCommit();
                conn.setAutoCommit(false);

                try (PreparedStatement upvoteStmt = conn.prepareStatement(insertUpvoteSql)) {
                    upvoteStmt.setInt(1, issueId);
                    upvoteStmt.setInt(2, userId);
                    upvoteStmt.executeUpdate();
                }

                try (PreparedStatement incStmt = conn.prepareStatement(incrementSql)) {
                    incStmt.setInt(1, issueId);
                    int updated = incStmt.executeUpdate();
                    if (updated == 0) {
                        conn.rollback();
                        throw new UniFixDatabaseException("Issue #" + issueId + " does not exist.");
                    }
                }

                conn.commit();
                return true;
            } catch (SQLException e) {
                try {
                    conn.rollback();
                } catch (SQLException rbEx) {
                    System.err.println("[IssueDAO ERROR] Rollback failed during upvoteIssue: " + rbEx.getMessage());
                }
                if ("23000".equals(e.getSQLState())) {
                    throw new DuplicateVoteException(issueId, userId);
                }
                throw new UniFixDatabaseException("Failed to upvote issue #" + issueId + ": " + e.getMessage(), e);
            } finally {
                try {
                    conn.setAutoCommit(originalAutoCommit);
                } catch (SQLException e) {
                    System.err.println("[IssueDAO ERROR] Failed to restore autoCommit: " + e.getMessage());
                }
            }
        }
    }

    /**
     * Updates status of an issue (PENDING, IN_PROGRESS, RESOLVED).
     *
     * @param issueId   Target issue ID
     * @param newStatus New status value
     * @return true if updated, false otherwise
     * @throws UniFixDatabaseException if a database error occurs
     */
    @Override
    public boolean updateIssueStatus(int issueId, String newStatus) throws UniFixDatabaseException {
        String sql = "UPDATE issues SET status = ? WHERE issue_id = ?";
        Connection conn = DatabaseConnection.getConnectionOrThrow();

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, newStatus.toUpperCase());
            stmt.setInt(2, issueId);
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new UniFixDatabaseException("Failed to update issue status: " + e.getMessage(), e);
        }
    }

    /**
     * Retrieves all issues sorted by urgency (upvotes DESC) or recent submission (created_at DESC).
     *
     * @param sortByUpvotes If true, sort by upvotes DESC; otherwise sort by created_at DESC
     * @return List of Issue models
     * @throws UniFixDatabaseException if a database error occurs
     */
    @Override
    public List<Issue> getAllIssues(boolean sortByUpvotes) throws UniFixDatabaseException {
        return getFilteredIssues(null, null, sortByUpvotes);
    }

    /**
     * Retrieves issues with optional category and status filters.
     *
     * @param categoryFilter Category to filter by (or null/All)
     * @param statusFilter   Status to filter by (or null/All)
     * @param sortByUpvotes  If true, sort by upvotes DESC; otherwise sort by created_at DESC
     * @return List of matching Issue models
     * @throws UniFixDatabaseException if a database error occurs
     */
    @Override
    public List<Issue> getFilteredIssues(String categoryFilter, String statusFilter, boolean sortByUpvotes)
            throws UniFixDatabaseException {
        List<Issue> list = new ArrayList<>();
        StringBuilder sql = new StringBuilder(
            "SELECT i.issue_id, i.title, i.category, i.location, i.description, i.status, " +
            "       i.upvotes, i.created_by, COALESCE(u.name, 'Anonymous') AS creator_name, i.created_at " +
            "FROM issues i " +
            "LEFT JOIN users u ON i.created_by = u.user_id " +
            "WHERE 1=1 "
        );

        List<Object> params = new ArrayList<>();

        if (categoryFilter != null && !categoryFilter.trim().isEmpty() && !categoryFilter.equalsIgnoreCase("All")) {
            sql.append("AND i.category = ? ");
            params.add(categoryFilter.trim());
        }

        if (statusFilter != null && !statusFilter.trim().isEmpty() && !statusFilter.equalsIgnoreCase("All")) {
            sql.append("AND i.status = ? ");
            params.add(statusFilter.trim().toUpperCase());
        }

        if (sortByUpvotes) {
            sql.append("ORDER BY i.upvotes DESC, i.created_at DESC");
        } else {
            sql.append("ORDER BY i.created_at DESC");
        }

        Connection conn = DatabaseConnection.getConnectionOrThrow();

        try (PreparedStatement stmt = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                stmt.setObject(i + 1, params.get(i));
            }

            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    Issue issue = new Issue(
                        rs.getInt("issue_id"),
                        rs.getString("title"),
                        rs.getString("category"),
                        rs.getString("location"),
                        rs.getString("description"),
                        rs.getString("status"),
                        rs.getInt("upvotes"),
                        rs.getInt("created_by"),
                        rs.getString("creator_name"),
                        rs.getTimestamp("created_at")
                    );
                    list.add(issue);
                }
            }
        } catch (SQLException e) {
            throw new UniFixDatabaseException("Failed to fetch issues: " + e.getMessage(), e);
        }
        return list;
    }

    /**
     * Deletes an issue by its primary ID.
     * Related rows in {@code issue_upvotes} are automatically deleted by ON DELETE CASCADE.
     *
     * @param issueId Target issue ID
     * @return true if deleted successfully, false otherwise
     * @throws UniFixDatabaseException if a database error occurs
     */
    @Override
    public boolean deleteIssue(int issueId) throws UniFixDatabaseException {
        String sql = "DELETE FROM issues WHERE issue_id = ?";
        Connection conn = DatabaseConnection.getConnectionOrThrow();

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, issueId);
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new UniFixDatabaseException("Failed to delete issue: " + e.getMessage(), e);
        }
    }

    /**
     * Computes live issue counts grouped by resolution status for dashboard analytics.
     *
     * @return Map containing keys TOTAL, PENDING, IN_PROGRESS, and RESOLVED
     * @throws UniFixDatabaseException if a database error occurs
     */
    @Override
    public Map<String, Integer> getIssueCountByStatus() throws UniFixDatabaseException {
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("TOTAL", 0);
        counts.put("PENDING", 0);
        counts.put("IN_PROGRESS", 0);
        counts.put("RESOLVED", 0);

        String sql = "SELECT status, COUNT(*) AS cnt FROM issues GROUP BY status";
        Connection conn = DatabaseConnection.getConnectionOrThrow();

        try (PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            int total = 0;
            while (rs.next()) {
                String status = rs.getString("status");
                int cnt = rs.getInt("cnt");
                counts.put(status, cnt);
                total += cnt;
            }
            counts.put("TOTAL", total);
        } catch (SQLException e) {
            throw new UniFixDatabaseException("Failed to compute status metrics: " + e.getMessage(), e);
        }
        return counts;
    }

    /**
     * Identifies the issue category with the highest number of reported issues.
     *
     * @return Most frequently reported category, or "None" if the table is empty
     * @throws UniFixDatabaseException if a database error occurs
     */
    @Override
    public String getTopCategory() throws UniFixDatabaseException {
        String sql = "SELECT category, COUNT(*) AS cnt FROM issues GROUP BY category ORDER BY cnt DESC, category ASC LIMIT 1";
        Connection conn = DatabaseConnection.getConnectionOrThrow();

        try (PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            if (rs.next()) {
                return rs.getString("category") + " (" + rs.getInt("cnt") + ")";
            }
        } catch (SQLException e) {
            throw new UniFixDatabaseException("Failed to fetch top category metric: " + e.getMessage(), e);
        }
        return "None";
    }
}
