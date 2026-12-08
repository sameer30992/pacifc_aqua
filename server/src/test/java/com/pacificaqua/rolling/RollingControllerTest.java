package com.pacificaqua.rolling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.rolling.RollingDtos.CloseSessionRequest;
import com.pacificaqua.rolling.RollingDtos.NextStopResponse;
import com.pacificaqua.rolling.RollingDtos.DailyLineResponse;
import com.pacificaqua.rolling.RollingDtos.LoadSessionRequest;
import com.pacificaqua.rolling.RollingDtos.ReorderStopsRequest;
import com.pacificaqua.rolling.RollingDtos.RollingDetailResponse;
import com.pacificaqua.rolling.RollingDtos.RollingSummaryResponse;
import com.pacificaqua.rolling.RollingDtos.SessionResponse;
import com.pacificaqua.rolling.RollingDtos.SetDailyLinesRequest;
import com.pacificaqua.rolling.RollingDtos.UpsertRollingRequest;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RollingControllerTest {

  @Mock RollingService service;
  @InjectMocks RollingController controller;

  @Test
  void listAndGetDelegate() {
    List<RollingSummaryResponse> summaries = List.of();
    RollingDetailResponse detail = mock(RollingDetailResponse.class);
    when(service.list()).thenReturn(summaries);
    when(service.get(4L)).thenReturn(detail);
    assertEquals(summaries, controller.list());
    assertEquals(detail, controller.get(4L));
  }

  @Test
  void nextStopEmptyMessage() {
    when(service.nextStopForMe()).thenReturn(Optional.empty());
    var res = controller.nextStop();
    assertEquals(HttpStatus.OK, res.getStatusCode());
    assertTrue(res.getBody() instanceof Map);
    assertEquals("No rolling assigned today", ((Map<?, ?>) res.getBody()).get("message"));
  }

  @Test
  void nextStopReturnsPayload() {
    RollingDtos.NextStopResponse stop = mock(RollingDtos.NextStopResponse.class);
    when(service.nextStopForMe()).thenReturn(Optional.of(stop));
    assertEquals(stop, controller.nextStop().getBody());
  }

  @Test
  void crudAndSessionsDelegate() {
    UpsertRollingRequest upsert = mock(UpsertRollingRequest.class);
    RollingDetailResponse detail = mock(RollingDetailResponse.class);
    SessionResponse session = mock(SessionResponse.class);
    ReorderStopsRequest reorder = mock(ReorderStopsRequest.class);
    LoadSessionRequest load = mock(LoadSessionRequest.class);
    CloseSessionRequest close = mock(CloseSessionRequest.class);
    List<DailyLineResponse> daily = List.of();
    SetDailyLinesRequest setDaily = mock(SetDailyLinesRequest.class);

    when(service.create(upsert)).thenReturn(detail);
    when(service.update(2L, upsert)).thenReturn(detail);
    when(service.refreshLeftoverOrders(2L)).thenReturn(detail);
    when(service.reorderStops(2L, reorder)).thenReturn(detail);
    when(service.loadSession(2L, load)).thenReturn(session);
    when(service.acquireLoadLock(8L)).thenReturn(session);
    when(service.releaseLoadLock(8L)).thenReturn(session);
    when(service.closeSession(8L, close)).thenReturn(session);
    when(service.getCustomerDailyLines(10L)).thenReturn(daily);
    when(service.setCustomerDailyLines(10L, setDaily)).thenReturn(daily);

    assertEquals(detail, controller.create(upsert));
    assertEquals(detail, controller.update(2L, upsert));
    assertEquals(HttpStatus.NO_CONTENT, controller.delete(2L).getStatusCode());
    assertEquals(detail, controller.refreshLeftover(2L));
    assertEquals(detail, controller.reorder(2L, reorder));
    assertEquals(session, controller.load(2L, load));
    assertEquals(session, controller.acquireLock(8L));
    assertEquals(session, controller.releaseLock(8L));
    assertEquals(session, controller.close(8L, close));
    assertEquals(daily, controller.getDaily(10L));
    assertEquals(daily, controller.setDaily(10L, setDaily));
    verify(service).delete(2L);
  }
}