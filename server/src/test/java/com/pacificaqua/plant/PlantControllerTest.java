package com.pacificaqua.plant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pacificaqua.plant.PlantDtos.CloseTripRequest;
import com.pacificaqua.plant.PlantDtos.CreateTripRequest;
import com.pacificaqua.plant.PlantDtos.PlantSummary;
import com.pacificaqua.plant.PlantDtos.TripResponse;
import java.time.LocalDate;
import java.util.List;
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
class PlantControllerTest {

  @Mock PlantService service;
  @InjectMocks PlantController controller;

  @Test
  void listAndSummaryDelegate() {
    LocalDate from = LocalDate.of(2025, 1, 1);
    LocalDate to = LocalDate.of(2025, 1, 31);
    List<TripResponse> trips = List.of();
    PlantSummary summary = mock(PlantSummary.class);
    when(service.list(from, to)).thenReturn(trips);
    when(service.summary()).thenReturn(summary);
    assertEquals(trips, controller.list(from, to));
    assertEquals(summary, controller.summary());
  }

  @Test
  void openMineNoContentWhenAbsent() {
    when(service.openMine()).thenReturn(null);
    var res = controller.openMine();
    assertEquals(HttpStatus.NO_CONTENT, res.getStatusCode());
    assertNull(res.getBody());
  }

  @Test
  void openMineOkWhenPresent() {
    TripResponse trip = mock(TripResponse.class);
    when(service.openMine()).thenReturn(trip);
    var res = controller.openMine();
    assertEquals(HttpStatus.OK, res.getStatusCode());
    assertEquals(trip, res.getBody());
  }

  @Test
  void createAndCloseDelegate() {
    CreateTripRequest create = mock(CreateTripRequest.class);
    CloseTripRequest close = mock(CloseTripRequest.class);
    TripResponse trip = mock(TripResponse.class);
    when(service.create(create)).thenReturn(trip);
    when(service.close(2L, close)).thenReturn(trip);
    assertEquals(trip, controller.create(create));
    assertEquals(trip, controller.close(2L, close));
  }
}