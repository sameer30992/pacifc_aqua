package com.pacificaqua.appupdate;

import com.pacificaqua.appupdate.AppUpdateDtos.AndroidUpdateResponse;
import com.pacificaqua.appupdate.AppUpdateDtos.PublishResponse;
import com.pacificaqua.common.ApiException;
import com.pacificaqua.common.TextSanitizer;
import com.pacificaqua.domain.AppRelease;
import com.pacificaqua.repo.AppReleaseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AppUpdateService {
  public static final String PLATFORM_ANDROID = "android";

  private final AppReleaseRepository releases;
  private final ApkStorageService apks;

  public AppUpdateService(AppReleaseRepository releases, ApkStorageService apks) {
    this.releases = releases;
    this.apks = apks;
  }

  @Transactional(readOnly = true)
  public AndroidUpdateResponse latestAndroid() {
    AppRelease row = releases
        .findFirstByPlatformAndActiveTrueOrderByVersionCodeDesc(PLATFORM_ANDROID)
        .orElseThrow(() -> ApiException.notFound("No Android release configured"));
    return new AndroidUpdateResponse(
        row.getVersionCode(),
        row.getVersionName(),
        blankToNull(row.getApkPath()),
        row.isForceUpdate(),
        blankToNull(row.getReleaseNotes()));
  }

  @Transactional
  public PublishResponse publishAndroid(
      int versionCode,
      String versionName,
      boolean forceUpdate,
      String releaseNotes,
      MultipartFile apk) {
    if (versionCode < 1) {
      throw ApiException.badRequest("versionCode must be >= 1");
    }
    String name = TextSanitizer.clean(versionName);
    if (name == null || name.isBlank() || name.length() > 40) {
      throw ApiException.badRequest("versionName is required (max 40 chars)");
    }
    String notes = TextSanitizer.clean(releaseNotes);
    if (notes != null && notes.length() > 500) {
      throw ApiException.badRequest("releaseNotes max 500 chars");
    }

    String apkPath = apks.store(versionCode, apk);
    releases.deactivatePlatform(PLATFORM_ANDROID);

    AppRelease row = new AppRelease();
    row.setPlatform(PLATFORM_ANDROID);
    row.setVersionCode(versionCode);
    row.setVersionName(name.trim());
    row.setApkPath(apkPath);
    row.setForceUpdate(forceUpdate);
    row.setReleaseNotes(notes == null || notes.isBlank() ? null : notes.trim());
    row.setActive(true);
    releases.save(row);

    return new PublishResponse(
        row.getId(),
        row.getVersionCode(),
        row.getVersionName(),
        row.getApkPath(),
        row.isForceUpdate(),
        row.isActive());
  }

  private static String blankToNull(String s) {
    return s == null || s.isBlank() ? null : s;
  }
}
