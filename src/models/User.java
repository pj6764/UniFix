package models;

import java.sql.Timestamp;

/**
 * Model representing a UniFix user (Student or Administrator).
 * Inherits common identity and timestamp properties from {@link BaseEntity}.
 */
public class User extends BaseEntity {

    private String name;
    private String email;
    private String role; // "STUDENT" or "ADMIN"

    /**
     * Default no-arg constructor.
     */
    public User() {
        super();
    }

    /**
     * Constructs a new User before persistence.
     *
     * @param name  Full name of the user
     * @param email University email address
     * @param role  Role ("STUDENT" or "ADMIN")
     */
    public User(String name, String email, String role) {
        super();
        this.name = name;
        this.email = email;
        this.role = role;
    }

    /**
     * Constructs a persisted User with an assigned ID.
     *
     * @param userId Database primary key
     * @param name   Full name of the user
     * @param email  University email address
     * @param role   Role ("STUDENT" or "ADMIN")
     */
    public User(int userId, String name, String email, String role) {
        super(userId, null);
        this.name = name;
        this.email = email;
        this.role = role;
    }

    /**
     * Constructs a persisted User with an ID and creation timestamp.
     *
     * @param userId    Database primary key
     * @param name      Full name of the user
     * @param email     University email address
     * @param role      Role ("STUDENT" or "ADMIN")
     * @param createdAt Account creation timestamp
     */
    public User(int userId, String name, String email, String role, Timestamp createdAt) {
        super(userId, createdAt);
        this.name = name;
        this.email = email;
        this.role = role;
    }

    /**
     * Returns the user's ID (delegates to {@link BaseEntity#getId()}).
     *
     * @return user ID
     */
    public int getUserId() {
        return getId();
    }

    /**
     * Sets the user's ID (delegates to {@link BaseEntity#setId(int)}).
     *
     * @param userId user ID
     */
    public void setUserId(int userId) {
        setId(userId);
    }

    /**
     * Returns the user's full name.
     *
     * @return full name
     */
    public String getName() {
        return name;
    }

    /**
     * Sets the user's full name.
     *
     * @param name full name
     */
    public void setName(String name) {
        this.name = name;
    }

    /**
     * Returns the user's email address.
     *
     * @return email address
     */
    public String getEmail() {
        return email;
    }

    /**
     * Sets the user's email address.
     *
     * @param email email address
     */
    public void setEmail(String email) {
        this.email = email;
    }

    /**
     * Returns the user's role.
     *
     * @return role ("STUDENT" or "ADMIN")
     */
    public String getRole() {
        return role;
    }

    /**
     * Sets the user's role.
     *
     * @param role role ("STUDENT" or "ADMIN")
     */
    public void setRole(String role) {
        this.role = role;
    }

    /**
     * Checks whether this user has Administrator privileges.
     *
     * @return true if role is ADMIN
     */
    public boolean isAdmin() {
        return "ADMIN".equalsIgnoreCase(role);
    }

    /**
     * Checks whether this user has Student privileges.
     *
     * @return true if role is STUDENT
     */
    public boolean isStudent() {
        return "STUDENT".equalsIgnoreCase(role);
    }

    @Override
    public String getSummary() {
        return "[" + (role != null ? role : "STUDENT") + "] " + name + " (" + email + ")";
    }

    @Override
    public String toString() {
        return "User{" +
                "userId=" + getId() +
                ", name='" + name + '\'' +
                ", email='" + email + '\'' +
                ", role='" + role + '\'' +
                '}';
    }
}
