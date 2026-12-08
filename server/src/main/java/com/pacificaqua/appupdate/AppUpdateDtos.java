package com.pacificaqua.appupdate;

public final class AppUpdateDtos {
  private AppUpdateDtos() {}

  public record AndroidUpdateResponse(
      int versionCode,
      String versionName,
      String apkUrl,
      boolean forceUpdate,
      String releaseNotes) {}

  public record PublishResponse(
      long id,
      int versionCode,
      String versionName,
      String apkPath,
      boolean forceUpdate,
      boolean active) {}
}
