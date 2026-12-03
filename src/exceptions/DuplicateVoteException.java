package exceptions;

/**
 * Checked exception thrown when a user attempts to upvote an issue
 * that they have already upvoted.
 */
public class DuplicateVoteException extends Exception {

    private static final long serialVersionUID = 1L;

    private final int issueId;
    private final int userId;

    /**
     * Constructs a duplicate vote exception with a default message.
     *
     * @param issueId ID of the issue targeted by the duplicate vote
     * @param userId  ID of the user who already voted
     */
    public DuplicateVoteException(int issueId, int userId) {
        super("User #" + userId + " has already upvoted Issue #" + issueId + ".");
        this.issueId = issueId;
        this.userId = userId;
    }

    /**
     * Constructs a duplicate vote exception with a custom message.
     *
     * @param message Custom detail message
     * @param issueId ID of the issue targeted by the duplicate vote
     * @param userId  ID of the user who already voted
     */
    public DuplicateVoteException(String message, int issueId, int userId) {
        super(message);
        this.issueId = issueId;
        this.userId = userId;
    }

    /**
     * Returns the issue ID associated with the duplicate vote attempt.
     *
     * @return target issue ID
     */
    public int getIssueId() {
        return issueId;
    }

    /**
     * Returns the user ID associated with the duplicate vote attempt.
     *
     * @return user ID
     */
    public int getUserId() {
        return userId;
    }
}
