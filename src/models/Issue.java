package models;

import java.sql.Timestamp;

/**
 * Model representing a campus issue reported by a student.
 * Inherits common identity and timestamp properties from {@link BaseEntity}.
 */
public class Issue extends BaseEntity {

    private String title;
    private String category; // Hostel, Mess, IT, Sanitation, Infrastructure
    private String location;
    private String description;
    private String status; // PENDING, IN_PROGRESS, RESOLVED
    private int upvotes;
    private int createdBy;
    private String creatorName; // Populated from users table join for display

    /**
     * Default no-arg constructor initializing default status and upvote count.
     */
    public Issue() {
        super();
        this.status = "PENDING";
        this.upvotes = 1;
    }

    /**
     * Constructs a new Issue before persistence.
     *
     * @param title       Short issue title
     * @param category    Issue category (Hostel, Mess, IT, Sanitation, Infrastructure)
     * @param location    Campus location
     * @param description Detailed description of the problem
     * @param createdBy   Reporting user ID
     */
    public Issue(String title, String category, String location, String description, int createdBy) {
        super();
        this.title = title;
        this.category = category;
        this.location = location;
        this.description = description;
        this.createdBy = createdBy;
        this.status = "PENDING";
        this.upvotes = 1;
    }

    /**
     * Constructs a persisted Issue loaded from the database.
     *
     * @param issueId     Database primary key
     * @param title       Short issue title
     * @param category    Issue category
     * @param location    Campus location
     * @param description Detailed description
     * @param status      Resolution status
     * @param upvotes     Total upvote count
     * @param createdBy   Reporting user ID
     * @param creatorName Reporting user's display name
     * @param createdAt   Creation timestamp
     */
    public Issue(int issueId, String title, String category, String location, String description,
                 String status, int upvotes, int createdBy, String creatorName, Timestamp createdAt) {
        super(issueId, createdAt);
        this.title = title;
        this.category = category;
        this.location = location;
        this.description = description;
        this.status = status;
        this.upvotes = upvotes;
        this.createdBy = createdBy;
        this.creatorName = creatorName;
    }

    /**
     * Returns the issue's ID (delegates to {@link BaseEntity#getId()}).
     *
     * @return issue ID
     */
    public int getIssueId() {
        return getId();
    }

    /**
     * Sets the issue's ID (delegates to {@link BaseEntity#setId(int)}).
     *
     * @param issueId issue ID
     */
    public void setIssueId(int issueId) {
        setId(issueId);
    }

    /**
     * Returns the issue title.
     *
     * @return title
     */
    public String getTitle() {
        return title;
    }

    /**
     * Sets the issue title.
     *
     * @param title issue title
     */
    public void setTitle(String title) {
        this.title = title;
    }

    /**
     * Returns the issue category.
     *
     * @return category name
     */
    public String getCategory() {
        return category;
    }

    /**
     * Sets the issue category.
     *
     * @param category category name
     */
    public void setCategory(String category) {
        this.category = category;
    }

    /**
     * Returns the campus location.
     *
     * @return location string
     */
    public String getLocation() {
        return location;
    }

    /**
     * Sets the campus location.
     *
     * @param location location string
     */
    public void setLocation(String location) {
        this.location = location;
    }

    /**
     * Returns the detailed problem description.
     *
     * @return description text
     */
    public String getDescription() {
        return description;
    }

    /**
     * Sets the detailed problem description.
     *
     * @param description description text
     */
    public void setDescription(String description) {
        this.description = description;
    }

    /**
     * Returns the current resolution status.
     *
     * @return status ("PENDING", "IN_PROGRESS", or "RESOLVED")
     */
    public String getStatus() {
        return status;
    }

    /**
     * Sets the current resolution status.
     *
     * @param status status string
     */
    public void setStatus(String status) {
        this.status = status;
    }

    /**
     * Returns the total number of upvotes.
     *
     * @return upvote count
     */
    public int getUpvotes() {
        return upvotes;
    }

    /**
     * Sets the total number of upvotes.
     *
     * @param upvotes upvote count
     */
    public void setUpvotes(int upvotes) {
        this.upvotes = upvotes;
    }

    /**
     * Returns the ID of the user who reported this issue.
     *
     * @return creator user ID
     */
    public int getCreatedBy() {
        return createdBy;
    }

    /**
     * Sets the ID of the user who reported this issue.
     *
     * @param createdBy creator user ID
     */
    public void setCreatedBy(int createdBy) {
        this.createdBy = createdBy;
    }

    /**
     * Returns the name of the reporting user.
     *
     * @return creator display name
     */
    public String getCreatorName() {
        return creatorName;
    }

    /**
     * Sets the name of the reporting user.
     *
     * @param creatorName creator display name
     */
    public void setCreatorName(String creatorName) {
        this.creatorName = creatorName;
    }

    @Override
    public String getSummary() {
        return "#" + getId() + " [" + category + "] " + title + " (" + status + ", " + upvotes + " upvotes)";
    }

    @Override
    public String toString() {
        return "Issue{" +
                "issueId=" + getId() +
                ", title='" + title + '\'' +
                ", category='" + category + '\'' +
                ", location='" + location + '\'' +
                ", status='" + status + '\'' +
                ", upvotes=" + upvotes +
                ", createdBy=" + createdBy +
                ", creatorName='" + creatorName + '\'' +
                ", createdAt=" + getCreatedAt() +
                '}';
    }
}
