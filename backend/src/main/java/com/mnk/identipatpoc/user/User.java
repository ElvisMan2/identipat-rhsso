package com.mnk.identipatpoc.user;

import jakarta.persistence.*;

@Entity
@Table(name = "app_users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 40)
    private String username;
    @Column(nullable = false, unique = true, length = 8)
    private String dni;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;
    private String passwordHash;
    @Column(nullable = false, length = 80)
    private String firstName;
    @Column(nullable = false, length = 80)
    private String paternalLastName;
    @Column(nullable = false, length = 80)
    private String maternalLastName;
    @Column(length = 120)
    private String email;
    @Column(length = 20)
    private String mobilePhone;
    private long credentialVersion;
    @Version
    private long revision;

    protected User() {}

    public User(String username, String dni, Role role, String passwordHash,
                String firstName, String paternalLastName, String maternalLastName,
                String email, String mobilePhone) {
        this.username = username;
        this.dni = dni;
        this.role = role;
        this.passwordHash = passwordHash;
        updateProfile(firstName, paternalLastName, maternalLastName, email, mobilePhone);
    }

    public void updateProfile(String firstName, String paternalLastName, String maternalLastName,
                              String email, String mobilePhone) {
        this.firstName = firstName.trim();
        this.paternalLastName = paternalLastName.trim();
        this.maternalLastName = maternalLastName.trim();
        this.email = email == null ? "" : email.trim();
        this.mobilePhone = mobilePhone == null ? "" : mobilePhone.trim();
    }

    public void changePassword(String passwordHash) {
        this.passwordHash = passwordHash;
        invalidateCredentials();
    }

    public void invalidateCredentials() { credentialVersion++; }
    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getDni() { return dni; }
    public Role getRole() { return role; }
    public String getPasswordHash() { return passwordHash; }
    public String getFirstName() { return firstName; }
    public String getPaternalLastName() { return paternalLastName; }
    public String getMaternalLastName() { return maternalLastName; }
    public String getEmail() { return email; }
    public String getMobilePhone() { return mobilePhone; }
    public long getCredentialVersion() { return credentialVersion; }
}
