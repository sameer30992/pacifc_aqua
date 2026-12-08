package com.pacificaqua.appupdate;

import com.pacificaqua.appupdate.AppUpdateDtos.PublishResponse;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/admin/app-releases")
public class AdminAppReleaseController {
  private final AppUpdateService updates;

  public AdminAppReleaseController(AppUpdateService updates) {
    this.updates = updates;
  }

  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN')")
  public PublishResponse publish(
      @RequestParam int versionCode,
      @RequestParam String versionName,
      @RequestParam(defaultValue = "false") boolean forceUpdate,
      @RequestParam(required = false) String releaseNotes,
      @RequestParam("apk") MultipartFile apk) {
    return updates.publishAndroid(versionCode, versionName, forceUpdate, releaseNotes, apk);
  }
}
