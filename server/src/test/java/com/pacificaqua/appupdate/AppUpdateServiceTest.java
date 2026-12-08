package com.pacificaqua.appupdate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.appupdate.AppUpdateDtos.AndroidUpdateResponse;
import com.pacificaqua.appupdate.AppUpdateDtos.PublishResponse;
import com.pacificaqua.common.ApiException;
import com.pacificaqua.domain.AppRelease;
import com.pacificaqua.repo.AppReleaseRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class AppUpdateServiceTest {

  @Mock AppReleaseRepository releases;
  @Mock ApkStorageService apks;

  AppUpdateService service;

  @BeforeEach
  void setUp() {
    service = new AppUpdateService(releases, apks);
  }

  @Test
  void latestAndroidMapsRow() {
    AppRelease row = new AppRelease();
    row.setVersionCode(4);
    row.setVersionName("1.2.0");
    row.setApkPath("/uploads/apks/pacific-aqua-field-4.apk");
    row.setForceUpdate(true);
    row.setReleaseNotes("Bug fixes");
    when(releases.findFirstByPlatformAndActiveTrueOrderByVersionCodeDesc("android"))
        .thenReturn(Optional.of(row));

    AndroidUpdateResponse res = service.latestAndroid();
    assertEquals(4, res.versionCode());
    assertEquals("1.2.0", res.versionName());
    assertEquals("/uploads/apks/pacific-aqua-field-4.apk", res.apkUrl());
    assertTrue(res.forceUpdate());
    assertEquals("Bug fixes", res.releaseNotes());
  }

  @Test
  void latestAndroidBlankApkBecomesNull() {
    AppRelease row = new AppRelease();
    row.setVersionCode(3);
    row.setVersionName("1.1.1-prod");
    row.setApkPath("  ");
    row.setForceUpdate(false);
    when(releases.findFirstByPlatformAndActiveTrueOrderByVersionCodeDesc("android"))
        .thenReturn(Optional.of(row));

    AndroidUpdateResponse res = service.latestAndroid();
    assertNull(res.apkUrl());
    assertFalse(res.forceUpdate());
  }

  @Test
  void latestAndroidMissingThrows() {
    when(releases.findFirstByPlatformAndActiveTrueOrderByVersionCodeDesc("android"))
        .thenReturn(Optional.empty());
    assertThrows(ApiException.class, () -> service.latestAndroid());
  }

  @Test
  void publishStoresAndActivates() {
    MockMultipartFile apk = new MockMultipartFile(
        "apk", "app.apk", "application/vnd.android.package-archive", new byte[] {1, 2, 3});
    when(apks.store(eq(5), any())).thenReturn("/uploads/apks/pacific-aqua-field-5.apk");
    when(releases.save(any(AppRelease.class))).thenAnswer(inv -> {
      AppRelease r = inv.getArgument(0);
      r.setId(99L);
      return r;
    });

    PublishResponse res = service.publishAndroid(5, "1.2.1", false, "Notes", apk);
    verify(releases).deactivatePlatform("android");
    ArgumentCaptor<AppRelease> cap = ArgumentCaptor.forClass(AppRelease.class);
    verify(releases).save(cap.capture());
    assertEquals(5, cap.getValue().getVersionCode());
    assertEquals("/uploads/apks/pacific-aqua-field-5.apk", cap.getValue().getApkPath());
    assertTrue(cap.getValue().isActive());
    assertEquals(99L, res.id());
    assertEquals("1.2.1", res.versionName());
  }

  @Test
  void publishRejectsBadVersionCode() {
    MockMultipartFile apk = new MockMultipartFile("apk", "a.apk", "application/octet-stream", new byte[] {1});
    assertThrows(ApiException.class, () -> service.publishAndroid(0, "1.0", false, null, apk));
  }
}
