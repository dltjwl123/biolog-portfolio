package com.biolog.biologserver.user.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.time.Instant;

@Entity
@Table(name = "users")
public class User {

    @jakarta.persistence.Version
    @Column(name = "row_version", nullable = false)
    private long rowVersion;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(unique = true, length = 254)
    private String email;

    @Column(length = 60)
    private String password;

    @Column(name = "recovery_email", nullable = false, length = 254)
    private String recoveryEmail;

    @Column(name = "recovery_email_verified_at", nullable = false)
    private LocalDateTime recoveryEmailVerifiedAt;

    @Column(unique = true, length = 20)
    private String nickname;

    @Column(length = 500)
    private String description;

    @Column(name = "profile_photo_path", length = 512)
    private String profilePhotoPath;

    @Column(name = "is_activity_invisible", nullable = false, columnDefinition = "boolean default false")
    private boolean isActivityInvisible;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean blocked;

    @Column(name = "blocked_until")
    private Instant blockedUntil;

    public boolean isBlocked() { return blocked && (blockedUntil == null || blockedUntil.isAfter(Instant.now())); }
    public void setBlocked(boolean value) {
        if (blocked != value || blockedUntil != null) { blocked = value; blockedUntil = null; credentialVersion++; }
    }

    private Integer status;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "credential_version", nullable = false, columnDefinition = "integer default 0")
    private int credentialVersion;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @OneToOne(mappedBy = "user", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    private SocialAccount socialAccount;

    protected User() {
    }

    private User(
            String email,
            String password,
            String recoveryEmail,
            String nickname,
            String description
    ) {
        this.email = email;
        this.password = password;
        this.recoveryEmail = recoveryEmail;
        this.recoveryEmailVerifiedAt = LocalDateTime.now();
        this.nickname = nickname;
        this.description = description;
        this.status = 1;
    }

    public static User emailUser(String email, String password, String nickname) {
        return emailUser(email, password, nickname, "");
    }

    public static User emailUser(String email, String password, String nickname, String description) {
        return new User(email, password, email, nickname, description);
    }

    public static User socialUser(String nickname, String recoveryEmail) {
        return socialUser(nickname, "", recoveryEmail);
    }

    public static User socialUser(String nickname, String description, String recoveryEmail) {
        return new User(null, null, recoveryEmail, nickname, description);
    }

    public Integer getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPassword() {
        return password;
    }

    public String getRecoveryEmail() {
        return recoveryEmail;
    }

    public LocalDateTime getRecoveryEmailVerifiedAt() {
        return recoveryEmailVerifiedAt;
    }

    public String getNickname() {
        return nickname;
    }

    public String getPublicNickname() {
        return nickname;
    }

    public String getDescription() {
        return description == null ? "" : description;
    }

    public String getPublicDescription() {
        return getDescription();
    }

    public String getProfilePhotoPath() {
        return profilePhotoPath;
    }

    public String getPublicProfilePhotoPath() {
        return profilePhotoPath;
    }

    public boolean isActivityInvisible() {
        return isActivityInvisible;
    }

    public Integer getStatus() {
        return status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public LocalDateTime getDeletedAt() {
        return deletedAt;
    }

    public int getCredentialVersion() {
        return credentialVersion;
    }

    public SocialAccount getSocialAccount() {
        return socialAccount;
    }

    void attachSocialAccount(SocialAccount socialAccount) {
        if (this.email != null || this.password != null) {
            throw new IllegalStateException("이메일 가입 사용자는 소셜 계정을 연결할 수 없습니다.");
        }
        if (this.socialAccount != null) {
            throw new IllegalStateException("사용자는 하나의 소셜 계정만 연결할 수 있습니다.");
        }
        this.socialAccount = socialAccount;
    }

    public void updateProfile(String description, String profilePhotoPath) {
        updateProfile(description, profilePhotoPath, isActivityInvisible);
    }

    public void updateProfile(String description, String profilePhotoPath, boolean isActivityInvisible) {
        this.description = description;
        this.profilePhotoPath = profilePhotoPath;
        this.isActivityInvisible = isActivityInvisible;
    }

    public void deactivate() {
        this.status = 2;
        this.deletedAt = LocalDateTime.now();
        this.socialAccount = null;
    }

    public void resetNicknameByModeration(String replacementNickname) {
        if (replacementNickname == null || replacementNickname.isBlank()) {
            throw new IllegalArgumentException("대체 닉네임은 비어 있을 수 없습니다.");
        }
        nickname = replacementNickname;
    }

    public void updateNickname(String nextNickname) {
        if (nextNickname == null || nextNickname.isBlank()) {
            throw new IllegalArgumentException("닉네임은 비어 있을 수 없습니다.");
        }
        nickname = nextNickname;
    }

    public void changePassword(String encodedPassword) {
        if (email == null || password == null) {
            throw new IllegalStateException("이메일 회원만 비밀번호를 변경할 수 있습니다.");
        }
        if (encodedPassword == null || encodedPassword.isBlank()) {
            throw new IllegalArgumentException("암호화된 비밀번호는 비어 있을 수 없습니다.");
        }
        password = encodedPassword;
        credentialVersion += 1;
    }

    public void resetProfilePhotoByModeration() {
        profilePhotoPath = null;
    }

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (description == null) {
            description = "";
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
