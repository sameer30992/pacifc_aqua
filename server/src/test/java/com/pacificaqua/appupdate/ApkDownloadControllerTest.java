package com.pacificaqua.appupdate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.ResponseEntity;

@ExtendWith(MockitoExtension.class)
class ApkDownloadControllerTest {

  @Mock ApkStorageService apks;
  @InjectMocks ApkDownloadController controller;

  @Test
  void downloadSetsApkContentType() {
    when(apks.open("pacific-aqua-field-4.apk"))
        .thenReturn(new ByteArrayResource(new byte[] {1, 2}));
    ResponseEntity<?> res = controller.download("pacific-aqua-field-4.apk");
    assertEquals(200, res.getStatusCode().value());
    assertEquals(
        "application/vnd.android.package-archive",
        res.getHeaders().getContentType().toString());
  }
}
