package dao;

import exceptions.UniFixDatabaseException;
import models.User;

/**
 * Contract interface defining operations for User data access.
 * Implemented by {@link UserDAO} to promote loose coupling and interface-driven design.
 */
public interface UserDAOInterface {

    /**
     * Authenticates a user by email and password.
     *
     * @param email    user email
     * @param password user password
     * @return authenticated {@link User}, or null if credentials do not match
     * @throws UniFixDatabaseException if a database error occurs
     */
    User authenticate(String email, String password) throws UniFixDatabaseException;

    /**
     * Checks if an email address is already registered.
     *
     * @param email email to check
     * @return true if email exists
     * @throws UniFixDatabaseException if a database error occurs
     */
    boolean isEmailTaken(String email) throws UniFixDatabaseException;

    /**
     * Registers a new user account in the database.
     *
     * @param user          user profile details
     * @param plainPassword password string
     * @return true if registration succeeded
     * @throws UniFixDatabaseException if a database error occurs
     */
    boolean registerUser(User user, String plainPassword) throws UniFixDatabaseException;
}
