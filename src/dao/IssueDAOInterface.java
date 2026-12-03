package dao;

import exceptions.DuplicateVoteException;
import exceptions.UniFixDatabaseException;
import models.Issue;

import java.util.List;
import java.util.Map;

/**
 * Contract interface defining operations for Issue data access and analytics.
 * Implemented by {@link IssueDAO} to demonstrate OOP interface abstraction.
 */
public interface IssueDAOInterface {

    /**
     * Inserts a new campus issue and registers the creator's initial upvote.
     *
     * @param issue issue details to persist
     * @return true if created successfully
     * @throws UniFixDatabaseException if a database error occurs
     */
    boolean createIssue(Issue issue) throws UniFixDatabaseException;

    /**
     * Checks if a user has already upvoted an issue.
     *
     * @param issueId target issue ID
     * @param userId  user ID
     * @return true if user has already voted
     * @throws UniFixDatabaseException if a database error occurs
     */
    boolean hasUserUpvoted(int issueId, int userId) throws UniFixDatabaseException;

    /**
     * Atomically upvotes an issue within a synchronized JDBC transaction.
     *
     * @param issueId target issue ID
     * @param userId  user ID
     * @return true if upvote succeeded
     * @throws DuplicateVoteException  if the user already upvoted this issue
     * @throws UniFixDatabaseException if a database error occurs
     */
    boolean upvoteIssue(int issueId, int userId) throws DuplicateVoteException, UniFixDatabaseException;

    /**
     * Updates the resolution status of an issue.
     *
     * @param issueId   target issue ID
     * @param newStatus new status ("PENDING", "IN_PROGRESS", "RESOLVED")
     * @return true if updated
     * @throws UniFixDatabaseException if a database error occurs
     */
    boolean updateIssueStatus(int issueId, String newStatus) throws UniFixDatabaseException;

    /**
     * Deletes an issue by ID (cascades related upvotes).
     *
     * @param issueId target issue ID
     * @return true if deleted
     * @throws UniFixDatabaseException if a database error occurs
     */
    boolean deleteIssue(int issueId) throws UniFixDatabaseException;

    /**
     * Retrieves all issues sorted by urgency or submission date.
     *
     * @param sortByUpvotes true to sort by upvotes descending
     * @return list of issues
     * @throws UniFixDatabaseException if a database error occurs
     */
    List<Issue> getAllIssues(boolean sortByUpvotes) throws UniFixDatabaseException;

    /**
     * Retrieves issues matching optional category and status filters.
     *
     * @param categoryFilter category filter ("All" or null for all)
     * @param statusFilter   status filter ("All" or null for all)
     * @param sortByUpvotes  true to sort by upvotes descending
     * @return list of matching issues
     * @throws UniFixDatabaseException if a database error occurs
     */
    List<Issue> getFilteredIssues(String categoryFilter, String statusFilter, boolean sortByUpvotes)
            throws UniFixDatabaseException;

    /**
     * Computes aggregate issue counts grouped by resolution status.
     *
     * @return map of status name to issue count
     * @throws UniFixDatabaseException if a database error occurs
     */
    Map<String, Integer> getIssueCountByStatus() throws UniFixDatabaseException;

    /**
     * Identifies the campus issue category with the highest number of reported issues.
     *
     * @return top category name, or "None" if no issues exist
     * @throws UniFixDatabaseException if a database error occurs
     */
    String getTopCategory() throws UniFixDatabaseException;
}
