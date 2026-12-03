package models;

import java.sql.Timestamp;

/**
 * Abstract base entity representing persistent domain objects in UniFix.
 * Provides common identity and timestamp attributes along with a polymorphic
 * summary contract implemented by concrete models.
 */
public abstract class BaseEntity {

    private int id;
    private Timestamp createdAt;

    /**
     * Default constructor.
     */
    protected BaseEntity() {
    }

    /**
     * Constructs a base entity with an explicit identifier and creation timestamp.
     *
     * @param id        Unique entity identifier
     * @param createdAt Creation timestamp
     */
    protected BaseEntity(int id, Timestamp createdAt) {
        this.id = id;
        this.createdAt = createdAt;
    }

    /**
     * Returns the entity's primary identifier.
     *
     * @return entity ID
     */
    public int getId() {
        return id;
    }

    /**
     * Sets the entity's primary identifier.
     *
     * @param id entity ID
     */
    public void setId(int id) {
        this.id = id;
    }

    /**
     * Returns the creation timestamp of the entity.
     *
     * @return creation timestamp, or null if not set
     */
    public Timestamp getCreatedAt() {
        return createdAt;
    }

    /**
     * Sets the creation timestamp of the entity.
     *
     * @param createdAt creation timestamp
     */
    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    /**
     * Returns a concise, human-readable summary of the entity.
     * Concrete subclasses must override this method for polymorphic display.
     *
     * @return formatted summary string
     */
    public abstract String getSummary();

    @Override
    public String toString() {
        return getClass().getSimpleName() + "{id=" + id + ", createdAt=" + createdAt + "}";
    }
}
