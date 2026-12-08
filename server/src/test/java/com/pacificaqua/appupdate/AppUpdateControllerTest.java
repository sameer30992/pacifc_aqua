package com.pacificaqua.appupdate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import com.pacificaqua.appupdate.AppUpdateDtos.AndroidUpdateResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AppUpdateControllerTest {

  @Mock AppUpdateService updates;
  @InjectMocks AppUpdateController controller;

  @Test
  void androidDelegates() {
    AndroidUpdateResponse body =
        new AndroidUpdateResponse(4, "1.2.0", "/uploads/apks/x.apk", false, "hi");
    when(updates.latestAndroid()).thenReturn(body);
    assertEquals(body, controller.android());
  }
}
