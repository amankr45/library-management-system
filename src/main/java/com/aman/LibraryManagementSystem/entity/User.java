package com.aman.LibraryManagementSystem.entity;

import com.aman.LibraryManagementSystem.enums.Role;
import jakarta.persistence.*;

@Entity
@Table(
        name = "users",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_users_email", columnNames = "email"),
                @UniqueConstraint(name = "uk_users_google_id", columnNames = "google_id")
        }
)
public class User {

    @Id
    @GeneratedValue(
            strategy = GenerationType.SEQUENCE,
            generator = "userSeqGen"
    )
    @SequenceGenerator(
            name = "userSeqGen",
            sequenceName = "user_id_seq",
            allocationSize = 1
    )
    private Long id;

    @Column(
            nullable = false,
            length = 100
    )
    private String name;

    @Column(
            nullable = false,
            unique = true,
            length = 150
    )
    private String email;

    @Column(
            name = "google_id",
            unique = true,
            length = 255
    )
    private String googleId;

    @Column(
            nullable = true,
            length = 255
    )
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(
            nullable = false,
            length = 30
    )
    private Role role;

    @Column(
            nullable = false
    )
    private boolean enabled = true;

    protected User() {
    }

    public User(
            String name,
            String email,
            String password,
            Role role
    ) {
        this(name, email, password, role, null);
    }

    public User(
            String name,
            String email,
            String password,
            Role role,
            String googleId
    ) {
        this.name = name;
        this.email = email;
        this.password = password;
        this.role = role;
        this.googleId = googleId;
        this.enabled = true;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getGoogleId() {
        return googleId;
    }

    public String getPassword() {
        return password;
    }

    public Role getRole() {
        return role;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public void setGoogleId(String googleId) {
        this.googleId = googleId;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
