package com.pacificaqua.appupdate;

import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ApkDownloadController {
  private static final MediaType APK_TYPE =
      MediaType.parseMediaType("application/vnd.android.package-archive");

  private final ApkStorageService apks;

  public ApkDownloadController(ApkStorageService apks) {
    this.apks = apks;
  }

  @GetMapping("/uploads/apks/{filename:.+}")
  public ResponseEntity<Resource> download(@PathVariable String filename) {
    Resource body = apks.open(filename);
    return ResponseEntity.ok()
        .contentType(APK_TYPE)
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
        .body(body);
  }
}
