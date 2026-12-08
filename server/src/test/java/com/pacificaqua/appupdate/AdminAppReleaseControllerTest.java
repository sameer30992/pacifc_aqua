package com.pacificaqua.appupdate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.appupdate.AppUpdateDtos.PublishResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class AdminAppReleaseControllerTest {

  @Mock AppUpdateService updates;
  @InjectMocks AdminAppReleaseController controller;

  @Test
  void publishDelegates() {
    MockMultipartFile apk = new MockMultipartFile("apk", "a.apk", "application/octet-stream", new byte[] {1});
    PublishResponse expected = new PublishResponse(1L, 4, "1.2.0", "/uploads/apks/a.apk", false, true);
    when(updates.publishAndroid(eq(4), eq("1.2.0"), eq(false), isNull(), eq(apk))).thenReturn(expected);

    PublishResponse res = controller.publish(4, "1.2.0", false, null, apk);
    assertEquals(expected, res);
    verify(updates).publishAndroid(4, "1.2.0", false, null, apk);
  }
}
