package cn.codesentinel.gitrepo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;

/**
 * Minimal repository registry (Phase 12.2 / Q1). Provides a stable id
 * for rule bindings without changing {@code review_task}. Named
 * {@code TrackedRepository} to avoid colliding with the existing GitHub
 * API DTO {@code cn.codesentinel.github.Repository}; the table is still
 * {@code repository}.
 */
@Entity
@Table(
        name = "repository",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_repository_owner_repo",
                columnNames = {"owner", "repo"}))
public class TrackedRepository {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner", nullable = false, length = 255)
    private String owner;

    @Column(name = "repo", nullable = false, length = 255)
    private String repo;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected TrackedRepository() {
    }

    public TrackedRepository(String owner, String repo) {
        this.owner = owner;
        this.repo = repo;
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getOwner() {
        return owner;
    }

    public String getRepo() {
        return repo;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
