package com.pacificaqua.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "app_releases")
public class AppRelease {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 20)
  private String platform = "android";

  @Column(name = "version_code", nullable = false)
  private int versionCode;

  @Column(name = "version_name", nullable = false, length = 40)
  private String versionName;

  @Column(name = "apk_path", length = 255)
  private String apkPath;

  @Column(name = "force_update", nullable = false)
  private boolean forceUpdate;

  @Column(name = "release_notes", length = 500)
  private String releaseNotes;

  @Column(nullable = false)
  private boolean active = true;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt = Instant.now();

  @PreUpdate
  void onUpdate() {
    updatedAt = Instant.now();
  }

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }
  public String getPlatform() { return platform; }
  public void setPlatform(String platform) { this.platform = platform; }
  public int getVersionCode() { return versionCode; }
  public void setVersionCode(int versionCode) { this.versionCode = versionCode; }
  public String getVersionName() { return versionName; }
  public void setVersionName(String versionName) { this.versionName = versionName; }
  public String getApkPath() { return apkPath; }
  public void setApkPath(String apkPath) { this.apkPath = apkPath; }
  public boolean isForceUpdate() { return forceUpdate; }
  public void setForceUpdate(boolean forceUpdate) { this.forceUpdate = forceUpdate; }
  public String getReleaseNotes() { return releaseNotes; }
  public void setReleaseNotes(String releaseNotes) { this.releaseNotes = releaseNotes; }
  public boolean isActive() { return active; }
  public void setActive(boolean active) { this.active = active; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
}
