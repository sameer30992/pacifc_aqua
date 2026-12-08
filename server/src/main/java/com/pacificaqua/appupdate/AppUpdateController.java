package com.pacificaqua.appupdate;

import com.pacificaqua.appupdate.AppUpdateDtos.AndroidUpdateResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/app/updates")
public class AppUpdateController {
  private final AppUpdateService updates;

  public AppUpdateController(AppUpdateService updates) {
    this.updates = updates;
  }

  /** Public: field APK compares local versionCode to this payload. */
  @GetMapping("/android")
  public AndroidUpdateResponse android() {
    return updates.latestAndroid();
  }
}
